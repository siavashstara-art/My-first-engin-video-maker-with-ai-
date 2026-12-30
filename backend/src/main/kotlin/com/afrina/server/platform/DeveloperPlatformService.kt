package com.afrina.server.platform

import com.afrina.server.config.ServerConfig
import com.afrina.server.errors.AuthenticationException
import com.afrina.server.errors.AuthorizationException
import com.afrina.server.errors.ValidationException
import com.afrina.server.governance.EditionGovernancePolicy
import com.afrina.server.models.ApiCredentialMetadata
import com.afrina.server.models.ApplicationCredentialIssued
import com.afrina.server.models.ApplicationStatus
import com.afrina.server.models.ApplicationSummary
import com.afrina.server.models.CapabilityType
import com.afrina.server.models.ContentRating
import com.afrina.server.models.CreateApplicationRequest
import com.afrina.server.models.CreateApplicationResponse
import com.afrina.server.models.CreateDeveloperRequest
import com.afrina.server.models.CreateSpendingApprovalRequest
import com.afrina.server.models.EditionTier
import com.afrina.server.models.GenerationJobResponse
import com.afrina.server.models.JobStatus
import com.afrina.server.models.Role
import com.afrina.server.models.SpendingApprovalSummary
import com.afrina.server.models.UsageMeResponse
import com.afrina.server.models.UsageRecordResponse
import com.afrina.server.models.UserSummary
import com.afrina.server.security.MultiDimensionRateLimiter
import com.afrina.server.security.PasswordHasher
import com.afrina.server.security.TokenCrypto
import com.afrina.server.store.GatewayBackendStore
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

data class CallerIdentity(
    val userId: String,
    val tenantId: String,
    val appId: String,
    val role: Role,
    val editionTier: EditionTier,
    val founderVerified: Boolean,
    val authMethod: String, // BEARER_JWT, API_KEY
)

private data class StoredApiCredential(
    val credentialId: String,
    val appId: String,
    val ownerUserId: String,
    val tenantId: String,
    val keyPrefix: String,
    val saltHex: String,
    val secretHashHex: String,
    val createdAtEpochMs: Long,
    var revoked: Boolean = false,
    var revokedAtEpochMs: Long? = null,
)

private class AppQuotaTracker {
    val dailyCount = AtomicInteger(0)
    val monthlyCount = AtomicInteger(0)
    var dayBucket: Long = 0L
}

