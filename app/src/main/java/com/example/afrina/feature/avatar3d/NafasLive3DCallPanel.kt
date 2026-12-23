package com.example.afrina.feature.avatar3d

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VideoCall
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.afrina.core.domain.PersonaArchitectureRepository
import com.example.afrina.core.model.AfrinaPersona
import com.example.afrina.core.model.AiRouteOutcome
import com.example.afrina.core.model.DataClassification
import com.example.afrina.core.model.TaskComplexity
import com.example.afrina.core.persona.GenderPresentation
import com.example.afrina.core.voice.AndroidSpeechToTextEngine
import com.example.afrina.core.voice.AndroidTextToSpeechOutputPort
import com.example.afrina.core.voice.PersonaVoiceProfile
import com.example.afrina.core.voice.ProcessingOffloadTarget
import com.example.afrina.core.voice.SpeechSynthesisRequest
import com.example.afrina.core.voice.VoicePresentationStyle
import com.example.afrina.core.voice.VoiceStyleTuning
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Interactive Live 3D Call & Real-Time Lip-Sync panel for Madam Nafas.
 * - Uses real Android TTS ([AndroidTextToSpeechOutputPort]) synced to 3D mouth/jaw/blink animation.
 * - Routes conversation through [PersonaArchitectureRepository.interactWithPersona] (real Firebase AI Logic first).
 * - Displays an unmistakable RED badge whenever a response came from a simulated/offline fallback.
 */
