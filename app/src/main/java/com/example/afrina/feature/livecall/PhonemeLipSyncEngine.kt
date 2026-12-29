package com.example.afrina.feature.livecall

import kotlin.math.PI
import kotlin.math.sin

/**
 * Standard facial visemes for real-time offline Persian & English lip-sync.
 */
enum class VisemeType(
    val code: String,
    val jawOpen: Float,
    val lipWidth: Float,
    val lipRound: Float,
    val teethVisible: Float,
) {
    REST("—", jawOpen = 0.04f, lipWidth = 0.50f, lipRound = 0.0f, teethVisible = 0.0f),
    AA("AA", jawOpen = 0.86f, lipWidth = 0.56f, lipRound = 0.12f, teethVisible = 0.45f),
    EE("EE", jawOpen = 0.42f, lipWidth = 0.86f, lipRound = 0.0f, teethVisible = 0.65f),
    OO("OO", jawOpen = 0.48f, lipWidth = 0.30f, lipRound = 0.95f, teethVisible = 0.12f),
    MM("MBP", jawOpen = 0.0f, lipWidth = 0.46f, lipRound = 0.08f, teethVisible = 0.0f),
    FF("FV", jawOpen = 0.18f, lipWidth = 0.58f, lipRound = 0.05f, teethVisible = 0.55f),
    SS("TDS", jawOpen = 0.26f, lipWidth = 0.68f, lipRound = 0.0f, teethVisible = 0.50f),
    KH("KG", jawOpen = 0.52f, lipWidth = 0.48f, lipRound = 0.22f, teethVisible = 0.25f),
    SMILE("SM", jawOpen = 0.22f, lipWidth = 0.92f, lipRound = 0.0f, teethVisible = 0.60f),
}

enum class AvatarEmotion(
    val labelFa: String,
    val eyebrowRaise: Float,
    val smileBias: Float,
    val headTiltDeg: Float,
) {
    WARM("صمیمی", eyebrowRaise = 0.12f, smileBias = 0.45f, headTiltDeg = 2.0f),
    HAPPY("شاد", eyebrowRaise = 0.32f, smileBias = 0.85f, headTiltDeg = 4.0f),
    THOUGHTFUL("متفکر", eyebrowRaise = -0.10f, smileBias = 0.10f, headTiltDeg = -3.5f),
    EXCITED("پرانرژی", eyebrowRaise = 0.48f, smileBias = 0.72f, headTiltDeg = 3.0f),
    CALM("آرام", eyebrowRaise = 0.04f, smileBias = 0.28f, headTiltDeg = 0.5f),
}

data class VisemeCue(
    val viseme: VisemeType,
    val startMs: Long,
    val endMs: Long,
    val energy: Float,
)

data class AvatarPoseFrame(
    val viseme: VisemeType,
    val jawOpen: Float,
    val lipWidth: Float,
    val lipRound: Float,
    val teethVisible: Float,
    val blinkAmount: Float,
    val eyebrowRaise: Float,
    val smileAmount: Float,
    val headNodDeg: Float,
    val headTiltDeg: Float,
    val breathingLift: Float,
    val audioLevel: Float,
    val emotion: AvatarEmotion,
)

/**
 * Pure offline Persian & English phoneme-to-viseme lip-sync & micro-gesture coordinator.
 * Synchronizes mouth opening, lip rounding, teeth reveal, blinking, head nods, and breathing.
 */
object PhonemeLipSyncEngine {

    fun detectEmotion(text: String): AvatarEmotion {
        val t = text.lowercase()
        return when {
            listOf("عالی", "تبریک", "خوشحال", "مبارک", "آفرین", "عشق", "زیبا", "wonderful", "great", "happy", "!").any { it in t } ->
                AvatarEmotion.HAPPY
            listOf("بیاید", "فوری", "شروع", "حماسی", "فوق‌العاده", "آماده", "ready", "awesome", "let's").any { it in t } ->
                AvatarEmotion.EXCITED
            listOf("بررسی", "تحلیل", "سوال", "چطور", "چرا", "راهنما", "؟", "?", "think", "analyze").any { it in t } ->
                AvatarEmotion.THOUGHTFUL
            listOf("آرام", "صبر", "نفس", "استراحت", "calm", "breathe").any { it in t } ->
                AvatarEmotion.CALM
            else -> AvatarEmotion.WARM
        }
    }

