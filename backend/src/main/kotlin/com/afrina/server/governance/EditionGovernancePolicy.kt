package com.afrina.server.governance

import com.afrina.server.models.ContentRating
import com.afrina.server.models.EditionTier
import com.afrina.server.models.FactoryGovernanceAction

data class GovernanceEvaluationResult(
    val allowed: Boolean,
    val tier: EditionTier,
    val action: FactoryGovernanceAction,
    val maxAllowedContentRating: ContentRating,
    val reason: String,
    val ruleCode: String,
)

/**
 * Immutable server-side governance policy separating AFRINA FOUNDER_MASTER from
 * customer editions (BASIC, PRO, ENTERPRISE):
 * 1. Only FOUNDER_MASTER may modify or upgrade AFRINA core, create new ecosystem AI/avatars,
 *    or operate AFRINA AI Factory white-label twin production.
 * 2. ENTERPRISE may develop/fix/analyze ONLY its own isolated client projects with employer approval,
 *    never touching AFRINA core, security, licensing, or self-upgrade paths.
 * 3. Content rating limit is enforced server-side: 18+ for FOUNDER_MASTER, 12+ max for all public/client tiers.
 */
object EditionGovernancePolicy {

    private val protectedCorePathMarkers = listOf(
        "afrina-core",
        "afrina/core",
        "com/afrina/server",
        "com/example/afrina/core",
        "editionpermissionpolicy",
        "editiongovernancepolicy",
        "founderexecutiongateway",
        "universalauthoritysystem",
        "security/",
        "governance/",
        "licensing/",
        "build.gradle",
        "settings.gradle",
        "androidmanifest.xml",
        "secrets",
        ".env",
    )

    fun maxContentRatingFor(tier: EditionTier): ContentRating = when (tier) {
        EditionTier.FOUNDER_MASTER -> ContentRating.RATING_18_PLUS
        EditionTier.BASIC, EditionTier.PRO, EditionTier.ENTERPRISE -> ContentRating.RATING_12_PLUS
    }

    fun evaluateContentRating(
        tier: EditionTier,
        requestedRating: ContentRating,
    ): GovernanceEvaluationResult {
        val ceiling = maxContentRatingFor(tier)
        val allowed = requestedRating.minAge <= ceiling.minAge
        return GovernanceEvaluationResult(
            allowed = allowed,
            tier = tier,
            action = FactoryGovernanceAction.USE_GENERAL_ASSISTANT,
            maxAllowedContentRating = ceiling,
            reason = if (allowed) {
                "Content rating ${requestedRating.name} permitted for ${tier.name} (ceiling ${ceiling.name})."
            } else {
                "Content rating ${requestedRating.name} (${requestedRating.minAge}+) exceeds maximum ${ceiling.name} (${ceiling.minAge}+) for ${tier.name}."
            },
            ruleCode = if (allowed) "CONTENT_RATING_OK" else "CONTENT_RATING_EXCEEDED",
        )
    }

    fun isProtectedCoreTarget(targetPath: String): Boolean {
        val normalized = targetPath.trim().replace('\\', '/').lowercase()
        if (normalized.isBlank() || normalized.contains("..") || normalized.startsWith("/")) {
            return true
        }
        return protectedCorePathMarkers.any { marker -> normalized.contains(marker) }
    }

