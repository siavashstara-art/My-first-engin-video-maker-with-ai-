package com.example.afrina.core.factory

data class TrendingTemplatePreset(
    val id: String,
    val titleFa: String,
    val subtitleFa: String,
    val samplePrompt: String,
    val deliverableType: ContentDeliverableType,
    val badgeFa: String
)

object TrendingTemplatesEngine {
    val presets = listOf(
        TrendingTemplatePreset(
            id = "trend_edu_carousel",
            titleFa = "کاروسل آموزشی ترفندهای اینستاگرام",
            subtitleFa = "۵ اسلاید آموزشی با بالاترین نرخ ذخیره (Save) و اشتراک‌گذاری",
            samplePrompt = "آموزش ترفندهای الگوریتم جدید اینستاگرام برای رشد پیج",
            deliverableType = ContentDeliverableType.SOCIAL_EDUCATIONAL_CAROUSEL,
            badgeFa = "ترند داغ 🔥"
        ),
        TrendingTemplatePreset(
            id = "trend_story_minimal",
            titleFa = "استوری مینیمال و پرسش و پاسخ",
            subtitleFa = "طراحی استوری ۹:۱۶ با رنگ‌بندی مدرن و دکمه تعامل",
            samplePrompt = "استوری معرفی محصول جدید با تخفیف ویژه ۲۴ ساعته",
            deliverableType = ContentDeliverableType.STORY,
            badgeFa = "تعامل بالا ⚡"
        ),
        TrendingTemplatePreset(
            id = "trend_sales_reel",
            titleFa = "ریلز فروش ۶۰ ثانیه‌ای (محصول/خدمت)",
            subtitleFa = "ساختار قلاب + معرفی درد + راه حل + کال تو اکشن نهایی",
            samplePrompt = "کمپین تبلیغاتی سالن زیبایی و خدمات تخصصی مو",
            deliverableType = ContentDeliverableType.SALES_REEL_60S,
            badgeFa = "پروشرو فروش 💰"
        ),
        TrendingTemplatePreset(
            id = "trend_telegram_post",
            titleFa = "پست پرمخاطب تلگرام (معرفی + بنر)",
            subtitleFa = "متن ساختاریافته همراه با بولت‌پوینت‌های جذاب و هشتگ‌های تخصصی",
            samplePrompt = "تحلیل بازار دیجیتال مارکتینگ و هوش مصنوعی",
            deliverableType = ContentDeliverableType.TELEGRAM_POST,
            badgeFa = "محبوب کانال‌ها 📢"
        )
    )
}
