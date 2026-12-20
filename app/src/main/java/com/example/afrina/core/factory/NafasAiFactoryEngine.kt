package com.example.afrina.core.factory

import com.example.afrina.core.model.AfrinaPersona
import com.example.afrina.core.persona.AfrinaEditionTier
import com.example.afrina.core.persona.ContentRating
import com.example.afrina.core.persona.EditionPermissionPolicy
import com.example.afrina.core.persona.FactoryGovernanceAction
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

enum class ClientProjectType(
    val displayNameEn: String,
    val displayNameFa: String,
    val governanceAction: FactoryGovernanceAction,
) {
    WEBSITE("Website", "وب‌سایت", FactoryGovernanceAction.DEVELOP_CLIENT_WEBSITE),
    ECOMMERCE("E-Commerce Store", "فروشگاه اینترنتی", FactoryGovernanceAction.DEVELOP_CLIENT_ECOMMERCE),
    MOBILE_APP("Application", "اپلیکیشن موبایل", FactoryGovernanceAction.DEVELOP_CLIENT_APPLICATION),
    CUSTOM_TOOL("Custom Client Tool / Bugfix", "ابزار اختصاصی و رفع خطا", FactoryGovernanceAction.DIAGNOSE_OR_PATCH_CLIENT_PROJECT),
}

data class FactoryWhiteLabelOrder(
    val orderId: String,
    val customerId: String,
    val brandName: String,
    val editionTier: AfrinaEditionTier,
    val maxContentRating: ContentRating,
    val customAssistantName: String,
    val preservedAvatarPreset: AfrinaPersona,
    val tenantNamespace: String,
    val voiceLocaleTag: String,
    val coreModificationLocked: Boolean = true,
    val ecosystemAiCreationLocked: Boolean = true,
    val createdAtEpochMs: Long,
)

data class ClientProjectRevision(
    val revisionId: String,
    val version: Int,
    val targetFilePath: String,
    val summary: String,
    val patchNotes: String,
    val employerApproved: Boolean,
    val rolledBackFromVersion: Int? = null,
    val createdAtEpochMs: Long,
)

data class EnterpriseClientProject(
    val projectId: String,
    val ownerTenantId: String,
    val employerName: String,
    val projectName: String,
    val projectType: ClientProjectType,
    val isolatedRepoIdentifier: String,
    val revisions: List<ClientProjectRevision> = emptyList(),
    val createdAtEpochMs: Long,
)

data class CustomAvatarBlueprint(
    val blueprintId: String,
    val targetBrandOrApp: String,
    val avatarDisplayName: String,
    val basePersona: AfrinaPersona,
    val skinToneSummary: String,
    val eyeLensSummary: String,
    val hairSummary: String,
    val wardrobeAndAccessoriesSummary: String,
    val directedAdScenario: String,
    val createdAtEpochMs: Long,
)

data class NafasFactorySnapshot(
    val orders: List<FactoryWhiteLabelOrder> = emptyList(),
    val clientProjects: List<EnterpriseClientProject> = emptyList(),
    val customAvatarBlueprints: List<CustomAvatarBlueprint> = emptyList(),
)

/**
 * AFRINA AI FACTORY — Founder-Only White-Label Edition Producer &
 * Enterprise Isolated Client Development Sandbox.
 *
 * Immutable Sovereignty Rules:
 * 1) ONLY FOUNDER_MASTER may operate the Factory to produce white-label editions,
 *    modify AFRINA core, or create new AI personas/avatars for the ecosystem.
 * 2) Client editions (BASIC, PRO, ENTERPRISE) are strictly capped at 12+ (RATING_12_PLUS).
 * 3) ENTERPRISE may develop websites, e-commerce, apps, bugfixes, and error analysis
 *    ONLY within its own isolated client project with employer approval and rollback history.
 */
