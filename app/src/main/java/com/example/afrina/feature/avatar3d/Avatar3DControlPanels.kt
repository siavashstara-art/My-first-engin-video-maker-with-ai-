package com.example.afrina.feature.avatar3d

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Checkroom
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Landscape
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.afrina.core.avatar.AccessoryKind
import com.example.afrina.core.avatar.AppearancePreset
import com.example.afrina.core.avatar.AvatarAnimationState
import com.example.afrina.core.avatar.AvatarCustomizationEngine
import com.example.afrina.core.avatar.AvatarCustomizationState
import com.example.afrina.core.avatar.BeardStylePreset
import com.example.afrina.core.avatar.EnvironmentSceneKind
import com.example.afrina.core.avatar.EyeLensColorPreset
import com.example.afrina.core.avatar.HairColorPreset
import com.example.afrina.core.avatar.HairStylePreset
import com.example.afrina.core.avatar.MakeupStylePreset
import com.example.afrina.core.avatar.SkinTonePreset
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import com.example.afrina.core.avatar.AvatarPosterExporter
import com.example.afrina.core.avatar.ExportedPosterResult
import com.example.afrina.core.avatar.PiercingLocation
import com.example.afrina.core.avatar.PosterExportFormat
import com.example.afrina.core.model.AfrinaPersona
import com.example.afrina.core.persona.AfrinaEditionTier
import com.example.afrina.core.persona.EditionPermissionPolicy
import com.example.afrina.core.persona.FactoryGovernanceAction
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun Avatar3DCustomizationPanel(
    engine: AvatarCustomizationEngine,
    selectedPersona: AfrinaPersona,
    currentState: AvatarCustomizationState,
    presets: List<AppearancePreset>,
    isFa: Boolean,
    onRefreshPresets: () -> Unit,
    onGeneratePosterPrompt: (String) -> Unit = {},
    onSendDirectorPlanToFactory: (String, String) -> Unit = { _, _ -> },
    onCaptureLive3dSnapshot: suspend () -> Bitmap? = { null },
    onSendPosterToVideo: (Uri) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var selectedSection by remember { mutableIntStateOf(0) }
    val sections = if (isFa) {
        listOf("ظاهر، لنز و پوست", "لباس و اکسسوری", "تناسب و حرکت", "سناریو و آواتار جدید")
    } else {
        listOf("Look & Lenses", "Wardrobe & Acc", "Body & Motion", "Director & Presets")
    }

    Column(modifier = modifier.fillMaxWidth()) {
        PrimaryTabRow(selectedTabIndex = selectedSection) {
            sections.forEachIndexed { idx, title ->
                Tab(
                    selected = selectedSection == idx,
                    onClick = { selectedSection = idx },
                    text = { Text(title, maxLines = 1) },
                    modifier = Modifier.testTag("avatar_panel_tab_$idx"),
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            when (selectedSection) {
                0 -> LookAndPrivacySection(engine, selectedPersona, currentState, isFa)
                1 -> WardrobeAndAccessoriesSection(engine, selectedPersona, currentState, isFa)
                2 -> BodyAndAnimationSection(engine, selectedPersona, currentState, isFa)
                else -> SceneAndPresetsSection(
                    engine = engine,
                    persona = selectedPersona,
                    state = currentState,
                    presets = presets,
                    isFa = isFa,
                    onRefreshPresets = onRefreshPresets,
                    onGeneratePosterPrompt = onGeneratePosterPrompt,
                    onSendDirectorPlanToFactory = onSendDirectorPlanToFactory,
                    onCaptureLive3dSnapshot = onCaptureLive3dSnapshot,
                    onSendPosterToVideo = onSendPosterToVideo,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LookAndPrivacySection(
    engine: AvatarCustomizationEngine,
    persona: AfrinaPersona,
    state: AvatarCustomizationState,
    isFa: Boolean,
) {
    Text(
        text = if (isFa) "حریم خصوصی چهره (شیدر GLSL زنده)" else "Face Privacy Filters (Live GLSL)",
        style = MaterialTheme.typography.titleSmall,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(
            onClick = {
                engine.setPrivacyEffects(
                    persona,
                    blur = !state.faceBlurEnabled,
                    pixelate = state.facePixelationEnabled,
                )
            },
            modifier = Modifier
                .weight(1f)
                .testTag("toggle_face_blur_button"),
        ) {
            Icon(
                imageVector = if (state.faceBlurEnabled) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                contentDescription = null,
            )
            Spacer(Modifier.width(6.dp))
            Text(if (state.faceBlurEnabled) "Face Blur: ON" else "Face Blur: OFF")
        }
        OutlinedButton(
            onClick = {
                engine.setPrivacyEffects(
                    persona,
                    blur = state.faceBlurEnabled,
                    pixelate = !state.facePixelationEnabled,
                )
            },
            modifier = Modifier
                .weight(1f)
                .testTag("toggle_face_pixel_button"),
        ) {
            Icon(Icons.Default.Face, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text(if (state.facePixelationEnabled) "Pixelate: ON" else "Pixelate: OFF")
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(if (isFa) "رنگ پوست" else "Skin Tone", style = MaterialTheme.typography.titleSmall)
        OutlinedButton(
            onClick = { engine.matchSkinToneToOutfit(persona) },
            modifier = Modifier.testTag("match_skin_to_outfit_button"),
        ) {
            Text(if (isFa) "تطبیق با لباس فعلی" else "Match to Outfit")
        }
    }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(SkinTonePreset.entries) { tone ->
            FilterChip(
                selected = state.skinTone == tone,
                onClick = { engine.setSkinTone(persona, tone) },
                label = { Text(if (isFa) tone.labelFa else tone.labelEn) },
            )
        }
    }

    Text(if (isFa) "لنز و رنگ چشم" else "Eye Contact Lens", style = MaterialTheme.typography.titleSmall)
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(EyeLensColorPreset.entries) { lens ->
            FilterChip(
                selected = state.eyeLensColor == lens,
                onClick = { engine.setEyeLensColor(persona, lens) },
                label = { Text(if (isFa) lens.labelFa else lens.labelEn) },
                modifier = Modifier.testTag("eye_lens_chip_${lens.name.lowercase()}"),
            )
        }
    }

    Text(if (isFa) "مدل مو" else "Hair Style", style = MaterialTheme.typography.titleSmall)
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(HairStylePreset.entries) { hair ->
            FilterChip(
                selected = state.hairStyle == hair,
                onClick = { engine.setHair(persona, hair, state.hairColor) },
                label = { Text(if (isFa) hair.labelFa else hair.labelEn) },
            )
        }
    }

    Text(if (isFa) "رنگ مو" else "Hair Color", style = MaterialTheme.typography.titleSmall)
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(HairColorPreset.entries) { color ->
            FilterChip(
                selected = state.hairColor == color,
                onClick = { engine.setHair(persona, state.hairStyle, color) },
                label = { Text(if (isFa) color.labelFa else color.labelEn) },
            )
        }
    }

    if (persona == AfrinaPersona.RADIN) {
        Text(if (isFa) "مدل ریش و اصلاح" else "Beard & Grooming", style = MaterialTheme.typography.titleSmall)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(BeardStylePreset.entries) { beard ->
                FilterChip(
                    selected = state.beardStyle == beard,
                    onClick = { engine.setBeardStyle(persona, beard) },
                    label = { Text(if (isFa) beard.labelFa else beard.labelEn) },
                )
            }
        }
    } else {
        Text(if (isFa) "آرایش چهره" else "Makeup Style", style = MaterialTheme.typography.titleSmall)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(MakeupStylePreset.entries) { makeup ->
                FilterChip(
                    selected = state.makeupStyle == makeup,
                    onClick = { engine.setMakeupStyle(persona, makeup) },
                    label = { Text(if (isFa) makeup.labelFa else makeup.labelEn) },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WardrobeAndAccessoriesSection(
    engine: AvatarCustomizationEngine,
    persona: AfrinaPersona,
    state: AvatarCustomizationState,
    isFa: Boolean,
) {
    val context = LocalContext.current
    var piercingDraft by remember { mutableStateOf("") }
    var tattooDraft by remember { mutableStateOf("") }

    val galleryOutfitLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            engine.setCustomGalleryOutfit(persona, uri.toString())
        }
    }

    Text(if (isFa) "کمد لباس اختصاصی" else "Personal Wardrobe", style = MaterialTheme.typography.titleSmall)
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(engine.availableWardrobe) { item ->
            FilterChip(
                selected = state.currentOutfit.itemId == item.itemId,
                onClick = { engine.setOutfit(persona, item) },
                label = { Text(if (isFa) item.nameFa else item.nameEn) },
                leadingIcon = { Icon(Icons.Default.Checkroom, contentDescription = null) },
                modifier = Modifier.testTag("wardrobe_chip_${item.itemId}"),
            )
        }
    }

    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
        OutlinedButton(
            onClick = {
                galleryOutfitLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            modifier = Modifier
                .weight(1f)
                .testTag("pick_gallery_outfit_button"),
        ) {
            Icon(Icons.Default.PhotoLibrary, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text(
                text = if (!state.customGalleryOutfitUri.isNullOrBlank()) {
                    if (isFa) "تغییر لباس گالری" else "Change Gallery Outfit"
                } else {
                    if (isFa) "انتخاب لباس از گالری" else "Pick Outfit from Gallery"
                },
                maxLines = 1,
            )
        }
        if (!state.customGalleryOutfitUri.isNullOrBlank()) {
            IconButton(
                onClick = { engine.setCustomGalleryOutfit(persona, null) },
                modifier = Modifier.testTag("clear_gallery_outfit_button"),
            ) {
                Icon(Icons.Default.Delete, contentDescription = "Clear Gallery Outfit")
            }
        }
    }
    if (!state.customGalleryOutfitUri.isNullOrBlank()) {
        Text(
            text = if (isFa) "لباس انتخابی شما از گالری متصل شد و در پوسترها استفاده می‌شود." else "Custom gallery outfit linked for styling and poster export.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
        )
    }

    Text(if (isFa) "اکسسوری‌ها (تاج، جواهرات، عینک آفتابی و...)" else "3D Accessories (Crown, Jewelry, Glasses, ...)", style = MaterialTheme.typography.titleSmall)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        AccessoryKind.entries.forEach { acc ->
            FilterChip(
                selected = acc in state.activeAccessories,
                onClick = { engine.toggleAccessory(persona, acc) },
                label = { Text(if (isFa) acc.labelFa else acc.labelEn) },
                modifier = Modifier.testTag("accessory_chip_${acc.name.lowercase()}"),
            )
        }
    }

    HorizontalDivider()
    Text(if (isFa) "پیرسینگ (لب، گونه، ابرو، بینی، گوش و سایر نقاط)" else "Piercings (Lip, Cheek, Eyebrow, Nose, Ear & More)", style = MaterialTheme.typography.titleSmall)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        PiercingLocation.entries.forEach { loc ->
            FilterChip(
                selected = loc in state.activePiercings,
                onClick = { engine.togglePiercing(persona, loc) },
                label = { Text(if (isFa) loc.labelFa else loc.labelEn) },
                modifier = Modifier.testTag("piercing_chip_${loc.name.lowercase()}"),
            )
        }
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        OutlinedTextField(
            value = piercingDraft,
            onValueChange = { piercingDraft = it },
            singleLine = true,
            label = { Text(if (isFa) "پیرسینگ سفارشی (مثلاً حلقه طلایی)" else "Custom piercing note") },
            modifier = Modifier.weight(1f),
        )
        IconButton(
            onClick = {
                engine.addCustomPiercingNote(persona, piercingDraft)
                piercingDraft = ""
            },
            modifier = Modifier.testTag("add_piercing_button"),
        ) {
            Icon(Icons.Default.Add, contentDescription = "Add Piercing")
        }
    }
    if (state.customPiercingNotes.isNotEmpty()) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            state.customPiercingNotes.forEach { note ->
                FilterChip(
                    selected = true,
                    onClick = { engine.removeCustomPiercingNote(persona, note) },
                    label = { Text(note) },
                    trailingIcon = { Icon(Icons.Default.Delete, contentDescription = "Remove Piercing") },
                )
            }
        }
    }

    HorizontalDivider()
    Text(if (isFa) "تاتو موقت و طرح‌های آماده" else "Temporary Tattoos", style = MaterialTheme.typography.titleSmall)
    val quickTattoos = if (isFa) {
        listOf("پروانه ظریف", "تاج مینیمال", "نقش اسلیمی", "ستاره شب")
    } else {
        listOf("Minimal Crown", "Delicate Butterfly", "Persian Paisley", "Starlight")
    }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(quickTattoos) { motif ->
            val selected = motif in state.activeTattoos
            FilterChip(
                selected = selected,
                onClick = {
                    if (selected) engine.removeTattoo(persona, motif) else engine.addTattoo(persona, motif)
                },
                label = { Text(motif) },
            )
        }
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        OutlinedTextField(
            value = tattooDraft,
            onValueChange = { tattooDraft = it },
            singleLine = true,
            label = { Text(if (isFa) "نام طرح تاتو سفارشی" else "Custom tattoo motif") },
            modifier = Modifier.weight(1f),
        )
        IconButton(
            onClick = {
                engine.addTattoo(persona, tattooDraft)
                tattooDraft = ""
            },
            modifier = Modifier.testTag("add_tattoo_button"),
        ) {
            Icon(Icons.Default.Add, contentDescription = "Add Tattoo")
        }
    }
    if (state.activeTattoos.isNotEmpty()) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            state.activeTattoos.forEach { tattoo ->
                FilterChip(
                    selected = true,
                    onClick = { engine.removeTattoo(persona, tattoo) },
                    label = { Text(tattoo) },
                    trailingIcon = { Icon(Icons.Default.Delete, contentDescription = "Remove Tattoo") },
                )
            }
        }
    }
}

