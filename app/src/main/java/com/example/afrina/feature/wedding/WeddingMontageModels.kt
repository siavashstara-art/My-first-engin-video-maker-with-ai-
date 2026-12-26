package com.example.afrina.feature.wedding

/**
 * Scene presets for the Wedding & Couple Montage Studio.
 * Tailored for bridal salons (آرایشگاه), bridal maisons (مزون عروس), and wedding halls (تالار).
 */
enum class WeddingSceneType(
    val id: String,
    val titleFa: String,
    val subtitleFa: String,
    val defaultCaptionFa: String,
) {
    CAR_DEPARTURE(
        id = "car_departure",
        titleFa = "ماشین عروس",
        subtitleFa = "عزیمت با خودروی گل‌آرایی‌شده و نور گرم غروب",
        defaultCaptionFa = "آغاز سفر مشترک به سوی فردایی سرشار از عشق و نور",
    ),
    HALL_ENTRANCE(
        id = "hall_entrance",
        titleFa = "ورود به تالار و تشویق حضار",
        subtitleFa = "فرش قرمز، طاق طلایی، آتش‌بازی سرد و تشویق مهمانان",
        defaultCaptionFa = "درخشش باشکوه ورود به شب خاطره‌انگیز زندگی",
    ),
    DANCE_FLOOR(
        id = "dance_floor",
        titleFa = "سن و پیست رقص دو نفره",
        subtitleFa = "نورپردازی رمانتیک، بخار سفید و بوکه‌های طلایی",
        defaultCaptionFa = "یک رقص، هزار خاطره و آغاز هم‌نفسی جاودانه",
    ),
    SOFREH_AGHD(
        id = "sofreh_aghd",
        titleFa = "جایگاه و سفره عقد سلطنتی",
        subtitleFa = "آینه و شمعدان، طاق گل سفید و قاب مجلل طلایی",
        defaultCaptionFa = "پیوند دو دل به نام عشق، مهر و برکت همیشگی",
    ),
}

enum class BrideAttireOption(
    val id: String,
    val labelFa: String,
    val badgeFa: String,
) {
    PRINCESS_GOWN("princess_gown", "پرنسسی پفی + تاج", "تاج و لباس عروس پرنسسی"),
    MODERN_SLIM("modern_slim", "مدرن و تور بلند", "تور و طراحی مدرن مینیمال"),
    ROYAL_LACE("royal_lace", "سلطنتی دانتل و شنل", "دانتل سلطنتی و شنل مجلل"),
    NO_OVERLAY("none", "بدون قاب لباس", "نمایش طبیعی پرتره"),
}

enum class GroomAttireOption(
    val id: String,
    val labelFa: String,
    val badgeFa: String,
) {
    CLASSIC_TUXEDO("classic_tuxedo", "تاکسیدو کلاسیک مشکی", "تاکسیدو مشکی و پاپیون"),
    DIPLOMAT_SUIT("diplomat_suit", "کت‌شلوار دیپلمات سرمه‌ای", "دیپلمات سرمه‌ای با گل سینه"),
    IVORY_ROYAL("ivory_royal", "کت سفید سلطنتی", "کت سفید مجلسی داماد"),
    NO_OVERLAY("none", "بدون قاب لباس", "نمایش طبیعی پرتره"),
}

data class WeddingMontageConfig(
    val scene: WeddingSceneType = WeddingSceneType.HALL_ENTRANCE,
    val brideAttire: BrideAttireOption = BrideAttireOption.PRINCESS_GOWN,
    val groomAttire: GroomAttireOption = GroomAttireOption.CLASSIC_TUXEDO,
    val brideName: String = "سارا",
    val groomName: String = "امیر",
    val weddingDate: String = "۱۴۰۵/۰۸/۱۵",
    val venueOrMaisonWatermark: String = "تالار و مزون لوکس آفرینا",
    val romanticCaption: String = WeddingSceneType.HALL_ENTRANCE.defaultCaptionFa,
    val portraitScale: Float = 1.0f,
    val coupleSpacing: Float = 0.22f,
    val showSparkles: Boolean = true,
    val showFloralFrame: Boolean = true,
    val showAttireBadge: Boolean = true,
) {
    val sanitizedCoupleTitle: String
        get() {
            val bride = brideName.trim().ifBlank { "عروس" }
            val groom = groomName.trim().ifBlank { "داماد" }
            return "$bride  ♥  $groom"
        }

    fun sanitizedScale(): Float = portraitScale.coerceIn(0.75f, 1.25f)
    fun sanitizedSpacing(): Float = coupleSpacing.coerceIn(0.14f, 0.30f)
}
