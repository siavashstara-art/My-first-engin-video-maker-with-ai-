package com.example.afrina.core.persona

enum class AfrinaEditionTier(
    val displayNameEn: String,
    val displayNameFa: String,
    val maxAllowedContentRating: ContentRating,
    val canAccessCoreDevelopment: Boolean,
    val canOperateAiFactory: Boolean,
    val canDevelopIsolatedClientProjects: Boolean,
) {
    FOUNDER_MASTER(
        displayNameEn = "AFRINA MASTER (Founder Edition)",
        displayNameFa = "آفرینا مستر (نسخه بنیان‌گذار)",
        maxAllowedContentRating = ContentRating.RATING_18_PLUS,
        canAccessCoreDevelopment = true,
        canOperateAiFactory = true,
        canDevelopIsolatedClientProjects = true,
    ),
    BASIC(
        displayNameEn = "Basic Edition",
        displayNameFa = "نسخه پایه (Basic)",
        maxAllowedContentRating = ContentRating.RATING_12_PLUS,
        canAccessCoreDevelopment = false,
        canOperateAiFactory = false,
        canDevelopIsolatedClientProjects = false,
    ),
    PRO(
        displayNameEn = "Pro Edition",
        displayNameFa = "نسخه حرفه‌ای (Pro)",
        maxAllowedContentRating = ContentRating.RATING_12_PLUS,
        canAccessCoreDevelopment = false,
        canOperateAiFactory = false,
        canDevelopIsolatedClientProjects = false,
    ),
    ENTERPRISE(
        displayNameEn = "Enterprise / Custom Edition",
        displayNameFa = "نسخه سازمانی / اختصاصی (Enterprise)",
        maxAllowedContentRating = ContentRating.RATING_12_PLUS,
        canAccessCoreDevelopment = false,
        canOperateAiFactory = false,
        canDevelopIsolatedClientProjects = true,
    ),
}

enum class ContentRating(val minAge: Int) {
    RATING_ALL(0),
    RATING_12_PLUS(12),
    RATING_16_PLUS(16),
    RATING_18_PLUS(18),
}

enum class FactoryGovernanceAction {
    USE_PUBLIC_ASSISTANT,
    USE_PRO_CONTENT_TOOLS,
    DEVELOP_CLIENT_WEBSITE,
    DEVELOP_CLIENT_ECOMMERCE,
    DEVELOP_CLIENT_APPLICATION,
    DIAGNOSE_OR_PATCH_CLIENT_PROJECT,
    CREATE_AVATAR,
    CREATE_WHITE_LABEL_TWIN_ORDER,
    CREATE_ECOSYSTEM_AI_OR_PERSONA,
    MODIFY_AFRINA_CORE_SYSTEM,
    MODIFY_GOVERNANCE_OR_LICENSING,
    PROPOSE_ISOLATED_UPGRADE_PR,
    SELF_CODE_MOTHER_APP,
}

data class GovernanceDecision(
    val allowed: Boolean,
    val tier: AfrinaEditionTier,
    val effectiveMaxRating: ContentRating,
    val reasonEn: String,
    val reasonFa: String,
)

/**
 * Enforces strict separation between Master Owner and Customer editions:
 * - Only FOUNDER_MASTER may develop/upgrade AFRINA core, create new AI/personas/avatars for
 *   the AFRINA ecosystem, or operate AFRINA AI Factory to spawn new editions/twins.
 * - BASIC, PRO, and ENTERPRISE NEVER receive core/ecosystem/factory authority and are capped at 12+.
 * - ENTERPRISE may develop websites, e-commerce, apps, bugfixes, and custom client tools
 *   STRICTLY inside its own isolated, employer-approved client workspace.
 */
