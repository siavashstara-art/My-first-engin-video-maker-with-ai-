package com.example.afrina.core.factory

import android.content.Context
import android.util.Log
import com.example.afrina.core.authority.SocialPlatform
import com.example.afrina.core.video.SubtitlePosition
import com.example.afrina.core.video.SubtitleStyle
import com.example.afrina.core.video.SubtitleTextAlignment
import com.example.afrina.core.video.TimedSubtitleCue
import com.example.afrina.core.video.ToneScriptGenerator
import com.example.afrina.core.video.VideoCompositionRequest
import com.example.afrina.core.video.VideoImageItem
import com.example.afrina.core.video.VideoTransitionType
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.util.Locale
import java.util.UUID

/**
 * Natural Persian & English parser for effortless Voice & Text Content / Reels / Story creation.
 */
object VoiceTextContentCommandParser {

    private val DURATION_REGEX = Regex("(\\d{1,3})\\s*(?:ثانیه|sec|s|دقیقه|min|m)", RegexOption.IGNORE_CASE)

    fun parse(
        rawCommand: String,
        explicitDeliverableType: ContentDeliverableType? = null,
        explicitPlatform: SocialPlatform? = null,
        explicitProductionMode: ProductionMode? = null,
        isVoiceInput: Boolean = false,
    ): VoiceTextContentCommand {
        val clean = rawCommand.trim().ifBlank { "معرفی خلاقانه محصول آفرینا" }
        val lower = clean.lowercase()
            .replace('۰', '0').replace('۱', '1').replace('۲', '2').replace('۳', '3').replace('۴', '4')
            .replace('۵', '5').replace('۶', '6').replace('۷', '7').replace('۸', '8').replace('۹', '9')

        val hasSalesKeyword = "فروش" in lower || "تبلیغ" in lower || "تخفیف" in lower ||
            "سفارش" in lower || "sales" in lower || "promo" in lower || "offer" in lower
        val hasSixtyKeyword = "۶۰" in lower || "60" in lower || "یک دقیقه" in lower || "1 min" in lower

        val deliverable = explicitDeliverableType ?: when {
            "آموزش" in clean || "educational" in lower || "کاروسل" in clean -> ContentDeliverableType.SOCIAL_EDUCATIONAL_CAROUSEL
            "کمپین" in clean || "campaign" in lower || "تبلیغاتی" in clean -> ContentDeliverableType.AD_CAMPAIGN_SPOT
            "استوری" in clean || "story" in lower || "stories" in lower -> ContentDeliverableType.STORY
            hasSalesKeyword && (hasSixtyKeyword || "ریلز" in clean || "ریلیز" in clean || "reel" in lower) -> ContentDeliverableType.SALES_REEL_60S
            "ریلز" in clean || "ریلیز" in clean || "reel" in lower -> ContentDeliverableType.REEL
            "شورت" in clean || "short" in lower -> ContentDeliverableType.YOUTUBE_SHORT
            "یوتیوب" in clean || "youtube" in lower -> ContentDeliverableType.YOUTUBE_LONG
            "تلگرام" in clean || "telegram" in lower -> ContentDeliverableType.TELEGRAM_POST
            hasSalesKeyword && hasSixtyKeyword -> ContentDeliverableType.SALES_REEL_60S
            else -> ContentDeliverableType.REEL
        }

        val platform = explicitPlatform ?: when {
            "تلگرام" in lower || "telegram" in lower -> SocialPlatform.TELEGRAM
            "یوتیوب" in lower || "youtube" in lower || "شورت" in lower -> SocialPlatform.YOUTUBE
            "اینستا" in lower || "ریلز" in lower || "ریلیز" in lower || "استوری" in lower ||
                "instagram" in lower || "reel" in lower || "story" in lower -> SocialPlatform.INSTAGRAM
            else -> deliverable.defaultPlatform
        }

        val mode = explicitProductionMode ?: when {
            "ریمیکس" in lower || "remix" in lower || "تدوین مجدد" in lower -> ProductionMode.LICENSED_MEDIA_REMIX
            "ترکیب" in lower || "hybrid" in lower -> ProductionMode.HYBRID_PRODUCTION
            else -> ProductionMode.PURE_AI_GENERATION
        }

        val parsedSeconds = DURATION_REGEX.find(lower)?.let { match ->
            val num = match.groupValues[1].toIntOrNull() ?: deliverable.defaultDurationSeconds
            if ("دقیقه" in match.value || "min" in match.value) {
                (num * 60).coerceIn(10, 600)
            } else {
                num.coerceIn(10, 300)
            }
        } ?: deliverable.defaultDurationSeconds

        val toneDial = when {
            "پرانرژی" in lower || "وایرال" in lower || "هیجان" in lower || "فروش" in lower || "sales" in lower || "viral" in lower -> 0.85f
            "علمی" in lower || "تخصصی" in lower || "آموزشی" in lower || "مستند" in lower || "formal" in lower -> 0.25f
            else -> 0.55f
        }

        val topic = extractConciseTopic(clean)
        return VoiceTextContentCommand(
            rawCommand = clean,
            topic = topic,
            deliverableType = deliverable,
            targetPlatform = platform,
            productionMode = mode,
            targetDurationSeconds = parsedSeconds,
            toneDial = toneDial,
            isVoiceInput = isVoiceInput,
        )
    }