@Composable
private fun BodyAndAnimationSection(
    engine: AvatarCustomizationEngine,
    persona: AfrinaPersona,
    state: AvatarCustomizationState,
    isFa: Boolean,
) {
    Text(if (isFa) "انیمیشن و ژست اسکلتی" else "3D Skeletal Animation", style = MaterialTheme.typography.titleSmall)
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(AvatarAnimationState.entries) { anim ->
            FilterChip(
                selected = state.animationState == anim,
                onClick = { engine.setAnimationState(persona, anim) },
                label = { Text(if (isFa) anim.labelFa else anim.labelEn) },
                leadingIcon = { Icon(Icons.AutoMirrored.Filled.DirectionsWalk, contentDescription = null) },
                modifier = Modifier.testTag("anim_chip_${anim.name.lowercase()}"),
            )
        }
    }

    val bp = state.bodyProportions
    Text(
        text = if (isFa) {
            "تناسب اندام (${bp.buildType} • ${bp.heightCm} سانتی‌متر)"
        } else {
            "Body Proportions (${bp.buildType} • ${bp.heightCm} cm)"
        },
        style = MaterialTheme.typography.titleSmall,
    )

    ProportionSliderRow(
        label = if (isFa) "قد (${bp.heightCm} cm)" else "Height (${bp.heightCm} cm)",
        value = bp.heightCm.toFloat(),
        range = 155f..205f,
        onValueChange = { v -> engine.setBodyProportions(persona, bp.copy(heightCm = v.roundToInt())) },
    )
    ProportionSliderRow(
        label = if (isFa) "عرض شانه" else "Shoulders",
        value = bp.shoulderWidthFactor.toFloat(),
        range = 0.78f..1.40f,
        onValueChange = { v -> engine.setBodyProportions(persona, bp.copy(shoulderWidthFactor = v.toDouble())) },
    )
    ProportionSliderRow(
        label = if (isFa) "سینه / بالاتنه" else "Chest / Bust",
        value = bp.bustOrChestFactor.toFloat(),
        range = 0.80f..1.40f,
        onValueChange = { v -> engine.setBodyProportions(persona, bp.copy(bustOrChestFactor = v.toDouble())) },
    )
    ProportionSliderRow(
        label = if (isFa) "کمر" else "Waist",
        value = bp.waistFactor.toFloat(),
        range = 0.68f..1.28f,
        onValueChange = { v -> engine.setBodyProportions(persona, bp.copy(waistFactor = v.toDouble())) },
    )
    ProportionSliderRow(
        label = if (isFa) "باسن" else "Hips",
        value = bp.hipsFactor.toFloat(),
        range = 0.80f..1.40f,
        onValueChange = { v -> engine.setBodyProportions(persona, bp.copy(hipsFactor = v.toDouble())) },
    )
    ProportionSliderRow(
        label = if (isFa) "تناسب عضلانی" else "Muscle Tone",
        value = bp.muscleToneFactor.toFloat(),
        range = 0.25f..1.00f,
        onValueChange = { v -> engine.setBodyProportions(persona, bp.copy(muscleToneFactor = v.toDouble())) },
    )
}