object EditionPermissionPolicy {
    fun evaluate(
        edition: AfrinaEdition,
        capability: DevelopmentCapability,
        inIsolatedDevEnvironment: Boolean,
        ownerApprovedWorkflow: Boolean,
    ): DevelopmentPermissionDecision {
        if (edition == AfrinaEdition.CUSTOMER_STANDARD) {
            return DevelopmentPermissionDecision.Denied(
                reasonEn = "Customer edition cannot modify AFRINA core, licensing, security controls, internal execution policies, or code.",
                reasonFa = "نسخه مشتری مجاز به تغییر هسته آفرینا، مجوزها، کنترل‌های امنیتی، سیاست‌های داخلی اجرا یا کد نیست.",
            )
        }

        return when (capability) {
            DevelopmentCapability.MODIFY_AFRINA_CORE,
            DevelopmentCapability.MODIFY_LICENSING,
            DevelopmentCapability.MODIFY_SECURITY_CONTROLS,
            DevelopmentCapability.MODIFY_INTERNAL_EXECUTION_POLICIES -> {
                DevelopmentPermissionDecision.Denied(
                    reasonEn = "Protected governance capability '${capability.name}' cannot be modified by automated workflows without dedicated core governance.",
                    reasonFa = "قابلیت حفاظتی '${capability.name}' بدون حاکمیت صریح هسته توسط چرخه خودکار قابل تغییر نیست.",
                )
            }

            DevelopmentCapability.PROPOSE_CODE,
            DevelopmentCapability.GENERATE_CODE_PATCH,
            DevelopmentCapability.RUN_ISOLATED_TESTS,
            DevelopmentCapability.IMPROVE_WORKFLOW_CODE -> {
                if (!inIsolatedDevEnvironment) {
                    DevelopmentPermissionDecision.Denied(
                        reasonEn = "Master development action '${capability.name}' requires an isolated development environment.",
                        reasonFa = "عملیات توسعه '${capability.name}' در نسخه مستر نیازمند محیط توسعه ایزوله است.",
                    )
                } else if (!ownerApprovedWorkflow) {
                    DevelopmentPermissionDecision.Denied(
                        reasonEn = "Master development action '${capability.name}' requires explicit owner-approved workflow sign-off.",
                        reasonFa = "عملیات توسعه '${capability.name}' نیازمند تایید صریح مالک سیستم در جریان کاری تاییدشده است.",
                    )
                } else {
                    DevelopmentPermissionDecision.Allowed(
                        reasonEn = "Allowed for Master edition inside isolated development environment with owner approval.",
                        reasonFa = "مجاز برای نسخه مستر در محیط توسعه ایزوله با تایید مالک.",
                    )
                }
            }
        }
    }

    fun evaluateContentRating(
        tier: AfrinaEditionTier,
        requestedRating: ContentRating,
    ): GovernanceDecision {
        val allowed = requestedRating.minAge <= tier.maxAllowedContentRating.minAge
        return GovernanceDecision(
            allowed = allowed,
            tier = tier,
            effectiveMaxRating = tier.maxAllowedContentRating,
            reasonEn = if (allowed) {
                "Content rating ${requestedRating.name} permitted for ${tier.name}."
            } else {
                "Content rating ${requestedRating.name} exceeds ${tier.maxAllowedContentRating.name} ceiling for ${tier.name}."
            },
            reasonFa = if (allowed) {
                "سطح محتوای ${requestedRating.name} برای ${tier.displayNameFa} مجاز است."
            } else {
                "سطح محتوای ${requestedRating.name} از سقف مجاز ${tier.maxAllowedContentRating.name} برای ${tier.displayNameFa} فراتر است."
            },
        )
    }

