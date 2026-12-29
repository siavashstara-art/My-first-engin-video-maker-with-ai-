package com.example.afrina.feature.livecall

import com.example.afrina.core.model.AfrinaPersona
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull

enum class CallConnectionMode(val labelFa: String) {
    AUTO_ONLINE_FIRST("خودکار (آنلاین ← آفلاین)"),
    ONLINE_ONLY("آنلاین (Firebase AI)"),
    OFFLINE_LOCAL("آفلاین محلی (سریع)"),
}

enum class StudioBackdropPreset(val labelFa: String) {
    WARM_STUDIO("استودیوی گرم"),
    SALON_LUXE("سالن زیبایی"),
    ROYAL_STAGE("صحنه طلایی"),
    SOFT_SAGE("مینیمال آرام"),
}

data class CallReplyResult(
    val replyText: String,
    val emotion: AvatarEmotion,
    val answeredOnline: Boolean,
    val sourceLabelFa: String,
)

/**
 * Dual-mode Live AI Video Call conversation brain.
 * - Online: calls Firebase AI Logic (`gemini-3.5-flash-lite`) with real timeout handling.
 * - Offline: smart local Persian conversational engine with zero network requirement.
 */
object LiveVideoCallEngine {

    private val primaryModel by lazy {
        Firebase.ai.generativeModel("gemini-3.5-flash-lite")
    }

    suspend fun generateReply(
        userMessage: String,
        persona: AfrinaPersona,
        mode: CallConnectionMode,
    ): CallReplyResult {
        val clean = userMessage.trim()
        if (clean.isEmpty()) {
            return CallReplyResult(
                replyText = "سلام! در خدمت شما هستم؛ چه کاری می‌توانم برایتان انجام دهم؟",
                emotion = AvatarEmotion.WARM,
                answeredOnline = false,
                sourceLabelFa = "آفلاین محلی",
            )
        }

        if (mode != CallConnectionMode.OFFLINE_LOCAL) {
            val onlineReply = tryOnlineGeminiReply(clean, persona)
            if (onlineReply != null) {
                return CallReplyResult(
                    replyText = onlineReply,
                    emotion = PhonemeLipSyncEngine.detectEmotion(onlineReply),
                    answeredOnline = true,
                    sourceLabelFa = "آنلاین • Firebase AI",
                )
            }
            if (mode == CallConnectionMode.ONLINE_ONLY) {
                val msg = "اتصال آنلاین در دسترس نیست؛ لطفاً اینترنت را بررسی کنید یا حالت را روی آفلاین محلی بگذارید."
                return CallReplyResult(
                    replyText = msg,
                    emotion = AvatarEmotion.THOUGHTFUL,
                    answeredOnline = false,
                    sourceLabelFa = "عدم اتصال آنلاین",
                )
            }
        }

        val offlineReply = buildOfflineReply(clean, persona)
        return CallReplyResult(
            replyText = offlineReply,
            emotion = PhonemeLipSyncEngine.detectEmotion(offlineReply),
            answeredOnline = false,
            sourceLabelFa = "آفلاین محلی",
        )
    }

    private suspend fun tryOnlineGeminiReply(prompt: String, persona: AfrinaPersona): String? {
        return try {
            val personaBio = when (persona) {
                AfrinaPersona.NAFAS -> "تو «نفس» هستی، مجری و مشاور صمیمی و حرفه‌ای آفرینا."
                AfrinaPersona.AVA -> "تو «آوا» هستی، متخصص طراحی، برندینگ و محتوای زیبایی و مد."
                AfrinaPersona.RADIN -> "تو «رادین» هستی، کارگردان هنری، استراتژیست فروش و فناوری."
                else -> "تو ${persona.titleFa} هستی، ${persona.focusFa}."
            }
            val fullPrompt = "$personaBio در یک تماس تصویری زنده فارسی بسیار کوتاه (حداکثر ۲ جمله طبیعی و گفتاری مناسب لب‌زنی) به پیام کاربر پاسخ بده: $prompt"
            withTimeoutOrNull(12_000L) {
                val response = primaryModel.generateContent(fullPrompt)
                response.text?.trim()?.takeIf { it.isNotBlank() }?.take(360)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            null
        }
    }

    fun buildOfflineReply(message: String, persona: AfrinaPersona): String {
        val m = message.lowercase()
        val speaker = when (persona) {
            AfrinaPersona.NAFAS -> "نفس"
            AfrinaPersona.AVA -> "آوا"
            AfrinaPersona.RADIN -> "رادین"
            else -> persona.titleFa
        }
        return when {
            listOf("سلام", "درود", "خوبی", "صبح بخیر", "عصر بخیر", "hello", "hi").any { it in m } ->
                "سلام عزیز! من $speaker هستم و در حالت آفلاین با لب‌زنی زنده در خدمت شما هستم. چطور کمکتان کنم؟"
            listOf("عروس", "داماد", "تالار", "مزون", "ماشین عروس", "رقص").any { it in m } ->
                "برای عروس و داماد پیشنهاد عالی دارم! در استودیوی مونتاژ می‌توانید صحنه ورود به تالار، ماشین عروس، رقص و سفره عقد را آماده و ویدیو بسازید."
            listOf("آرایش", "مو", "سالن", "کلینیک", "بلور", "شطرنجی", "پیکسل").any { it in m } ->
                "در استودیوی زیبایی می‌توانید قبل و بعد مدل مو را نمایش دهید، صورت مدل را بلور یا شطرنجی کنید و مستقیم در اینستاگرام یا تلگرام استوری بگذارید."
            listOf("ویزیتور", "قالب", "فروشگاه", "بوتیک", "مانتو").any { it in m } ->
                "به‌عنوان ویزیتور می‌توانید همین لحظه در محل مشتری نام، شعار و آیدی مغازه را روی سربرگ آرایشگاه، مزون یا بوتیک شخصی‌سازی و ذخیره کنید."
            listOf("لب", "ویدیو", "صدا", "آفلاین", "چطور").any { it in m } ->
                "همین الان موتور لب‌زنی آفلاین با حرکت دهان، پلک‌زدن، نفس‌کشیدن و تکان‌سر هماهنگ با گفتار روی گوشی شما فعال است!"
            listOf("ممنون", "مرسی", "سپاس", "عالی").any { it in m } ->
                "خواهش می‌کنم، خیلی خوشحالم که کنار هم هستیم! هر زمان آماده بودید ادامه دهیم."
            else ->
                "پیام شما درباره «${message.take(36)}» را شنیدم. من $speaker در حالت آفلاین هستم و برای سناریو، معرفی خدمات یا تست لب‌زنی آماده‌ام!"
        }
    }

    val sampleTestPhrases: List<String> = listOf(
        "سلام! من نفس هستم، به استودیوی لب‌زنی و تماس تصویری زنده آفرینا خوش آمدید!",
        "در این سالن زیبایی، زیباترین استایل عروس و میکاپ تخصصی را قبل از اجرا با هم ببینیم.",
        "آغاز سفری سرشار از عشق، لبخند و خاطره‌های ماندگار برای عروس و داماد عزیز!",
    )
}
