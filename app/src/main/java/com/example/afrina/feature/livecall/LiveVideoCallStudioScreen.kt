package com.example.afrina.feature.livecall

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.ViewInAr
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.afrina.core.designsystem.AfrinaPalette
import com.example.afrina.core.designsystem.StatusPill
import com.example.afrina.core.model.AfrinaPersona
import com.example.afrina.core.persona.GenderPresentation
import com.example.afrina.core.voice.AndroidSpeechToTextEngine
import com.example.afrina.core.voice.AndroidTextToSpeechOutputPort
import com.example.afrina.core.voice.PersonaVoiceProfile
import com.example.afrina.core.voice.ProcessingOffloadTarget
import com.example.afrina.core.voice.SpeechSynthesisRequest
import com.example.afrina.core.voice.VoicePresentationStyle
import com.example.afrina.core.voice.VoiceStyleTuning
import java.util.UUID
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveVideoCallStudioScreen(
    onBack: () -> Unit,
    onOpen3DStage: () -> Unit,
    speechToTextEngine: AndroidSpeechToTextEngine?,
    textToSpeechOutputPort: AndroidTextToSpeechOutputPort?,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedPersona by remember { mutableStateOf(AfrinaPersona.NAFAS) }
    var connectionMode by remember { mutableStateOf(CallConnectionMode.AUTO_ONLINE_FIRST) }
    var backdrop by remember { mutableStateOf(StudioBackdropPreset.WARM_STUDIO) }
    var activeEmotion by remember { mutableStateOf(AvatarEmotion.WARM) }

    var subtitleText by remember {
        mutableStateOf("سلام! من نفس هستم. دکمه «تست لب‌زنی» یا میکروفون را بزنید تا گفتگوی زنده شروع شود.")
    }
    var sourceBadge by remember { mutableStateOf("آماده • آنلاین/آفلاین") }
    var answeredOnline by remember { mutableStateOf(false) }

    var inputText by remember { mutableStateOf("") }
    var isThinking by remember { mutableStateOf(false) }
    var isListening by remember { mutableStateOf(false) }
    var isSpeaking by remember { mutableStateOf(false) }
    var activeSttSessionId by remember { mutableStateOf<String?>(null) }

    var activeTimeline by remember { mutableStateOf<List<VisemeCue>>(emptyList()) }
    var speechStartMs by remember { mutableLongStateOf(0L) }
    var frameClockMs by remember { mutableLongStateOf(0L) }
    var callSeconds by remember { mutableIntStateOf(0) }
    var sampleIndex by remember { mutableIntStateOf(0) }
    var micGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }

    val micLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        micGranted = granted
    }

    // Continuous 60fps animation clock driving blinking, breathing, head nod & phoneme lip-sync
    LaunchedEffect(Unit) {
        val origin = System.currentTimeMillis()
        while (true) {
            frameClockMs = System.currentTimeMillis() - origin
            delay(16L)
        }
    }

    // Live call duration timer
    LaunchedEffect(Unit) {
        while (true) {
            delay(1_000L)
            callSeconds += 1
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            scope.launch {
                textToSpeechOutputPort?.interruptPlayback()
                activeSttSessionId?.let { speechToTextEngine?.cancelStream(it) }
            }
        }
    }

    fun speakWithLipSync(text: String, emotion: AvatarEmotion) {
        scope.launch {
            textToSpeechOutputPort?.interruptPlayback()
            activeEmotion = emotion
            subtitleText = text
            val timeline = PhonemeLipSyncEngine.buildTimeline(text, speedMultiplier = 1.0f)
            activeTimeline = timeline
            speechStartMs = frameClockMs
            isSpeaking = true

            val tts = textToSpeechOutputPort
            if (tts != null && tts.isSynthesisEngineConfigured) {
                val tuning = VoiceStyleTuning(
                    style = VoicePresentationStyle.NATURAL_CONVERSATIONAL,
                    pitchShift = if (selectedPersona == AfrinaPersona.RADIN) -0.10 else 0.08,
                    speakingRate = 1.0,
                )
                val profile = PersonaVoiceProfile(
                    profileId = "live-call-${selectedPersona.name.lowercase()}",
                    tenantKey = "master",
                    persona = selectedPersona,
                    voiceName = "afrina-live-call",
                    genderPresentation = if (selectedPersona == AfrinaPersona.RADIN) {
                        GenderPresentation.MALE
                    } else {
                        GenderPresentation.FEMALE
                    },
                    activeLocaleTag = "fa-IR",
                    styleTunings = mapOf(VoicePresentationStyle.NATURAL_CONVERSATIONAL to tuning),
                    updatedAtEpochMs = System.currentTimeMillis(),
                )
                // Run TTS and keep lip-sync synced for at least the computed utterance duration
                tts.synthesizeAndPlay(
                    SpeechSynthesisRequest(
                        turnId = "live-${UUID.randomUUID().toString().take(8)}",
                        tenantKey = "master",
                        persona = selectedPersona,
                        textEn = text,
                        textFa = text,
                        localeTag = "fa-IR",
                        voiceProfile = profile,
                        activeTuning = tuning,
                        offloadTarget = ProcessingOffloadTarget.CLIENT_LIGHTWEIGHT_MOBILE,
                    ),
                )
            } else {
                delay(PhonemeLipSyncEngine.totalDurationMs(timeline).coerceIn(1_200L, 12_000L))
            }
            isSpeaking = false
        }
    }

    fun stopSpeakingBargeIn() {
        scope.launch {
            textToSpeechOutputPort?.interruptPlayback()
        }
        isSpeaking = false
        activeTimeline = emptyList()
    }

    fun sendUserMessage(rawText: String) {
        val clean = rawText.trim()
        if (clean.isEmpty() || isThinking) return
        inputText = ""
        isThinking = true
        scope.launch {
            val result = LiveVideoCallEngine.generateReply(
                userMessage = clean,
                persona = selectedPersona,
                mode = connectionMode,
            )
            answeredOnline = result.answeredOnline
            sourceBadge = result.sourceLabelFa
            isThinking = false
            speakWithLipSync(result.replyText, result.emotion)
        }
    }

    val poseFrame = PhonemeLipSyncEngine.samplePose(
        clockMs = frameClockMs,
        isSpeaking = isSpeaking,
        elapsedSpeechMs = (frameClockMs - speechStartMs).coerceAtLeast(0L),
        timeline = activeTimeline,
        emotion = activeEmotion,
        isListening = isListening,
    )

    val callTimerText = "%02d:%02d".format(callSeconds / 60, callSeconds % 60)

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "تماس تصویری زنده و لب‌زنی هوش مصنوعی",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "$callTimerText  •  $sourceBadge",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (answeredOnline) AfrinaPalette.SageHealthy else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("livecall_back_button"),
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "بازگشت")
                    }
                },
                actions = {
                    IconButton(
                        onClick = onOpen3DStage,
                        modifier = Modifier.testTag("livecall_open_3d_button"),
                    ) {
                        Icon(Icons.Outlined.ViewInAr, contentDescription = "استودیوی ۳بعدی")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Persona & Online/Offline Mode Bar
            Row(
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf(AfrinaPersona.NAFAS, AfrinaPersona.AVA, AfrinaPersona.RADIN).forEach { persona ->
                    FilterChip(
                        selected = selectedPersona == persona,
                        onClick = { selectedPersona = persona },
                        label = { Text(persona.titleFa.removePrefix("شخصیت ")) },
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    )
                }
                Spacer(Modifier.width(4.dp))
                CallConnectionMode.entries.forEach { mode ->
                    FilterChip(
                        selected = connectionMode == mode,
                        onClick = { connectionMode = mode },
                        label = { Text(mode.labelFa) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("livecall_mode_${mode.name.lowercase()}"),
                    )
                }
            }

            // Main Live AI Video Call Stage
            Box(
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(24.dp))
                    .testTag("livecall_avatar_stage"),
            ) {
                LiveCallAvatarCanvas(
                    persona = selectedPersona,
                    pose = poseFrame,
                    backdrop = backdrop,
                    modifier = Modifier.fillMaxSize(),
                )

                // Top overlay status badges (Viseme + Emotion + Connection)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StatusPill(
                        label = when {
                            isSpeaking -> "در حال صحبت • لب‌زنی: ${poseFrame.viseme.code}"
                            isListening -> "در حال شنیدن صدای شما..."
                            isThinking -> "در حال پاسخ‌گویی..."
                            else -> "آماده • حالت: ${activeEmotion.labelFa}"
                        },
                        color = when {
                            isSpeaking -> AfrinaPalette.TerracottaCopper
                            isListening -> AfrinaPalette.SageHealthy
                            isThinking -> AfrinaPalette.OchreWarning
                            else -> AfrinaPalette.ChampagneGold
                        },
                    )
                    Surface(
                        color = Color.Black.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Text(
                            text = if (answeredOnline) "ONLINE" else "OFFLINE",
                            color = if (answeredOnline) Color(0xFF9EE493) else Color(0xFFF6DFB8),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }

                // Bottom live subtitle ribbon
                Surface(
                    color = Color.Black.copy(alpha = 0.58f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 34.dp),
                ) {
                    Text(
                        text = subtitleText,
                        color = Color(0xFFFAF4EA),
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                            .testTag("livecall_subtitle_text"),
                    )
                }
            }

            // Backdrop Selector
            Row(
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                StudioBackdropPreset.entries.forEach { preset ->
                    FilterChip(
                        selected = backdrop == preset,
                        onClick = { backdrop = preset },
                        label = { Text(preset.labelFa) },
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    )
                }
            }

            // Call Controls Dock
            Row(
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = {
                        if (!micGranted) {
                            micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            return@Button
                        }
                        if (isListening) {
                            val sessionId = activeSttSessionId
                            isListening = false
                            activeSttSessionId = null
                            scope.launch {
                                val res = if (sessionId != null) {
                                    speechToTextEngine?.finalizeUtterance(sessionId)
                                } else {
                                    null
                                }
                                val heard = res?.getOrNull()?.text.orEmpty()
                                if (heard.isNotBlank()) {
                                    sendUserMessage(heard)
                                }
                            }
                        } else {
                            stopSpeakingBargeIn()
                            scope.launch {
                                val started = speechToTextEngine?.beginStream("fa-IR")
                                val id = started?.getOrNull()
                                if (id != null) {
                                    activeSttSessionId = id
                                    isListening = true
                                } else {
                                    subtitleText = "میکروفون دستگاه آماده نبود؛ از پیام متنی یا دکمه «تست لب‌زنی» استفاده کنید."
                                }
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isListening) AfrinaPalette.RustAlert else MaterialTheme.colorScheme.primary,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("livecall_mic_button"),
                ) {
                    Icon(if (isListening) Icons.Filled.MicOff else Icons.Filled.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (isListening) "ارسال صدا" else "صحبت زنده")
                }

                OutlinedButton(
                    onClick = {
                        val phrase = LiveVideoCallEngine.sampleTestPhrases[sampleIndex % LiveVideoCallEngine.sampleTestPhrases.size]
                        sampleIndex += 1
                        sourceBadge = "تست آفلاین لب‌زنی"
                        answeredOnline = false
                        speakWithLipSync(phrase, PhonemeLipSyncEngine.detectEmotion(phrase))
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("livecall_test_lipsync_button"),
                ) {
                    Icon(Icons.Outlined.RecordVoiceOver, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("تست لب‌زنی")
                }

                IconButton(
                    onClick = { stopSpeakingBargeIn() },
                    modifier = Modifier.testTag("livecall_stop_button"),
                ) {
                    Icon(Icons.Filled.Stop, contentDescription = "توقف صدا")
                }

                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("livecall_hangup_button"),
                ) {
                    Icon(Icons.Filled.CallEnd, contentDescription = "پایان تماس", tint = AfrinaPalette.RustAlert)
                }
            }

            // Text Chat Bar inside call
            Row(
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .fillMaxWidth()
                    .padding(bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    label = { Text("پیام متنی در تماس زنده...") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("livecall_text_input"),
                )
                Button(
                    onClick = { sendUserMessage(inputText) },
                    enabled = inputText.isNotBlank() && !isThinking,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("livecall_send_button"),
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "ارسال")
                }
            }
        }
    }
}