    fun evaluateFactoryOrClientAction(
        tier: AfrinaEditionTier,
        action: FactoryGovernanceAction,
        actorTenantId: String,
        targetTenantId: String,
        targetPathOrModule: String? = null,
        inIsolatedClientWorkspace: Boolean = false,
        employerApproved: Boolean = false,
    ): GovernanceDecision {
        val maxRating = tier.maxAllowedContentRating
        fun deny(en: String, fa: String) = GovernanceDecision(
            allowed = false,
            tier = tier,
            effectiveMaxRating = maxRating,
            reasonEn = en,
            reasonFa = fa,
        )

        fun allow(en: String, fa: String) = GovernanceDecision(
            allowed = true,
            tier = tier,
            effectiveMaxRating = maxRating,
            reasonEn = en,
            reasonFa = fa,
        )

        val normalizedPath = targetPathOrModule.orEmpty().lowercase()
        val protectedPathTokens = listOf("afrina-core", "core/persona", "core/authority", "core/security", "editiongovernance", "license", "auth/")
        if (protectedPathTokens.any { it in normalizedPath } && tier != AfrinaEditionTier.FOUNDER_MASTER) {
            return deny(
                en = "Protected AFRINA core/licensing/security path '$targetPathOrModule' is strictly reserved for FOUNDER_MASTER.",
                fa = "مسیر حفاظتی هسته، مجوز یا امنیت '$targetPathOrModule' منحصراً در اختیار بنیان‌گذار (FOUNDER_MASTER) است.",
            )
        }

        return when (action) {
            FactoryGovernanceAction.USE_PUBLIC_ASSISTANT ->
                allow("Standard assistant access allowed.", "دسترسی عمومی دستیار مجاز است.")

            FactoryGovernanceAction.USE_PRO_CONTENT_TOOLS ->
                if (tier == AfrinaEditionTier.BASIC) {
                    deny(
                        "Pro content production tools require PRO, ENTERPRISE, or FOUNDER_MASTER.",
                        "ابزارهای پیشرفته تولید محتوا نیازمند نسخه PRO یا بالاتر است.",
                    )
                } else {
                    allow("Pro content tools permitted.", "استفاده از ابزارهای حرفه‌ای مجاز است.")
                }

            FactoryGovernanceAction.DEVELOP_CLIENT_WEBSITE,
            FactoryGovernanceAction.DEVELOP_CLIENT_ECOMMERCE,
            FactoryGovernanceAction.DEVELOP_CLIENT_APPLICATION,
            FactoryGovernanceAction.DIAGNOSE_OR_PATCH_CLIENT_PROJECT -> {
                when {
                    tier != AfrinaEditionTier.FOUNDER_MASTER && tier != AfrinaEditionTier.ENTERPRISE ->
                        deny(
                            "Client engineering and code modification require ENTERPRISE or FOUNDER_MASTER.",
                            "توسعه نرم‌افزار و تغییر کد پروژه کارفرما نیازمند نسخه Enterprise یا Founder Master است.",
                        )
                    tier != AfrinaEditionTier.FOUNDER_MASTER && actorTenantId != targetTenantId ->
                        deny(
                            "Cross-tenant engineering denied ($actorTenantId cannot touch $targetTenantId).",
                            "دسترسی مهندسی به فضای کاری مستاجر دیگر مسدود است.",
                        )
                    !inIsolatedClientWorkspace ->
                        deny(
                            "Client engineering action requires an isolated client workspace.",
                            "عملیات برنامه‌نویسی کارفرما باید در فضای کاری ایزوله پروژه کارفرما انجام شود.",
                        )
                    tier != AfrinaEditionTier.FOUNDER_MASTER && !employerApproved ->
                        deny(
                            "Client code change requires explicit employer approval.",
                            "اعمال تغییر در کد پروژه کارفرما نیازمند تایید صریح کارفرما است.",
                        )
                    else -> allow(
                        "Isolated client project engineering permitted with change tracking.",
                        "توسعه و اصلاح کد در پروژه ایزوله کارفرما با ثبت تاریخچه و امکان بازگشت مجاز است.",
                    )
                }
            }

            FactoryGovernanceAction.CREATE_AVATAR,
            FactoryGovernanceAction.CREATE_WHITE_LABEL_TWIN_ORDER,
            FactoryGovernanceAction.CREATE_ECOSYSTEM_AI_OR_PERSONA -> {
                if (tier == AfrinaEditionTier.FOUNDER_MASTER) {
                    allow(
                        "Allowed ONLY in Mother App (FOUNDER_MASTER): creating avatars and personalized customer twins.",
                        "مجاز فقط در برنامه مادر (نسخه بنیان‌گذار): ساخت آواتار جدید و همزادسازی شخصی‌سازی‌شده برای مشتریان.",
                    )
                } else {
                    deny(
                        "IMMUTABLE MOTHER-APP BLOCK: '${action.name}' is disabled in Twin/Customer apps.",
                        "محدودیت قطعی نسخه همزاد: خانم نفس در برنامه‌های مشتری مجاز به همزادسازی یا ساخت آواتار نیست (این قابلیت انحصاری برنامه مادر است).",
                    )
                }
            }

            FactoryGovernanceAction.PROPOSE_ISOLATED_UPGRADE_PR -> {
                when {
                    tier != AfrinaEditionTier.FOUNDER_MASTER -> deny(
                        "Upgrade PR proposals for the Mother App are reserved strictly for FOUNDER_MASTER.",
                        "پیشنهاد ارتقای برنامه مادر از طریق Pull Request ایزوله فقط در برنامه مادر (نسخه بنیان‌گذار) مجاز است.",
                    )
                    !inIsolatedClientWorkspace -> deny(
                        "Upgrade PR must target an isolated branch, never main directly.",
                        "ارتقا باید روی شاخه ایزوله (Pull Request) انجام شود و تغییر مستقیم شاخه اصلی مجاز نیست.",
                    )
                    !employerApproved -> deny(
                        "Founder confirmation is required before submitting an upgrade PR.",
                        "پیش از ثبت Pull Request ارتقا، تایید صریح بنیان‌گذار الزامی است.",
                    )
                    else -> allow(
                        "Allowed in Mother App: isolated GitHub branch + PR upgrade pending CI & Founder merge approval.",
                        "مجاز در برنامه مادر: ثبت تغییر در شاخه ایزوله گیت‌هاب و ایجاد Pull Request (ادغام نهایی منوط به CI و تایید شماست).",
                    )
                }
            }

            FactoryGovernanceAction.SELF_CODE_MOTHER_APP,
            FactoryGovernanceAction.MODIFY_AFRINA_CORE_SYSTEM,
            FactoryGovernanceAction.MODIFY_GOVERNANCE_OR_LICENSING -> {
                deny(
                    "IMMUTABLE SELF-CODING BLOCK: Direct autonomous overwrite of Mother App core is blocked; use isolated PR upgrades with Founder approval.",
                    "محدودیت امنیتی: بازنویسی خودکار و مستقیم هسته برنامه مادر مسدود است؛ برای ارتقا از مسیر شاخه ایزوله (Pull Request) با تایید خودتان استفاده کنید.",
                )
            }
        }
    }
}