class NafasAiFactoryEngine(
    private val clockEpochMs: () -> Long = { System.currentTimeMillis() },
) {
    private val ordersList = mutableListOf<FactoryWhiteLabelOrder>()
    private val projectsMap = linkedMapOf<String, EnterpriseClientProject>()
    private val avatarBlueprints = mutableListOf<CustomAvatarBlueprint>()
    private val snapshotFlow = MutableStateFlow(NafasFactorySnapshot())

    fun observeSnapshot(): StateFlow<NafasFactorySnapshot> = snapshotFlow.asStateFlow()

    fun createWhiteLabelTwinOrder(
        actorEditionTier: AfrinaEditionTier,
        actorTenantId: String,
        customerId: String,
        brandName: String,
        targetEditionTier: AfrinaEditionTier,
        customAssistantName: String = "نفس اختصاصی",
        preservedAvatarPreset: AfrinaPersona = AfrinaPersona.NAFAS,
        voiceLocaleTag: String = "fa-IR",
    ): Result<FactoryWhiteLabelOrder> {
        val gov = EditionPermissionPolicy.evaluateFactoryOrClientAction(
            tier = actorEditionTier,
            action = FactoryGovernanceAction.CREATE_WHITE_LABEL_TWIN_ORDER,
            actorTenantId = actorTenantId,
            targetTenantId = "tenant:customer:$customerId",
        )
        if (!gov.allowed) {
            return Result.failure(SecurityException(gov.reasonFa))
        }
        if (targetEditionTier == AfrinaEditionTier.FOUNDER_MASTER) {
            return Result.failure(
                SecurityException("نسخه مشتری نمی‌تواند از نوع FOUNDER_MASTER صادر شود؛ فقط BASIC، PRO یا ENTERPRISE مجاز است.")
            )
        }
        if (customerId.isBlank() || brandName.isBlank()) {
            return Result.failure(IllegalArgumentException("شناسه مشتری و نام برند نمی‌تواند خالی باشد."))
        }
        if (customerId.equals("master", ignoreCase = true) || customerId.equals("founder", ignoreCase = true)) {
            return Result.failure(SecurityException("شناسه مشتری نمی‌تواند با فضای مستر بنیان‌گذار تداخل داشته باشد."))
        }

        val order = FactoryWhiteLabelOrder(
            orderId = "fac-ord-${UUID.randomUUID().toString().take(8)}",
            customerId = customerId.trim(),
            brandName = brandName.trim(),
            editionTier = targetEditionTier,
            maxContentRating = ContentRating.RATING_12_PLUS, // strictly capped at 12+ for white-label editions
            customAssistantName = customAssistantName.trim().ifBlank { "دستیار هوشمند ${brandName.trim()}" },
            preservedAvatarPreset = preservedAvatarPreset,
            tenantNamespace = "tenant:customer:${customerId.trim()}",
            voiceLocaleTag = voiceLocaleTag,
            coreModificationLocked = true,
            ecosystemAiCreationLocked = true,
            createdAtEpochMs = clockEpochMs(),
        )
        ordersList.add(0, order)
        publishSnapshot()
        return Result.success(order)
    }

    fun createEnterpriseClientProject(
        actorEditionTier: AfrinaEditionTier,
        actorTenantId: String,
        targetTenantId: String,
        employerName: String,
        projectName: String,
        projectType: ClientProjectType,
        isolatedRepoIdentifier: String,
        employerApproved: Boolean = true,
    ): Result<EnterpriseClientProject> {
        val gov = EditionPermissionPolicy.evaluateFactoryOrClientAction(
            tier = actorEditionTier,
            action = projectType.governanceAction,
            actorTenantId = actorTenantId,
            targetTenantId = targetTenantId,
            targetPathOrModule = isolatedRepoIdentifier,
            inIsolatedClientWorkspace = true,
            employerApproved = employerApproved,
        )
        if (!gov.allowed) {
            return Result.failure(SecurityException(gov.reasonFa))
        }
        if (employerName.isBlank() || projectName.isBlank() || isolatedRepoIdentifier.isBlank()) {
            return Result.failure(IllegalArgumentException("نام کارفرما، نام پروژه و شناسه مخزن ایزوله الزامی است."))
        }

        val project = EnterpriseClientProject(
            projectId = "cli-prj-${UUID.randomUUID().toString().take(8)}",
            ownerTenantId = targetTenantId,
            employerName = employerName.trim(),
            projectName = projectName.trim(),
            projectType = projectType,
            isolatedRepoIdentifier = isolatedRepoIdentifier.trim(),
            revisions = emptyList(),
            createdAtEpochMs = clockEpochMs(),
        )
        projectsMap[project.projectId] = project
        publishSnapshot()
        return Result.success(project)
    }

    fun applyClientCodeChange(
        actorEditionTier: AfrinaEditionTier,
        actorTenantId: String,
        projectId: String,
        targetFilePath: String,
        summary: String,
        patchNotes: String,
        employerApproved: Boolean,
    ): Result<ClientProjectRevision> {
        val project = projectsMap[projectId]
            ?: return Result.failure(IllegalArgumentException("پروژه کارفرما یافت نشد: $projectId"))

        val gov = EditionPermissionPolicy.evaluateFactoryOrClientAction(
            tier = actorEditionTier,
            action = FactoryGovernanceAction.DIAGNOSE_OR_PATCH_CLIENT_PROJECT,
            actorTenantId = actorTenantId,
            targetTenantId = project.ownerTenantId,
            targetPathOrModule = targetFilePath,
            inIsolatedClientWorkspace = true,
            employerApproved = employerApproved,
        )
        if (!gov.allowed) {
            return Result.failure(SecurityException(gov.reasonFa))
        }

        val nextVersion = (project.revisions.maxOfOrNull { it.version } ?: 0) + 1
        val revision = ClientProjectRevision(
            revisionId = "rev-${UUID.randomUUID().toString().take(8)}",
            version = nextVersion,
            targetFilePath = targetFilePath.trim(),
            summary = summary.trim(),
            patchNotes = patchNotes.trim(),
            employerApproved = employerApproved,
            createdAtEpochMs = clockEpochMs(),
        )
        projectsMap[projectId] = project.copy(revisions = project.revisions + revision)
        publishSnapshot()
        return Result.success(revision)
    }

    fun rollbackClientProject(
        actorEditionTier: AfrinaEditionTier,
        actorTenantId: String,
        projectId: String,
        targetVersion: Int,
        employerApproved: Boolean,
    ): Result<ClientProjectRevision> {
        val project = projectsMap[projectId]
            ?: return Result.failure(IllegalArgumentException("پروژه کارفرما یافت نشد: $projectId"))

        val gov = EditionPermissionPolicy.evaluateFactoryOrClientAction(
            tier = actorEditionTier,
            action = FactoryGovernanceAction.DIAGNOSE_OR_PATCH_CLIENT_PROJECT,
            actorTenantId = actorTenantId,
            targetTenantId = project.ownerTenantId,
            targetPathOrModule = project.isolatedRepoIdentifier,
            inIsolatedClientWorkspace = true,
            employerApproved = employerApproved,
        )
        if (!gov.allowed) {
            return Result.failure(SecurityException(gov.reasonFa))
        }
        val targetRev = project.revisions.firstOrNull { it.version == targetVersion }
            ?: return Result.failure(IllegalArgumentException("نسخه $targetVersion برای بازگشت در تاریخچه پروژه وجود ندارد."))

        val nextVersion = (project.revisions.maxOfOrNull { it.version } ?: 0) + 1
        val rollbackRev = ClientProjectRevision(
            revisionId = "rev-${UUID.randomUUID().toString().take(8)}",
            version = nextVersion,
            targetFilePath = targetRev.targetFilePath,
            summary = "بازگشت به نسخه v$targetVersion: ${targetRev.summary}",
            patchNotes = "Rolled back from current head to revision v$targetVersion",
            employerApproved = employerApproved,
            rolledBackFromVersion = targetVersion,
            createdAtEpochMs = clockEpochMs(),
        )
        projectsMap[projectId] = project.copy(revisions = project.revisions + rollbackRev)
        publishSnapshot()
        return Result.success(rollbackRev)
    }

    fun createCustomAvatarAndAdBlueprint(
        actorEditionTier: AfrinaEditionTier,
        actorTenantId: String,
        targetBrandOrApp: String,
        avatarDisplayName: String,
        basePersona: AfrinaPersona,
        skinToneSummary: String,
        eyeLensSummary: String,
        hairSummary: String,
        wardrobeAndAccessoriesSummary: String,
        directedAdScenario: String,
    ): Result<CustomAvatarBlueprint> {
        val gov = EditionPermissionPolicy.evaluateFactoryOrClientAction(
            tier = actorEditionTier,
            action = FactoryGovernanceAction.CREATE_ECOSYSTEM_AI_OR_PERSONA,
            actorTenantId = actorTenantId,
            targetTenantId = targetBrandOrApp,
        )
        if (!gov.allowed) {
            return Result.failure(SecurityException(gov.reasonFa))
        }
        val cleanBrand = targetBrandOrApp.trim().ifBlank { "AFRINA Master" }
        val cleanName = avatarDisplayName.trim().ifBlank { "آواتار اختصاصی $cleanBrand" }
        val blueprint = CustomAvatarBlueprint(
            blueprintId = "avt-${UUID.randomUUID().toString().take(8)}",
            targetBrandOrApp = cleanBrand,
            avatarDisplayName = cleanName,
            basePersona = basePersona,
            skinToneSummary = skinToneSummary,
            eyeLensSummary = eyeLensSummary,
            hairSummary = hairSummary,
            wardrobeAndAccessoriesSummary = wardrobeAndAccessoriesSummary,
            directedAdScenario = directedAdScenario,
            createdAtEpochMs = clockEpochMs(),
        )
        avatarBlueprints.add(0, blueprint)
        publishSnapshot()
        return Result.success(blueprint)
    }

    private fun publishSnapshot() {
        snapshotFlow.value = NafasFactorySnapshot(
            orders = ordersList.toList(),
            clientProjects = projectsMap.values.toList(),
            customAvatarBlueprints = avatarBlueprints.toList(),
        )
    }
}
