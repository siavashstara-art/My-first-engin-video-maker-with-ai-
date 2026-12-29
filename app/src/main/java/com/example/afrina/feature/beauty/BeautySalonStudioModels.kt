package com.example.afrina.feature.beauty

import android.graphics.Color

/**
 * Customizable storefront header/top-banner templates for field visitors (ویزیتورها)
 * personalizing the app live inside a client's shop.
 */
enum class StorefrontPresetCategory(
    val id: String,
    val labelFa: String,
    val defaultBusinessNameFa: String,
    val defaultTaglineFa: String,
    val defaultPhoneOrHandle: String,
    val defaultBadgeFa: String,
    val accentHex: Int,
    val surfaceStartHex: Int,
    val surfaceEndHex: Int,
) {
    SALON_CLINIC(
        id = "salon_clinic",
        labelFa = "آرایشگاه و کلینیک زیبایی",
        defaultBusinessNameFa = "سالن و کلینیک زیبایی آفرینا",
        defaultTaglineFa = "میکاپ عروس، رنگ و لایت تخصصی و مراقبت پوست",
        defaultPhoneOrHandle = "@afrina_beauty_clinic",
        defaultBadgeFa = "VIP رزرو نوبت",
        accentHex = Color.rgb(166, 94, 67),
        surfaceStartHex = Color.rgb(48, 34, 28),
        surfaceEndHex = Color.rgb(108, 66, 50),
    ),
    BRIDAL_MAISON(
        id = "bridal_maison",
        labelFa = "مزون لباس عروس",
        defaultBusinessNameFa = "مزون اختصاصی لباس عروس",
        defaultTaglineFa = "طراحی و دوخت سفارشی لباس عروس و نامزدی",
        defaultPhoneOrHandle = "@afrina_bridal_maison",
        defaultBadgeFa = "کالکشن جدید ۱۴۰۵",
        accentHex = Color.rgb(214, 181, 138),
        surfaceStartHex = Color.rgb(34, 28, 24),
        surfaceEndHex = Color.rgb(88, 70, 52),
    ),
    BOUTIQUE_MANTO(
        id = "boutique_manto",
        labelFa = "بوتیک و مانتوسرا",
        defaultBusinessNameFa = "بوتیک و مانتوسرای مدرن",
        defaultTaglineFa = "مانتوهای مزونی، ست‌های مجلسی و ارسال فوری",
        defaultPhoneOrHandle = "@afrina_manto_boutique",
        defaultBadgeFa = "فروش ویژه فصل",
        accentHex = Color.rgb(120, 129, 107),
        surfaceStartHex = Color.rgb(30, 36, 28),
        surfaceEndHex = Color.rgb(74, 86, 68),
    ),
}

data class BusinessHeaderConfig(
    val category: StorefrontPresetCategory = StorefrontPresetCategory.SALON_CLINIC,
    val businessName: String = StorefrontPresetCategory.SALON_CLINIC.defaultBusinessNameFa,
    val tagline: String = StorefrontPresetCategory.SALON_CLINIC.defaultTaglineFa,
    val contactOrInstagram: String = StorefrontPresetCategory.SALON_CLINIC.defaultPhoneOrHandle,
    val badgeText: String = StorefrontPresetCategory.SALON_CLINIC.defaultBadgeFa,
    val accentColorInt: Int = StorefrontPresetCategory.SALON_CLINIC.accentHex,
    val showVerificationSeal: Boolean = true,
) {
    companion object {
        fun fromPreset(preset: StorefrontPresetCategory): BusinessHeaderConfig = BusinessHeaderConfig(
            category = preset,
            businessName = preset.defaultBusinessNameFa,
            tagline = preset.defaultTaglineFa,
            contactOrInstagram = preset.defaultPhoneOrHandle,
            badgeText = preset.defaultBadgeFa,
            accentColorInt = preset.accentHex,
        )
    }
}

enum class VirtualStyleOverlay(
    val id: String,
    val labelFa: String,
    val descriptionFa: String,
    val tintColorInt: Int,
) {
    NONE("none", "اصلی (بدون تغییر)", "نمایش عکس خام مشتری", Color.TRANSPARENT),
    GOLDEN_BALAYAGE("golden_balayage", "رنگ مو بالیاژ طلایی", "درخشش گرم عسلی و کاراملی", Color.argb(95, 224, 178, 106)),
    CHESTNUT_GLOSS("chestnut_gloss", "آمبره فندقی براق", "تون گرم شکلاتی و مخملی", Color.argb(95, 134, 78, 52)),
    ROSE_BRIDAL_MAKEUP("rose_makeup", "میکاپ عروس رزگلد", "نورپردازی لطیف صورتی و گونه‌های گرم", Color.argb(72, 220, 148, 142)),
    CLASSIC_FADE_GROOM("groom_style", "اصلاح و گریم دامادی", "کنتراست تمیز و اصلاح خط ریش و مو", Color.argb(75, 48, 42, 38)),
    STUDIO_GLOW("studio_glow", "نورپردازی فیشال و شفافیت", "روشن‌تر شدن نرم چهره برای قبل/بعد", Color.argb(60, 255, 244, 224)),
}

enum class PrivacyMaskMode(
    val id: String,
    val labelFa: String,
) {
    NONE("none", "بدون پوشش"),
    BLUR("blur", "بلور (تار کردن صورت)"),
    PIXELATE_MOSAIC("pixelate", "شطرنجی / پیکسل‌گذاری"),
}