    fun buildTimeline(
        text: String,
        speedMultiplier: Float = 1.0f,
    ): List<VisemeCue> {
        val safeSpeed = speedMultiplier.coerceIn(0.6f, 1.8f)
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return emptyList()

        val cues = mutableListOf<VisemeCue>()
        var cursorMs = 0L

        cleaned.forEach { ch ->
            val (viseme, baseMs, energy) = mapCharToViseme(ch)
            val duration = (baseMs / safeSpeed).toLong().coerceAtLeast(38L)
            // Merge adjacent identical visemes slightly for natural coarticulation
            val prev = cues.lastOrNull()
            if (prev != null && prev.viseme == viseme && (prev.endMs - prev.startMs) < 160L) {
                cues[cues.lastIndex] = prev.copy(endMs = prev.endMs + (duration * 0.65f).toLong())
                cursorMs = cues.last().endMs
            } else {
                cues += VisemeCue(
                    viseme = viseme,
                    startMs = cursorMs,
                    endMs = cursorMs + duration,
                    energy = energy,
                )
                cursorMs += duration
            }
        }
        // Final rest settle
        cues += VisemeCue(VisemeType.REST, cursorMs, cursorMs + 180L, 0f)
        return cues
    }

    fun totalDurationMs(timeline: List<VisemeCue>): Long = timeline.lastOrNull()?.endMs ?: 0L

    private fun mapCharToViseme(ch: Char): Triple<VisemeType, Long, Float> = when (ch.lowercaseChar()) {
        // Persian & English open vowels
        'ا', 'آ', 'أ', 'إ', 'a', 'ه', 'ة' -> Triple(VisemeType.AA, 98L, 0.92f)
        // Rounded vowels
        'و', 'ؤ', 'o', 'u', 'w' -> Triple(VisemeType.OO, 96L, 0.80f)
        // Wide front vowels
        'ی', 'ي', 'ئ', 'e', 'i', 'y' -> Triple(VisemeType.EE, 90L, 0.78f)
        // Bilabial closures (M, B, P)
        'م', 'ب', 'پ', 'm', 'b', 'p' -> Triple(VisemeType.MM, 78L, 0.35f)
        // Labiodentals (F, V)
        'ف', 'f', 'v' -> Triple(VisemeType.FF, 76L, 0.55f)
        // Dentals & sibilants
        'ت', 'د', 'س', 'ش', 'ز', 'ژ', 'ث', 'ص', 'ض', 'ط', 'ظ', 'ذ', 'ن', 'ل', 'ر', 'ج', 'چ',
        't', 'd', 's', 'z', 'n', 'l', 'r', 'j', 'c',
        -> Triple(VisemeType.SS, 72L, 0.62f)
        // Gutturals & velars
        'ک', 'گ', 'ق', 'غ', 'خ', 'ح', 'ع', 'k', 'g', 'q', 'h', 'x' -> Triple(VisemeType.KH, 82L, 0.70f)
        // Punctuation pauses
        '،', ',', ';', '؛' -> Triple(VisemeType.REST, 175L, 0.0f)
        '.', '!', '؟', '?', '…', '\n' -> Triple(VisemeType.REST, 250L, 0.0f)
        ' ' -> Triple(VisemeType.REST, 52L, 0.05f)
        else -> Triple(VisemeType.SS, 68L, 0.50f)
    }