@Composable
fun NafasLive3DCallPanel(
    isFa: Boolean,
    selectedPersona: AfrinaPersona,
    personaRepository: PersonaArchitectureRepository?,
    speechToTextEngine: AndroidSpeechToTextEngine?,
    textToSpeechOutputPort: AndroidTextToSpeechOutputPort?,
    onSpeakingStateChange: (Boolean, Float) -> Unit,
    onReadMouthOpenness: () -> Float,
    onCloseCall: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var inputText by remember { mutableStateOf("") }
    var isThinking by remember { mutableStateOf(false) }
    var isListening by remember { mutableStateOf(false) }
    var isSpeakingLocal by remember { mutableStateOf(false) }
    var mouthLevel by remember { mutableFloatStateOf(0f) }
    var lastReplyText by remember {
        mutableStateOf(
            if (isFa) {
                "سلام! من نفس هستم. آماده گفتگوی صوتی و لب‌زنی زنده سه‌بعدی در خدمت شما."
            } else {
                "Hello! I am Nafas, ready for live 3D voice and lip-sync conversation."
            }
        )
    }
    var lastProviderId by remember { mutableStateOf<String?>(null) }
    var lastWasSimulated by remember { mutableStateOf(false) }
    var lastFallbackReason by remember { mutableStateOf<String?>(null) }
    var activeSttSessionId by remember { mutableStateOf<String?>(null) }
    var errorNotice by remember { mutableStateOf<String?>(null) }

    val hasMicPermission = remember(context) {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMicPermission.value = granted
        if (!granted) {
            errorNotice = if (isFa) {
                "مجوز میکروفون رد شد؛ می‌توانید پیام متنی بنویسید."
            } else {
                "Microphone permission denied; you can type your message instead."
            }
        }
    }

    // Keep live speaking indicator and 3D mouth openness meter synced smoothly
    LaunchedEffect(isSpeakingLocal) {
        while (isSpeakingLocal) {
            mouthLevel = onReadMouthOpenness()
            delay(55L)
        }
        mouthLevel = 0f
    }

    DisposableEffect(Unit) {
        onDispose {
            onSpeakingStateChange(false, 0f)
            scope.launch {
                textToSpeechOutputPort?.interruptPlayback()
                activeSttSessionId?.let { speechToTextEngine?.cancelStream(it) }
            }
        }
    }

    fun speakWithLipSync(textFa: String, textEn: String) {
        scope.launch {
            isSpeakingLocal = true
            onSpeakingStateChange(true, 0.85f)
            val tts = textToSpeechOutputPort
            if (tts != null && tts.isSynthesisEngineConfigured) {
                val tuning = VoiceStyleTuning(
                    style = VoicePresentationStyle.NATURAL_CONVERSATIONAL,
                    pitchShift = if (selectedPersona == AfrinaPersona.RADIN) -0.10 else 0.08,
                    speakingRate = 1.0,
                )
                val profile = PersonaVoiceProfile(
                    profileId = "live-3d-${selectedPersona.name.lowercase()}",
                    tenantKey = "master",
                    persona = selectedPersona,
                    voiceName = "nafas-live",
                    genderPresentation = if (selectedPersona == AfrinaPersona.RADIN) GenderPresentation.MALE else GenderPresentation.FEMALE,
                    activeLocaleTag = if (isFa) "fa-IR" else "en-US",
                    styleTunings = mapOf(VoicePresentationStyle.NATURAL_CONVERSATIONAL to tuning),
                    updatedAtEpochMs = System.currentTimeMillis(),
                )
                tts.synthesizeAndPlay(
                    SpeechSynthesisRequest(
                        turnId = "call-${UUID.randomUUID().toString().take(8)}",
                        tenantKey = "master",
                        persona = selectedPersona,
                        textEn = textEn,
                        textFa = textFa,
                        localeTag = if (isFa) "fa-IR" else "en-US",
                        voiceProfile = profile,
                        activeTuning = tuning,
                        offloadTarget = ProcessingOffloadTarget.CLIENT_LIGHTWEIGHT_MOBILE,
                    )
                )
            } else {
                // Visual lip-sync preview timed smoothly to message length when device TTS isn't initialized yet
                val durationMs = (textFa.length.coerceIn(18, 95) * 65L)
                delay(durationMs)
            }
            onSpeakingStateChange(false, 0f)
            isSpeakingLocal = false
        }
    }

    fun sendPromptToNafas(rawPrompt: String) {
        val clean = rawPrompt.trim()
        if (clean.isEmpty() || isThinking) return
        inputText = ""
        errorNotice = null
        isThinking = true
        scope.launch {
            if (personaRepository == null) {
                lastReplyText = if (isFa) {
                    "پاسخ محلی پیش‌نمایش (موتور AI متصل نیست): پیام «$clean» دریافت شد."
                } else {
                    "Local preview (AI engine not wired): received '$clean'."
                }
                lastWasSimulated = true
                lastProviderId = "local-preview-disconnected"
                lastFallbackReason = if (isFa) "موتور هوشمند متصل نیست" else "AI engine disconnected"
                isThinking = false
                speakWithLipSync(lastReplyText, lastReplyText)
                return@launch
            }

            when (
                val outcome = personaRepository.interactWithPersona(
                    persona = selectedPersona,
                    taskTitle = "Live 3D Call Turn",
                    prompt = clean,
                    complexity = TaskComplexity.SIMPLE,
                    requiresCoding = false,
                    dataClassification = DataClassification.PUBLIC_OR_SYNTHETIC,
                )
            ) {
                is AiRouteOutcome.Success -> {
                    val chosen = if (isFa) outcome.outputFa.ifBlank { outcome.outputEn } else outcome.outputEn.ifBlank { outcome.outputFa }
                    lastReplyText = chosen.take(700)
                    lastProviderId = "${outcome.providerId} (${outcome.modelId})"
                    lastWasSimulated = outcome.isSimulatedExecution
                    lastFallbackReason = outcome.fallbackReason
                    isThinking = false
                    speakWithLipSync(outcome.outputFa.ifBlank { chosen }, outcome.outputEn.ifBlank { chosen })
                }
                is AiRouteOutcome.PausedQuotaOrProviderUnavailable -> {
                    lastReplyText = if (isFa) outcome.messageFa else outcome.messageEn
                    lastWasSimulated = true
                    lastProviderId = "offline-unavailable"
                    lastFallbackReason = if (isFa) "سرویس هوش مصنوعی واقعی در دسترس نبود" else "Real AI unavailable"
                    isThinking = false
                }
                is AiRouteOutcome.PrivacyAuthorizationRequired -> {
                    lastReplyText = if (isFa) outcome.messageFa else outcome.messageEn
                    lastWasSimulated = false
                    isThinking = false
                }
                is AiRouteOutcome.PaidApprovalRequired -> {
                    lastReplyText = if (isFa) outcome.proposal.reasonFa else outcome.proposal.reasonEn
                    lastWasSimulated = true
                    lastProviderId = "paid-approval-gate"
                    isThinking = false
                }
            }
        }
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 4.dp,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag("nafas_live_3d_call_panel"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.VideoCall,
                        contentDescription = null,
                        tint = if (isSpeakingLocal) Color(0xFF2E7D32) else MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.width(6.dp))
                    Column {
                        Text(
                            text = if (isFa) "تماس زنده سه‌بعدی با نفس (لب‌زنی TTS)" else "Live 3D Call (Animated Lip-Sync)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = if (isFa) {
                                "آواتار انیمیشنی سه‌بعدی با حرکت لب، فک و پلک — نه استریم تصویری WebRTC"
                            } else {
                                "Animated 3D avatar with live TTS lip-sync (not cloud WebRTC video)"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                IconButton(
                    onClick = {
                        onSpeakingStateChange(false, 0f)
                        scope.launch { textToSpeechOutputPort?.interruptPlayback() }
                        onCloseCall()
                    },
                    modifier = Modifier.testTag("close_live_3d_call_button"),
                ) {
                    Icon(Icons.Default.CallEnd, contentDescription = "End Call", tint = MaterialTheme.colorScheme.error)
                }
            }

            // Explicit RED warning badge whenever a simulated fallback occurred
            if (lastWasSimulated) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.error)
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .testTag("simulated_fallback_red_badge"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = "Simulated warning",
                        tint = MaterialTheme.colorScheme.onError,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isFa) {
                            "هشدار: این پاسخ شبیه‌سازی‌شده است (آفلاین / سرویس واقعی Firebase AI Logic در دسترس نیست)" +
                                (lastFallbackReason?.let { " — $it" } ?: "")
                        } else {
                            "WARNING: SIMULATED RESPONSE — real Firebase AI Logic unavailable" +
                                (lastFallbackReason?.let { " ($it)" } ?: "")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onError,
                    )
                }
            } else if (lastProviderId != null) {
                Text(
                    text = if (isFa) "متصل به هوش مصنوعی واقعی: $lastProviderId" else "Live Real AI: $lastProviderId",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF2E7D32),
                    fontWeight = FontWeight.SemiBold,
                )
            }

            // Reply bubble + Live lip-sync amplitude meter
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = lastReplyText,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 4,
                    )
                    AnimatedVisibility(visible = isSpeakingLocal || isThinking) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (isThinking) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = if (isFa) "در حال تفکر..." else "Thinking...",
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                }
                            } else {
                                Text(
                                    text = if (isFa) "لب‌زنی فعال (Live Lip-Sync)" else "Lip-Sync Active",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF2E7D32),
                                )
                                LinearProgressIndicator(
                                    progress = { mouthLevel.coerceIn(0.05f, 1f) },
                                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                                )
                            }
                        }
                    }
                }
            }

            errorNotice?.let { err ->
                Text(
                    text = err,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            // Controls: Text input + Send + Mic + Test Lip-Sync
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = {
                        Text(if (isFa) "با نفس صحبت کنید یا بنویسید..." else "Speak or type to Nafas...")
                    },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("live_call_text_input"),
                )
                IconButton(
                    onClick = { sendPromptToNafas(inputText) },
                    enabled = inputText.isNotBlank() && !isThinking,
                    modifier = Modifier.testTag("live_call_send_button"),
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send")
                }
                IconButton(
                    onClick = {
                        if (!hasMicPermission.value) {
                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            return@IconButton
                        }
                        val stt = speechToTextEngine
                        if (stt == null || !stt.isConfigured) {
                            errorNotice = if (isFa) {
                                "تشخیص گفتار دستگاه در دسترس نیست؛ لطفاً پیام را تایپ کنید."
                            } else {
                                "Device SpeechRecognizer unavailable; please type your message."
                            }
                            return@IconButton
                        }
                        scope.launch {
                            if (!isListening) {
                                isListening = true
                                errorNotice = null
                                textToSpeechOutputPort?.interruptPlayback()
                                onSpeakingStateChange(false, 0f)
                                isSpeakingLocal = false
                                val res = stt.beginStream(if (isFa) "fa-IR" else "en-US")
                                res.onSuccess { sid ->
                                    activeSttSessionId = sid
                                }.onFailure { err ->
                                    isListening = false
                                    errorNotice = err.message
                                }
                            } else {
                                isListening = false
                                val sid = activeSttSessionId ?: return@launch
                                activeSttSessionId = null
                                val finalRes = stt.finalizeUtterance(sid)
                                finalRes.onSuccess { finalText ->
                                    sendPromptToNafas(finalText.text)
                                }.onFailure { err ->
                                    errorNotice = err.message
                                }
                            }
                        }
                    },
                    modifier = Modifier.testTag("live_call_mic_button"),
                ) {
                    Icon(
                        imageVector = if (isListening) Icons.Default.Stop else Icons.Default.Mic,
                        contentDescription = if (isListening) "Stop listening" else "Speak",
                        tint = if (isListening) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        val sampleFa = "سلام عزیز! من خانم نفس هستم. الان در حال اجرای لب‌زنی زنده سه‌بعدی هستم و می‌توانم همزمان پوستر و ویدیوی تبلیغاتی شما را آماده کنم."
                        val sampleEn = "Hello! I am Madam Nafas running live 3D lip-sync right now, ready to help you create posters and promotional videos."
                        lastReplyText = if (isFa) sampleFa else sampleEn
                        lastWasSimulated = false
                        speakWithLipSync(sampleFa, sampleEn)
                    },
                    modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("test_3d_lipsync_button"),
                ) {
                    Icon(Icons.Default.RecordVoiceOver, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(if (isFa) "تست لب‌زنی" else "Test Lip-Sync", maxLines = 1)
                }
                if (isSpeakingLocal) {
                    Button(
                        onClick = {
                            onSpeakingStateChange(false, 0f)
                            isSpeakingLocal = false
                            scope.launch { textToSpeechOutputPort?.interruptPlayback() }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("stop_3d_speech_button"),
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text(if (isFa) "توقف" else "Stop", maxLines = 1)
                    }
                }
            }
        }
    }
}