data class PrivacyMaskConfig(
    val mode: PrivacyMaskMode = PrivacyMaskMode.BLUR,
    val centerXRatio: Float = 0.50f,
    val centerYRatio: Float = 0.30f,
    val radiusRatio: Float = 0.20f,
    val intensity: Float = 0.72f,
) {
    fun clamped(): PrivacyMaskConfig = copy(
        centerXRatio = centerXRatio.coerceIn(0.15f, 0.85f),
        centerYRatio = centerYRatio.coerceIn(0.12f, 0.85f),
        radiusRatio = radiusRatio.coerceIn(0.08f, 0.42f),
        intensity = intensity.coerceIn(0.25f, 1.0f),
    )
}

/**
 * Clinic consultation modes for doctors & aesthetic specialists.
 */
enum class ClinicalSimulationMode(
    val id: String,
    val labelFa: String,
    val defaultProtectFace: Boolean,
) {
    HAIR_TRANSPLANT("hair_transplant", "کاشت مو و خط رویش", false),
    FACIAL_CONTOUR("facial_contour", "بینی، گونه، چانه و فک", false),
    BODY_PROPORTION("body_proportion", "تناسب سینه و باسن (روی لباس)", true),
}

enum class HairTransplantStyle(
    val id: String,
    val labelFa: String,
    val descriptionFa: String,
) {
    CLASSIC_STRAIGHT("classic", "کلاسیک پرتراکم", "خط رویش طبیعی صاف با حجم متعادل"),
    HIGH_VOLUME_SIDE("side_volume", "حجیم و کناره‌دار", "پر کردن شقیقه‌ها و بالای سر با حجم بیشتر"),
    NATURAL_MATURE("natural_mature", "طبیعی متعادل", "خط رویش ملایم و مناسب سن بالاتر"),
    CURLY_TEXTURE("curly", "بافت موج‌دار / فر", "تراکم بافت‌دار نرم روی فرق سر و شقیقه"),
    FULL_LONG_CROWN("long_crown", "پرپشت بلند", "پوشش کامل تاج سر با فرم کشیده"),
}

enum class HairShadeOption(
    val id: String,
    val labelFa: String,
    val colorInt: Int,
) {
    JET_BLACK("black", "مشکی طبیعی", Color.rgb(30, 26, 24)),
    DARK_BROWN("dark_brown", "قهوه‌ای تیره", Color.rgb(62, 42, 30)),
    WARM_CHESTNUT("chestnut", "فندقی گرم", Color.rgb(104, 66, 44)),
    SALT_PEPPER("salt_pepper", "جوگندمی", Color.rgb(112, 110, 108)),
    GOLDEN_BLONDE("blonde", "طلایی / بلوند", Color.rgb(184, 146, 92)),
}

enum class FacialContourTarget(
    val id: String,
    val labelFa: String,
    val descriptionFa: String,
) {
    NOSE_RHINOPLASTY("nose", "فرم و تقارن بینی", "خطوط تقارن پل بینی و ظرافت نوک بینی"),
    CHEEK_FILLER("cheek", "حجم‌دهی و لیفت گونه", "هایلایت و تقارن گونه در دو طرف صورت"),
    CHIN_JAWLINE("chin_jaw", "زاویه‌سازی چانه و فک", "تقویت خط فک و تناسب یک‌سوم پایینی صورت"),
    FULL_FACE_HARMONY("harmony", "تناسب کلی (بینی+گونه+چانه)", "نمای هم‌زمان محور تقارن و نسبت طلایی صورت"),
}

enum class ClinicalProportionZone(
    val id: String,
    val labelFa: String,
    val guidelineYRatio: Float,
) {
    SHOULDER_LINE("shoulder", "خط شانه و تناسب بالاتنه", 0.38f),
    UPPER_TORSO_CONTOUR("upper_torso", "سایز سینه / بالاتنه (روی لباس)", 0.49f),
    WAIST_LINE("waist", "خط کمر و تعادل ساعت‌شنی", 0.61f),
    HIP_GLUTE_CONTOUR("hip_glute", "سایز باسن / لگن (روی لباس)", 0.72f),
}

/**
 * Strictly tasteful, non-explicit clothed clinical consultation guide.
 * Covers hair transplant simulation, facial aesthetic guides (nose/cheek/chin/jaw),
 * and clothed body proportion guides in cm for planning conversations.
 */
data class ClinicalContourConfig(
    val mode: ClinicalSimulationMode = ClinicalSimulationMode.HAIR_TRANSPLANT,
    // Body proportion guide (clothed cm)
    val selectedZone: ClinicalProportionZone = ClinicalProportionZone.UPPER_TORSO_CONTOUR,
    val baselineCm: Float = 88f,
    val targetDeltaCm: Float = 4f,
    // Hair transplant simulation
    val hairStyle: HairTransplantStyle = HairTransplantStyle.CLASSIC_STRAIGHT,
    val hairShade: HairShadeOption = HairShadeOption.DARK_BROWN,
    val hairlineYRatio: Float = 0.22f,
    val hairDensity: Float = 0.85f,
    // Facial contour simulation (nose / cheek / chin / jaw)
    val facialTarget: FacialContourTarget = FacialContourTarget.FULL_FACE_HARMONY,
    val facialIntensity: Float = 0.65f,
    val facialCenterYRatio: Float = 0.33f,
    // Shared guides & privacy
    val showSymmetryAxis: Boolean = true,
    val showMeasurementGrid: Boolean = true,
    val protectFaceByDefault: Boolean = true,
) {
    val estimatedTargetCm: Float
        get() = (baselineCm + targetDeltaCm).coerceIn(60f, 150f)

    val disclaimerFa: String =
        "تخمین مشاوره‌ای — نتیجه پزشکی قطعی نیست و صرفاً جهت راهنمای اولیه طراحی و مشاوره در کلینیک استفاده می‌شود."
}