class DeveloperPlatformService(
    private val config: ServerConfig,
    private val store: GatewayBackendStore,
    private val rateLimiter: MultiDimensionRateLimiter,
) {
    private val credentialsById = ConcurrentHashMap<String, StoredApiCredential>()
    private val quotaTrackers = ConcurrentHashMap<String, AppQuotaTracker>()
    private val spendingApprovals = ConcurrentHashMap<String, SpendingApprovalSummary>()
    private val usageRecords = java.util.Collections.synchronizedList(mutableListOf<UsageRecordResponse>())
    private val appJobsCountByApp = ConcurrentHashMap<String, AtomicInteger>()

    fun registerDeveloper(req: CreateDeveloperRequest): UserSummary {
        if (req.editionTier == EditionTier.FOUNDER_MASTER) {
            throw AuthorizationException("FOUNDER_MASTER tier cannot be created via developer signup.")
        }
        return store.registerDeveloper(
            email = req.email,
            displayName = req.displayName,
            password = req.password,
            editionTier = req.editionTier,
        )
    }

    fun authenticateCaller(authHeader: String?, apiKeyHeader: String?): CallerIdentity {
        if (!apiKeyHeader.isNullOrBlank()) {
            return verifyApiKeyHeader(apiKeyHeader)
        }
        val claims = store.verifyAccessToken(authHeader.orEmpty())
        val userSummary = store.findUserSummary(claims.sub)
            ?: throw AuthenticationException("Caller user account not found.")
        if (userSummary.status != "ACTIVE") {
            throw AuthorizationException("Caller account is not active.")
        }
        val userTier = store.userEditionTier(claims.sub)
        val userTenantId = store.userTenantId(claims.sub)
        val app = store.getApplication(claims.appId)
        val isFounder = claims.founderVerified && claims.role == Role.OWNER && userTier == EditionTier.FOUNDER_MASTER
        val tier = if (isFounder) {
            EditionTier.FOUNDER_MASTER
        } else {
            val ownedNonFounderAppTier = app?.editionTier?.takeIf {
                it != EditionTier.FOUNDER_MASTER && (app.ownerUserId == claims.sub || app.tenantId == userTenantId)
            }
            ownedNonFounderAppTier ?: userTier
        }
        val tenantId = if (isFounder) {
            userTenantId
        } else if (app != null && (app.ownerUserId == claims.sub || app.tenantId == userTenantId)) {
            app.tenantId
        } else {
            userTenantId
        }
        return CallerIdentity(
            userId = claims.sub,
            tenantId = tenantId,
            appId = claims.appId,
            role = userSummary.role,
            editionTier = tier,
            founderVerified = isFounder,
            authMethod = "BEARER_JWT",
        )
    }

    private fun verifyApiKeyHeader(rawHeader: String): CallerIdentity {
        val trimmed = rawHeader.removePrefix("ApiKey ").trim()
        val dotIndex = trimmed.indexOf('.')
        if (dotIndex <= 0 || dotIndex >= trimmed.lastIndex) {
            throw AuthenticationException("Malformed API key format. Expected '<credentialId>.<secret>'.")
        }
        val credentialId = trimmed.substring(0, dotIndex)
        val providedSecret = trimmed.substring(dotIndex + 1)

        val stored = credentialsById[credentialId]
            ?: throw AuthenticationException("API credential not recognized.")
        if (stored.revoked) {
            throw AuthenticationException("API credential '$credentialId' has been revoked.")
        }
        val actualHash = PasswordHasher.hashPassword(providedSecret, stored.saltHex)
        val matches = MessageDigest.isEqual(
            stored.secretHashHex.toByteArray(Charsets.UTF_8),
            actualHash.toByteArray(Charsets.UTF_8),
        )
        if (!matches) {
            store.recordGatewayAudit(stored.ownerUserId, "API_KEY", "API_KEY_AUTH_FAILED", credentialId, "INVALID_SECRET")
            throw AuthenticationException("Invalid API credential secret.")
        }
        val app = store.getApplication(stored.appId)
            ?: throw AuthenticationException("Application '${stored.appId}' no longer exists.")
        if (app.status != ApplicationStatus.ACTIVE) {
            throw AuthorizationException("Application '${app.appId}' is ${app.status}.")
        }
        val user = store.findUserSummary(app.ownerUserId)
            ?: throw AuthenticationException("Application owner user not found.")
        if (user.status != "ACTIVE") {
            throw AuthorizationException("Application owner is not active.")
        }
        // API Keys NEVER elevate to FOUNDER_MASTER privilege
        val effectiveTier = if (app.editionTier == EditionTier.FOUNDER_MASTER) EditionTier.PRO else app.editionTier
        return CallerIdentity(
            userId = user.userId,
            tenantId = app.tenantId,
            appId = app.appId,
            role = user.role,
            editionTier = effectiveTier,
            founderVerified = false,
            authMethod = "API_KEY",
        )
    }

    fun createApplication(caller: CallerIdentity, req: CreateApplicationRequest): CreateApplicationResponse {
        val cleanAppId = req.appId.trim()
        if (!cleanAppId.matches(Regex("^[a-zA-Z0-9._-]{4,64}$"))) {
            throw ValidationException("appId must be 4-64 chars (alphanumeric, dot, dash, underscore).")
        }
        if (req.name.isBlank()) {
            throw ValidationException("Application name must not be blank.")
        }
        if (req.allowedCapabilities.isEmpty()) {
            throw ValidationException("At least one capability must be enabled.")
        }
        if (store.getApplication(cleanAppId) != null) {
            throw ValidationException("Application ID '$cleanAppId' already exists.")
        }

        val resolvedTier = when {
            req.editionTier == EditionTier.FOUNDER_MASTER && !caller.founderVerified ->
                throw AuthorizationException("Only verified Founder may assign FOUNDER_MASTER edition.")
            req.editionTier != null -> req.editionTier
            else -> caller.editionTier
        }
        val resolvedTenantId = if (caller.founderVerified && !req.tenantId.isNullOrBlank()) {
            req.tenantId.trim()
        } else {
            caller.tenantId
        }
        val maxRating = EditionGovernancePolicy.maxContentRatingFor(resolvedTier)
        val app = ApplicationSummary(
            appId = cleanAppId,
            name = req.name.trim(),
            ownerUserId = caller.userId,
            tenantId = resolvedTenantId,
            editionTier = resolvedTier,
            maxContentRating = maxRating,
            status = ApplicationStatus.ACTIVE,
            allowedCapabilities = req.allowedCapabilities.distinct(),
            rateLimitPerMinute = req.rateLimitPerMinute.coerceIn(1, 10_000),
            dailyQuota = req.dailyQuota.coerceIn(1, 1_000_000),
            monthlyQuota = req.monthlyQuota.coerceIn(1, 30_000_000),
            callerUserId = caller.userId,
            callerRole = caller.role,
            createdAtEpochMs = store.nowMs(),
        )
        store.putApplication(app)
        val credential = issueNewCredentialInternal(app)
        store.recordGatewayAudit(caller.userId, caller.role.name, "APP_CREATED", cleanAppId, resolvedTier.name)
        return CreateApplicationResponse(application = app, initialCredential = credential)
    }

    internal fun createProvisionedCustomerApplication(
        ownerUserId: String,
        tenantId: String,
        appId: String,
        appName: String,
        editionTier: EditionTier,
        capabilities: List<CapabilityType>,
    ): CreateApplicationResponse {
        val maxRating = EditionGovernancePolicy.maxContentRatingFor(editionTier)
        val app = ApplicationSummary(
            appId = appId,
            name = appName,
            ownerUserId = ownerUserId,
            tenantId = tenantId,
            editionTier = editionTier,
            maxContentRating = maxRating,
            status = ApplicationStatus.ACTIVE,
            allowedCapabilities = capabilities,
            rateLimitPerMinute = when (editionTier) {
                EditionTier.ENTERPRISE -> 600
                EditionTier.PRO -> 240
                EditionTier.BASIC -> 60
                EditionTier.FOUNDER_MASTER -> 1200
            },
            dailyQuota = when (editionTier) {
                EditionTier.ENTERPRISE -> 50_000
                EditionTier.PRO -> 5_000
                EditionTier.BASIC -> 500
                EditionTier.FOUNDER_MASTER -> 200_000
            },
            monthlyQuota = when (editionTier) {
                EditionTier.ENTERPRISE -> 1_000_000
                EditionTier.PRO -> 100_000
                EditionTier.BASIC -> 10_000
                EditionTier.FOUNDER_MASTER -> 5_000_000
            },
            createdAtEpochMs = store.nowMs(),
        )
        store.putApplication(app)
        val credential = issueNewCredentialInternal(app)
        return CreateApplicationResponse(application = app, initialCredential = credential)
    }

    fun listApplications(caller: CallerIdentity): List<ApplicationSummary> =
        store.listApplications()
            .filter { caller.founderVerified || it.ownerUserId == caller.userId || it.tenantId == caller.tenantId }
            .sortedByDescending { it.createdAtEpochMs }

    fun getApplication(caller: CallerIdentity, appId: String): ApplicationSummary {
        val app = store.getApplication(appId) ?: throw ValidationException("Application '$appId' not found.")
        assertAppOwnership(caller, app)
        return app
    }

    fun updateApplicationStatus(
        caller: CallerIdentity,
        appId: String,
        newStatus: ApplicationStatus,
    ): ApplicationSummary {
        val app = getApplication(caller, appId)
        val updated = app.copy(status = newStatus)
        store.putApplication(updated)
        if (newStatus == ApplicationStatus.REVOKED) {
            credentialsById.values.filter { it.appId == appId && !it.revoked }.forEach {
                it.revoked = true
                it.revokedAtEpochMs = store.nowMs()
            }
        }
        store.recordGatewayAudit(caller.userId, caller.role.name, "APP_STATUS_UPDATED", appId, newStatus.name)
        return updated
    }

    fun issueCredential(caller: CallerIdentity, appId: String): ApplicationCredentialIssued {
        val app = getApplication(caller, appId)
        if (app.status != ApplicationStatus.ACTIVE) {
            throw AuthorizationException("Cannot issue credentials for ${app.status} application '$appId'.")
        }
        val issued = issueNewCredentialInternal(app)
        store.recordGatewayAudit(caller.userId, caller.role.name, "CREDENTIAL_ISSUED", "${appId}:${issued.keyPrefix}", "ACTIVE")
        return issued
    }

    fun listCredentials(caller: CallerIdentity, appId: String): List<ApiCredentialMetadata> {
        getApplication(caller, appId)
        return credentialsById.values
            .filter { it.appId == appId }
            .map {
                ApiCredentialMetadata(
                    credentialId = it.credentialId,
                    appId = it.appId,
                    keyPrefix = it.keyPrefix,
                    revoked = it.revoked,
                    createdAtEpochMs = it.createdAtEpochMs,
                    revokedAtEpochMs = it.revokedAtEpochMs,
                )
            }
            .sortedByDescending { it.createdAtEpochMs }
    }

    fun rotateCredential(caller: CallerIdentity, appId: String, credentialId: String): ApplicationCredentialIssued {
        val app = getApplication(caller, appId)
        val existing = credentialsById[credentialId]
            ?: throw ValidationException("Credential '$credentialId' not found.")
        if (existing.appId != app.appId) {
            throw AuthorizationException("Credential '$credentialId' does not belong to app '$appId'.")
        }
        existing.revoked = true
        existing.revokedAtEpochMs = store.nowMs()
        val replacement = issueNewCredentialInternal(app)
        store.recordGatewayAudit(caller.userId, caller.role.name, "CREDENTIAL_ROTATED", "$credentialId->${replacement.credentialId}", "ROTATED")
        return replacement
    }

    fun revokeCredential(caller: CallerIdentity, appId: String, credentialId: String): ApiCredentialMetadata {
        val app = getApplication(caller, appId)
        val existing = credentialsById[credentialId]
            ?: throw ValidationException("Credential '$credentialId' not found.")
        if (existing.appId != app.appId) {
            throw AuthorizationException("Credential '$credentialId' does not belong to app '$appId'.")
        }
        existing.revoked = true
        existing.revokedAtEpochMs = store.nowMs()
        store.recordGatewayAudit(caller.userId, caller.role.name, "CREDENTIAL_REVOKED", credentialId, "REVOKED")
        return ApiCredentialMetadata(
            credentialId = existing.credentialId,
            appId = existing.appId,
            keyPrefix = existing.keyPrefix,
            revoked = true,
            createdAtEpochMs = existing.createdAtEpochMs,
            revokedAtEpochMs = existing.revokedAtEpochMs,
        )
    }

    fun createSpendingApproval(caller: CallerIdentity, req: CreateSpendingApprovalRequest): SpendingApprovalSummary {
        if (!caller.founderVerified || caller.role != Role.OWNER) {
            throw AuthorizationException("Only verified Founder/OWNER may authorize paid spending or sensitive data approvals.")
        }
        val now = store.nowMs()
        val summary = SpendingApprovalSummary(
            approvalId = "pay-apr-${UUID.randomUUID().toString().take(8)}",
            approvedByUserId = caller.userId,
            forUserId = req.targetUserId,
            appId = req.targetAppId,
            capability = req.capability,
            maxApprovedCostUsd = req.maxApprovedCostUsd,
            allowUnknownCost = req.allowUnknownCost,
            allowSensitiveData = req.allowSensitiveData,
            expiresAtEpochMs = now + req.ttlSeconds.coerceIn(60L, 86_400L) * 1000L,
            consumedByJobId = null,
        )
        spendingApprovals[summary.approvalId] = summary
        store.recordGatewayAudit(caller.userId, caller.role.name, "SPENDING_APPROVAL_CREATED", summary.approvalId, req.capability.name)
        return summary
    }

    fun listSpendingApprovals(caller: CallerIdentity): List<SpendingApprovalSummary> {
        if (!caller.founderVerified || caller.role != Role.OWNER) {
            throw AuthorizationException("Only verified Founder/OWNER can list spending approvals.")
        }
        return spendingApprovals.values.toList()
    }

    fun verifyAndConsumeSpendingApproval(
        approvalId: String?,
        caller: CallerIdentity,
        capability: CapabilityType,
        estimatedCostUsd: Double?,
        isSensitiveData: Boolean,
        jobId: String,
    ): SpendingApprovalSummary? {
        if ((estimatedCostUsd == null || estimatedCostUsd > 0.0 || isSensitiveData) && approvalId.isNullOrBlank()) {
            throw AuthorizationException("Explicit Founder budget/data approvalId is required ($0 automatic spend limit).")
        }
        if (approvalId.isNullOrBlank()) return null

        synchronized(spendingApprovals) {
            val approval = spendingApprovals[approvalId]
                ?: throw AuthorizationException("Spending approval '$approvalId' not found.")
            if (approval.consumedByJobId != null) {
                throw AuthorizationException("Spending approval '$approvalId' was already consumed.")
            }
            if (store.nowMs() >= approval.expiresAtEpochMs) {
                throw AuthorizationException("Spending approval '$approvalId' expired.")
            }
            if (approval.capability != capability) {
                throw AuthorizationException("Approval '$approvalId' is for ${approval.capability}, not $capability.")
            }
            if (approval.forUserId != null && approval.forUserId != caller.userId) {
                throw AuthorizationException("Approval '$approvalId' is bound to another user.")
            }
            if (approval.appId != null && approval.appId != caller.appId) {
                throw AuthorizationException("Approval '$approvalId' is bound to another application.")
            }
            if (estimatedCostUsd == null && !approval.allowUnknownCost) {
                throw AuthorizationException("Approval '$approvalId' does not allow unknown cost.")
            }
            if (estimatedCostUsd != null && approval.maxApprovedCostUsd != null && estimatedCostUsd > approval.maxApprovedCostUsd) {
                throw AuthorizationException("Estimated cost $$estimatedCostUsd exceeds approved ceiling $${approval.maxApprovedCostUsd}.")
            }
            if (isSensitiveData && !approval.allowSensitiveData) {
                throw AuthorizationException("Approval '$approvalId' does not authorize sensitive data transfer.")
            }
            val consumed = approval.copy(consumedByJobId = jobId)
            spendingApprovals[approvalId] = consumed
            return consumed
        }
    }

    fun consumeQuotaAndAuthorizeApp(caller: CallerIdentity, capability: CapabilityType): ApplicationSummary {
        val app = store.getApplication(caller.appId)
            ?: throw AuthorizationException("Caller application '${caller.appId}' is not registered.")
        if (app.status != ApplicationStatus.ACTIVE) {
            throw AuthorizationException("Application '${app.appId}' is ${app.status}.")
        }
        if (capability !in app.allowedCapabilities) {
            throw AuthorizationException("Application '${app.appId}' is not authorized for capability '${capability.name}'.")
        }
        rateLimiter.checkUser(caller.userId)
        rateLimiter.checkApp(app.appId, app.rateLimitPerMinute)

        val currentDay = store.nowMs() / 86_400_000L
        val tracker = quotaTrackers.computeIfAbsent(app.appId) { AppQuotaTracker() }
        synchronized(tracker) {
            if (tracker.dayBucket != currentDay) {
                tracker.dayBucket = currentDay
                tracker.dailyCount.set(0)
            }
            if (tracker.dailyCount.get() >= app.dailyQuota) {
                throw AuthorizationException("Daily quota (${app.dailyQuota}) exhausted for application '${app.appId}'.")
            }
            if (tracker.monthlyCount.get() >= app.monthlyQuota) {
                throw AuthorizationException("Monthly quota (${app.monthlyQuota}) exhausted for application '${app.appId}'.")
            }
            tracker.dailyCount.incrementAndGet()
            tracker.monthlyCount.incrementAndGet()
        }
        appJobsCountByApp.computeIfAbsent(app.appId) { AtomicInteger(0) }.incrementAndGet()
        return app
    }

    fun recordUsage(record: UsageRecordResponse) {
        synchronized(usageRecords) {
            usageRecords.add(0, record)
        }
    }

    fun getUsageMe(caller: CallerIdentity, allJobs: List<GenerationJobResponse>): UsageMeResponse {
        val matchingJobs = allJobs.filter { it.appId == caller.appId && it.tenantId == caller.tenantId }
        val records = synchronized(usageRecords) {
            usageRecords.filter { it.appId == caller.appId && it.tenantId == caller.tenantId }.toList()
        }
        val app = store.getApplication(caller.appId)
        val tracker = quotaTrackers[caller.appId]
        return UsageMeResponse(
            userId = caller.userId,
            tenantId = caller.tenantId,
            appId = caller.appId,
            editionTier = caller.editionTier,
            dailyQuotaLimit = app?.dailyQuota ?: 1000,
            dailyQuotaUsed = tracker?.dailyCount?.get() ?: 0,
            monthlyQuotaLimit = app?.monthlyQuota ?: 25_000,
            monthlyQuotaUsed = tracker?.monthlyCount?.get() ?: 0,
            totalJobs = matchingJobs.size,
            completedJobs = matchingJobs.count { it.status == JobStatus.COMPLETED },
            failedJobs = matchingJobs.count { it.status == JobStatus.FAILED },
            estimatedTotalUsd = records.sumOf { it.estimatedCostUsd ?: 0.0 },
            actualTotalUsd = records.sumOf { it.actualCostUsd ?: 0.0 },
            records = records,
        )
    }

    fun getAppUsage(caller: CallerIdentity, appId: String, allJobs: List<GenerationJobResponse>): UsageMeResponse {
        val app = getApplication(caller, appId)
        val matchingJobs = allJobs.filter { it.appId == app.appId }
        val records = synchronized(usageRecords) {
            usageRecords.filter { it.appId == app.appId }.toList()
        }
        val tracker = quotaTrackers[app.appId]
        return UsageMeResponse(
            userId = app.ownerUserId,
            tenantId = app.tenantId,
            appId = app.appId,
            editionTier = app.editionTier,
            dailyQuotaLimit = app.dailyQuota,
            dailyQuotaUsed = tracker?.dailyCount?.get() ?: 0,
            monthlyQuotaLimit = app.monthlyQuota,
            monthlyQuotaUsed = tracker?.monthlyCount?.get() ?: 0,
            totalJobs = matchingJobs.size,
            completedJobs = matchingJobs.count { it.status == JobStatus.COMPLETED },
            failedJobs = matchingJobs.count { it.status == JobStatus.FAILED },
            estimatedTotalUsd = records.sumOf { it.estimatedCostUsd ?: 0.0 },
            actualTotalUsd = records.sumOf { it.actualCostUsd ?: 0.0 },
            records = records,
        )
    }

    private fun issueNewCredentialInternal(app: ApplicationSummary): ApplicationCredentialIssued {
        val credentialId = "cred_${UUID.randomUUID().toString().take(10)}"
        val rawSecret = TokenCrypto.generateOpaqueToken("afkey_")
        val keyPrefix = rawSecret.take(12)
        val salt = PasswordHasher.generateSaltHex()
        val hash = PasswordHasher.hashPassword(rawSecret, salt)
        credentialsById[credentialId] = StoredApiCredential(
            credentialId = credentialId,
            appId = app.appId,
            ownerUserId = app.ownerUserId,
            tenantId = app.tenantId,
            keyPrefix = keyPrefix,
            saltHex = salt,
            secretHashHex = hash,
            createdAtEpochMs = store.nowMs(),
        )
        return ApplicationCredentialIssued(
            credentialId = credentialId,
            appId = app.appId,
            keyPrefix = keyPrefix,
            clientSecret = "$credentialId.$rawSecret",
        )
    }

    private fun assertAppOwnership(caller: CallerIdentity, app: ApplicationSummary) {
        if (!caller.founderVerified && app.ownerUserId != caller.userId && app.tenantId != caller.tenantId) {
            throw AuthorizationException("Cross-tenant access blocked: caller cannot manage app '${app.appId}'.")
        }
    }
}
