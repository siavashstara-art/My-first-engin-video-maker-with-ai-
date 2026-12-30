package com.example.afrina.core.factory

data class EngagementPredictionResult(
    val score: Int, // 0 to 100
    val viralPotentialFa: String,
    val predictedReachTier: String,
    val recommendationsFa: List<String>,
    val bestPostingTimeFa: String
)

object EngagementPredictorEngine {
    fun analyze(topic: String, deliverableType: ContentDeliverableType, caption: String?, scriptLength: Int): EngagementPredictionResult {
        val cleanTopic = topic.trim()
        val baseScore = when (deliverableType) {
            ContentDeliverableType.REEL, ContentDeliverableType.YOUTUBE_SHORT, ContentDeliverableType.SALES_REEL_60S -> 85
            ContentDeliverableType.SOCIAL_EDUCATIONAL_CAROUSEL -> 89
            ContentDeliverableType.STORY -> 82
            ContentDeliverableType.TELEGRAM_POST -> 78
            ContentDeliverableType.YOUTUBE_LONG -> 80
            ContentDeliverableType.AD_CAMPAIGN_SPOT -> 83
        }

        val hasHook = cleanTopic.length > 5 || (caption?.contains("؟") == true)
        val score = (baseScore + if (hasHook) 7 else 0).coerceIn(40, 99)

        val potential = when {
            score >= 90 -> "چک‌لیست آماده انتشار (بدون داده آماری زنده)"
            score >= 80 -> "ساختار مناسب — نیازمند بررسی قلاب و عنوان"
            score >= 70 -> "متوسط — پیشنهاد می‌شود قلاب کوتاه‌تر اضافه شود"
            else -> "نیاز به بازبینی قلاب (Hook) و ساختار محتوا"
        }

        val reach = "پیش‌بینی عددی بازدید بدون اتصال به آمار واقعی اکانت غیرممکن است"

        val recs = mutableListOf<String>()
        recs.add("استفاده از قلاب (Hook) روشن یا سوالی در ۳ ثانیه اول ویدیو یا اسلاید اول")
        recs.add("افزودن دعوت به اقدام (CTA) واضح متناسب با هدف پست")
        if (deliverableType == ContentDeliverableType.SOCIAL_EDUCATIONAL_CAROUSEL) {
            recs.add("اسلاید دوم را به بیان مسئله اصلی مخاطب اختصاص دهید")
        } else {
            recs.add("بررسی تراز صدا و وضوح تصویر پیش از انتشار")
        }
        recs.add("زمان انتشار را بر اساس آمار واقعی مخاطبان صفحه خود تنظیم کنید")

        return EngagementPredictionResult(
            score = score,
            viralPotentialFa = potential,
            predictedReachTier = reach,
            recommendationsFa = recs,
            bestPostingTimeFa = "بر اساس آمار Insights اکانت (بدون داده زنده پیش‌بینی نمی‌شود)",
        )
    }
}
