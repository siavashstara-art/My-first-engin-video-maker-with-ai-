package com.example.afrina.feature.avatar3d

import android.graphics.Bitmap
import android.net.Uri
import android.opengl.GLSurfaceView
import androidx.activity.compose.BackHandler
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.VideoCall
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.afrina.core.avatar.AvatarCustomizationEngine
import com.example.afrina.core.avatar.AvatarRepresentationKind
import com.example.afrina.core.avatar3d.Avatar3DGLRenderer
import com.example.afrina.core.avatar3d.GlbModelLoader
import com.example.afrina.core.avatar3d.LoadedGlbModel
import com.example.afrina.core.designsystem.AfrinaPalette
import com.example.afrina.core.designsystem.StatusPill
import com.example.afrina.core.i18n.LocalAppLanguage
import com.example.afrina.core.model.AfrinaPersona
import com.example.afrina.core.model.AppLanguage

import com.example.afrina.core.domain.PersonaArchitectureRepository
import com.example.afrina.core.voice.AndroidSpeechToTextEngine
import com.example.afrina.core.voice.AndroidTextToSpeechOutputPort

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Afrina3DStudioScreen(
    engine: AvatarCustomizationEngine,
    onBack: () -> Unit,
    onGeneratePosterPrompt: (String) -> Unit = {},
    onSendDirectorPlanToFactory: (String, String) -> Unit = { _, _ -> },
    onSendPosterToVideo: (Uri) -> Unit = {},
    personaRepository: PersonaArchitectureRepository? = null,
    speechToTextEngine: AndroidSpeechToTextEngine? = null,
    textToSpeechOutputPort: AndroidTextToSpeechOutputPort? = null,
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val isFa = LocalAppLanguage.current == AppLanguage.PERSIAN

    val statesMap by engine.statesFlow.collectAsStateWithLifecycle()
    var selectedPersona by remember { mutableStateOf(AfrinaPersona.NAFAS) }
    var multiPersonaScene by remember { mutableStateOf(false) }
    var inspectLoadedGlb by remember { mutableStateOf(false) }
    var loadedGlbModel by remember { mutableStateOf<LoadedGlbModel?>(null) }
    var glbStatusText by remember { mutableStateOf("Loading reference .glb...") }
    var presetsRefreshTick by remember { mutableIntStateOf(0) }
    var showLiveCall by remember { mutableStateOf(false) }
    var showMagicFlow by remember { mutableStateOf(false) }

    val currentState = statesMap[selectedPersona] ?: engine.getState(selectedPersona)!!
    val allThreeStates = listOfNotNull(
        statesMap[AfrinaPersona.NAFAS] ?: engine.getState(AfrinaPersona.NAFAS),
        statesMap[AfrinaPersona.AVA] ?: engine.getState(AfrinaPersona.AVA),
        statesMap[AfrinaPersona.RADIN] ?: engine.getState(AfrinaPersona.RADIN),
    )
    val presets = remember(selectedPersona, presetsRefreshTick) {
        engine.getPresets(selectedPersona)
    }

    val renderer = remember { Avatar3DGLRenderer() }
    var glSurfaceViewRef by remember { mutableStateOf<GLSurfaceView?>(null) }

    LaunchedEffect(currentState.modelAssetPath) {
        val result = GlbModelLoader.loadFromAssets(context, currentState.modelAssetPath)
        result.onSuccess { model ->
            loadedGlbModel = model
            glbStatusText = "GLB v${model.gltfVersion}: ${model.totalVertices} verts / ${model.totalTriangles} tris"
        }.onFailure { err ->
            loadedGlbModel = null
            glbStatusText = "GLB unavailable: ${err.message ?: "unknown error"}"
        }
    }

    SideEffect {
        renderer.updateSceneState(
            selectedState = currentState,
            allStates = allThreeStates,
            multiPersona = multiPersonaScene,
            glbPreview = loadedGlbModel,
            showGlbPreview = inspectLoadedGlb,
        )
    }

    DisposableEffect(lifecycleOwner, glSurfaceViewRef) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> glSurfaceViewRef?.onResume()
                Lifecycle.Event.ON_PAUSE -> glSurfaceViewRef?.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            val glView = glSurfaceViewRef
            glView?.queueEvent { renderer.releaseGlResources() }
        }
    }

    val personas = listOf(AfrinaPersona.NAFAS, AfrinaPersona.AVA, AfrinaPersona.RADIN)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(if (isFa) "استودیوی ۳بعدی نفس (دارایی‌های یکپارچه)" else "NAFAS Unified 3D Studio (OpenGL ES)")
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("avatar3d_back_button"),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = { showMagicFlow = true },
                        modifier = Modifier.testTag("open_magic_flow_from_3d_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = if (isFa) "جریان جادویی ۶۰ ثانیه" else "60s Magic Flow",
                        )
                    }
                    IconButton(
                        onClick = {
                            showLiveCall = !showLiveCall
                            if (showLiveCall) {
                                inspectLoadedGlb = false
                                multiPersonaScene = false
                                glSurfaceViewRef?.queueEvent {
                                    renderer.setCameraPreset(Avatar3DGLRenderer.CameraPreset.FACE_CLOSEUP)
                                }
                            } else {
                                renderer.setSpeakingState(false, 0f)
                            }
                        },
                        modifier = Modifier.testTag("toggle_live_3d_call_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Default.VideoCall,
                            contentDescription = if (isFa) "تماس زنده سه‌بعدی با نفس" else "Live 3D Call",
                            tint = if (showLiveCall) AfrinaPalette.SageHealthy else MaterialTheme.colorScheme.primary,
                        )
                    }
                    IconButton(
                        onClick = {
                            val nextKind = if (currentState.representationKind == AvatarRepresentationKind.HUMAN_PHOTOREALISTIC) {
                                AvatarRepresentationKind.CARTOON_STYLIZED
                            } else {
                                AvatarRepresentationKind.HUMAN_PHOTOREALISTIC
                            }
                            engine.setRepresentation(selectedPersona, nextKind)
                        },
                        modifier = Modifier.testTag("toggle_representation_button"),
                    ) {
                        Icon(
                            imageVector = if (currentState.representationKind == AvatarRepresentationKind.HUMAN_PHOTOREALISTIC) {
                                Icons.Default.Face
                            } else {
                                Icons.Default.SmartToy
                            },
                            contentDescription = "Toggle Human/Cartoon 3D Shader",
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            PrimaryTabRow(selectedTabIndex = personas.indexOf(selectedPersona).coerceAtLeast(0)) {
                personas.forEach { persona ->
                    val label = when (persona) {
                        AfrinaPersona.NAFAS -> if (isFa) "نفس (دستیار اصلی)" else "Nafas (Unified)"
                        AfrinaPersona.AVA -> if (isFa) "پریست مد و زیبایی" else "Beauty Preset (Ava)"
                        AfrinaPersona.RADIN -> if (isFa) "پریست فیتنس و استایل" else "Fitness Preset (Radin)"
                        else -> persona.name
                    }
                    Tab(
                        selected = selectedPersona == persona,
                        onClick = {
                            selectedPersona = persona
                            inspectLoadedGlb = false
                        },
                        text = { Text(label, maxLines = 1) },
                        icon = {
                            Icon(
                                imageVector = when (persona) {
                                    AfrinaPersona.NAFAS -> Icons.Default.AdminPanelSettings
                                    AfrinaPersona.AVA -> Icons.Default.Style
                                    AfrinaPersona.RADIN -> Icons.Default.FitnessCenter
                                    else -> Icons.Default.Person
                                },
                                contentDescription = label,
                            )
                        },
                        modifier = Modifier.testTag("persona_tab_${persona.name.lowercase()}"),
                    )
                }
            }

            // Real-Time OpenGL ES 2.0 3D Viewport
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1.1f)
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            glSurfaceViewRef?.queueEvent {
                                renderer.updateCamera(
                                    yawDeltaDeg = pan.x * 0.35f,
                                    pitchDeltaDeg = -pan.y * 0.25f,
                                    zoomFactor = zoom,
                                )
                            }
                        }
                    },
            ) {
                AndroidView(
                    factory = { ctx ->
                        GLSurfaceView(ctx).apply {
                            setEGLContextClientVersion(2)
                            setRenderer(renderer)
                            renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
                            glSurfaceViewRef = this
                        }
                    },
                    update = { view ->
                        glSurfaceViewRef = view
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("avatar_gl_surface_view"),
                )

                // Telemetry Badge + Status
                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp),
                ) {
                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                        StatusPill(
                            label = if (isFa) {
                                if (showLiveCall) "تماس سه‌بعدی فعال • لب‌زنی زنده TTS" else "۳بعدی زنده • آماده تماس و لب‌زنی"
                            } else {
                                if (showLiveCall) "Live 3D Call • Animated TTS Lip-Sync" else "Live 3D • Ready for Call & Lip-Sync"
                            },
                            color = AfrinaPalette.SageHealthy,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "${currentState.persona.name} • ${currentState.skinTone.labelFa} • لنز ${currentState.eyeLensColor.labelFa}",
                            style = MaterialTheme.typography.labelMedium,
                        )
                        Text(
                            text = "${currentState.currentOutfit.nameFa} • ${currentState.activeEnvironment.labelFa}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Text(
                            text = if (inspectLoadedGlb) glbStatusText else {
                                val mode = if (currentState.representationKind == AvatarRepresentationKind.HUMAN_PHOTOREALISTIC) {
                                    "Human Blinn-Phong 3D"
                                } else {
                                    "Cartoon Cel 3D"
                                }
                                "$mode • ${currentState.animationState.labelEn}"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }

                // Quick Camera & Scene Mode Overlay Bar
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                ) {
                    item {
                        FilterChip(
                            selected = multiPersonaScene && !inspectLoadedGlb,
                            onClick = {
                                inspectLoadedGlb = false
                                multiPersonaScene = !multiPersonaScene
                                glSurfaceViewRef?.queueEvent {
                                    renderer.setCameraPreset(Avatar3DGLRenderer.CameraPreset.FULL_BODY)
                                }
                            },
                            label = { Text(if (isFa) "صحنه سه‌نفره" else "All 3 Stage") },
                            leadingIcon = { Icon(Icons.Default.Groups, contentDescription = null) },
                            modifier = Modifier.testTag("toggle_all3_scene_chip"),
                        )
                    }
                    item {
                        FilterChip(
                            selected = inspectLoadedGlb,
                            onClick = { inspectLoadedGlb = !inspectLoadedGlb },
                            label = { Text(if (isFa) "پیش‌نمایش GLB" else "Inspect .GLB") },
                            leadingIcon = { Icon(Icons.Default.ViewInAr, contentDescription = null) },
                            modifier = Modifier.testTag("toggle_glb_inspect_chip"),
                        )
                    }
                    item {
                        FilterChip(
                            selected = false,
                            onClick = {
                                glSurfaceViewRef?.queueEvent {
                                    renderer.setCameraPreset(Avatar3DGLRenderer.CameraPreset.FULL_BODY)
                                }
                            },
                            label = { Text(if (isFa) "نمای کامل" else "Full Body") },
                            leadingIcon = { Icon(Icons.Default.CameraAlt, contentDescription = null) },
                        )
                    }
                    item {
                        FilterChip(
                            selected = false,
                            onClick = {
                                glSurfaceViewRef?.queueEvent {
                                    renderer.setCameraPreset(Avatar3DGLRenderer.CameraPreset.FACE_CLOSEUP)
                                }
                            },
                            label = { Text(if (isFa) "نمای چهره" else "Face Zoom") },
                            leadingIcon = { Icon(Icons.Default.Face, contentDescription = null) },
                        )
                    }
                    item {
                        FilterChip(
                            selected = false,
                            onClick = {
                                glSurfaceViewRef?.queueEvent {
                                    renderer.setCameraPreset(Avatar3DGLRenderer.CameraPreset.SIDE_PROFILE)
                                }
                            },
                            label = { Text(if (isFa) "نیم‌رخ" else "Side") },
                        )
                    }
                }
            }

            // Live 3D Call & Real-Time Lip-Sync Panel OR Full 3D Customization Panel
            Surface(
                tonalElevation = 3.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(if (showLiveCall) 1.0f else 0.95f),
            ) {
                if (showLiveCall) {
                    NafasLive3DCallPanel(
                        isFa = isFa,
                        selectedPersona = selectedPersona,
                        personaRepository = personaRepository,
                        speechToTextEngine = speechToTextEngine,
                        textToSpeechOutputPort = textToSpeechOutputPort,
                        onSpeakingStateChange = { speaking, energy ->
                            renderer.setSpeakingState(speaking, energy)
                        },
                        onReadMouthOpenness = { renderer.getCurrentMouthOpenness() },
                        onCloseCall = {
                            showLiveCall = false
                            renderer.setSpeakingState(false, 0f)
                        },
                    )
                } else {
                    Avatar3DCustomizationPanel(
                        engine = engine,
                        selectedPersona = selectedPersona,
                        currentState = currentState,
                        presets = presets,
                        isFa = isFa,
                        onRefreshPresets = { presetsRefreshTick++ },
                        onGeneratePosterPrompt = onGeneratePosterPrompt,
                        onSendDirectorPlanToFactory = onSendDirectorPlanToFactory,
                        onCaptureLive3dSnapshot = {
                            val glView = glSurfaceViewRef ?: return@Avatar3DCustomizationPanel null
                            withTimeoutOrNull(1800L) {
                                suspendCancellableCoroutine<Bitmap?> { cont ->
                                    glView.queueEvent {
                                        renderer.requestSnapshot { bmp ->
                                            if (cont.isActive) cont.resume(bmp) else bmp?.recycle()
                                        }
                                        glView.requestRender()
                                    }
                                }
                            }
                        },
                        onSendPosterToVideo = onSendPosterToVideo,
                    )
                }
            }
        }
    }

    if (showMagicFlow) {
        MagicFlow60sSheet(
            isFa = isFa,
            engine = engine,
            onDismiss = { showMagicFlow = false },
            onSendPosterToVideo = onSendPosterToVideo,
            onCaptureLive3dSnapshot = {
                val glView = glSurfaceViewRef ?: return@MagicFlow60sSheet null
                withTimeoutOrNull(1800L) {
                    suspendCancellableCoroutine<Bitmap?> { cont ->
                        glView.queueEvent {
                            renderer.requestSnapshot { bmp ->
                                if (cont.isActive) cont.resume(bmp) else bmp?.recycle()
                            }
                            glView.requestRender()
                        }
                    }
                }
            },
        )
    }
}
