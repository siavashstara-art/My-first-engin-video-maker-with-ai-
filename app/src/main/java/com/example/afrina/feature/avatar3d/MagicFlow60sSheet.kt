package com.example.afrina.feature.avatar3d

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.afrina.core.avatar.AvatarCustomizationEngine
import com.example.afrina.core.avatar.AvatarPosterExporter
import com.example.afrina.core.avatar.BusinessStudioTemplate
import com.example.afrina.core.avatar.BusinessStudioTemplates
import com.example.afrina.core.avatar.ExportedPosterResult
import com.example.afrina.core.model.AfrinaPersona
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 60-Second Magic Flow Sheet:
 * 1. Choose an Iranian business preset (Salon, Gym, Boutique, Academy, Clinic, Online Store)
 * 2. Optionally pick a gallery outfit photo (zero broad storage permissions via Photo Picker)
 * 3. Apply look to Madam Nafas & export a real PNG poster
 * 4. Jump straight into local MP4 Video Studio with the poster loaded
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MagicFlow60sSheet(
    isFa: Boolean,
    engine: AvatarCustomizationEngine,
    onDismiss: () -> Unit,
    onOpen3DStudio: () -> Unit = {},
    onSendPosterToVideo: (Uri) -> Unit,
    onCaptureLive3dSnapshot: (suspend () -> Bitmap?)? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedTemplate by remember { mutableStateOf(BusinessStudioTemplates.all.first()) }
    var headline by remember(selectedTemplate) { mutableStateOf(selectedTemplate.headlineFa) }
    var cta by remember(selectedTemplate) { mutableStateOf(selectedTemplate.ctaFa) }
    var pickedGalleryUri by remember { mutableStateOf<String?>(null) }
    var isExporting by remember { mutableStateOf(false) }
    var exportedResult by remember { mutableStateOf<ExportedPosterResult?>(null) }
    var exportedPreview by remember { mutableStateOf<Bitmap?>(null) }
    var statusError by remember { mutableStateOf<String?>(null) }

    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pickedGalleryUri = uri.toString()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(
                        text = if (isFa) "جریان جادویی ۶۰ ثانیه‌ای" else "60-Second Magic Flow",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = if (isFa) {
                            "قالب صنفی ← لباس اختیاری گالری ← پوستر واقعی PNG ← استودیوی ویدیو MP4"
                        } else {
                            "Business preset → optional gallery outfit → real PNG poster → MP4 Video Studio"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Text(
                text = if (isFa) "۱. قالب صنفی خود را انتخاب کنید:" else "1. Choose your business preset:",
                style = MaterialTheme.typography.labelLarge,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                BusinessStudioTemplates.all.forEach { tpl: BusinessStudioTemplate ->
                    FilterChip(
                        selected = selectedTemplate.id == tpl.id,
                        onClick = {
                            selectedTemplate = tpl
                            exportedResult = null
                            exportedPreview = null
                            statusError = null
                        },
                        label = { Text(if (isFa) tpl.titleFa else tpl.titleEn) },
                        modifier = Modifier.testTag("magic_tpl_${tpl.id}"),
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = selectedTemplate.subtitleFa,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "${if (isFa) "صحنه:" else "Scene:"} ${selectedTemplate.environment.labelFa} • ${selectedTemplate.posterFormat.labelFa}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            OutlinedTextField(
                value = headline,
                onValueChange = { headline = it },
                label = { Text(if (isFa) "تیتر اصلی پوستر" else "Poster Headline") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("magic_headline_input"),
            )
            OutlinedTextField(
                value = cta,
                onValueChange = { cta = it },
                label = { Text(if (isFa) "فراخوان اقدام (CTA / قیمت / تماس)" else "Call To Action") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("magic_cta_input"),
            )

            OutlinedButton(
                onClick = {
                    galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("magic_pick_outfit_button"),
            ) {
                Icon(Icons.Default.PhotoLibrary, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(
                    if (pickedGalleryUri != null) {
                        if (isFa) "عکس لباس از گالری انتخاب شد (تغییر)" else "Gallery outfit selected (Change)"
                    } else {
                        if (isFa) "۲. انتخاب عکس لباس از گالری (اختیاری)" else "2. Pick outfit photo from gallery (optional)"
                    }
                )
            }

            Button(
                onClick = {
                    if (isExporting) return@Button
                    isExporting = true
                    statusError = null
                    scope.launch {
                        val updatedState = BusinessStudioTemplates.applyToAvatarEngine(
                            engine = engine,
                            template = selectedTemplate,
                            persona = AfrinaPersona.NAFAS,
                            customGalleryOutfitUri = pickedGalleryUri,
                        )
                        if (updatedState == null) {
                            statusError = if (isFa) "خطا در اعمال قالب روی نفس" else "Failed to apply template"
                            isExporting = false
                            return@launch
                        }
                        val snapshot = onCaptureLive3dSnapshot?.invoke()
                        val result = AvatarPosterExporter.exportPosterPng(
                            context = context,
                            state = updatedState,
                            brandOrHeadline = headline.ifBlank { selectedTemplate.headlineFa },
                            subtitleOrCta = cta.ifBlank { selectedTemplate.ctaFa },
                            format = selectedTemplate.posterFormat,
                            liveAvatarSnapshot = snapshot,
                        )
                        result.onSuccess { exported ->
                            exportedResult = exported
                            exportedPreview = withContext(Dispatchers.IO) {
                                runCatching { BitmapFactory.decodeFile(exported.file.absolutePath) }.getOrNull()
                            }
                        }.onFailure { err ->
                            statusError = err.message ?: "Export error"
                        }
                        isExporting = false
                    }
                },
                enabled = !isExporting,
                modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("magic_generate_poster_button"),
            ) {
                if (isExporting) {
                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.width(18.dp).height(18.dp))
                    Spacer(Modifier.width(8.dp))
                } else {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                }
                Text(if (isFa) "۳. اعمال روی نفس و ساخت پوستر واقعی PNG" else "3. Apply & Export Real PNG Poster")
            }

            statusError?.let { err ->
                Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }

            exportedResult?.let { done ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF2E7D32))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (isFa) {
                                    "پوستر واقعی ساخته شد (${done.widthPx}×${done.heightPx})"
                                } else {
                                    "Real PNG Poster Ready (${done.widthPx}×${done.heightPx})"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        exportedPreview?.let { bmp ->
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Exported Poster Preview",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(220.dp)
                                    .clip(RoundedCornerShape(10.dp)),
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Button(
                                onClick = {
                                    onDismiss()
                                    onSendPosterToVideo(done.uri)
                                },
                                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("magic_send_to_video_button"),
                            ) {
                                Icon(Icons.Default.MovieCreation, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text(if (isFa) "۴. ساخت ویدیو MP4" else "4. Make MP4 Video", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = {
                                    onDismiss()
                                    onOpen3DStudio()
                                },
                                modifier = Modifier.minimumInteractiveComponentSize(),
                            ) {
                                Text(if (isFa) "استودیو ۳بعدی" else "3D Studio", maxLines = 1)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