    /**
     * Computes a smooth animated pose frame at [clockMs] given the active [timeline].
     */
    fun samplePose(
        clockMs: Long,
        isSpeaking: Boolean,
        elapsedSpeechMs: Long,
        timeline: List<VisemeCue>,
        emotion: AvatarEmotion,
        isListening: Boolean = false,
    ): AvatarPoseFrame {
        // Natural periodic blink every ~3.6 seconds
        val blinkCycle = clockMs % 3600L
        val blink = when {
            blinkCycle in 0L..85L -> blinkCycle / 85f
            blinkCycle in 86L..170L -> 1f - ((blinkCycle - 86L) / 84f)
            else -> 0f
        }

        // Gentle breathing oscillation
        val breathPhase = (clockMs / 3200.0) * 2.0 * PI
        val breathingLift = ((sin(breathPhase) + 1.0) * 0.5).toFloat()

        val baseHeadTilt = emotion.headTiltDeg + sin((clockMs / 4600.0) * 2.0 * PI).toFloat() * 1.4f

        if (!isSpeaking || timeline.isEmpty()) {
            val restSmile = if (isListening) (emotion.smileBias + 0.14f).coerceAtMost(0.9f) else emotion.smileBias
            val listenNod = if (isListening) sin((clockMs / 1400.0) * 2.0 * PI).toFloat() * 3.0f else 0f
            return AvatarPoseFrame(
                viseme = if (restSmile > 0.55f) VisemeType.SMILE else VisemeType.REST,
                jawOpen = VisemeType.REST.jawOpen,
                lipWidth = (VisemeType.REST.lipWidth + restSmile * 0.28f).coerceAtMost(0.95f),
                lipRound = 0f,
                teethVisible = if (restSmile > 0.6f) 0.28f else 0f,
                blinkAmount = blink.coerceIn(0f, 1f),
                eyebrowRaise = (emotion.eyebrowRaise + if (isListening) 0.14f else 0f).coerceIn(-0.4f, 0.7f),
                smileAmount = restSmile,
                headNodDeg = listenNod,
                headTiltDeg = baseHeadTilt,
                breathingLift = breathingLift,
                audioLevel = if (isListening) 0.22f + breathingLift * 0.12f else 0.04f,
                emotion = emotion,
            )
        }

        val totalMs = totalDurationMs(timeline).coerceAtLeast(1L)
        val localMs = elapsedSpeechMs.coerceIn(0L, totalMs)
        val idx = timeline.indexOfFirst { localMs in it.startMs..it.endMs }.coerceAtLeast(0)
        val cue = timeline[idx]
        val prevCue = if (idx > 0) timeline[idx - 1] else cue

        val cueLen = (cue.endMs - cue.startMs).coerceAtLeast(1L).toFloat()
        val progress = ((localMs - cue.startMs) / cueLen).coerceIn(0f, 1f)
        // Smooth blend across first 35% of the viseme cue
        val blend = (progress / 0.35f).coerceIn(0f, 1f)

        val jaw = lerp(prevCue.viseme.jawOpen, cue.viseme.jawOpen, blend)
        val width = lerp(prevCue.viseme.lipWidth, cue.viseme.lipWidth, blend)
        val round = lerp(prevCue.viseme.lipRound, cue.viseme.lipRound, blend)
        val teeth = lerp(prevCue.viseme.teethVisible, cue.viseme.teethVisible, blend)
        val energy = lerp(prevCue.energy, cue.energy, blend)

        // Subtle head nod coordinated with speech syllable energy
        val headNod = sin((elapsedSpeechMs / 620.0) * 2.0 * PI).toFloat() * (2.6f + energy * 2.8f)
        val browAccent = emotion.eyebrowRaise + energy * 0.20f

        return AvatarPoseFrame(
            viseme = cue.viseme,
            jawOpen = jaw.coerceIn(0f, 1f),
            lipWidth = width.coerceIn(0.25f, 1f),
            lipRound = round.coerceIn(0f, 1f),
            teethVisible = teeth.coerceIn(0f, 1f),
            blinkAmount = blink.coerceIn(0f, 1f),
            eyebrowRaise = browAccent.coerceIn(-0.4f, 0.8f),
            smileAmount = emotion.smileBias,
            headNodDeg = headNod,
            headTiltDeg = baseHeadTilt + sin((elapsedSpeechMs / 1900.0) * 2.0 * PI).toFloat() * 1.6f,
            breathingLift = breathingLift,
            audioLevel = (0.18f + energy * 0.82f).coerceIn(0f, 1f),
            emotion = emotion,
        )
    }

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t
}