    private fun extractConciseTopic(raw: String): String {
        val stripped = raw
            .replace(Regex("(یک|یه)\\s+(ریلز|ریلیز|استوری|پست|ویدیو|ویدیوی)\\s*"), "")
            .replace(Regex("(برای|در)\\s*(اینستاگرام|یوتیوب|تلگرام)\\s*"), "")
            .replace(Regex("(بساز|آماده کن|تولید کن|درست کن|بنویس)"), "")
            .replace(DURATION_REGEX, "")
            .replace("با کپشن فارسی", "")
            .replace("با صدای من", "")
            .trim()
        return stripped.take(80).ifBlank { raw.take(80) }
    }
}

/**
 * Generates real SRT & WebVTT captions for Persian & multilingual localization.
 * Honestly reports dubbing execution status: unless an external synthesized audio file is supplied,
 * marks status as SUBTITLES_READY_DUBBING_DEPENDENCY_MISSING rather than fabricating dubbing claims.
 */
object SubtitleAndLocalizationFormatter {

    fun buildSubtitlesAndLocalization(
        scriptPlan: OriginalScriptAndStoryboard,
        sourceTranscript: String? = null,
        sourceLanguageCode: String = "fa",
    ): DubbingAndLocalizationOutput {
        val cues = mutableListOf<SubtitleCueEntry>()
        var cursorMs = 0L
        scriptPlan.scenes.forEachIndexed { idx, scene ->
            val segDuration = scene.durationMs.coerceAtLeast(1_500L)
            val endMs = cursorMs + segDuration - 120L
            cues += SubtitleCueEntry(
                index = idx + 1,
                startMs = cursorMs,
                endMs = endMs.coerceAtLeast(cursorMs + 600L),
                text = scene.narrationLineFa,
                speakerLabel = "راوی آفرینا",
            )
            cursorMs += segDuration
        }
        return DubbingAndLocalizationOutput(
            sourceLanguageCode = sourceLanguageCode,
            targetLanguageCode = "fa",
            extractedSourceTranscript = sourceTranscript?.takeIf { it.isNotBlank() } ?: scriptPlan.fullScriptFa,
            persianTranslation = scriptPlan.narrationFa,
            subtitleSrt = toSrt(cues),
            subtitleWebVtt = toWebVtt(cues),
            subtitleCues = cues,
            dubbingExecutionStatus = "SUBTITLES_READY_DUBBING_DEPENDENCY_MISSING",
            dubbingVoiceDescription = "فایل زیرنویس فارسی (SRT/WebVTT) و متن کامل گویندگی آماده است؛ ترکیب خودکار فایل صدای دوبله به خروجی MP4 نیازمند اتصال موتور TTS خارجی است.",
            licensedNarrationOnly = true,
        )
    }

    fun toSrt(cues: List<SubtitleCueEntry>): String = buildString {
        cues.forEachIndexed { idx, cue ->
            appendLine(idx + 1)
            appendLine("${formatSrtTimestamp(cue.startMs)} --> ${formatSrtTimestamp(cue.endMs)}")
            appendLine(cue.text)
            appendLine()
        }
    }.trim()

    fun toWebVtt(cues: List<SubtitleCueEntry>): String = buildString {
        appendLine("WEBVTT")
        appendLine()
        cues.forEachIndexed { idx, cue ->
            appendLine(idx + 1)
            appendLine("${formatVttTimestamp(cue.startMs)} --> ${formatVttTimestamp(cue.endMs)}")
            appendLine(cue.text)
            appendLine()
        }
    }.trim()

    private fun formatSrtTimestamp(ms: Long): String {
        val safe = ms.coerceAtLeast(0L)
        val hours = safe / 3_600_000L
        val minutes = (safe % 3_600_000L) / 60_000L
        val seconds = (safe % 60_000L) / 1_000L
        val millis = safe % 1_000L
        return String.format(Locale.US, "%02d:%02d:%02d,%03d", hours, minutes, seconds, millis)
    }

    private fun formatVttTimestamp(ms: Long): String =
        formatSrtTimestamp(ms).replace(',', '.')
}

/**
 * Optional Firebase AI Logic script & storyboard planner using Gemini 4 Hydrogen +
 * automatic fallback to Gemini 3.5 Flash-Lite when FirebaseApp is initialized.
 * Never fabricates Firebase connectivity when Google Services / FirebaseApp is missing.
 */
