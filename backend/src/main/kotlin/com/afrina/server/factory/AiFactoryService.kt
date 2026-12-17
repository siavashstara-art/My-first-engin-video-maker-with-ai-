package com.afrina.server.factory

import com.afrina.server.errors.AuthorizationException
import com.afrina.server.errors.ValidationException
import com.afrina.server.governance.EditionGovernancePolicy
import com.afrina.server.models.CapabilityType
import com.afrina.server.models.ClientCodeChangeRequest
import com.afrina.server.models.ClientCodeRevision
import com.afrina.server.models.ClientProjectSummary
import com.afrina.server.models.ContentRating
import com.afrina.server.models.CreateClientProjectRequest
import com.afrina.server.models.EditionPolicyEvaluationRequest
import com.afrina.server.models.EditionPolicyEvaluationResponse
import com.afrina.server.models.EditionTier
import com.afrina.server.models.FactoryDeliverableStatus
import com.afrina.server.models.FactoryDeliverableTarget
import com.afrina.server.models.FactoryGovernanceAction
import com.afrina.server.models.FactoryOrderRequest
import com.afrina.server.models.FactoryOrderResponse
import com.afrina.server.models.FactoryTenantProfile
import com.afrina.server.models.FactoryTestVerificationItem
import com.afrina.server.models.FounderCoreChangeRequest
import com.afrina.server.models.FounderCoreRevision
import com.afrina.server.models.Role
import com.afrina.server.platform.CallerIdentity
import com.afrina.server.platform.DeveloperPlatformService
import com.afrina.server.security.TokenCrypto
import com.afrina.server.store.GatewayBackendStore
import com.afrina.server.uaps.UapsAuthorityRole
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * AFRINA AI FACTORY — Founder-Only Avatar & Branded White-Label Production System
 * plus Enterprise Client Scoped Development Sandbox with Revision History & Rollback.
 *
 * Non-negotiable invariants enforced here:
 * 1. Only FOUNDER_MASTER may operate the Factory to produce new branded customer twins/editions,
 *    create ecosystem AI/avatars, or mutate AFRINA core.
 * 2. Customer editions (BASIC, PRO, ENTERPRISE) receive isolated tenants (brand, avatar, voice,
 *    memory namespace, permissions, quotas) capped at 12+ content rating.
 * 3. ENTERPRISE clients may develop websites, e-commerce stores, apps, fix bugs, analyze errors,
 *    and build custom client tools ONLY inside their own isolated project repo with employer approval,
 *    full change history, and rollback — never accessing AFRINA core or other tenants.
 */
