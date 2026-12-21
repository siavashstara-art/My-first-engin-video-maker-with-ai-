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
            score >= 90 -> "بسیار بالا - پتانسیل وایرال شدید در اکسپلور"
            score >= 80 -> "بالا - نرخ تعامل عالی و ذخیره‌سازی زیاد"
            score >= 70 -> "متوسط - مناسب برای رشد پایدار مخاطبین"
            else -> "نیاز به بهبود قلاب (Hook) و عنوان جذاب‌تر"
        }

        val reach = when {
            score >= 90 -> "بیش از ۵۰,۰۰۰ بازدید تخمینی"
            score >= 80 -> "۲۰,۰۰۰ تا ۵۰,۰۰۰ بازدید تخمینی"
            else -> "زیر ۱۰,۰۰۰ بازدید (نیازمند هشتگ‌گذاری بهتر)"
        }

        val recs = mutableListOf<String>()
        recs.add("استفاده از قلاب (Hook) احساسی یا سوالی در ۳ ثانیه اول ویدیو یا اسلاید اول")
        recs.add("افزودن دکمه دعوا به اقدام (CTA) واضح مانند 'ذخیره کن و برای دوستمون بفرست'")
        if (deliverableType == ContentDeliverableType.SOCIAL_EDUCATIONAL_CAROUSEL) {
            recs.add("اسلاید دوم را به بیان مشکل اصلی مخاطب اختصاص دهید")
        } else {
            recs.add("استفاده از موسیقی ترند با ریتم ۱۲۰ BPM برای حفظ ریزش مخاطب")
        }
        recs.add("زمان طلایی انتشار: ساعت ۱۸ الی ۲۱ (پیک ترافیک شبانه)")

        return EngagementPredictionResult(
            score = score,
            viralPotentialFa = potential,
            predictedReachTier = reach,
            recommendationsFa = recs,
            bestPostingTimeFa = "ساعت ۱۹:۳۰ (بهترین زمان مشارکت مخاطبان فارسی‌زبان)"
        )
    }
}