class FirebaseAiScriptPlanner(
    private val context: Context?,
) {
    private val primaryModel: GenerativeModel by lazy {
        createModel("gemini-4-hydrogen", ThinkingLevel.LOW)
    }

    private val fallbackModel: GenerativeModel by lazy {
        createModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
    }

    fun isFirebaseAvailable(): Boolean {
        val ctx = context ?: return false
        return runCatching {
            FirebaseApp.getApps(ctx).isNotEmpty()
        }.getOrDefault(false)
    }

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
        )

    suspend fun tryPlanScriptJson(
        topic: String,
        deliverableType: ContentDeliverableType,
        targetPlatform: SocialPlatform,
        targetDurationSeconds: Int,
        sourceFacts: List<String>,
    ): JSONObject? {
        if (!isFirebaseAvailable()) return null
        val prompt = buildString {
            appendLine("Create a concise, engaging Persian social video script JSON.")
            appendLine("Topic: $topic")
            appendLine("Deliverable: ${deliverableType.displayNameEn} (${deliverableType.orientation.name}, ~${targetDurationSeconds}s)")
            appendLine("Target Platform: ${targetPlatform.displayNameEn}")
            if (sourceFacts.isNotEmpty()) {
                appendLine("Authorized Facts: ${sourceFacts.joinToString("; ")}")
            }
            if (deliverableType == ContentDeliverableType.SALES_REEL_60S) {
                appendLine("Structure as a 5-stage 60-second Persian conversion sales funnel: (1) Hook & Pain Point 0-12s, (2) Product Solution 12-24s, (3) Key Benefits & Proof 24-36s, (4) Special Offer & Guarantee 36-48s, (5) Strong Sales CTA 48-60s.")
                appendLine(
                    "Respond ONLY with JSON object keys: title, hookFa, centralMessageFa, ctaFa, captionFa, sceneNarrations (array of exactly 5 punchy Persian sales lines), hashtags (array of 4-6 sales & Persian words without #)."
                )
            } else {
                appendLine(
                    "Respond ONLY with JSON object keys: title, hookFa, centralMessageFa, ctaFa, captionFa, sceneNarrations (array of 3-4 short Persian lines), hashtags (array of 3-5 words without #)."
                )
            }
        }
        return runCatching {
            val response = try {
                withTimeout(15_000L) { primaryModel.generateContent(prompt) }
            } catch (e: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                try {
                    withTimeout(20_000L) { fallbackModel.generateContent(prompt) }
                } catch (fallbackTimeout: TimeoutCancellationException) {
                    currentCoroutineContext().ensureActive()
                    Log.w("FirebaseAiScriptPlanner", "Fallback timed out; using local planner")
                    return@runCatching null
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (isTransient(e)) {
                    try {
                        withTimeout(20_000L) { fallbackModel.generateContent(prompt) }
                    } catch (fallbackTimeout: TimeoutCancellationException) {
                        currentCoroutineContext().ensureActive()
                        Log.w("FirebaseAiScriptPlanner", "Fallback timed out after transient error; using local planner")
                        return@runCatching null
                    }
                } else {
                    throw e
                }
            }
            val raw = response.text?.trim().orEmpty()
            if (raw.isBlank()) null else JSONObject(raw)
        }.onFailure { err ->
            if (err is CancellationException && err !is TimeoutCancellationException) throw err
            Log.w("FirebaseAiScriptPlanner", "Falling back to local planner: ${err.message}")
        }.getOrNull()
    }

    suspend fun tryTranslateAndDubScriptJson(
        sourceEnglishTranscript: String,
        deliverableType: ContentDeliverableType,
        targetPlatform: SocialPlatform,
        targetDurationSeconds: Int,
    ): JSONObject? {
        if (!isFirebaseAvailable()) return null
        val prompt = buildString {
            appendLine("You are an expert bilingual creative director and Persian dubbing adapter.")
            appendLine("Translate and adapt this English copyright-free/licensed content into a natural, engaging Persian spoken narration for social media.")
            appendLine("English Source Transcript:")
            appendLine(sourceEnglishTranscript.take(2500))
            appendLine("Deliverable: ${deliverableType.displayNameEn} (${deliverableType.orientation.name}, ~${targetDurationSeconds}s)")
            appendLine("Target Platform: ${targetPlatform.displayNameEn}")
            appendLine(
                "Respond ONLY with a JSON object containing keys: title, hookFa, centralMessageFa, ctaFa, captionFa, sceneNarrations (array of 3-4 natural Persian spoken dubbing lines for each scene), hashtags (array of 3-5 Persian hashtags without #)."
            )
        }
        return runCatching {
            val response = try {
                withTimeout(15_000L) { primaryModel.generateContent(prompt) }
            } catch (e: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                try {
                    withTimeout(20_000L) { fallbackModel.generateContent(prompt) }
                } catch (fallbackTimeout: TimeoutCancellationException) {
                    currentCoroutineContext().ensureActive()
                    Log.w("FirebaseAiScriptPlanner", "Translation fallback timed out; using local dubbing")
                    return@runCatching null
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (isTransient(e)) {
                    try {
                        withTimeout(20_000L) { fallbackModel.generateContent(prompt) }
                    } catch (fallbackTimeout: TimeoutCancellationException) {
                        currentCoroutineContext().ensureActive()
                        Log.w("FirebaseAiScriptPlanner", "Translation fallback timed out after transient error")
                        return@runCatching null
                    }
                } else {
                    throw e
                }
            }
            val raw = response.text?.trim().orEmpty()
            if (raw.isBlank()) null else JSONObject(raw)
        }.onFailure { err ->
            if (err is CancellationException && err !is TimeoutCancellationException) throw err
            Log.w("FirebaseAiScriptPlanner", "Falling back to local dubbing translation: ${err.message}")
        }.getOrNull()
    }

    private fun isTransient(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("400" in msg || "401" in msg || "403" in msg || "app check" in msg) return false
            return "429" in msg || "503" in msg || "504" in msg || "unavailable" in msg || "quota" in msg
        }
        return false
    }
}

/**
 * Analyzes authorized sources, designs original Mode A / B / C scripts & storyboards,
 * builds Instagram/YouTube/Telegram adaptations, handles conversational revision, and
 * prepares 9:16 Reels/Story & 16:9 VideoCompositionRequest payloads for real MP4 export.
 */
