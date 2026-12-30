package com.example.afrina.feature.beauty

import android.content.Intent
import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.BlurOn
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FaceRetouchingNatural
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.afrina.core.designsystem.AfrinaPalette
import com.example.afrina.core.designsystem.AfrinaSurfaceCard
import com.example.afrina.core.designsystem.StatusPill
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BeautySalonStudioScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var activeTab by remember { mutableIntStateOf(0) } // 0=Templates, 1=Salon Before/After+Blur, 2=Clinical Guide
    var headerConfig by remember { mutableStateOf(BusinessHeaderConfig()) }
    var virtualStyle by remember { mutableStateOf(VirtualStyleOverlay.GOLDEN_BALAYAGE) }
    var privacyConfig by remember { mutableStateOf(PrivacyMaskConfig(mode = PrivacyMaskMode.BLUR)) }
    var clinicalConfig by remember { mutableStateOf(ClinicalContourConfig()) }
    var showAfterSplit by remember { mutableStateOf(true) }

    var pickedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var bannerPreview by remember { mutableStateOf<Bitmap?>(null) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var isExporting by remember { mutableStateOf(false) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val bmp = withContext(Dispatchers.IO) { BeautySalonImageProcessor.loadScaledBitmap(context, uri) }
                if (bmp != null) {
                    pickedBitmap = bmp
                    statusMessage = "تصویر مشتری با موفقیت بارگذاری شد."
                }
            }
        }
    }

    LaunchedEffect(headerConfig) {
        bannerPreview = withContext(Dispatchers.Default) {
            BeautySalonImageProcessor.renderBusinessHeaderBannerBitmap(headerConfig, 900, 230)
        }
    }

    LaunchedEffect(activeTab, pickedBitmap, virtualStyle, privacyConfig, clinicalConfig, headerConfig, showAfterSplit) {
        previewBitmap = withContext(Dispatchers.Default) {
            val base = pickedBitmap ?: BeautySalonImageProcessor.createPlaceholderClientBitmap(
                isClinical = activeTab == 2,
            )
            when (activeTab) {
                2 -> {
                    if (!showAfterSplit) {
                        val protect = clinicalConfig.mode == ClinicalSimulationMode.BODY_PROPORTION &&
                            clinicalConfig.protectFaceByDefault
                        val mask = when {
                            protect && privacyConfig.mode == PrivacyMaskMode.NONE ->
                                privacyConfig.copy(mode = PrivacyMaskMode.BLUR)
                            clinicalConfig.mode == ClinicalSimulationMode.BODY_PROPORTION -> privacyConfig
                            else -> privacyConfig.copy(mode = PrivacyMaskMode.NONE)
                        }
                        BeautySalonImageProcessor.applyPrivacyMask(base, mask)
                    } else {
                        BeautySalonImageProcessor.renderClinicalConsultationBitmap(
                            source = base,
                            clinical = clinicalConfig,
                            privacyConfig = privacyConfig,
                            businessHeader = headerConfig,
                        )
                    }
                }
                else -> {
                    val styled = if (showAfterSplit) {
                        BeautySalonImageProcessor.applyVirtualStyleOverlay(base, virtualStyle)
                    } else {
                        base
                    }
                    BeautySalonImageProcessor.applyPrivacyMask(styled, privacyConfig)
                }
            }
        }
    }

    fun exportAndShare(targetPackage: String? = null) {
        if (isExporting) return
        isExporting = true
        scope.launch {
            val file = runCatching {
                withContext(Dispatchers.IO) {
                    val base = pickedBitmap ?: BeautySalonImageProcessor.createPlaceholderClientBitmap(isClinical = activeTab == 2)
                    val bmp = when (activeTab) {
                        0 -> BeautySalonImageProcessor.renderBusinessHeaderBannerBitmap(headerConfig, 1080, 320)
                        1 -> BeautySalonImageProcessor.renderBeforeAfterComparisonBitmap(
                            original = base,
                            style = virtualStyle,
                            privacyConfig = privacyConfig,
                            businessHeader = headerConfig,
                        )
                        else -> BeautySalonImageProcessor.renderClinicalBeforeAfterBitmap(
                            original = base,
                            clinical = clinicalConfig,
                            privacyConfig = privacyConfig,
                            businessHeader = headerConfig,
                        )
                    }
                    val prefix = when (activeTab) {
                        0 -> "storefront_header"
                        1 -> "salon_before_after"
                        else -> "clinical_guide"
                    }
                    val exported = BeautySalonImageProcessor.exportPng(context, bmp, prefix)
                    com.example.afrina.core.media.GalleryMediaStoreExporter.savePngToGallery(context, exported)
                    exported
                }
            }.getOrNull()
            isExporting = false
            if (file == null) {
                statusMessage = "خطا در ذخیره فایل؛ دوباره تلاش کنید."
                return@launch
            }
            statusMessage = "تصویر با موفقیت در گالری (Pictures/Afrina) ذخیره شد."
            if (targetPackage != null) {
                val caption = "${headerConfig.businessName} — ${headerConfig.tagline}\n${headerConfig.contactOrInstagram}"
                val intent = BeautySalonImageProcessor.createShareIntent(
                    context = context,
                    file = file,
                    caption = caption,
                    targetPackage = if (targetPackage == "SYSTEM") null else targetPackage,
                )
                runCatching {
                    if (targetPackage == "SYSTEM") {
                        context.startActivity(Intent.createChooser(intent, "اشتراک‌گذاری در اینستاگرام یا تلگرام"))
                    } else {
                        context.startActivity(intent)
                    }
                }.onFailure {
                    // Graceful fallback to system share sheet if app is not installed
                    val fallback = BeautySalonImageProcessor.createShareIntent(context, file, caption, null)
                    runCatching {
                        context.startActivity(Intent.createChooser(fallback, "اشتراک‌گذاری تصویر"))
                    }.onFailure {
                        Toast.makeText(context, "اپلیکیشن مقصد روی دستگاه یافت نشد.", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "استودیوی مشاغل، آرایشگاه و کلینیک",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "قالب ویزیتور، قبل/بعد مجازی، بلور صورت و مشاوره",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("beauty_back_button"),
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "بازگشت")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Segmented Tabs
            item {
                val tabs = listOf("قالب ویزیتور", "آرایشگاه قبل/بعد", "مشاوره کلینیک")
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier
                        .widthIn(max = 720.dp)
                        .fillMaxWidth(),
                ) {
                    tabs.forEachIndexed { idx, label ->
                        SegmentedButton(
                            selected = activeTab == idx,
                            onClick = { activeTab = idx },
                            shape = SegmentedButtonDefaults.itemShape(idx, tabs.size),
                            modifier = Modifier.testTag("beauty_tab_$idx"),
                        ) {
                            Text(label, maxLines = 1, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }

            // Live Customizable Storefront Header Banner Preview (always visible on Tab 0, compact header elsewhere)
            item {
                AfrinaSurfaceCard(
                    modifier = Modifier
                        .widthIn(max = 720.dp)
                        .fillMaxWidth(),
                    highlightColor = AfrinaPalette.ChampagneGold,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Storefront, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(6.dp))
                            Text("سربرگ شخصی‌سازی‌شده فروشگاه مشتری", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        }
                        StatusPill(label = headerConfig.category.labelFa, color = AfrinaPalette.SageHealthy)
                    }
                    Spacer(Modifier.height(8.dp))
                    bannerPreview?.let { bmp ->
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "پیش‌نمایش سربرگ کسب‌وکار",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(900f / 230f)
                                .clip(RoundedCornerShape(12.dp))
                                .testTag("storefront_header_preview"),
                        )
                    }
                }
            }

            // TAB 0: Visitor Business Storefront Templates
            if (activeTab == 0) {
                item {
                    AfrinaSurfaceCard(
                        modifier = Modifier
                            .widthIn(max = 720.dp)
                            .fillMaxWidth(),
                    ) {
                        Text("انتخاب قالب آماده صنف در محل مشتری", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            StorefrontPresetCategory.entries.forEach { preset ->
                                FilterChip(
                                    selected = headerConfig.category == preset,
                                    onClick = { headerConfig = BusinessHeaderConfig.fromPreset(preset) },
                                    label = { Text(preset.labelFa) },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("template_preset_${preset.id}"),
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = headerConfig.businessName,
                            onValueChange = { headerConfig = headerConfig.copy(businessName = it) },
                            label = { Text("نام مغازه / سالن / مزون مشتری") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("business_name_input"),
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = headerConfig.tagline,
                            onValueChange = { headerConfig = headerConfig.copy(tagline = it) },
                            label = { Text("شعار تبلیغاتی یا معرفی خدمات") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedTextField(
                                value = headerConfig.contactOrInstagram,
                                onValueChange = { headerConfig = headerConfig.copy(contactOrInstagram = it) },
                                label = { Text("آیدی اینستاگرام / شماره تماس") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedTextField(
                                value = headerConfig.badgeText,
                                onValueChange = { headerConfig = headerConfig.copy(badgeText = it) },
                                label = { Text("نشان ویژه بالای کارت") },
                                singleLine = true,
                                modifier = Modifier.weight(0.75f),
                            )
                        }
                    }
                }
            }

            // TAB 1 & TAB 2: Photo Preview Canvas + Picker
            if (activeTab == 1 || activeTab == 2) {
                item {
                    AfrinaSurfaceCard(
                        modifier = Modifier
                            .widthIn(max = 720.dp)
                            .fillMaxWidth(),
                        highlightColor = if (activeTab == 2) AfrinaPalette.OchreWarning else AfrinaPalette.TerracottaCopper,
                    ) {
                        if (activeTab == 2) {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 10.dp)
                                    .testTag("clinical_disclaimer_banner"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(Icons.Outlined.Info, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer)
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = clinicalConfig.disclaimerFa,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                    )
                                }
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(4f / 5f)
                                .clip(RoundedCornerShape(14.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            previewBitmap?.let { bmp ->
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = if (activeTab == 2) "پیش‌نمایش مشاوره تناسب کلینیک" else "پیش‌نمایش قبل و بعد آرایشگاه",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .testTag("beauty_studio_preview_image"),
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Button(
                                onClick = {
                                    photoPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("beauty_pick_photo_button"),
                            ) {
                                Icon(Icons.Outlined.PhotoLibrary, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text(if (pickedBitmap == null) "انتخاب عکس مشتری" else "تغییر عکس")
                            }
                            OutlinedButton(
                                onClick = { showAfterSplit = !showAfterSplit },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("beauty_before_after_toggle"),
                            ) {
                                Text(if (showAfterSplit) "نمایش: بعد" else "نمایش: قبل")
                            }
                        }
                    }
                }
            }

            // TAB 1: Virtual Hair / Makeup / Grooming Style Selector
            if (activeTab == 1) {
                item {
                    AfrinaSurfaceCard(
                        modifier = Modifier
                            .widthIn(max = 720.dp)
                            .fillMaxWidth(),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.FaceRetouchingNatural, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(6.dp))
                            Text("تست مجازی مدل مو، میکاپ و گریم قبل از اجرا", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            VirtualStyleOverlay.entries.forEach { style ->
                                FilterChip(
                                    selected = virtualStyle == style,
                                    onClick = {
                                        virtualStyle = style
                                        showAfterSplit = true
                                    },
                                    label = { Text(style.labelFa) },
                                    modifier = Modifier.minimumInteractiveComponentSize(),
                                )
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(virtualStyle.descriptionFa, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            // TAB 2: Multi-mode Clinic Consultation Controls (Hair Transplant, Face Contour, Clothed Body Proportion)
            if (activeTab == 2) {
                item {
                    AfrinaSurfaceCard(
                        modifier = Modifier
                            .widthIn(max = 720.dp)
                            .fillMaxWidth(),
                    ) {
                        Text("انتخاب خدمت مشاوره‌ای پزشک و کلینیک", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ClinicalSimulationMode.entries.forEach { simMode ->
                                FilterChip(
                                    selected = clinicalConfig.mode == simMode,
                                    onClick = {
                                        clinicalConfig = clinicalConfig.copy(
                                            mode = simMode,
                                            protectFaceByDefault = simMode.defaultProtectFace,
                                        )
                                        showAfterSplit = true
                                    },
                                    label = { Text(simMode.labelFa) },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("clinical_mode_${simMode.id}"),
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))

                        when (clinicalConfig.mode) {
                            ClinicalSimulationMode.HAIR_TRANSPLANT -> {
                                Text("مدل کاشت مو و خط رویش", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    HairTransplantStyle.entries.forEach { style ->
                                        FilterChip(
                                            selected = clinicalConfig.hairStyle == style,
                                            onClick = { clinicalConfig = clinicalConfig.copy(hairStyle = style) },
                                            label = { Text(style.labelFa) },
                                            modifier = Modifier.minimumInteractiveComponentSize(),
                                        )
                                    }
                                }
                                Text(
                                    clinicalConfig.hairStyle.descriptionFa,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.height(8.dp))
                                Text("رنگ مو", style = MaterialTheme.typography.labelLarge)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    HairShadeOption.entries.forEach { shade ->
                                        FilterChip(
                                            selected = clinicalConfig.hairShade == shade,
                                            onClick = { clinicalConfig = clinicalConfig.copy(hairShade = shade) },
                                            label = { Text(shade.labelFa) },
                                            modifier = Modifier.minimumInteractiveComponentSize(),
                                        )
                                    }
                                }
                                Spacer(Modifier.height(6.dp))
                                Text("ارتفاع خط رویش روی پیشانی", style = MaterialTheme.typography.labelMedium)
                                Slider(
                                    value = clinicalConfig.hairlineYRatio,
                                    onValueChange = { clinicalConfig = clinicalConfig.copy(hairlineYRatio = it) },
                                    valueRange = 0.14f..0.28f,
                                )
                                Text("تراکم تارهای مو: ${(clinicalConfig.hairDensity * 100).toInt()}٪", style = MaterialTheme.typography.labelMedium)
                                Slider(
                                    value = clinicalConfig.hairDensity,
                                    onValueChange = { clinicalConfig = clinicalConfig.copy(hairDensity = it) },
                                    valueRange = 0.35f..1.0f,
                                )
                            }

                            ClinicalSimulationMode.FACIAL_CONTOUR -> {
                                Text("ناحیه مشاوره زیبایی صورت", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    FacialContourTarget.entries.forEach { target ->
                                        FilterChip(
                                            selected = clinicalConfig.facialTarget == target,
                                            onClick = { clinicalConfig = clinicalConfig.copy(facialTarget = target) },
                                            label = { Text(target.labelFa) },
                                            modifier = Modifier.minimumInteractiveComponentSize(),
                                        )
                                    }
                                }
                                Text(
                                    clinicalConfig.facialTarget.descriptionFa,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.height(8.dp))
                                Text("میزان تغییرات نمایشی: ${(clinicalConfig.facialIntensity * 100).toInt()}٪", style = MaterialTheme.typography.labelMedium)
                                Slider(
                                    value = clinicalConfig.facialIntensity,
                                    onValueChange = { clinicalConfig = clinicalConfig.copy(facialIntensity = it) },
                                    valueRange = 0.25f..1.0f,
                                )
                                Text("موقعیت عمودی صورت در عکس", style = MaterialTheme.typography.labelMedium)
                                Slider(
                                    value = clinicalConfig.facialCenterYRatio,
                                    onValueChange = { clinicalConfig = clinicalConfig.copy(facialCenterYRatio = it) },
                                    valueRange = 0.24f..0.46f,
                                )
                            }

                            ClinicalSimulationMode.BODY_PROPORTION -> {
                                Text("تنظیمات راهنمای تناسب و سایز (سانتی‌متر — روی لباس)", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    ClinicalProportionZone.entries.forEach { zone ->
                                        FilterChip(
                                            selected = clinicalConfig.selectedZone == zone,
                                            onClick = { clinicalConfig = clinicalConfig.copy(selectedZone = zone) },
                                            label = { Text(zone.labelFa) },
                                            modifier = Modifier.minimumInteractiveComponentSize(),
                                        )
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                Text("سایز پایه فعلی: ${clinicalConfig.baselineCm.toInt()} سانتی‌متر", style = MaterialTheme.typography.labelLarge)
                                Slider(
                                    value = clinicalConfig.baselineCm,
                                    onValueChange = { clinicalConfig = clinicalConfig.copy(baselineCm = it) },
                                    valueRange = 70f..125f,
                                )
                                Text("تغییر تخمینی مشاوره‌ای: ${if (clinicalConfig.targetDeltaCm >= 0) "+" else ""}${clinicalConfig.targetDeltaCm.toInt()} سانتی‌متر (هدف: ${clinicalConfig.estimatedTargetCm.toInt()}cm)", style = MaterialTheme.typography.labelLarge)
                                Slider(
                                    value = clinicalConfig.targetDeltaCm,
                                    onValueChange = { clinicalConfig = clinicalConfig.copy(targetDeltaCm = it) },
                                    valueRange = -8f..16f,
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("پوشش خودکار صورت برای حفظ حریم خصوصی", style = MaterialTheme.typography.bodySmall)
                                    Switch(
                                        checked = clinicalConfig.protectFaceByDefault,
                                        onCheckedChange = { clinicalConfig = clinicalConfig.copy(protectFaceByDefault = it) },
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("نمایش محور تقارن و شبکه راهنما", style = MaterialTheme.typography.bodySmall)
                            Switch(
                                checked = clinicalConfig.showMeasurementGrid,
                                onCheckedChange = {
                                    clinicalConfig = clinicalConfig.copy(showMeasurementGrid = it, showSymmetryAxis = it)
                                },
                            )
                        }
                    }
                }
            }

            // Face Privacy Anonymization Card (Salon Before/After & Clothed Body Proportion mode)
            if (activeTab == 1 || (activeTab == 2 && clinicalConfig.mode == ClinicalSimulationMode.BODY_PROPORTION)) {
                item {
                    AfrinaSurfaceCard(
                        modifier = Modifier
                            .widthIn(max = 720.dp)
                            .fillMaxWidth(),
                        highlightColor = AfrinaPalette.MutedSage,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.BlurOn, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(6.dp))
                            Text("حفظ حریم خصوصی مدل (بلور / شطرنجی کردن چهره)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            PrivacyMaskMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = privacyConfig.mode == mode,
                                    onClick = { privacyConfig = privacyConfig.copy(mode = mode) },
                                    label = { Text(mode.labelFa) },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("privacy_mode_${mode.id}"),
                                )
                            }
                        }
                        if (privacyConfig.mode != PrivacyMaskMode.NONE) {
                            Spacer(Modifier.height(6.dp))
                            Text("موقعیت عمودی ناحیه صورت", style = MaterialTheme.typography.labelMedium)
                            Slider(
                                value = privacyConfig.centerYRatio,
                                onValueChange = { privacyConfig = privacyConfig.copy(centerYRatio = it) },
                                valueRange = 0.14f..0.60f,
                            )
                            Text("اندازه و شدت بلور / پیکسل‌گذاری", style = MaterialTheme.typography.labelMedium)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Slider(
                                    value = privacyConfig.radiusRatio,
                                    onValueChange = { privacyConfig = privacyConfig.copy(radiusRatio = it) },
                                    valueRange = 0.10f..0.36f,
                                    modifier = Modifier.weight(1f),
                                )
                                Slider(
                                    value = privacyConfig.intensity,
                                    onValueChange = { privacyConfig = privacyConfig.copy(intensity = it) },
                                    valueRange = 0.30f..1.0f,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }

            // Export & Direct Share Actions (Instagram Story / Telegram / Save PNG)
            item {
                AfrinaSurfaceCard(
                    modifier = Modifier
                        .widthIn(max = 720.dp)
                        .fillMaxWidth(),
                    highlightColor = AfrinaPalette.SageHealthy,
                ) {
                    statusMessage?.let { msg ->
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 10.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = AfrinaPalette.SageHealthy, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(msg, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    Button(
                        onClick = { exportAndShare(null) },
                        enabled = !isExporting,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("beauty_export_png_button"),
                    ) {
                        Icon(Icons.Outlined.Download, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            when {
                                isExporting -> "در حال آماده‌سازی..."
                                activeTab == 0 -> "ذخیره بنر سربرگ فروشگاه (PNG)"
                                activeTab == 1 -> "ذخیره پوستر قبل و بعد (PNG)"
                                else -> "ذخیره برگه قبل و بعد مشاوره (PNG)"
                            },
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = { exportAndShare(BeautySalonImageProcessor.INSTAGRAM_PACKAGE) },
                            enabled = !isExporting,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("share_instagram_button"),
                        ) {
                            Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("اینستاگرام")
                        }
                        OutlinedButton(
                            onClick = { exportAndShare(BeautySalonImageProcessor.TELEGRAM_PACKAGE) },
                            enabled = !isExporting,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("share_telegram_button"),
                        ) {
                            Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("تلگرام")
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}