@Composable
private fun ProportionSliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.width(120.dp),
        )
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            modifier = Modifier.weight(1f),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SceneAndPresetsSection(
    engine: AvatarCustomizationEngine,
    persona: AfrinaPersona,
    state: AvatarCustomizationState,
    presets: List<AppearancePreset>,
    isFa: Boolean,
    onRefreshPresets: () -> Unit,
    onGeneratePosterPrompt: (String) -> Unit,
    onSendDirectorPlanToFactory: (String, String) -> Unit,
    onCaptureLive3dSnapshot: suspend () -> Bitmap?,
    onSendPosterToVideo: (Uri) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var presetName by remember { mutableStateOf("") }
    var targetBrandName by remember { mutableStateOf("") }
    var posterCta by remember { mutableStateOf("") }
    var generatedDirectorText by remember { mutableStateOf<String?>(null) }
    var exportedPoster by remember { mutableStateOf<ExportedPosterResult?>(null) }
    var exportedPreviewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var exportStatus by remember { mutableStateOf<String?>(null) }
    var isExporting by remember { mutableStateOf(false) }

    val avatarDecision = remember {
        EditionPermissionPolicy.evaluateFactoryOrClientAction(
            tier = AfrinaEditionTier.FOUNDER_MASTER,
            action = FactoryGovernanceAction.CREATE_AVATAR,
            actorTenantId = "master",
            targetTenantId = "master",
        )
    }
    val selfCodeDecision = remember {
        EditionPermissionPolicy.evaluateFactoryOrClientAction(
            tier = AfrinaEditionTier.FOUNDER_MASTER,
            action = FactoryGovernanceAction.SELF_CODE_MOTHER_APP,
            actorTenantId = "master",
            targetTenantId = "master",
        )
    }
    val isolatedUpgradeDecision = remember {
        EditionPermissionPolicy.evaluateFactoryOrClientAction(
            tier = AfrinaEditionTier.FOUNDER_MASTER,
            action = FactoryGovernanceAction.PROPOSE_ISOLATED_UPGRADE_PR,
            actorTenantId = "master",
            targetTenantId = "master",
            inIsolatedClientWorkspace = true,
            employerApproved = true,
        )
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(
                    text = if (isFa) "حاکمیت برنامه مادر و نسخه همزاد" else "Mother App vs Twin Governance",
                    style = MaterialTheme.typography.titleSmall,
                )
            }
            Text(
                text = if (isFa) {
                    "• ساخت آواتار و همزادسازی: ${if (avatarDecision.allowed) "فعال (فقط در برنامه مادر)" else "غیرفعال"}\n• ارتقای ایزوله با Pull Request و تایید شما: ${if (isolatedUpgradeDecision.allowed) "فعال (از بخش پروژه‌ها ← گیت‌هاب)" else "غیرفعال"}\n• بازنویسی مستقیم و خودکار هسته: ${if (selfCodeDecision.allowed) "مجاز" else "مسدود"}"
                } else {
                    "• Avatar & Twin Spawning: ${if (avatarDecision.allowed) "Enabled (Mother App ONLY)" else "Disabled"}\n• Isolated PR Upgrade (Founder-Approved): ${if (isolatedUpgradeDecision.allowed) "Enabled (Projects -> GitHub)" else "Disabled"}\n• Direct Autonomous Core Overwrite: ${if (selfCodeDecision.allowed) "Allowed" else "Blocked"}"
                },
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }

    Text(if (isFa) "محیط و بک‌گراند سه‌بعدی" else "3D Environment & Backgrounds", style = MaterialTheme.typography.titleSmall)
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(EnvironmentSceneKind.entries) { env ->
            FilterChip(
                selected = state.activeEnvironment == env,
                onClick = { engine.setEnvironment(persona, env) },
                label = { Text(if (isFa) env.labelFa else env.labelEn) },
                leadingIcon = { Icon(Icons.Default.Landscape, contentDescription = null) },
                modifier = Modifier.testTag("env_chip_${env.name.lowercase()}"),
            )
        }
    }

    HorizontalDivider()
    Text(
        text = if (isFa) "ساخت پوستر واقعی (PNG) و تبلیغات خانم نفس" else "Real PNG Poster Export & Advertising",
        style = MaterialTheme.typography.titleSmall,
    )
    OutlinedTextField(
        value = targetBrandName,
        onValueChange = { targetBrandName = it },
        singleLine = true,
        label = { Text(if (isFa) "عنوان پوستر / نام برند یا مشتری" else "Poster headline / Brand name") },
        modifier = Modifier.fillMaxWidth(),
    )
    OutlinedTextField(
        value = posterCta,
        onValueChange = { posterCta = it },
        singleLine = true,
        label = { Text(if (isFa) "شعار تبلیغاتی یا دعوت به اقدام (CTA)" else "Advertising tagline / CTA") },
        modifier = Modifier.fillMaxWidth(),
    )
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(PosterExportFormat.entries) { format ->
            Button(
                enabled = !isExporting,
                onClick = {
                    isExporting = true
                    exportStatus = if (isFa) "در حال ثبت نمای زنده ۳بعدی و ساخت پوستر ${format.labelFa}..." else "Capturing live 3D & exporting ${format.labelEn} PNG..."
                    scope.launch {
                        val liveSnapshot = runCatching { onCaptureLive3dSnapshot() }.getOrNull()
                        val res = AvatarPosterExporter.exportPosterPng(
                            context = context,
                            state = state,
                            brandOrHeadline = targetBrandName,
                            subtitleOrCta = posterCta,
                            format = format,
                            liveAvatarSnapshot = liveSnapshot,
                        )
                        if (liveSnapshot != null && !liveSnapshot.isRecycled) {
                            liveSnapshot.recycle()
                        }
                        isExporting = false
                        res.onSuccess { exported ->
                            exportedPoster = exported
                            val thumb = withContext(Dispatchers.IO) {
                                runCatching {
                                    val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
                                    BitmapFactory.decodeFile(exported.file.absolutePath, opts)
                                }.getOrNull()
                            }
                            exportedPreviewBitmap = thumb
                            exportStatus = if (isFa) {
                                val srcLabel = if (liveSnapshot != null) "با نمای واقعی آواتار ۳بعدی" else "با کارت طراحی استودیویی"
                                "پوستر واقعی PNG ذخیره شد (${exported.widthPx}×${exported.heightPx} • $srcLabel): ${exported.file.name}"
                            } else {
                                "Saved real PNG (${exported.widthPx}x${exported.heightPx}): ${exported.file.name}"
                            }
                        }.onFailure { err ->
                            exportStatus = if (isFa) {
                                "خطا در ساخت پوستر: ${err.message}"
                            } else {
                                "Poster export failed: ${err.message}"
                            }
                        }
                    }
                },
                modifier = Modifier.testTag("export_poster_png_${format.name.lowercase()}"),
            ) {
                Icon(Icons.Default.Image, contentDescription = null)
                Spacer(Modifier.width(4.dp))
                Text(if (isFa) format.labelFa else format.labelEn, maxLines = 1)
            }
        }
    }
    exportedPoster?.let { poster ->
        exportedPreviewBitmap?.let { preview ->
            Image(
                bitmap = preview.asImageBitmap(),
                contentDescription = if (isFa) "پیش‌نمایش پوستر ساخته‌شده" else "Exported poster preview",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .testTag("exported_poster_preview_image"),
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Button(
                onClick = { onSendPosterToVideo(poster.uri) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("send_poster_to_video_button"),
            ) {
                Icon(Icons.Default.MovieCreation, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(if (isFa) "ساخت ویدیو MP4" else "Make MP4 Video", maxLines = 1)
            }
            OutlinedButton(
                onClick = {
                    AvatarPosterExporter.sharePoster(
                        context = context,
                        uri = poster.uri,
                        title = targetBrandName.ifBlank { "پوستر اختصاصی خانم نفس" },
                    )
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("share_exported_poster_button"),
            ) {
                Icon(Icons.Default.Share, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(if (isFa) "اشتراک‌گذاری" else "Share", maxLines = 1)
            }
        }
    }
    exportStatus?.let { msg ->
        Text(
            text = msg,
            style = MaterialTheme.typography.bodySmall,
            color = if (exportedPoster != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
        )
    }

    HorizontalDivider()
    Text(
        text = if (isFa) "ساخت آواتار سفارشی، سناریو و کارگردانی تبلیغ" else "Spawn Avatar Preset & Commercial Directing",
        style = MaterialTheme.typography.titleSmall,
    )
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Button(
            enabled = avatarDecision.allowed,
            onClick = {
                val brand = targetBrandName.trim().ifBlank { "برند اختصاصی" }
                engine.savePreset(persona, "آواتار $brand")
                onRefreshPresets()
                val script = engine.buildCommercialDirectorPlan(persona, brand)
                generatedDirectorText = script
                onSendDirectorPlanToFactory(brand, script)
            },
            modifier = Modifier
                .weight(1f)
                .testTag("generate_director_plan_button"),
        ) {
            Text(if (isFa) "ساخت آواتار + کارگردانی تبلیغ" else "Spawn & Direct Ad")
        }
        OutlinedButton(
            onClick = {
                val posterPrompt = engine.buildFashionPosterPrompt(persona)
                onGeneratePosterPrompt(posterPrompt)
                generatedDirectorText = posterPrompt
            },
            modifier = Modifier
                .weight(1f)
                .testTag("export_poster_prompt_button"),
        ) {
            Text(if (isFa) "پرامپت پوستر استودیویی" else "Poster Prompt")
        }
    }
    generatedDirectorText?.let { plan ->
        Text(
            text = plan,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
        )
    }

    HorizontalDivider()
    Text(if (isFa) "پریست‌های ذخیره‌شده ظاهر" else "Saved Appearance Presets", style = MaterialTheme.typography.titleSmall)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        OutlinedTextField(
            value = presetName,
            onValueChange = { presetName = it },
            singleLine = true,
            label = { Text(if (isFa) "نام پریست جدید" else "Preset name") },
            modifier = Modifier.weight(1f),
        )
        Button(
            onClick = {
                engine.savePreset(persona, presetName)
                presetName = ""
                onRefreshPresets()
            },
            modifier = Modifier.testTag("save_preset_button"),
        ) {
            Icon(Icons.Default.Bookmark, contentDescription = null)
            Spacer(Modifier.width(4.dp))
            Text(if (isFa) "ذخیره" else "Save")
        }
    }

    if (presets.isEmpty()) {
        Text(
            text = if (isFa) "هنوز پریستی برای این شخصیت ذخیره نشده است." else "No saved presets for this persona yet.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    } else {
        Spacer(Modifier.height(4.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            presets.forEach { preset ->
                FilterChip(
                    selected = false,
                    onClick = { engine.applyPreset(persona, preset.presetId) },
                    label = { Text(preset.presetName) },
                )
            }
        }
    }
}