class ContentAnalysisRemixAndDirector(
    context: Context? = null,
) {
    private val firebasePlanner = FirebaseAiScriptPlanner(context)

    fun analyzeSources(assets: List<LicensedMediaAssetRecord>): List<SourceAnalysisSummary> =
        assets.map { asset ->
            val duration = (asset.durationMs ?: 12_000L).coerceAtLeast(3_000L)
            val clipEnd = (duration / 2L).coerceAtLeast(2_500L).coerceAtMost(duration)
            SourceAnalysisSummary(
                assetId = asset.assetId,
                extractedFacts = listOf(
                    "عنوان منبع: ${asset.title}",
                    "نوع مجوز: ${asset.licenseType.displayNameFa}",
                    if (asset.attributionRequired) "الزام ذکر منبع فعال است" else "بدون الزام ذکر منبع اجباری",
                ),
                detectedTopics = asset.title.split(" ", "-", "_").filter { it.length >= 3 }.take(4),
                narrativeHooks = listOf(
                    "نکته کلیدی ${asset.title} که باید بدانید:",
                    "بررسی تخصصی از ${asset.originalSourceName}",
                ),
                candidateClipWindowsMs = listOf(0L..clipEnd),
                attributionCredit = asset.attributionText,
                summaryFa = "${asset.title} (${asset.mediaKind.name}) — ${asset.verificationStatus.displayNameFa}",
            )
        }

    suspend fun createScriptAndStoryboard(
        command: VoiceTextContentCommand,
        authorizedAssets: List<LicensedMediaAssetRecord>,
        attributionManifest: AttributionManifest?,
    ): Pair<OriginalScriptAndStoryboard, String> {
        val analyses = analyzeSources(authorizedAssets)
        val sourceFacts = analyses.flatMap { it.extractedFacts }.take(6)

        val geminiJson = firebasePlanner.tryPlanScriptJson(
            topic = command.topic,
            deliverableType = command.deliverableType,
            targetPlatform = command.targetPlatform,
            targetDurationSeconds = command.targetDurationSeconds,
            sourceFacts = sourceFacts,
        )

        val sceneCount = when (command.deliverableType) {
            ContentDeliverableType.STORY -> 3
            ContentDeliverableType.REEL, ContentDeliverableType.YOUTUBE_SHORT -> 4
            ContentDeliverableType.SALES_REEL_60S -> 5
            ContentDeliverableType.YOUTUBE_LONG -> 5
            ContentDeliverableType.TELEGRAM_POST -> 3
            ContentDeliverableType.SOCIAL_EDUCATIONAL_CAROUSEL -> 5
            ContentDeliverableType.AD_CAMPAIGN_SPOT -> 4
        }
        val perSceneMs = ((command.targetDurationSeconds * 1_000L) / sceneCount)
            .coerceIn(
                com.example.afrina.core.video.VideoExportLimits.MIN_IMAGE_DURATION_MS,
                com.example.afrina.core.video.VideoExportLimits.MAX_IMAGE_DURATION_MS,
            )

        val tonePlan = ToneScriptGenerator.generate(
            projectTitle = command.topic,
            slideCount = sceneCount,
            toneDial = command.toneDial,
            isFa = true,
            perSlideDurationMs = perSceneMs,
            bpm = 120,
            beatSyncEnabled = false,
        )

        val salesFallbackNarrations = if (command.deliverableType == ContentDeliverableType.SALES_REEL_60S) {
            val offerText = command.salesOfferHighlight?.takeIf { it.isNotBlank() }
                ?: "شرایط ویژه فروش و تضمین اصالت و کیفیت برای سفارش امروز"
            val ctaLine = command.salesCtaText?.takeIf { it.isNotBlank() }
                ?: "همین الان عدد ۱ را دایرکت بفرست یا از لینک بیو سفارش بده!"
            listOf(
                "هنوز برای ${command.topic} دنبال یک انتخاب مطمئن و به‌صرفه هستی؟ این ۶۰ ثانیه دقیقاً برای توست!",
                "با ${command.topic} دقیقاً همون کیفیتی رو می‌گیری که هم در زمانت صرفه‌جویی می‌کنه و هم نتیجه ملموس می‌ده.",
                "کیفیت ساخت بالا، تجربه رضایت مشتریان قبلی و پشتیبانی پاسخ‌گو؛ همه‌چیز برای یک خرید مطمئن آماده است.",
                "$offerText — این فرصت محدود برای سفارش‌های امروز فعاله!",
                ctaLine,
            )
        } else {
            tonePlan.slideCaptions
        }

        val origin: String
        val finalTitle: String
        val hookOrConcept: String
        val centralMessage: String
        val callToAction: String
        val narrations: List<String>
        val customCaption: String?
        val customHashtags: List<String>

        if (geminiJson != null) {
            origin = "FIREBASE_AI_GEMINI"
            finalTitle = geminiJson.optString("title").ifBlank { command.topic }
            hookOrConcept = geminiJson.optString("hookFa").ifBlank { tonePlan.globalCaption }
            centralMessage = geminiJson.optString("centralMessageFa").ifBlank { "روایت اصیل ${command.topic}" }
            callToAction = geminiJson.optString("ctaFa").ifBlank {
                command.salesCtaText?.takeIf { it.isNotBlank() } ?: "ذخیره و ارسال برای دوستان!"
            }
            customCaption = geminiJson.optString("captionFa").takeIf { it.isNotBlank() }
            val jsonArr = geminiJson.optJSONArray("sceneNarrations")
            val parsedLines = mutableListOf<String>()
            if (jsonArr != null) {
                for (i in 0 until jsonArr.length()) {
                    jsonArr.optString(i).takeIf { it.isNotBlank() }?.let { parsedLines += it }
                }
            }
            narrations = if (parsedLines.isEmpty()) {
                salesFallbackNarrations
            } else if (command.deliverableType == ContentDeliverableType.SALES_REEL_60S && parsedLines.size < sceneCount) {
                (parsedLines + salesFallbackNarrations.drop(parsedLines.size)).take(sceneCount)
            } else {
                parsedLines.take(sceneCount)
            }
            val hashArr = geminiJson.optJSONArray("hashtags")
            val parsedHashes = mutableListOf<String>()
            if (hashArr != null) {
                for (i in 0 until hashArr.length()) {
                    hashArr.optString(i).takeIf { it.isNotBlank() }?.let { parsedHashes += it.removePrefix("#") }
                }
            }
            customHashtags = parsedHashes
        } else {
            origin = "LOCAL_STRUCTURED_TEMPLATE"
            finalTitle = "${command.deliverableType.formatLabel}: ${command.topic}"
            hookOrConcept = when (command.deliverableType) {
                ContentDeliverableType.STORY -> "استوری سریع ۱۵ ثانیه‌ای: ${command.topic}"
                ContentDeliverableType.REEL -> "قلاب ۳ ثانیه اول ریلز: ${tonePlan.globalCaption}"
                ContentDeliverableType.SALES_REEL_60S -> "قیف فروش ۶۰ ثانیه‌ای (۵ صحنه): ${command.topic}"
                ContentDeliverableType.YOUTUBE_SHORT -> "شورتس ۹:۱۶ با ریتم تند: ${command.topic}"
                ContentDeliverableType.YOUTUBE_LONG -> "تحلیل جامع یوتیوب: ${command.topic}"
                ContentDeliverableType.TELEGRAM_POST -> "پست خلاصه و کاربردی تلگرام: ${command.topic}"
                ContentDeliverableType.SOCIAL_EDUCATIONAL_CAROUSEL -> "اسلایدهای آموزشی (۴:۵): ${command.topic}"
                ContentDeliverableType.AD_CAMPAIGN_SPOT -> "اسپات کمپین تبلیغاتی (۹:۱۶): ${command.topic}"
            }
            centralMessage = if (command.deliverableType == ContentDeliverableType.SALES_REEL_60S) {
                "ریلز فروش ۶۰ ثانیه‌ای ۵ مرحله‌ای برای ${command.topic} (${command.targetPlatform.displayNameFa})"
            } else {
                "ارائه محتوای اصیل درباره ${command.topic} برای ${command.targetPlatform.displayNameFa}"
            }
            callToAction = if (command.deliverableType == ContentDeliverableType.SALES_REEL_60S) {
                command.salesCtaText?.takeIf { it.isNotBlank() }
                    ?: "همین الان عدد ۱ را دایرکت بفرست یا از لینک بیو سفارش خودت را ثبت کن!"
            } else {
                when (command.targetPlatform) {
                    SocialPlatform.INSTAGRAM -> "این ریلز را ذخیره کن و نظرت را بنویس!"
                    SocialPlatform.YOUTUBE -> "کانال را سابسکرایب کن و ویدئوی بعدی را ببین."
                    SocialPlatform.TELEGRAM -> "با کانال به اشتراک بگذارید و نظر بدهید."
                }
            }
            narrations = salesFallbackNarrations
            customCaption = null
            customHashtags = if (command.deliverableType == ContentDeliverableType.SALES_REEL_60S) {
                listOf("فروش_اینستاگرام", "ریلز_۶۰_ثانیه", "پیشنهاد_ویژه", "خرید_آنلاین", "آفرینا")
            } else {
                listOf("آفرینا", command.deliverableType.name.lowercase(), "تولید_محتوا")
            }
        }

        val salesStageTitles = listOf(
            "۱. قلاب توجه و نیاز مخاطب (۰–۱۲ ثانیه)",
            "۲. معرفی محصول و راه‌حل (۱۲–۲۴ ثانیه)",
            "۳. مزیت رقابتی و اعتماد (۲۴–۳۶ ثانیه)",
            "۴. پیشنهاد ویژه و تضمین (۳۶–۴۸ ثانیه)",
            "۵. فراخوان فروش فوری CTA (۴۸–۶۰ ثانیه)",
        )
        val salesVisualDirections = listOf(
            "کلوزآپ پرانرژی محصول + تیتر درشت قلاب",
            "نمایش کاربرد واقعی محصول در کادر عمودی ۹:۱۶",
            "نمای جزئیات کیفیت، بسته‌بندی و رضایت مشتری",
            "کارت پیشنهاد ویژه، قیمت/تخفیف و نشان تضمین",
            "تیتر CTA پررنگ + فلش راهنمای دایرکت و سفارش",
        )

        val scenes = narrations.mapIndexed { idx, line ->
            val sourceAsset = authorizedAssets.getOrNull(idx % authorizedAssets.size.coerceAtLeast(1))
                .takeIf { command.productionMode != ProductionMode.PURE_AI_GENERATION }
            val needsAi = command.productionMode == ProductionMode.PURE_AI_GENERATION ||
                (command.productionMode == ProductionMode.HYBRID_PRODUCTION && (sourceAsset == null || idx % 2 == 1))
            val sceneTitle = if (command.deliverableType == ContentDeliverableType.SALES_REEL_60S) {
                salesStageTitles.getOrElse(idx) { "صحنه فروش ${idx + 1}" }
            } else if (idx == 0) {
                "قلاب آغازین (Hook)"
            } else if (idx == narrations.lastIndex) {
                "جمع‌بندی و CTA"
            } else {
                "صحنه ${idx + 1}"
            }
            val visualDir = if (command.deliverableType == ContentDeliverableType.SALES_REEL_60S) {
                salesVisualDirections.getOrElse(idx) { "نمایی تبلیغاتی از ${command.topic}" }
            } else {
                tonePlan.bRollTags.getOrElse(idx) { "نمایی پویا از ${command.topic}" }
            }
            SceneSegmentSpec(
                sceneIndex = idx + 1,
                sceneTitle = sceneTitle,
                narrationLineFa = line,
                visualDirection = visualDir,
                soundDirection = if (idx == 0) "ضرب‌آهنگ آغازین پرانرژی (-14 LUFS)" else "موسیقی پس‌زمینه ملایم زیر نریشن",
                durationMs = perSceneMs,
                sourceAssetId = sourceAsset?.assetId,
                sourceClipStartMs = 0L,
                sourceClipEndMs = perSceneMs,
                requiresAiGeneration = needsAi,
            )
        }

        val creditsLine = attributionManifest?.formattedCreditsBlock
            ?.takeIf { attributionManifest.entries.any { e -> e.requiredAttributionLine != null } }

        val fullCaptionFa = buildString {
            append(customCaption ?: hookOrConcept)
            append("\n")
            append(callToAction)
            if (!creditsLine.isNullOrBlank()) {
                append("\n\n")
                append(creditsLine)
            }
        }

        // Strictly Instagram, YouTube, Telegram adaptations ONLY
        val adaptations = mapOf(
            SocialPlatform.INSTAGRAM to PlatformAdaptationSpec(
                platform = SocialPlatform.INSTAGRAM,
                formatLabel = if (command.deliverableType == ContentDeliverableType.STORY) "Instagram Story (9:16)" else "Instagram Reels (9:16)",
                recommendedOrientation = com.example.afrina.core.video.VideoOrientation.PORTRAIT_720P,
                maxDurationSeconds = if (command.deliverableType == ContentDeliverableType.STORY) 15 else 60,
                title = finalTitle,
                captionOrDescription = fullCaptionFa,
                hashtags = customHashtags.ifEmpty { listOf("ریلز", "آفرینا", "اینستاگرام") },
                includesRequiredCredits = !creditsLine.isNullOrBlank(),
            ),
            SocialPlatform.YOUTUBE to PlatformAdaptationSpec(
                platform = SocialPlatform.YOUTUBE,
                formatLabel = if (command.deliverableType == ContentDeliverableType.YOUTUBE_LONG) "YouTube Long-Form (16:9)" else "YouTube Shorts (9:16)",
                recommendedOrientation = command.deliverableType.orientation,
                maxDurationSeconds = if (command.deliverableType == ContentDeliverableType.YOUTUBE_LONG) 600 else 60,
                title = finalTitle.take(95),
                captionOrDescription = fullCaptionFa,
                hashtags = customHashtags.ifEmpty { listOf("YouTubeShorts", "AFRINA") },
                includesRequiredCredits = !creditsLine.isNullOrBlank(),
            ),
            SocialPlatform.TELEGRAM to PlatformAdaptationSpec(
                platform = SocialPlatform.TELEGRAM,
                formatLabel = "Telegram Channel Post & Video",
                recommendedOrientation = command.deliverableType.orientation,
                maxDurationSeconds = 180,
                title = finalTitle,
                captionOrDescription = "$fullCaptionFa\n\nخلاصه صحنه‌ها:\n" + scenes.joinToString("\n") { "• ${it.narrationLineFa}" },
                hashtags = customHashtags.ifEmpty { listOf("تلگرام", "آفرینا") },
                includesRequiredCredits = !creditsLine.isNullOrBlank(),
            ),
        )

        val storyboard = OriginalScriptAndStoryboard(
            originalTitle = finalTitle,
            contentConcept = hookOrConcept,
            centralMessage = centralMessage,
            targetAudience = "مخاطبان فارسی‌زبان در ${command.targetPlatform.displayNameFa}",
            fullScriptFa = scenes.joinToString("\n") { "${it.sceneTitle}: ${it.narrationLineFa}" },
            narrationFa = scenes.joinToString(" ") { it.narrationLineFa },
            musicAndSoundDirection = "پیشنهاد صداگذاری نرم با فید ورودی ۳۰۰ms و بالانس نریشن (۰.۹) بر موسیقی (۰.۲۸)",
            callToActionFa = callToAction,
            scenes = scenes,
            platformAdaptations = adaptations,
            revisionCount = 0,
        )
        return storyboard to origin
    }

    suspend fun translateAndDubEnglishTranscript(
        englishSourceTranscript: String,
        deliverableType: ContentDeliverableType,
        targetPlatform: SocialPlatform,
        authorizedAssets: List<LicensedMediaAssetRecord>,
        attributionManifest: AttributionManifest?,
    ): Pair<OriginalScriptAndStoryboard, String> {
        val cleanSource = englishSourceTranscript.trim().ifBlank { "Educational copyright-free creative remix" }
        val targetSeconds = deliverableType.defaultDurationSeconds
        val geminiJson = firebasePlanner.tryTranslateAndDubScriptJson(
            sourceEnglishTranscript = cleanSource,
            deliverableType = deliverableType,
            targetPlatform = targetPlatform,
            targetDurationSeconds = targetSeconds,
        )

        val fallbackSentences = cleanSource
            .split(Regex("[.!?\\n]+"))
            .map { it.trim() }
            .filter { it.length >= 4 }
            .take(5)
            .ifEmpty { listOf(cleanSource.take(120)) }

        val origin: String
        val title: String
        val concept: String
        val cta: String
        val scenesFa: List<String>
        val hashtags: List<String>

        if (geminiJson != null) {
            origin = "FIREBASE_AI_TRANSLATION_DUB"
            title = geminiJson.optString("title").ifBlank { "ریمیکس و دوبله فارسی: ${cleanSource.take(42)}" }
            concept = geminiJson.optString("hookFa").ifBlank { "برگردان و بازآفرینی فارسی با حفظ مجوز CC" }
            cta = geminiJson.optString("ctaFa").ifBlank { "برای نسخه‌های بیشتر کانال را دنبال کنید!" }
            val jsonArr = geminiJson.optJSONArray("sceneNarrations")
            val parsed = mutableListOf<String>()
            if (jsonArr != null) {
                for (i in 0 until jsonArr.length()) {
                    jsonArr.optString(i).takeIf { it.isNotBlank() }?.let { parsed += it }
                }
            }
            scenesFa = parsed.ifEmpty { fallbackSentences.mapIndexed { idx, s -> "بخش ${idx + 1}: $s" } }
            val hashArr = geminiJson.optJSONArray("hashtags")
            val parsedHashes = mutableListOf<String>()
            if (hashArr != null) {
                for (i in 0 until hashArr.length()) {
                    hashArr.optString(i).takeIf { it.isNotBlank() }?.let { parsedHashes += it.removePrefix("#") }
                }
            }
            hashtags = parsedHashes.ifEmpty { listOf("ترجمه_فارسی", "ویدیو_بدون_کپی_رایت", "آفرینا") }
        } else {
            origin = "LOCAL_STRUCTURED_LOCALIZATION"
            title = "ریمیکس فارسی محتوای مجاز: ${fallbackSentences.first().take(40)}"
            concept = "ترجمه و اقتباس ساختاریافته (برای ترجمه هوشمند کامل، Firebase AI را متصل کنید)"
            cta = "محتوای بازآفرینی‌شده با رعایت کامل منبع اصلی • ذخیره و ارسال"
            scenesFa = fallbackSentences.mapIndexed { idx, line ->
                "بخش ${idx + 1} (زیرنویس و گویندگی فارسی): $line"
            }
            hashtags = listOf("زیرنویس_فارسی", "محتوای_مجاز", "ریمیکس_آفرینا")
        }

        val perSceneMs = ((targetSeconds * 1_000L) / scenesFa.size.coerceAtLeast(1))
            .coerceIn(
                com.example.afrina.core.video.VideoExportLimits.MIN_IMAGE_DURATION_MS,
                com.example.afrina.core.video.VideoExportLimits.MAX_IMAGE_DURATION_MS,
            )

        val sceneSpecs = scenesFa.mapIndexed { idx, lineFa ->
            val asset = authorizedAssets.getOrNull(idx % authorizedAssets.size.coerceAtLeast(1))
            SceneSegmentSpec(
                sceneIndex = idx + 1,
                sceneTitle = if (idx == 0) "مقدمه و قلاب فارسی" else "سکانس ترجمه‌شده ${idx + 1}",
                narrationLineFa = lineFa,
                visualDirection = "کلیپ یا اسلاید ریمیکس ${idx + 1} + زیرنویس RTL",
                soundDirection = "نریشن فارسی (۰.۹۵) + موسیقی مجاز بدون کپی‌رایت (۰.۲۵)",
                durationMs = perSceneMs,
                sourceAssetId = asset?.assetId,
                sourceClipStartMs = 0L,
                sourceClipEndMs = perSceneMs,
                requiresAiGeneration = asset == null,
            )
        }

        val creditsLine = attributionManifest?.formattedCreditsBlock
            ?.takeIf { attributionManifest.entries.any { e -> e.requiredAttributionLine != null } }
        val captionBody = buildString {
            append(concept)
            append("\n")
            append(cta)
            if (!creditsLine.isNullOrBlank()) {
                append("\n\n")
                append(creditsLine)
            }
        }
        val adaptations = mapOf(
            targetPlatform to PlatformAdaptationSpec(
                platform = targetPlatform,
                formatLabel = "${deliverableType.formatLabel} • Persian Dub & Subtitles",
                recommendedOrientation = deliverableType.orientation,
                maxDurationSeconds = targetSeconds,
                title = title.take(95),
                captionOrDescription = captionBody,
                hashtags = hashtags,
                includesRequiredCredits = !creditsLine.isNullOrBlank(),
            ),
        )

        val storyboard = OriginalScriptAndStoryboard(
            originalTitle = title,
            contentConcept = concept,
            centralMessage = scenesFa.joinToString(" • "),
            targetAudience = "مخاطبان فارسی‌زبان (${targetPlatform.displayNameFa})",
            fullScriptFa = sceneSpecs.joinToString("\n") { "${it.sceneTitle}: ${it.narrationLineFa}" },
            narrationFa = sceneSpecs.joinToString(" ") { it.narrationLineFa },
            musicAndSoundDirection = "میکس صدای گوینده فارسی و موسیقی بدون کپی‌رایت با فید نرم",
            callToActionFa = cta,
            scenes = sceneSpecs,
            platformAdaptations = adaptations,
            revisionCount = 0,
        )
        return storyboard to origin
    }

    fun reviseScript(
        existing: OriginalScriptAndStoryboard,
        revisionInstruction: String,
    ): OriginalScriptAndStoryboard {
        val lower = revisionInstruction.lowercase()
        val updatedScenes = existing.scenes.mapIndexed { idx, scene ->
            val revisedLine = when {
                "کوتاه" in lower || "خلاصه" in lower || "shorter" in lower ->
                    scene.narrationLineFa.take(54)
                "انرژی" in lower || "جذاب" in lower || "قلاب" in lower || "energy" in lower ->
                    if (idx == 0) "همین الان ببینید: ${scene.narrationLineFa}" else scene.narrationLineFa
                else ->
                    if (idx == 0) "${scene.narrationLineFa} (${revisionInstruction.trim().take(48)})" else scene.narrationLineFa
            }
            scene.copy(
                narrationLineFa = revisedLine,
                durationMs = if ("کوتاه" in lower || "shorter" in lower) {
                    (scene.durationMs * 0.75).toLong().coerceAtLeast(2_000L)
                } else {
                    scene.durationMs
                },
            )
        }
        return existing.copy(
            scenes = updatedScenes,
            fullScriptFa = updatedScenes.joinToString("\n") { "${it.sceneTitle}: ${it.narrationLineFa}" },
            narrationFa = updatedScenes.joinToString(" ") { it.narrationLineFa },
            revisionCount = existing.revisionCount + 1,
        )
    }

    fun buildAudioMixSummary(
        assets: List<LicensedMediaAssetRecord>,
    ): AudioMixSummary {
        val audioAsset = assets.firstOrNull { it.mediaKind == AssetMediaKind.AUDIO }
        return AudioMixSummary(
            narrationIncluded = false,
            backgroundMusicAssetId = audioAsset?.assetId,
            backgroundMusicVolume = if (audioAsset != null) 0.30f else 0.0f,
            narrationVolume = 0.90f,
            fadeInMs = 350L,
            fadeOutMs = 500L,
            masteringStatusNoteFa = if (audioAsset != null) {
                "فایل موسیقی مجاز (${audioAsset.title}) آماده ترکیب با ولوم 30% و فید 350/500ms است."
            } else {
                "خروجی ویدیو بدون فایل موسیقی جداگانه یا با فایل صوتی انتخاب‌شده کاربر رندر می‌شود."
            },
            masteringStatusNoteEn = if (audioAsset != null) {
                "Licensed audio asset '${audioAsset.title}' prepared for AAC muxing."
            } else {
                "No external audio track attached; video renders cleanly with Persian subtitles."
            },
            preservedAudioRightsNote = audioAsset?.licenseEvidence ?: "Original AFRINA narration text / silent video until user selects audio.",
        )
    }

    fun buildVideoCompositionRequest(
        job: ContentFactoryJob,
        imageUriStrings: List<String>,
        audioTrack: com.example.afrina.core.video.AudioTrackSpec? = null,
    ): VideoCompositionRequest? {
        if (imageUriStrings.isEmpty()) return null
        val script = job.scriptPlan ?: return null
        val scenes = script.scenes.ifEmpty { return null }
        val effectiveDurationPerSlide = scenes.firstOrNull()?.durationMs?.coerceIn(
            com.example.afrina.core.video.VideoExportLimits.MIN_IMAGE_DURATION_MS,
            com.example.afrina.core.video.VideoExportLimits.MAX_IMAGE_DURATION_MS,
        ) ?: 3_000L

        val videoItems = scenes.mapIndexed { idx, scene ->
            val uri = imageUriStrings[idx % imageUriStrings.size]
            VideoImageItem(
                uriString = uri,
                caption = scene.narrationLineFa,
                overlayTag = scene.visualDirection,
            )
        }

        var cursorMs = 0L
        val timedCues = scenes.mapIndexed { idx, scene ->
            val dur = effectiveDurationPerSlide
            val cue = TimedSubtitleCue(
                id = "fac-cue-${idx + 1}-${UUID.randomUUID().toString().take(4)}",
                text = scene.narrationLineFa,
                startTimeMs = cursorMs,
                endTimeMs = (cursorMs + dur - 100L).coerceAtLeast(cursorMs + 500L),
            )
            cursorMs += dur
            cue
        }

        return VideoCompositionRequest(
            jobId = "vid-${job.jobId}",
            title = job.title.take(60),
            images = videoItems,
            orientation = job.deliverableType.orientation,
            perImageDurationMs = effectiveDurationPerSlide,
            fps = 24,
            transitionType = VideoTransitionType.CROSS_FADE,
            transitionDurationMs = 400L,
            kenBurnsEnabled = true,
            audioTrack = audioTrack,
            globalCaption = script.contentConcept.take(120),
            subtitleStyle = SubtitleStyle(
                position = SubtitlePosition.BOTTOM,
                alignment = SubtitleTextAlignment.AUTO_BIDI,
                kineticCaptionsEnabled = job.deliverableType == ContentDeliverableType.REEL ||
                    job.deliverableType == ContentDeliverableType.SALES_REEL_60S ||
                    job.deliverableType == ContentDeliverableType.STORY,
            ),
            subtitleCues = timedCues,
        )
    }
}
