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
import com.example.afrina.core.avatar.HairColorPreset
import com.example.afrina.core.avatar.HairStylePreset
import com.example.afrina.core.avatar.MakeupStylePreset
import com.example.afrina.core.avatar.SkinTonePreset
import androidx.compose.material3.ExperimentalMaterial3Api
import com.example.afrina.core.model.AfrinaPersona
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
    modifier: Modifier = Modifier,
) {
    var selectedSection by remember { mutableIntStateOf(0) }
    val sections = if (isFa) {
        listOf("ظاهر و حریم", "لباس و اکسسوری", "تناسب و حرکت", "صحنه و پریست")
    } else {
        listOf("Look & Privacy", "Wardrobe", "Body & Motion", "Scene & Presets")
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
                else -> SceneAndPresetsSection(engine, selectedPersona, currentState, presets, isFa, onRefreshPresets)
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

    Text(if (isFa) "رنگ پوست" else "Skin Tone", style = MaterialTheme.typography.titleSmall)
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(SkinTonePreset.entries) { tone ->
            FilterChip(
                selected = state.skinTone == tone,
                onClick = { engine.setSkinTone(persona, tone) },
                label = { Text(if (isFa) tone.labelFa else tone.labelEn) },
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
    var tattooDraft by remember { mutableStateOf("") }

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

    Text(if (isFa) "اکسسوری‌ها و جزئیات سه‌بعدی" else "3D Accessories", style = MaterialTheme.typography.titleSmall)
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
    Text(if (isFa) "تاتو موقت" else "Temporary Tattoos", style = MaterialTheme.typography.titleSmall)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        OutlinedTextField(
            value = tattooDraft,
            onValueChange = { tattooDraft = it },
            singleLine = true,
            label = { Text(if (isFa) "نام طرح تاتو" else "Tattoo motif") },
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
) {
    var presetName by remember { mutableStateOf("") }

    Text(if (isFa) "محیط و نورپردازی سه‌بعدی" else "3D Environment & Lighting", style = MaterialTheme.typography.titleSmall)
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
