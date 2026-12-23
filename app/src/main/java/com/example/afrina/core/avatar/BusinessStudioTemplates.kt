package com.example.afrina.core.avatar

import com.example.afrina.core.model.AfrinaPersona

/**
 * Curated Iranian business & retail presets powering the 60-Second Magic Flow:
 * Salon, Gym, Fashion Boutique, Academy, Doctor/Clinic, Online Store.
 */
data class BusinessStudioTemplate(
    val id: String,
    val titleFa: String,
    val titleEn: String,
    val subtitleFa: String,
    val environment: EnvironmentSceneKind,
    val skinTone: SkinTonePreset,
    val hairStyle: HairStylePreset,
    val hairColor: HairColorPreset,
    val makeupStyle: MakeupStylePreset,
    val eyeLensColor: EyeLensColorPreset,
    val recommendedAccessories: Set<AccessoryKind>,
    val preferredOutfitCategory: ClothingCategory,
    val headlineFa: String,
    val ctaFa: String,
    val posterFormat: PosterExportFormat,
    val scriptHintFa: String,
)

object BusinessStudioTemplates {

    val all: List<BusinessStudioTemplate> = listOf(
        BusinessStudioTemplate(
            id = "salon",
            titleFa = "آرایشگاه و سالن زیبایی",
            titleEn = "Beauty Salon",
            subtitleFa = "استوری لوکس رزرو نوبت، رنگ مو و میکاپ",
            environment = EnvironmentSceneKind.BEAUTY_SALON,
            skinTone = SkinTonePreset.NATURAL_FAIR,
            hairStyle = HairStylePreset.LONG_FLOWING,
            hairColor = HairColorPreset.GOLDEN_BLONDE,
            makeupStyle = MakeupStylePreset.WARM_GLAM,
            eyeLensColor = EyeLensColorPreset.EMERALD_GREEN,
            recommendedAccessories = setOf(AccessoryKind.EARRINGS_NECKLACE, AccessoryKind.CROWN_TIARA_HEADBAND),
            preferredOutfitCategory = ClothingCategory.CEREMONIAL,
            headlineFa = "درخشش زیبایی شما در سالن اختصاصی ما",
            ctaFa = "رزرو نوبت امروز • تخفیف ویژه مشتریان جدید",
            posterFormat = PosterExportFormat.STORY_9_16,
            scriptHintFa = "معرفی پکیج میکاپ و رنگ موی فصل با دعوت مستقیم به رزرو نوبت واتس‌اپ یا تلگرام",
        ),
        BusinessStudioTemplate(
            id = "gym",
            titleFa = "باشگاه بدنسازی و فیتنس",
            titleEn = "Fitness Gym",
            subtitleFa = "پوستر پرانرژی ثبت‌نام برنامه تمرینی و شهریه",
            environment = EnvironmentSceneKind.GYM,
            skinTone = SkinTonePreset.GOLDEN_TAN,
            hairStyle = HairStylePreset.SLEEK_UPDO,
            hairColor = HairColorPreset.ESPRESSO_BROWN,
            makeupStyle = MakeupStylePreset.NATURAL_DEWY,
            eyeLensColor = EyeLensColorPreset.HONEY_AMBER,
            recommendedAccessories = setOf(AccessoryKind.WATCHES_AND_JEWELRY, AccessoryKind.SHOES_AND_BOOTS),
            preferredOutfitCategory = ClothingCategory.SPORTSWEAR,
            headlineFa = "تغییر واقعی از امروز در باشگاه شروع می‌شود",
            ctaFa = "دریافت برنامه تمرینی و مشاوره رایگان",
            posterFormat = PosterExportFormat.STORY_9_16,
            scriptHintFa = "شروع قوی ۳ ثانیه‌ای، نمایش روحیه ورزشی و دعوت به ثبت‌نام کلاس‌های خصوصی",
        ),
        BusinessStudioTemplate(
            id = "boutique",
            titleFa = "مزون لباس و پوشاک",
            titleEn = "Fashion Boutique",
            subtitleFa = "معرفی کالکشن جدید با لباس گالری خودتان",
            environment = EnvironmentSceneKind.STUDIO,
            skinTone = SkinTonePreset.WARM_OLIVE,
            hairStyle = HairStylePreset.CURLY_VOLUME,
            hairColor = HairColorPreset.WARM_CHESTNUT,
            makeupStyle = MakeupStylePreset.CLASSIC_EDITORIAL,
            eyeLensColor = EyeLensColorPreset.SMOKE_GREY,
            recommendedAccessories = setOf(
                AccessoryKind.SUNGLASSES_AND_OPTICAL,
                AccessoryKind.EARRINGS_NECKLACE,
                AccessoryKind.SHOES_AND_BOOTS,
            ),
            preferredOutfitCategory = ClothingCategory.CEREMONIAL,
            headlineFa = "کالکشن جدید مزون — دوخت خاص و محدود",
            ctaFa = "ثبت سفارش دایرکت و ارسال فوری به سراسر کشور",
            posterFormat = PosterExportFormat.EDUCATIONAL_4_5,
            scriptHintFa = "معرفی پارچه، سایزبندی، رنگ‌بندی و دعوت به ثبت سفارش سریع پیش از اتمام موجودی",
        ),
        BusinessStudioTemplate(
            id = "academy",
            titleFa = "آموزشگاه و دوره آنلاین",
            titleEn = "Academy & Course",
            subtitleFa = "پوستر آموزشی ۴:۵ برای جذب هنرجو و ثبت‌نام",
            environment = EnvironmentSceneKind.CLASSROOM,
            skinTone = SkinTonePreset.WARM_OLIVE,
            hairStyle = HairStylePreset.EXECUTIVE_BOB,
            hairColor = HairColorPreset.JET_BLACK,
            makeupStyle = MakeupStylePreset.SOFT_ROSE,
            eyeLensColor = EyeLensColorPreset.NATURAL_BROWN,
            recommendedAccessories = setOf(AccessoryKind.WATCHES_AND_JEWELRY),
            preferredOutfitCategory = ClothingCategory.FORMAL,
            headlineFa = "آموزش تخصصی و کاربردی از صفر تا درآمد",
            ctaFa = "ظرفیت محدود — ثبت‌نام در دوره جدید",
            posterFormat = PosterExportFormat.EDUCATIONAL_4_5,
            scriptHintFa = "بیان ۳ مزیت اصلی دوره، گواهینامه پایانی و لینک ثبت‌نام یا شماره تماس",
        ),
        BusinessStudioTemplate(
            id = "doctor",
            titleFa = "پزشک، کلینیک و مطب",
            titleEn = "Medical Clinic",
            subtitleFa = "محتوای رسمی، مطمئن و حرفه‌ای نوبت‌دهی",
            environment = EnvironmentSceneKind.OFFICE,
            skinTone = SkinTonePreset.NATURAL_FAIR,
            hairStyle = HairStylePreset.SLEEK_UPDO,
            hairColor = HairColorPreset.ESPRESSO_BROWN,
            makeupStyle = MakeupStylePreset.NATURAL_DEWY,
            eyeLensColor = EyeLensColorPreset.NATURAL_BROWN,
            recommendedAccessories = setOf(AccessoryKind.WATCHES_AND_JEWELRY),
            preferredOutfitCategory = ClothingCategory.FORMAL,
            headlineFa = "مشاوره تخصصی و نوبت‌دهی آنلاین کلینیک",
            ctaFa = "همین حالا نوبت ویزیت خود را رزرو کنید",
            posterFormat = PosterExportFormat.EDUCATIONAL_4_5,
            scriptHintFa = "معرفی شفاف خدمات پزشکی و راه‌های ارتباط و نوبت‌دهی معتبر",
        ),
        BusinessStudioTemplate(
            id = "online_shop",
            titleFa = "فروشگاه آنلاین و تلگرام",
            titleEn = "Online Store",
            subtitleFa = "کارت مربع فروش سریع برای تلگرام و اینستاگرام",
            environment = EnvironmentSceneKind.URBAN_STREET,
            skinTone = SkinTonePreset.WARM_OLIVE,
            hairStyle = HairStylePreset.LONG_FLOWING,
            hairColor = HairColorPreset.AUBURN_COPPER,
            makeupStyle = MakeupStylePreset.SOFT_ROSE,
            eyeLensColor = EyeLensColorPreset.OCEAN_BLUE,
            recommendedAccessories = setOf(AccessoryKind.SUNGLASSES_AND_OPTICAL, AccessoryKind.WATCHES_AND_JEWELRY),
            preferredOutfitCategory = ClothingCategory.CASUAL,
            headlineFa = "پرفروش‌ترین محصول فروشگاه با ارسال فوری",
            ctaFa = "خرید آنلاین با ضمانت کیفیت و بازگشت وجه",
            posterFormat = PosterExportFormat.TELEGRAM_SQUARE,
            scriptHintFa = "معرفی مزیت محصول، قیمت ویژه و دعوت فوری به کلیک روی لینک خرید یا ربات تلگرام",
        ),
    )

    fun applyToAvatarEngine(
        engine: AvatarCustomizationEngine,
        template: BusinessStudioTemplate,
        persona: AfrinaPersona = AfrinaPersona.NAFAS,
        customGalleryOutfitUri: String? = null,
    ): AvatarCustomizationState? {
        val matchingOutfit = engine.wardrobeFor(persona)
            .firstOrNull { it.category == template.preferredOutfitCategory }
            ?: engine.wardrobeFor(persona).firstOrNull()
        return engine.updateState(persona) { current ->
            current.copy(
                activeEnvironment = template.environment,
                skinTone = template.skinTone,
                hairStyle = template.hairStyle,
                hairColor = template.hairColor,
                makeupStyle = template.makeupStyle,
                eyeLensColor = template.eyeLensColor,
                activeAccessories = template.recommendedAccessories,
                currentOutfit = matchingOutfit ?: current.currentOutfit,
                customGalleryOutfitUri = customGalleryOutfitUri ?: current.customGalleryOutfitUri,
                animationState = AvatarAnimationState.MODELING_POSE,
            )
        }
    }
}
