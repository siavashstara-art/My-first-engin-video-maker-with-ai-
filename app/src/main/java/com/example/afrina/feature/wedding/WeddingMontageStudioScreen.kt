package com.example.afrina.feature.wedding

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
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
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.MovieCreation
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.core.net.toUri
import com.example.afrina.core.designsystem.AfrinaPalette
import com.example.afrina.core.designsystem.AfrinaSurfaceCard
import com.example.afrina.core.designsystem.StatusPill
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeddingMontageStudioScreen(
    onBack: () -> Unit,
    onSendToVideoStudio: (Uri) -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var config by remember { mutableStateOf(WeddingMontageConfig()) }
    var brideBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var groomBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var lastExportedFile by remember { mutableStateOf<File?>(null) }
    var isExporting by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    val bridePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val bmp = withContext(Dispatchers.IO) { WeddingMontageExporter.loadScaledBitmap(context, uri) }
                if (bmp != null) {
                    brideBitmap = bmp
                    statusMessage = "عکس عروس با موفقیت بارگذاری شد."
                }
            }
        }
    }

    val groomPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val bmp = withContext(Dispatchers.IO) { WeddingMontageExporter.loadScaledBitmap(context, uri) }
                if (bmp != null) {
                    groomBitmap = bmp
                    statusMessage = "عکس داماد با موفقیت بارگذاری شد."
                }
            }
        }
    }

    // Re-render live preview bitmap off the main thread whenever inputs change
    LaunchedEffect(config, brideBitmap, groomBitmap) {
        previewBitmap = withContext(Dispatchers.Default) {
            WeddingMontageExporter.renderMontageBitmap(
                config = config,
                brideBitmap = brideBitmap,
                groomBitmap = groomBitmap,
                width = 720,
                height = 900,
            )
        }
    }

    fun exportAndThen(onReady: (File) -> Unit) {
        if (isExporting) return
        isExporting = true
        scope.launch {
            val file = runCatching {
                withContext(Dispatchers.IO) {
                    val outFile = WeddingMontageExporter.exportMontagePng(
                        context = context,
                        config = config,
                        brideBitmap = brideBitmap,
                        groomBitmap = groomBitmap,
                    )
                    com.example.afrina.core.media.GalleryMediaStoreExporter.savePngToGallery(context, outFile)
                    outFile
                }
            }.getOrNull()
            isExporting = false
            if (file != null) {
                lastExportedFile = file
                statusMessage = "پوستر عروس و داماد در گالری (Pictures/Afrina) ذخیره شد."
                onReady(file)
            } else {
                statusMessage = "ذخیره فایل با خطا مواجه شد؛ دوباره تلاش کنید."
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
                            text = "استودیوی مونتاژ عروس و داماد",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "ویژه مزون‌ها، تالارها و سالن‌های زیبایی",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("wedding_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "بازگشت",
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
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
            // 1. Live Montage Preview Card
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
                        Text(
                            text = "پیش‌نمایش زنده مونتاژ",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        StatusPill(
                            label = config.scene.titleFa,
                            color = AfrinaPalette.TerracottaCopper,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(4f / 5f)
                            .clip(RoundedCornerShape(16.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        previewBitmap?.let { bmp ->
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "پیش‌نمایش مونتاژ عروس و داماد",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("wedding_preview_image"),
                            )
                        }
                    }
                }
            }

            // 2. Photo Picker Buttons (Zero-permission PickVisualMedia)
            item {
                AfrinaSurfaceCard(
                    modifier = Modifier
                        .widthIn(max = 720.dp)
                        .fillMaxWidth(),
                ) {
                    Text(
                        text = "۱. انتخاب عکس عروس و داماد از گالری",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = {
                                bridePicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("pick_bride_photo_button"),
                        ) {
                            Icon(Icons.Outlined.PhotoLibrary, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(if (brideBitmap == null) "انتخاب عروس" else "تغییر عروس")
                        }
                        if (brideBitmap != null) {
                            IconButton(
                                onClick = { brideBitmap = null },
                                modifier = Modifier.testTag("clear_bride_photo_button"),
                            ) {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = "حذف عکس عروس")
                            }
                        }
                        Button(
                            onClick = {
                                groomPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("pick_groom_photo_button"),
                        ) {
                            Icon(Icons.Outlined.PhotoLibrary, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(if (groomBitmap == null) "انتخاب داماد" else "تغییر داماد")
                        }
                        if (groomBitmap != null) {
                            IconButton(
                                onClick = { groomBitmap = null },
                                modifier = Modifier.testTag("clear_groom_photo_button"),
                            ) {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = "حذف عکس داماد")
                            }
                        }
                    }
                }
            }

            // 3. Scene Selector (4 Wedding Scenes)
            item {
                AfrinaSurfaceCard(
                    modifier = Modifier
                        .widthIn(max = 720.dp)
                        .fillMaxWidth(),
                ) {
                    Text(
                        text = "۲. انتخاب صحنه مراسم",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        WeddingSceneType.entries.forEach { scene ->
                            val selected = config.scene == scene
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    config = config.copy(
                                        scene = scene,
                                        romanticCaption = scene.defaultCaptionFa,
                                    )
                                },
                                label = { Text(scene.titleFa) },
                                leadingIcon = if (selected) {
                                    { Icon(Icons.Outlined.Favorite, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                } else {
                                    null
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("wedding_scene_${scene.id}"),
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = config.scene.subtitleFa,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // 4. Attire Styling + Framing Sliders
            item {
                AfrinaSurfaceCard(
                    modifier = Modifier
                        .widthIn(max = 720.dp)
                        .fillMaxWidth(),
                ) {
                    Text(
                        text = "۳. استایل لباس عروس و داماد و تنظیم قاب",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("لباس عروس", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        BrideAttireOption.entries.forEach { option ->
                            FilterChip(
                                selected = config.brideAttire == option,
                                onClick = { config = config.copy(brideAttire = option) },
                                label = { Text(option.labelFa) },
                                modifier = Modifier.minimumInteractiveComponentSize(),
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("استایل داماد", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        GroomAttireOption.entries.forEach { option ->
                            FilterChip(
                                selected = config.groomAttire == option,
                                onClick = { config = config.copy(groomAttire = option) },
                                label = { Text(option.labelFa) },
                                modifier = Modifier.minimumInteractiveComponentSize(),
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("اندازه پرتره‌ها", style = MaterialTheme.typography.labelMedium)
                    Slider(
                        value = config.portraitScale,
                        onValueChange = { config = config.copy(portraitScale = it) },
                        valueRange = 0.78f..1.20f,
                    )
                    Text("فاصله کنار هم ایستادن عروس و داماد", style = MaterialTheme.typography.labelMedium)
                    Slider(
                        value = config.coupleSpacing,
                        onValueChange = { config = config.copy(coupleSpacing = it) },
                        valueRange = 0.14f..0.28f,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(
                            selected = config.showSparkles,
                            onClick = { config = config.copy(showSparkles = !config.showSparkles) },
                            label = { Text("جرقه و گلبرگ") },
                            leadingIcon = { Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        )
                        FilterChip(
                            selected = config.showFloralFrame,
                            onClick = { config = config.copy(showFloralFrame = !config.showFloralFrame) },
                            label = { Text("قاب طلایی") },
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        )
                        FilterChip(
                            selected = config.showAttireBadge,
                            onClick = { config = config.copy(showAttireBadge = !config.showAttireBadge) },
                            label = { Text("نشان لباس") },
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        )
                    }
                }
            }

            // 5. Couple Names, Date, Watermark & Caption
            item {
                AfrinaSurfaceCard(
                    modifier = Modifier
                        .widthIn(max = 720.dp)
                        .fillMaxWidth(),
                ) {
                    Text(
                        text = "۴. مشخصات عروس، داماد و واترمارک کسب‌وکار",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = config.brideName,
                            onValueChange = { config = config.copy(brideName = it) },
                            label = { Text("نام عروس") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("bride_name_input"),
                        )
                        OutlinedTextField(
                            value = config.groomName,
                            onValueChange = { config = config.copy(groomName = it) },
                            label = { Text("نام داماد") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("groom_name_input"),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = config.weddingDate,
                            onValueChange = { config = config.copy(weddingDate = it) },
                            label = { Text("تاریخ مراسم") },
                            singleLine = true,
                            modifier = Modifier.weight(0.45f),
                        )
                        OutlinedTextField(
                            value = config.venueOrMaisonWatermark,
                            onValueChange = { config = config.copy(venueOrMaisonWatermark = it) },
                            label = { Text("نام تالار / مزون / آرایشگاه") },
                            singleLine = true,
                            modifier = Modifier.weight(0.55f),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = config.romanticCaption,
                        onValueChange = { config = config.copy(romanticCaption = it) },
                        label = { Text("شعر یا متن عاشقانه زیر پوستر") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            // 6. Export, Share & Video Studio Handoff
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
                                Icon(
                                    Icons.Outlined.CheckCircle,
                                    contentDescription = null,
                                    tint = AfrinaPalette.SageHealthy,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(msg, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }

                    Button(
                        onClick = { exportAndThen { } },
                        enabled = !isExporting,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("export_wedding_montage_button"),
                    ) {
                        Icon(Icons.Outlined.Download, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(if (isExporting) "در حال ساخت پوستر..." else "ذخیره پوستر عروس و داماد (PNG)")
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = {
                                exportAndThen { file ->
                                    val caption = "${config.sanitizedCoupleTitle}\n${config.romanticCaption}\n${config.venueOrMaisonWatermark}"
                                    val intent = WeddingMontageExporter.createShareIntent(context, file, caption)
                                    runCatching {
                                        context.startActivity(Intent.createChooser(intent, "اشتراک‌گذاری پوستر عروس و داماد"))
                                    }.onFailure {
                                        Toast.makeText(context, "اپلیکیشنی برای اشتراک‌گذاری یافت نشد.", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            enabled = !isExporting,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("share_wedding_montage_button"),
                        ) {
                            Icon(Icons.Outlined.Share, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("اشتراک‌گذاری")
                        }
                        OutlinedButton(
                            onClick = {
                                exportAndThen { file -> onSendToVideoStudio(file.toUri()) }
                            },
                            enabled = !isExporting,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("send_to_video_studio_button"),
                        ) {
                            Icon(Icons.Outlined.MovieCreation, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("ساخت ویدیو")
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}