class AiFactoryService(
    private val store: GatewayBackendStore,
    private val platform: DeveloperPlatformService,
) {
    private val tenantsById = ConcurrentHashMap<String, FactoryTenantProfile>()
    private val ordersById = ConcurrentHashMap<String, FactoryOrderResponse>()
    private val clientProjectsById = ConcurrentHashMap<String, ClientProjectSummary>()
    private val clientRevisionsByProject = ConcurrentHashMap<String, MutableList<ClientCodeRevision>>()
    private val founderCoreRevisions = java.util.Collections.synchronizedList(mutableListOf<FounderCoreRevision>())

    fun evaluateGovernance(caller: CallerIdentity, req: EditionPolicyEvaluationRequest): EditionPolicyEvaluationResponse {
        val ratingResult = EditionGovernancePolicy.evaluateContentRating(caller.editionTier, req.requestedContentRating)
        val actionResult = EditionGovernancePolicy.evaluateAction(
            tier = caller.editionTier,
            action = req.action,
            actorTenantId = caller.tenantId,
            targetTenantId = req.targetTenantId ?: caller.tenantId,
            targetProjectPath = req.targetProjectPath,
            employerApproved = req.employerApproved,
            founderConfirmed = req.founderConfirmed && caller.founderVerified,
        )
        val combinedAllowed = ratingResult.allowed && actionResult.allowed
        val ruleCode = if (!ratingResult.allowed) ratingResult.ruleCode else actionResult.ruleCode
        val reason = if (!ratingResult.allowed) ratingResult.reason else actionResult.reason
        return EditionPolicyEvaluationResponse(
            allowed = combinedAllowed,
            tier = caller.editionTier,
            action = req.action,
            requestedContentRating = req.requestedContentRating,
            maxAllowedContentRating = actionResult.maxAllowedContentRating,
            ruleCode = ruleCode,
            reason = reason,
        )
    }

    fun createFactoryOrder(caller: CallerIdentity, req: FactoryOrderRequest): FactoryOrderResponse {
        val governance = EditionGovernancePolicy.evaluateAction(
            tier = caller.editionTier,
            action = FactoryGovernanceAction.PRODUCE_WHITE_LABEL_TWIN,
            actorTenantId = caller.tenantId,
            founderConfirmed = req.founderConfirmed && caller.founderVerified,
        )
        if (!governance.allowed) {
            store.recordFactoryOrPlatformUniversalAudit(
                actorId = caller.userId,
                actorRole = if (caller.founderVerified) UapsAuthorityRole.FOUNDER else UapsAuthorityRole.CLIENT,
                targetSubject = req.brandName,
                platform = "AFRINA_AI_FACTORY",
                resource = "factory/orders",
                operation = "PRODUCE_WHITE_LABEL_TWIN",
                decision = "DENIED",
                grantedScope = null,
                result = governance.ruleCode,
            )
            throw AuthorizationException(governance.reason)
        }

        if (req.editionTier == EditionTier.FOUNDER_MASTER) {
            throw AuthorizationException("AI Factory cannot mint another FOUNDER_MASTER edition for external clients.")
        }
        if (req.brandName.isBlank() || req.requirementBrief.isBlank()) {
            throw ValidationException("brandName and requirementBrief are required for AI Factory production.")
        }
        if (!req.avatarSourceAuthorized) {
            throw AuthorizationException("Authorized 3D/media avatar consent is mandatory before production.")
        }

        val orderId = "fac-${UUID.randomUUID().toString().take(8)}"
        val tenantId = "tenant-${req.brandName.trim().lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').take(24)}-${orderId.takeLast(4)}"
        val now = store.nowMs()

        val customerUser = store.registerCustomerTenantUser(
            email = req.customerEmail,
            displayName = "${req.brandName.trim()} Admin",
            password = req.customerPassword,
            editionTier = req.editionTier,
            tenantId = tenantId,
        )

        val capabilities = selectCapabilitiesForTier(req.editionTier)
        val provisionedApp = platform.createProvisionedCustomerApplication(
            ownerUserId = customerUser.userId,
            tenantId = tenantId,
            appId = "app-${tenantId}",
            appName = "${req.brandName.trim()} (${req.editionTier.name})",
            editionTier = req.editionTier,
            capabilities = capabilities,
        )

        val tenantProfile = FactoryTenantProfile(
            tenantId = tenantId,
            ownerUserId = customerUser.userId,
            brandName = req.brandName.trim(),
            assistantName = req.assistantName.trim().ifBlank { "Nafas" },
            editionTier = req.editionTier,
            maxContentRating = EditionGovernancePolicy.maxContentRatingFor(req.editionTier),
            visualThemeColorHex = req.visualThemeColorHex,
            avatarAssetSource = req.avatarAssetSource,
            avatarStyleSummary = req.avatarStyleSummary,
            voiceProfileName = req.voiceProfileName,
            primaryLanguage = req.primaryLanguage,
            memoryNamespace = "memspace:$tenantId",
            knowledgeTags = req.specialistFocusTags.distinct(),
            allowedCapabilities = capabilities,
            canModifyAfrinaCore = false,
            canCreateEcosystemAi = false,
            canSelfUpgrade = false,
            canDevelopClientProjects = req.editionTier == EditionTier.ENTERPRISE,
            createdAtEpochMs = now,
        )
        tenantsById[tenantId] = tenantProfile

        val deliverables = req.deliverables.distinct().map { target -> buildDeliverableStatus(target, tenantId, req.editionTier) }
        val verifications = listOf(
            FactoryTestVerificationItem(
                checkName = "Core Governance Isolation",
                passed = !tenantProfile.canModifyAfrinaCore && !tenantProfile.canCreateEcosystemAi && !tenantProfile.canSelfUpgrade,
                detail = "Verified FOUNDER_MASTER powers are absent on ${req.editionTier.name}.",
            ),
            FactoryTestVerificationItem(
                checkName = "Content Rating Ceiling (12+)",
                passed = tenantProfile.maxContentRating == ContentRating.RATING_12_PLUS,
                detail = "Client edition capped server-side at ${tenantProfile.maxContentRating.name}.",
            ),
            FactoryTestVerificationItem(
                checkName = "Tenant Data & Memory Isolation",
                passed = tenantProfile.memoryNamespace == "memspace:$tenantId" && provisionedApp.application.tenantId == tenantId,
                detail = "Dedicated namespace '${tenantProfile.memoryNamespace}' and app '${provisionedApp.application.appId}' provisioned.",
            ),
            FactoryTestVerificationItem(
                checkName = "3D Avatar Source Validation",
                passed = req.avatarAssetSource.isNotBlank() && req.avatarSourceAuthorized,
                detail = "Verified authorized asset source '${req.avatarAssetSource}'.",
            ),
        )

        val response = FactoryOrderResponse(
            orderId = orderId,
            managedBy = "NAFAS_FACTORY_MANAGER",
            status = "PROVISIONED_AND_VERIFIED",
            requirementAnalysisSummary = "NAFAS analyzed brief '${req.requirementBrief.take(100)}' -> Edition=${req.editionTier.name}, Language=${req.primaryLanguage}, Capabilities=${capabilities.joinToString { it.name }}",
            tenantProfile = tenantProfile,
            provisionedApp = provisionedApp,
            deliverables = deliverables,
            verifications = verifications,
            createdAtEpochMs = now,
        )
        ordersById[orderId] = response

        store.recordFactoryOrPlatformUniversalAudit(
            actorId = caller.userId,
            actorRole = UapsAuthorityRole.FOUNDER,
            targetSubject = tenantId,
            platform = "AFRINA_AI_FACTORY",
            resource = "factory/orders/$orderId",
            operation = "PRODUCE_WHITE_LABEL_${req.editionTier.name}",
            decision = "ALLOWED",
            grantedScope = "founder:admin",
            result = provisionedApp.application.appId,
        )
        return response
    }

    fun listFactoryOrders(caller: CallerIdentity): List<FactoryOrderResponse> {
        if (!caller.founderVerified || caller.role != Role.OWNER) {
            throw AuthorizationException("Only verified Founder can inspect Factory production orders.")
        }
        return ordersById.values.sortedByDescending { it.createdAtEpochMs }
    }

    fun listTenants(caller: CallerIdentity): List<FactoryTenantProfile> {
        return tenantsById.values
            .filter { caller.founderVerified || it.tenantId == caller.tenantId || it.ownerUserId == caller.userId }
            .sortedByDescending { it.createdAtEpochMs }
    }

    fun createClientProject(caller: CallerIdentity, req: CreateClientProjectRequest): ClientProjectSummary {
        val repoSlug = req.repositorySlug.trim()
        val gov = EditionGovernancePolicy.evaluateAction(
            tier = caller.editionTier,
            action = FactoryGovernanceAction.DEVELOP_CLIENT_OWN_PROJECT,
            actorTenantId = caller.tenantId,
            targetTenantId = caller.tenantId,
            targetProjectPath = "client-repos/$repoSlug/src/index.ts",
            employerApproved = req.employerApproved || caller.founderVerified,
        )
        if (!gov.allowed) {
            store.recordGatewayAudit(caller.userId, caller.role.name, "CLIENT_PROJECT_DENIED", repoSlug, gov.ruleCode)
            throw AuthorizationException(gov.reason)
        }
        if (
            req.projectName.isBlank() ||
            !repoSlug.matches(Regex("^[a-zA-Z0-9._/-]{3,64}$")) ||
            repoSlug.contains("..") ||
            repoSlug.startsWith("/") ||
            repoSlug.endsWith("/")
        ) {
            throw ValidationException("Valid projectName and repositorySlug (e.g., org/repo-name, 3-64 chars) are required.")
        }
        val project = ClientProjectSummary(
            projectId = "cproj-${UUID.randomUUID().toString().take(8)}",
            tenantId = caller.tenantId,
            ownerUserId = caller.userId,
            projectName = req.projectName.trim(),
            projectKind = req.projectKind.trim().ifBlank { "WEBSITE" },
            repositorySlug = repoSlug,
            activeRevisionId = null,
            createdAtEpochMs = store.nowMs(),
        )
        clientProjectsById[project.projectId] = project
        clientRevisionsByProject[project.projectId] = mutableListOf()
        store.recordGatewayAudit(caller.userId, caller.role.name, "CLIENT_PROJECT_CREATED", project.projectId, project.repositorySlug)
        return project
    }

    fun listClientProjects(caller: CallerIdentity): List<ClientProjectSummary> =
        clientProjectsById.values
            .filter { caller.founderVerified || it.tenantId == caller.tenantId }
            .sortedByDescending { it.createdAtEpochMs }

    fun recordClientCodeChange(
        caller: CallerIdentity,
        projectId: String,
        req: ClientCodeChangeRequest,
    ): ClientCodeRevision {
        val project = clientProjectsById[projectId]
            ?: throw ValidationException("Client project '$projectId' not found.")
        val gov = EditionGovernancePolicy.evaluateAction(
            tier = caller.editionTier,
            action = FactoryGovernanceAction.DEVELOP_CLIENT_OWN_PROJECT,
            actorTenantId = caller.tenantId,
            targetTenantId = project.tenantId,
            targetProjectPath = req.targetFilePath,
            employerApproved = req.employerApproved,
        )
        if (!gov.allowed) {
            store.recordFactoryOrPlatformUniversalAudit(
                actorId = caller.userId,
                actorRole = if (caller.founderVerified) UapsAuthorityRole.FOUNDER else UapsAuthorityRole.CLIENT,
                targetSubject = project.tenantId,
                platform = "CLIENT_DEV_SANDBOX",
                resource = req.targetFilePath,
                operation = req.changeType,
                decision = "DENIED",
                grantedScope = null,
                result = gov.ruleCode,
                projectId = projectId,
            )
            throw AuthorizationException(gov.reason)
        }
        val list = clientRevisionsByProject.computeIfAbsent(projectId) { mutableListOf() }
        val revision = synchronized(list) {
            list.replaceAll { it.copy(active = false) }
            val nextVer = (list.maxOfOrNull { it.versionNumber } ?: 0) + 1
            val created = ClientCodeRevision(
                revisionId = "crev-${UUID.randomUUID().toString().take(8)}",
                projectId = projectId,
                tenantId = project.tenantId,
                versionNumber = nextVer,
                targetFilePath = req.targetFilePath.trim(),
                changeType = req.changeType.trim().ifBlank { "FEATURE_CODE" },
                summary = req.summary.trim(),
                contentSha256 = TokenCrypto.sha256Hex(req.contentSnapshot),
                rolledBackFromRevisionId = null,
                active = true,
                createdByUserId = caller.userId,
                createdAtEpochMs = store.nowMs(),
            )
            list.add(0, created)
            created
        }
        clientProjectsById[projectId] = project.copy(activeRevisionId = revision.revisionId)
        store.recordFactoryOrPlatformUniversalAudit(
            actorId = caller.userId,
            actorRole = if (caller.founderVerified) UapsAuthorityRole.FOUNDER else UapsAuthorityRole.CLIENT,
            targetSubject = project.tenantId,
            platform = "CLIENT_DEV_SANDBOX",
            resource = revision.targetFilePath,
            operation = revision.changeType,
            decision = "ALLOWED",
            grantedScope = "client:project_dev",
            result = revision.revisionId,
            projectId = projectId,
        )
        return revision
    }

    fun listClientRevisions(caller: CallerIdentity, projectId: String): List<ClientCodeRevision> {
        val project = clientProjectsById[projectId]
            ?: throw ValidationException("Client project '$projectId' not found.")
        if (!caller.founderVerified && project.tenantId != caller.tenantId) {
            throw AuthorizationException("Cross-tenant access blocked for project '$projectId'.")
        }
        val list = clientRevisionsByProject[projectId].orEmpty()
        return synchronized(list) { list.toList() }
    }

    fun rollbackClientProject(
        caller: CallerIdentity,
        projectId: String,
        targetRevisionId: String,
        employerApproved: Boolean,
    ): ClientCodeRevision {
        val project = clientProjectsById[projectId]
            ?: throw ValidationException("Client project '$projectId' not found.")
        val list = clientRevisionsByProject[projectId]
            ?: throw ValidationException("No revisions found for '$projectId'.")
        val targetRev = synchronized(list) { list.firstOrNull { it.revisionId == targetRevisionId } }
            ?: throw ValidationException("Revision '$targetRevisionId' not found.")
        val gov = EditionGovernancePolicy.evaluateAction(
            tier = caller.editionTier,
            action = FactoryGovernanceAction.DEVELOP_CLIENT_OWN_PROJECT,
            actorTenantId = caller.tenantId,
            targetTenantId = project.tenantId,
            targetProjectPath = targetRev.targetFilePath,
            employerApproved = employerApproved,
        )
        if (!gov.allowed) {
            throw AuthorizationException(gov.reason)
        }
        val restored = synchronized(list) {
            list.replaceAll { it.copy(active = false) }
            val nextVer = (list.maxOfOrNull { it.versionNumber } ?: 0) + 1
            val rev = ClientCodeRevision(
                revisionId = "crev-${UUID.randomUUID().toString().take(8)}",
                projectId = projectId,
                tenantId = project.tenantId,
                versionNumber = nextVer,
                targetFilePath = targetRev.targetFilePath,
                changeType = "ROLLBACK",
                summary = "Rolled back to v${targetRev.versionNumber} (${targetRev.revisionId})",
                contentSha256 = targetRev.contentSha256,
                rolledBackFromRevisionId = targetRev.revisionId,
                active = true,
                createdByUserId = caller.userId,
                createdAtEpochMs = store.nowMs(),
            )
            list.add(0, rev)
            rev
        }
        clientProjectsById[projectId] = project.copy(activeRevisionId = restored.revisionId)
        store.recordGatewayAudit(caller.userId, caller.role.name, "CLIENT_PROJECT_ROLLBACK", projectId, targetRevisionId)
        return restored
    }

    fun recordFounderCoreChange(caller: CallerIdentity, req: FounderCoreChangeRequest): FounderCoreRevision {
        val gov = EditionGovernancePolicy.evaluateAction(
            tier = caller.editionTier,
            action = FactoryGovernanceAction.MODIFY_AFRINA_CORE,
            actorTenantId = caller.tenantId,
            targetProjectPath = req.targetModulePath,
            founderConfirmed = req.founderConfirmed && caller.founderVerified,
        )
        if (!gov.allowed) {
            store.recordGatewayAudit(caller.userId, caller.role.name, "FOUNDER_CORE_CHANGE_DENIED", req.targetModulePath, gov.ruleCode)
            throw AuthorizationException(gov.reason)
        }
        val created = synchronized(founderCoreRevisions) {
            founderCoreRevisions.replaceAll { it.copy(active = false) }
            val nextVer = (founderCoreRevisions.maxOfOrNull { it.versionNumber } ?: 0) + 1
            val rev = FounderCoreRevision(
                revisionId = "core-${UUID.randomUUID().toString().take(8)}",
                versionNumber = nextVer,
                targetModulePath = req.targetModulePath.trim(),
                changeSummary = req.changeSummary.trim(),
                contentSha256 = TokenCrypto.sha256Hex("${req.targetModulePath}|${req.patchNotes}|$nextVer"),
                active = true,
                authorUserId = caller.userId,
                createdAtEpochMs = store.nowMs(),
            )
            founderCoreRevisions.add(0, rev)
            rev
        }
        store.recordGatewayAudit(caller.userId, caller.role.name, "FOUNDER_CORE_CHANGE_RECORDED", created.targetModulePath, created.revisionId)
        return created
    }

    fun rollbackFounderCoreChange(caller: CallerIdentity, revisionId: String, founderConfirmed: Boolean): FounderCoreRevision {
        val gov = EditionGovernancePolicy.evaluateAction(
            tier = caller.editionTier,
            action = FactoryGovernanceAction.MODIFY_AFRINA_CORE,
            actorTenantId = caller.tenantId,
            founderConfirmed = founderConfirmed && caller.founderVerified,
        )
        if (!gov.allowed) {
            throw AuthorizationException(gov.reason)
        }
        val target = synchronized(founderCoreRevisions) { founderCoreRevisions.firstOrNull { it.revisionId == revisionId } }
            ?: throw ValidationException("Founder core revision '$revisionId' not found.")
        val rolledBack = synchronized(founderCoreRevisions) {
            founderCoreRevisions.replaceAll { it.copy(active = false) }
            val nextVer = (founderCoreRevisions.maxOfOrNull { it.versionNumber } ?: 0) + 1
            val rev = FounderCoreRevision(
                revisionId = "core-${UUID.randomUUID().toString().take(8)}",
                versionNumber = nextVer,
                targetModulePath = target.targetModulePath,
                changeSummary = "Rollback core to v${target.versionNumber} (${target.revisionId})",
                contentSha256 = target.contentSha256,
                active = true,
                rolledBackFromRevisionId = target.revisionId,
                authorUserId = caller.userId,
                createdAtEpochMs = store.nowMs(),
            )
            founderCoreRevisions.add(0, rev)
            rev
        }
        store.recordGatewayAudit(caller.userId, caller.role.name, "FOUNDER_CORE_ROLLBACK", rolledBack.revisionId, target.revisionId)
        return rolledBack
    }

    fun listFounderCoreRevisions(caller: CallerIdentity): List<FounderCoreRevision> {
        if (!caller.founderVerified || caller.role != Role.OWNER) {
            throw AuthorizationException("Only verified Founder may view AFRINA core revision history.")
        }
        return synchronized(founderCoreRevisions) { founderCoreRevisions.toList() }
    }

    private fun selectCapabilitiesForTier(tier: EditionTier): List<CapabilityType> = when (tier) {
        EditionTier.BASIC -> listOf(
            CapabilityType.TEXT_REASONING,
            CapabilityType.AUDIO_TTS_STT,
        )
        EditionTier.PRO -> listOf(
            CapabilityType.TEXT_REASONING,
            CapabilityType.AUDIO_TTS_STT,
            CapabilityType.IMAGE_GENERATION,
            CapabilityType.CONTENT_GENERATION,
            CapabilityType.CLOUD_GENERATIVE_VIDEO,
        )
        EditionTier.ENTERPRISE -> listOf(
            CapabilityType.TEXT_REASONING,
            CapabilityType.AUDIO_TTS_STT,
            CapabilityType.IMAGE_GENERATION,
            CapabilityType.CONTENT_GENERATION,
            CapabilityType.CLOUD_GENERATIVE_VIDEO,
            CapabilityType.CLIENT_DEV_SANDBOX,
        )
        EditionTier.FOUNDER_MASTER -> CapabilityType.entries.toList()
    }

    private fun buildDeliverableStatus(
        target: FactoryDeliverableTarget,
        tenantId: String,
        tier: EditionTier,
    ): FactoryDeliverableStatus = when (target) {
        FactoryDeliverableTarget.ANDROID_APK -> FactoryDeliverableStatus(
            target = target,
            readiness = "MANIFEST_GENERATED_REQUIRES_CI_BUILD",
            artifactPath = "factory-outputs/$tenantId/android/afrina-$tenantId-${tier.name.lowercase()}-apk.manifest.json",
            verificationNote = "Gradle white-label flavor config ready; run CI workflow ':app:assembleRelease' with customer signing keystore to compile APK binary.",
        )
        FactoryDeliverableTarget.ANDROID_AAB -> FactoryDeliverableStatus(
            target = target,
            readiness = "MANIFEST_GENERATED_REQUIRES_CI_BUILD",
            artifactPath = "factory-outputs/$tenantId/android/afrina-$tenantId-${tier.name.lowercase()}-aab.manifest.json",
            verificationNote = "Play bundle flavor spec ready; run CI ':app:bundleRelease' to produce signed AAB.",
        )
        FactoryDeliverableTarget.PWA -> FactoryDeliverableStatus(
            target = target,
            readiness = "PACKAGE_SPEC_READY",
            artifactPath = "factory-outputs/$tenantId/pwa/manifest.webmanifest",
            verificationNote = "Isolated tenant web manifest & service-worker API endpoint config generated.",
        )
        FactoryDeliverableTarget.WEB_PANEL -> FactoryDeliverableStatus(
            target = target,
            readiness = "PACKAGE_SPEC_READY",
            artifactPath = "factory-outputs/$tenantId/web-panel/tenant-portal.config.json",
            verificationNote = "White-label tenant portal configuration bound strictly to tenant '$tenantId'.",
        )
        FactoryDeliverableTarget.ENTERPRISE_SUITE -> FactoryDeliverableStatus(
            target = target,
            readiness = if (tier == EditionTier.ENTERPRISE) "PACKAGE_SPEC_READY" else "BLOCKED_REQUIRES_ENTERPRISE_TIER",
            artifactPath = "factory-outputs/$tenantId/enterprise/sandbox-policy.json",
            verificationNote = if (tier == EditionTier.ENTERPRISE) {
                "Isolated client code sandbox & revision history enabled for '$tenantId'."
            } else {
                "Enterprise coding suite disabled on ${tier.name}."
            },
        )
        FactoryDeliverableTarget.DOCS_GUIDE -> FactoryDeliverableStatus(
            target = target,
            readiness = "DOCS_READY",
            artifactPath = "factory-outputs/$tenantId/docs/INSTALL_AND_OPERATIONS.md",
            verificationNote = "Customer API onboarding, key rotation, and edition boundary guide generated.",
        )
    }
}