    fun evaluateAction(
        tier: EditionTier,
        action: FactoryGovernanceAction,
        actorTenantId: String,
        targetTenantId: String = actorTenantId,
        targetProjectPath: String? = null,
        employerApproved: Boolean = false,
        founderConfirmed: Boolean = false,
    ): GovernanceEvaluationResult {
        val maxRating = maxContentRatingFor(tier)

        // Founder-only untransferable authority checks
        when (action) {
            FactoryGovernanceAction.MODIFY_AFRINA_CORE,
            FactoryGovernanceAction.UPGRADE_AFRINA_CORE,
            FactoryGovernanceAction.CREATE_ECOSYSTEM_AI,
            FactoryGovernanceAction.CREATE_ECOSYSTEM_PERSONA_AVATAR,
            FactoryGovernanceAction.PRODUCE_WHITE_LABEL_TWIN -> {
                if (tier != EditionTier.FOUNDER_MASTER) {
                    return GovernanceEvaluationResult(
                        allowed = false,
                        tier = tier,
                        action = action,
                        maxAllowedContentRating = maxRating,
                        reason = "DENIED: '${action.name}' is strictly restricted to AFRINA FOUNDER_MASTER and never transferable to ${tier.name}.",
                        ruleCode = "FOUNDER_ONLY_IMMUTABLE_BOUNDARY",
                    )
                }
                if (!founderConfirmed) {
                    return GovernanceEvaluationResult(
                        allowed = false,
                        tier = tier,
                        action = action,
                        maxAllowedContentRating = maxRating,
                        reason = "DENIED: Founder master action '${action.name}' requires explicit Founder confirmation.",
                        ruleCode = "FOUNDER_CONFIRMATION_REQUIRED",
                    )
                }
                return GovernanceEvaluationResult(
                    allowed = true,
                    tier = tier,
                    action = action,
                    maxAllowedContentRating = maxRating,
                    reason = "ALLOWED for verified FOUNDER_MASTER.",
                    ruleCode = "FOUNDER_MASTER_AUTHORIZED",
                )
            }

            FactoryGovernanceAction.USE_GENERAL_ASSISTANT -> {
                return GovernanceEvaluationResult(
                    allowed = true,
                    tier = tier,
                    action = action,
                    maxAllowedContentRating = maxRating,
                    reason = "General assistant capabilities permitted on ${tier.name}.",
                    ruleCode = "BASIC_CAPABILITY_ALLOWED",
                )
            }

            FactoryGovernanceAction.USE_PRO_CONTENT_FACTORY -> {
                val allowed = tier == EditionTier.FOUNDER_MASTER || tier == EditionTier.PRO || tier == EditionTier.ENTERPRISE
                return GovernanceEvaluationResult(
                    allowed = allowed,
                    tier = tier,
                    action = action,
                    maxAllowedContentRating = maxRating,
                    reason = if (allowed) {
                        "Pro content tools permitted on ${tier.name}."
                    } else {
                        "DENIED: Professional tools require PRO, ENTERPRISE, or FOUNDER_MASTER."
                    },
                    ruleCode = if (allowed) "PRO_CAPABILITY_ALLOWED" else "TIER_UPGRADE_REQUIRED",
                )
            }

            FactoryGovernanceAction.DEVELOP_CLIENT_OWN_PROJECT -> {
                if (tier != EditionTier.FOUNDER_MASTER && tier != EditionTier.ENTERPRISE) {
                    return GovernanceEvaluationResult(
                        allowed = false,
                        tier = tier,
                        action = action,
                        maxAllowedContentRating = maxRating,
                        reason = "DENIED: Software/web development services are available only on ENTERPRISE or FOUNDER_MASTER.",
                        ruleCode = "ENTERPRISE_TIER_REQUIRED",
                    )
                }
                if (tier != EditionTier.FOUNDER_MASTER && actorTenantId != targetTenantId) {
                    return GovernanceEvaluationResult(
                        allowed = false,
                        tier = tier,
                        action = action,
                        maxAllowedContentRating = maxRating,
                        reason = "DENIED: Cross-tenant project access blocked ('$actorTenantId' cannot access '$targetTenantId').",
                        ruleCode = "CROSS_TENANT_FORBIDDEN",
                    )
                }
                val path = targetProjectPath.orEmpty()
                if (path.isBlank() || isProtectedCoreTarget(path)) {
                    return GovernanceEvaluationResult(
                        allowed = false,
                        tier = tier,
                        action = action,
                        maxAllowedContentRating = maxRating,
                        reason = "DENIED: Protected AFRINA core, security, or traversal path '$path' cannot be modified by client engineering.",
                        ruleCode = "AFRINA_CORE_PROTECTED",
                    )
                }
                if (tier != EditionTier.FOUNDER_MASTER && !employerApproved) {
                    return GovernanceEvaluationResult(
                        allowed = false,
                        tier = tier,
                        action = action,
                        maxAllowedContentRating = maxRating,
                        reason = "DENIED: Client project engineering mutation requires explicit employer/client approval.",
                        ruleCode = "EMPLOYER_APPROVAL_REQUIRED",
                    )
                }
                return GovernanceEvaluationResult(
                    allowed = true,
                    tier = tier,
                    action = action,
                    maxAllowedContentRating = maxRating,
                    reason = "ALLOWED inside isolated tenant workspace '$targetTenantId' for path '$path'.",
                    ruleCode = "CLIENT_SANDBOX_AUTHORIZED",
                )
            }
        }
    }
}
