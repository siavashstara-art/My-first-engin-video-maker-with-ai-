package com.example.afrina.feature.social

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.afrina.core.authority.SocialPlatform
import com.example.afrina.core.designsystem.AfrinaPalette
import com.example.afrina.core.designsystem.AfrinaSurfaceCard
import com.example.afrina.core.designsystem.MonoChip
import com.example.afrina.core.designsystem.StatusPill
import com.example.afrina.core.factory.ContentDeliverableType
import com.example.afrina.core.factory.ProductionMode
import com.example.afrina.core.social.PublishingMode
import com.example.afrina.core.social.SocialPublishState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SocialAndFactoryScreen(
    uiState: SocialAndFactoryUiState,
    onSelectTab: (Int) -> Unit,
    onSelectDeliverableType: (ContentDeliverableType) -> Unit,
    onSelectProductionMode: (ProductionMode) -> Unit,
    onSelectPublishingMode: (PublishingMode) -> Unit,
    onSelectPlatform: (SocialPlatform) -> Unit,
    onSetMicrophonePermission: (Boolean) -> Unit,
    onStartVoiceRecording: () -> Unit,
    onStopVoiceAndSubmit: (String?, String) -> Unit,
    onCreateContentFromCommand: (String, Boolean) -> Unit,
    onExportJobMp4: (String) -> Unit,
    onStageJobToSocial: (String, String) -> Unit,
    onSearchMedia: (com.example.afrina.core.factory.AssetSourceKind, String) -> Unit,
    onConnectSocialAccount: (SocialPlatform, String, String, Boolean) -> Unit,
    onApproveSocialItem: (String, Boolean) -> Unit,
    onPublishSocialItem: (String) -> Unit,
    onTriggerEmergencyStop: () -> Unit,
    onResumeWorkflows: () -> Unit,
    onPhotoUrisPicked: (List<android.net.Uri>) -> Unit,
    onStartCreatorVocalRecording: (String) -> Unit = {},
    onStopCreatorVocalRecording: (String) -> Unit = {},
    onSynthesizeStudioDubbing: (String) -> Unit = {},
    onAuditMusicCopyright: (String) -> Unit = {},
    onCreateWhiteLabelTwinOrder: (String, String, com.example.afrina.core.persona.AfrinaEditionTier, String) -> Unit = { _, _, _, _ -> },
    onCreateEnterpriseClientProject: (String, String, com.example.afrina.core.factory.ClientProjectType, String) -> Unit = { _, _, _, _ -> },
    onRunNafasSpecialistQuery: (com.example.afrina.core.nafas.NafasSpecialistDomain, String, com.example.afrina.core.persona.AfrinaEditionTier) -> Unit = { _, _, _ -> },
    onCreateSalesReel60s: (String, String, String, Boolean) -> Unit = { _, _, _, _ -> },
    onTranslateAndDubEnglish: (String, String?) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var commandInput by remember { mutableStateOf("") }
    var accountHandleInput by remember { mutableStateOf("") }
    var accountSecretInput by remember { mutableStateOf("") }
    var mediaSearchQuery by remember { mutableStateOf("") }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 10),
    ) { uris ->
        if (uris.isNotEmpty()) onPhotoUrisPicked(uris)
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        onSetMicrophonePermission(granted)
        if (granted) onStartVoiceRecording()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("social_and_factory_screen"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Security,
                        contentDescription = null,
                        tint = if (uiState.emergencyState.globalPublishingPaused) AfrinaPalette.RustAlert else AfrinaPalette.SageHealthy,
                    )
                    Text(
                        text = if (uiState.emergencyState.globalPublishingPaused) "توقف اضطراری فعال است" else "کارخانه محتوا و سوشال هاب امن",
                        style = MaterialTheme.typography.titleSmall,
                    )
                }
                Button(
                    onClick = {
                        if (uiState.emergencyState.globalPublishingPaused) {
                            onResumeWorkflows()
                        } else {
                            onTriggerEmergencyStop()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (uiState.emergencyState.globalPublishingPaused) AfrinaPalette.SageHealthy else AfrinaPalette.RustAlert,
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("emergency_stop_all_button"),
                ) {
                    Icon(
                        imageVector = if (uiState.emergencyState.globalPublishingPaused) Icons.Outlined.CheckCircle else Icons.Outlined.Warning,
                        contentDescription = null,
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(if (uiState.emergencyState.globalPublishingPaused) "ازسرگیری انتشار" else "توقف انتشار (Emergency)")
                }
            }

            uiState.feedbackMessage?.let { msg ->
                AfrinaSurfaceCard(
                    highlightColor = AfrinaPalette.TerracottaCopper,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(text = msg, style = MaterialTheme.typography.bodySmall)
                }
            }

            ScrollableTabRow(
                selectedTabIndex = uiState.selectedTab,
                edgePadding = 0.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Tab(
                    selected = uiState.selectedTab == 0,
                    onClick = { onSelectTab(0) },
                    text = { Text("ساخت سریع ریلز و استوری") },
                    modifier = Modifier.testTag("tab_reels_story"),
                )
                Tab(
                    selected = uiState.selectedTab == 1,
                    onClick = { onSelectTab(1) },
                    text = { Text("کارخانه محتوا و کپی‌رایت") },
                    modifier = Modifier.testTag("tab_content_factory"),
                )
                Tab(
                    selected = uiState.selectedTab == 2,
                    onClick = { onSelectTab(2) },
                    text = { Text("سوشال هاب (اینستا/یوتیوب/تلگرام)") },
                    modifier = Modifier.testTag("tab_social_hub"),
                )
                Tab(
                    selected = uiState.selectedTab == 3,
                    onClick = { onSelectTab(3) },
                    text = { Text("مجوزها و UAPS") },
                    modifier = Modifier.testTag("tab_uaps"),
                )
                Tab(
                    selected = uiState.selectedTab == 4,
                    onClick = { onSelectTab(4) },
                    text = { Text("کارخانه AI و ۹ حوزه نفس") },
                    modifier = Modifier.testTag("tab_ai_factory_governance"),
                )
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            when (uiState.selectedTab) {
                0 -> ReelsAndStoryStudioTab(
                    uiState = uiState,
                    commandInput = commandInput,
                    onCommandChanged = { commandInput = it },
                    onSelectDeliverableType = onSelectDeliverableType,
                    onSelectPlatform = onSelectPlatform,
                    onPickPhotos = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onStartVoice = {
                        val hasPermission = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                        if (!hasPermission) {
                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        } else {
                            onStartVoiceRecording()
                        }
                    },
                    onStopVoice = { onStopVoiceAndSubmit(null, commandInput) },
                    onSubmitText = {
                        if (commandInput.isNotBlank()) {
                            onCreateContentFromCommand(commandInput, false)
                            commandInput = ""
                        }
                    },
                    onExportMp4 = onExportJobMp4,
                    onStageToSocial = onStageJobToSocial,
                    socialAccounts = uiState.socialAccounts,
                    onStartCreatorVocalRecording = onStartCreatorVocalRecording,
                    onStopCreatorVocalRecording = onStopCreatorVocalRecording,
                    onSynthesizeStudioDubbing = onSynthesizeStudioDubbing,
                    onAuditMusicCopyright = onAuditMusicCopyright,
                    onCreateSalesReel60s = onCreateSalesReel60s,
                )

                1 -> ContentFactoryTab(
                    uiState = uiState,
                    mediaSearchQuery = mediaSearchQuery,
                    onQueryChanged = { mediaSearchQuery = it },
                    onSelectProductionMode = onSelectProductionMode,
                    onSearchMedia = onSearchMedia,
                    onExportMp4 = onExportJobMp4,
                    onTranslateAndDubEnglish = onTranslateAndDubEnglish,
                )

                2 -> SocialHubTab(
                    uiState = uiState,
                    handleInput = accountHandleInput,
                    onHandleChanged = { accountHandleInput = it },
                    secretInput = accountSecretInput,
                    onSecretChanged = { accountSecretInput = it },
                    onConnectAccount = { platform, handle, secret, pro ->
                        onConnectSocialAccount(platform, handle, secret, pro)
                        accountHandleInput = ""
                        accountSecretInput = ""
                    },
                    onApproveItem = onApproveSocialItem,
                    onPublishItem = onPublishSocialItem,
                )

                3 -> UapsGovernanceTab(
                    uiState = uiState,
                )

                else -> AiFactoryAndNafasDomainsTab(
                    uiState = uiState,
                    onCreateWhiteLabelTwinOrder = onCreateWhiteLabelTwinOrder,
                    onCreateEnterpriseClientProject = onCreateEnterpriseClientProject,
                    onRunNafasSpecialistQuery = onRunNafasSpecialistQuery,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReelsAndStoryStudioTab(
    uiState: SocialAndFactoryUiState,
    commandInput: String,
    onCommandChanged: (String) -> Unit,
    onSelectDeliverableType: (ContentDeliverableType) -> Unit,
    onSelectPlatform: (SocialPlatform) -> Unit,
    onPickPhotos: () -> Unit,
    onStartVoice: () -> Unit,
    onStopVoice: () -> Unit,
    onSubmitText: () -> Unit,
    onExportMp4: (String) -> Unit,
    onStageToSocial: (String, String) -> Unit,
    socialAccounts: List<com.example.afrina.core.social.SocialAccountProfile>,
    onStartCreatorVocalRecording: (String) -> Unit,
    onStopCreatorVocalRecording: (String) -> Unit,
    onSynthesizeStudioDubbing: (String) -> Unit,
    onAuditMusicCopyright: (String) -> Unit,
    onCreateSalesReel60s: (String, String, String, Boolean) -> Unit,
) {
    var salesProductInput by remember { mutableStateOf("") }
    var salesOfferInput by remember { mutableStateOf("") }
    var salesCtaInput by remember { mutableStateOf("همین الان عدد ۱ را دایرکت بفرست یا از لینک بیو سفارش بده!") }
    var salesAutoDubbing by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("reels_story_studio_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("انتخاب قالب خروجی (9:16 عمودی یا 16:9 افقی):", style = MaterialTheme.typography.titleSmall)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ContentDeliverableType.entries.forEach { type ->
                        val selected = uiState.deliverableType == type
                        OutlinedButton(
                            onClick = { onSelectDeliverableType(type) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("deliverable_pill_${type.name}"),
                        ) {
                            if (selected) {
                                Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                            }
                            Text(type.displayNameFa)
                        }
                    }
                }
            }
        }

        item {
            AfrinaSurfaceCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sales_reel_60s_card"),
                highlightColor = AfrinaPalette.TerracottaCopper,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "استودیوی اختصاصی ریلز فروش ۶۰ ثانیه‌ای",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                    )
                    StatusPill(
                        label = "۶۰ ثانیه • ۵ صحنه",
                        color = AfrinaPalette.TerracottaCopper,
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "ساخت خودکار سناریوی ۵ مرحله‌ای فروش (قلاب ← معرفی ← مزیت ← پیشنهاد ← CTA) + زیرنویس SRT و خروجی ۹:۱۶ عمودی",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = salesProductInput,
                    onValueChange = { salesProductInput = it },
                    label = { Text("نام محصول یا خدمت (مثلاً دوره هوش مصنوعی / ست مراقبت پوست)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sales_reel_product_input"),
                )
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = salesOfferInput,
                    onValueChange = { salesOfferInput = it },
                    label = { Text("پیشنهاد ویژه، قیمت یا تضمین (اختیاری)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sales_reel_offer_input"),
                )
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = salesCtaInput,
                    onValueChange = { salesCtaInput = it },
                    label = { Text("فراخوان به اقدام پایانی (CTA)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sales_reel_cta_input"),
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(
                        onClick = { salesAutoDubbing = !salesAutoDubbing },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("sales_reel_auto_dub_button"),
                    ) {
                        if (salesAutoDubbing) {
                            Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                        }
                        Text(if (salesAutoDubbing) "دوبله استودیویی فعال" else "دوبله خودکار ۶۰s")
                    }
                    Button(
                        onClick = {
                            if (salesProductInput.isNotBlank()) {
                                onCreateSalesReel60s(
                                    salesProductInput,
                                    salesOfferInput,
                                    salesCtaInput,
                                    salesAutoDubbing,
                                )
                                salesProductInput = ""
                                salesOfferInput = ""
                            }
                        },
                        enabled = salesProductInput.isNotBlank() && !uiState.isProcessing,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("sales_reel_60s_generate_button"),
                    ) {
                        Icon(Icons.Outlined.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("تولید ریلز فروش ۶۰ ثانیه‌ای")
                    }
                }
            }
        }

        item {
            AfrinaSurfaceCard(
                modifier = Modifier.fillMaxWidth(),
                highlightColor = if (uiState.isVoiceListening) AfrinaPalette.RustAlert else MaterialTheme.colorScheme.primary,
            ) {
                Text("ساخت هوشمند ریلز و استوری با صدا یا دستور متنی", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Button(
                        onClick = {
                            if (uiState.isVoiceListening) onStopVoice() else onStartVoice()
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (uiState.isVoiceListening) AfrinaPalette.RustAlert else MaterialTheme.colorScheme.primary,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("studio_voice_mic_button"),
                    ) {
                        Icon(
                            imageVector = if (uiState.isVoiceListening) Icons.Filled.Stop else Icons.Filled.Mic,
                            contentDescription = null,
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(if (uiState.isVoiceListening) "پایان صحبت و تولید" else "صحبت با میکروفون")
                    }

                    OutlinedButton(
                        onClick = onPickPhotos,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("studio_pick_photos_button"),
                    ) {
                        Icon(Icons.Outlined.PhotoLibrary, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("تصاویر (${uiState.selectedPhotoUris.size})")
                    }
                }

                if (uiState.isVoiceListening && uiState.livePartialTranscript.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "در حال شنیدن: ${uiState.livePartialTranscript}",
                        style = MaterialTheme.typography.bodySmall,
                        color = AfrinaPalette.OchreWarning,
                    )
                }

                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = commandInput,
                        onValueChange = onCommandChanged,
                        label = { Text("مثال: یک ریلز ۳۰ ثانیه‌ای برای معرفی محصول با زیرنویس فارسی...") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("studio_command_input"),
                    )
                    Button(
                        onClick = onSubmitText,
                        enabled = commandInput.isNotBlank() && !uiState.isProcessing,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("studio_create_reel_story_button"),
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = null)
                    }
                }

                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            onSelectDeliverableType(ContentDeliverableType.SALES_REEL_60S)
                            onCommandChanged("یه ریلز فروش ۶۰ ثانیه‌ای پرقدرت با قلاب، مزیت، پیشنهاد ویژه و CTA بساز")
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("preset_sales_reel_60s_button"),
                    ) {
                        Text("🛍️ ریلز فروش ۶۰ ثانیه‌ای")
                    }
                    OutlinedButton(
                        onClick = { onCommandChanged("یه ریلز ۳۰ ثانیه‌ای جذاب برای معرفی اپلیکیشن آفرینا بساز") },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text("✨ ریلز معرفی آفرینا")
                    }
                    OutlinedButton(
                        onClick = { onCommandChanged("یک استوری ۱۵ ثانیه‌ای با کپشن و هشتگ وایرال بساز") },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text("⚡ استوری وایرال")
                    }
                }

                // Creative Feature: Trending Templates & AI Engagement Predictor
                Spacer(Modifier.height(12.dp))
                AfrinaSurfaceCard(
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "✨ قالب‌های ترند آماده و پیش‌بینی نرخ تعامل (هوش مصنوعی)",
                            style = MaterialTheme.typography.titleSmall,
                            color = AfrinaPalette.EmeraldNeon
                        )
                        Text(
                            text = "انتخاب سریع الگوهای پربازدید اینستاگرام و تلگرام با تحلیل هوشمند پیش از انتشار:",
                            style = MaterialTheme.typography.bodySmall
                        )

                        var activeEngagementResult by remember { mutableStateOf<com.example.afrina.core.factory.EngagementPredictionResult?>(null) }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            com.example.afrina.core.factory.TrendingTemplatesEngine.presets.forEach { preset ->
                                OutlinedButton(
                                    onClick = {
                                        onSelectDeliverableType(preset.deliverableType)
                                        onCommandChanged(preset.samplePrompt)
                                        activeEngagementResult = com.example.afrina.core.factory.EngagementPredictorEngine.analyze(
                                            topic = preset.samplePrompt,
                                            deliverableType = preset.deliverableType,
                                            caption = preset.subtitleFa,
                                            scriptLength = 30
                                        )
                                    },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text("${preset.badgeFa} ${preset.titleFa}")
                                }
                            }
                        }

                        Button(
                            onClick = {
                                val topicText = if (commandInput.isBlank()) "محتوای ویژه اینستاگرام و تلگرام" else commandInput
                                activeEngagementResult = com.example.afrina.core.factory.EngagementPredictorEngine.analyze(
                                    topic = topicText,
                                    deliverableType = uiState.selectedDeliverableType,
                                    caption = commandInput,
                                    scriptLength = 45
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("ai_engagement_predict_button")
                        ) {
                            Text("📊 تحلیل هوشمند و پیش‌بینی امتیاز وایرال شدن")
                        }

                        activeEngagementResult?.let { result ->
                            Spacer(Modifier.height(4.dp))
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text("امتیاز تعامل: ${result.score}/100 (${result.viralPotentialFa})", style = MaterialTheme.typography.labelLarge, color = AfrinaPalette.EmeraldNeon)
                                Text("پیش‌بینی بازدید: ${result.predictedReachTier}", style = MaterialTheme.typography.bodySmall)
                                Text("زمان انتشار طلایی: ${result.bestPostingTimeFa}", style = MaterialTheme.typography.bodySmall)
                                result.recommendationsFa.forEach { rec ->
                                    Text("• $rec", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Text("خروجی‌ها و پروژه‌های آماده رندر و انتشار:", style = MaterialTheme.typography.titleMedium)
        }

        if (uiState.jobs.isEmpty()) {
            item {
                AfrinaSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Text("هنوز پروژه‌ای در کارخانه محتوا ایجاد نشده است. از بالا دستور صوتی یا متنی خود را وارد کنید.", style = MaterialTheme.typography.bodyMedium)
                }
            }
        } else {
            items(uiState.jobs, key = { it.jobId }) { job ->
                AfrinaSurfaceCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("factory_job_card_${job.jobId}"),
                    highlightColor = if (job.status == com.example.afrina.core.factory.FactoryJobStatus.COMPLETED) AfrinaPalette.SageHealthy else AfrinaPalette.TerracottaCopper,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = job.title, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "${job.deliverableType.displayNameFa} • ${job.targetPlatform.displayNameFa} • ${job.scriptGenerationOrigin}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        StatusPill(
                            label = job.status.displayNameFa,
                            color = if (job.status == com.example.afrina.core.factory.FactoryJobStatus.COMPLETED) AfrinaPalette.SageHealthy else AfrinaPalette.OchreWarning,
                        )
                    }

                    job.scriptPlan?.let { script ->
                        val totalDurationSec = (script.scenes.sumOf { it.durationMs } / 1_000L).coerceAtLeast(0L)
                        Spacer(Modifier.height(8.dp))
                        Text(text = script.centralMessage, style = MaterialTheme.typography.bodySmall)
                        Spacer(Modifier.height(4.dp))
                        MonoChip(text = "${script.scenes.size} صحنه • ${totalDurationSec} ثانیه • ${job.deliverableType.formatLabel}")
                    }

                    job.localization?.let { loc ->
                        Spacer(Modifier.height(6.dp))
                        MonoChip(text = "زیرنویس SRT آماده (${loc.subtitleSrt.take(40)}...)")
                    }

                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = { onExportMp4(job.jobId) },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("factory_export_mp4_button_${job.jobId}"),
                        ) {
                            Icon(Icons.Outlined.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("رندر MP4 عمودی")
                        }

                        if (socialAccounts.isNotEmpty()) {
                            OutlinedButton(
                                onClick = { onStageToSocial(job.jobId, socialAccounts.first().accountId) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("factory_stage_social_button_${job.jobId}"),
                            ) {
                                Icon(Icons.Outlined.Share, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("سوشال هاب")
                            }
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        val isRecordingThisJob = uiState.isVocalRecording && uiState.activeRecordingJobId == job.jobId
                        OutlinedButton(
                            onClick = {
                                if (isRecordingThisJob) {
                                    onStopCreatorVocalRecording(job.jobId)
                                } else {
                                    onStartCreatorVocalRecording(job.jobId)
                                }
                            },
                            colors = if (isRecordingThisJob) ButtonDefaults.outlinedButtonColors(contentColor = AfrinaPalette.RustAlert) else ButtonDefaults.outlinedButtonColors(),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("factory_vocal_record_button_${job.jobId}"),
                        ) {
                            Icon(if (isRecordingThisJob) Icons.Filled.Stop else Icons.Filled.Mic, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text(if (isRecordingThisJob) "توقف ضبط" else "ضبط صدای من")
                        }

                        OutlinedButton(
                            onClick = { onSynthesizeStudioDubbing(job.jobId) },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("factory_dubbing_button_${job.jobId}"),
                        ) {
                            Text("دوبله و زیرنویس")
                        }

                        OutlinedButton(
                            onClick = { onAuditMusicCopyright(job.jobId) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("factory_copyright_audit_button_${job.jobId}"),
                        ) {
                            Text("کپی‌رایت")
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ContentFactoryTab(
    uiState: SocialAndFactoryUiState,
    mediaSearchQuery: String,
    onQueryChanged: (String) -> Unit,
    onSelectProductionMode: (ProductionMode) -> Unit,
    onSearchMedia: (com.example.afrina.core.factory.AssetSourceKind, String) -> Unit,
    onExportMp4: (String) -> Unit,
    onTranslateAndDubEnglish: (String, String?) -> Unit,
) {
    var englishTranscriptInput by remember { mutableStateOf("") }
    var selectedRemixAssetId by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("content_factory_tab_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Text("حالت‌های تولید و جستجوی رسانه بدون کپی‌رایت (YouTube CC, Wikimedia, Archive, Pixabay):", style = MaterialTheme.typography.titleMedium)
        }

        item {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ProductionMode.entries.forEach { mode ->
                    val selected = uiState.productionMode == mode
                    OutlinedButton(
                        onClick = { onSelectProductionMode(mode) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        if (selected) {
                            Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                        }
                        Text(mode.displayNameFa)
                    }
                }
            }
        }

        item {
            AfrinaSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Text("جستجوی منابع دارای مجوز CC / بدون کپی‌رایت:", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(4.dp))
                Text(
                    "ویدیوهای Creative Commons یوتیوب یا منابع ویکی‌مدیا/آرشیو را با بررسی خودکار لایسنس جستجو کنید.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = mediaSearchQuery,
                    onValueChange = onQueryChanged,
                    label = { Text("عبارت جستجو (مثلاً AI technology, Nature documentary)...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = { onSearchMedia(com.example.afrina.core.factory.AssetSourceKind.YOUTUBE_AUDIO_LIBRARY, mediaSearchQuery) },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("search_youtube_cc_button"),
                    ) {
                        Text("یوتیوب CC")
                    }
                    Button(
                        onClick = { onSearchMedia(com.example.afrina.core.factory.AssetSourceKind.WIKIMEDIA_COMMONS, mediaSearchQuery) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text("ویکی‌مدیا")
                    }
                    OutlinedButton(
                        onClick = { onSearchMedia(com.example.afrina.core.factory.AssetSourceKind.INTERNET_ARCHIVE, mediaSearchQuery) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text("آرشیو آزاد")
                    }
                    OutlinedButton(
                        onClick = { onSearchMedia(com.example.afrina.core.factory.AssetSourceKind.PIXABAY, mediaSearchQuery) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text("پیکسابای")
                    }
                }
            }
        }

        item {
            AfrinaSurfaceCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("youtube_cc_remix_dub_card"),
                highlightColor = AfrinaPalette.SageHealthy,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "ریمیکس، ترجمه فارسی، زیرنویس SRT و صداگذاری",
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f),
                    )
                    StatusPill(label = "قابل اجرا", color = AfrinaPalette.SageHealthy)
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "متن انگلیسی ویدیوی بدون کپی‌رایت یوتیوب را اینجا بگذارید (و در صورت تمایل یک دارایی CC زیر و اسلایدهای گالری را انتخاب کنید) تا سناریو، زیرنویس SRT، فایل صدا و MP4 ساخته شود. دانلود مستقیم فایل از لینک یوتیوب روی موبایل نیازمند کلیپ دانلودشده مجاز یا سرور yt-dlp است.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = englishTranscriptInput,
                    onValueChange = { englishTranscriptInput = it },
                    label = { Text("متن یا زیرنویس انگلیسی ویدیوی بدون کپی‌رایت...") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("english_remix_transcript_input"),
                )
                selectedRemixAssetId?.let { chosen ->
                    Spacer(Modifier.height(6.dp))
                    MonoChip(text = "منبع CC انتخاب‌شده: $chosen (ذکر منبع خودکار فعال)")
                }
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = {
                        if (englishTranscriptInput.isNotBlank()) {
                            onTranslateAndDubEnglish(englishTranscriptInput, selectedRemixAssetId)
                            englishTranscriptInput = ""
                        }
                    },
                    enabled = englishTranscriptInput.isNotBlank() && !uiState.isProcessing,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("remix_translate_dub_button"),
                ) {
                    Text("ساخت ریمیکس فارسی + زیرنویس SRT + صداگذاری MP4")
                }
            }
        }

        item {
            Text("دارایی‌های رسانه‌ای ثبت‌شده و بررسی کپی‌رایت:", style = MaterialTheme.typography.titleMedium)
        }

        items(uiState.assets, key = { it.assetId }) { asset ->
            AfrinaSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = asset.title,
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f),
                    )
                    StatusPill(
                        label = asset.verificationStatus.displayNameFa,
                        color = if (asset.verificationStatus == com.example.afrina.core.factory.RightsVerificationStatus.VERIFIED_COMMERCIAL_REMIX) AfrinaPalette.SageHealthy else AfrinaPalette.OchreWarning,
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "مجوز: ${asset.licenseType.displayNameFa} • سازنده: ${asset.originalCreator ?: "ناشناس"}",
                    style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.height(6.dp))
                OutlinedButton(
                    onClick = { selectedRemixAssetId = asset.assetId },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(if (selectedRemixAssetId == asset.assetId) "✓ انتخاب‌شده برای ریمیکس" else "انتخاب برای ریمیکس و ذکر منبع")
                }
            }
        }
    }
}

@Composable
private fun SocialHubTab(
    uiState: SocialAndFactoryUiState,
    handleInput: String,
    onHandleChanged: (String) -> Unit,
    secretInput: String,
    onSecretChanged: (String) -> Unit,
    onConnectAccount: (SocialPlatform, String, String, Boolean) -> Unit,
    onApproveItem: (String, Boolean) -> Unit,
    onPublishItem: (String) -> Unit,
) {
    var selectedPlatformToConnect by remember { mutableStateOf(SocialPlatform.INSTAGRAM) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("social_hub_tab_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            AfrinaSurfaceCard(
                modifier = Modifier.fillMaxWidth(),
                highlightColor = AfrinaPalette.OchreWarning,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "انتشار خودکار اینستاگرام و یوتیوب",
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f),
                    )
                    StatusPill(label = "در حال کار و تکمیل", color = AfrinaPalette.OchreWarning)
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "ربات فروش تلگرام در سرور آماده است؛ انتشار مستقیم خودکار اینستاگرام و یوتیوب در حال تکمیل (نیازمند OAuth رسمی متا/گوگل) و پلتفرم‌های داخلی (آپارات/بله/روبیکا) در «برنامه‌های آینده» قرار دارند.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item {
            Text("مدیریت حساب‌ها (فقط اینستاگرام، یوتیوب و تلگرام):", style = MaterialTheme.typography.titleMedium)
        }

        item {
            AfrinaSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Text("اتصال حساب جدید با توکن امن Keystore:", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(SocialPlatform.INSTAGRAM, SocialPlatform.YOUTUBE, SocialPlatform.TELEGRAM).forEach { plt ->
                        OutlinedButton(
                            onClick = { selectedPlatformToConnect = plt },
                        ) {
                            if (selectedPlatformToConnect == plt) {
                                Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                            }
                            Text(plt.displayNameFa)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = handleInput,
                    onValueChange = onHandleChanged,
                    label = { Text("نام کاربری یا شناسه کانال (${selectedPlatformToConnect.displayNameFa})...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = secretInput,
                    onValueChange = onSecretChanged,
                    label = { Text("توکن دسترسی / بات API (ذخیره رمزنگاری‌شده در گاوصندوق)...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = { onConnectAccount(selectedPlatformToConnect, handleInput, secretInput, true) },
                    enabled = handleInput.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                ) {
                    Text("اتصال امن حساب ${selectedPlatformToConnect.displayNameFa}")
                }
            }
        }

        item {
            Text("صف اقلام محتوا و وضعیت انتشار (سوشال هاب):", style = MaterialTheme.typography.titleMedium)
        }

        if (uiState.socialItems.isEmpty()) {
            item {
                AfrinaSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Text("هیچ قلم محتوایی برای انتشار در سوشال هاب آماده نشده است.", style = MaterialTheme.typography.bodyMedium)
                }
            }
        } else {
            items(uiState.socialItems, key = { it.itemId }) { item ->
                AfrinaSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(item.title, style = MaterialTheme.typography.titleSmall)
                        StatusPill(
                            label = item.publishState.name,
                            color = if (item.publishState == SocialPublishState.PUBLISHED) AfrinaPalette.SageHealthy else AfrinaPalette.OchreWarning,
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(item.captionText, style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (item.publishState == SocialPublishState.AWAITING_APPROVAL) {
                            Button(
                                onClick = { onApproveItem(item.itemId, true) },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            ) {
                                Text("تایید انتشار")
                            }
                        }
                        if (item.publishState == SocialPublishState.APPROVED || item.publishState == SocialPublishState.SCHEDULED) {
                            Button(
                                onClick = { onPublishItem(item.itemId) },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            ) {
                                Text("انتشار مستقیم")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UapsGovernanceTab(
    uiState: SocialAndFactoryUiState,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("uaps_governance_tab_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Text("مدیریت جامع مجوزها (UAPS) و ممیزی رمزنگاری‌شده SHA-256:", style = MaterialTheme.typography.titleMedium)
        }

        item {
            AfrinaSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Text("تعداد مجوزهای اعطایی فعال: ${uiState.clientGrants.size}", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(4.dp))
                Text("تعداد وقایع ممیزی زنجیره‌ای: ${uiState.auditRecords.size}", style = MaterialTheme.typography.bodyMedium)
            }
        }

        items(uiState.auditRecords.take(10), key = { it.auditId }) { audit ->
            AfrinaSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    MonoChip(text = audit.operation)
                    StatusPill(
                        label = audit.authorizationDecision,
                        color = if (audit.authorizationDecision == "ALLOWED" || audit.authorizationDecision == "EXECUTED") AfrinaPalette.SageHealthy else AfrinaPalette.RustAlert,
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text("منبع: ${audit.platform} / ${audit.resource}", style = MaterialTheme.typography.bodySmall)
                Text("هش ممیزی: ${audit.entryHashHex.take(24)}...", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AiFactoryAndNafasDomainsTab(
    uiState: SocialAndFactoryUiState,
    onCreateWhiteLabelTwinOrder: (String, String, com.example.afrina.core.persona.AfrinaEditionTier, String) -> Unit,
    onCreateEnterpriseClientProject: (String, String, com.example.afrina.core.factory.ClientProjectType, String) -> Unit,
    onRunNafasSpecialistQuery: (com.example.afrina.core.nafas.NafasSpecialistDomain, String, com.example.afrina.core.persona.AfrinaEditionTier) -> Unit,
) {
    var customerIdInput by remember { mutableStateOf("") }
    var brandNameInput by remember { mutableStateOf("") }
    var selectedClientTier by remember { mutableStateOf(com.example.afrina.core.persona.AfrinaEditionTier.PRO) }

    var employerNameInput by remember { mutableStateOf("") }
    var clientProjectNameInput by remember { mutableStateOf("") }
    var clientRepoInput by remember { mutableStateOf("") }
    var selectedProjectType by remember { mutableStateOf(com.example.afrina.core.factory.ClientProjectType.WEBSITE) }

    var selectedDomain by remember { mutableStateOf(com.example.afrina.core.nafas.NafasSpecialistDomain.LANGUAGE_EDUCATION) }
    var domainQueryInput by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("ai_factory_domains_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            AfrinaSurfaceCard(
                modifier = Modifier.fillMaxWidth(),
                highlightColor = AfrinaPalette.SageHealthy,
            ) {
                Text("حاکمیت غیرقابل تغییر AFRINA AI FACTORY (مستر بنیان‌گذار)", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(
                    "فقط نسخه FOUNDER_MASTER مجاز به توسعه هسته، ساخت هوش مصنوعی اکوسیستم و تولید نسخه‌های مشتریان (سقف ۱۲+) است. نسخه‌های Basic، Pro و Enterprise صرفاً مجاز به امکانات خودشان هستند.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }

        // 1. White-Label Production (Founder-Only)
        item {
            AfrinaSurfaceCard(modifier = Modifier.fillMaxWidth().testTag("factory_whitelabel_card")) {
                Text("تولید نسخه اختصاصی مشتری (فقط بنیان‌گذار • سقف محتوایی ۱۲+)", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = customerIdInput,
                    onValueChange = { customerIdInput = it },
                    label = { Text("شناسه مشتری (مثلاً acme-health)") },
                    modifier = Modifier.fillMaxWidth().testTag("factory_customer_id_input"),
                    singleLine = true,
                )
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = brandNameInput,
                    onValueChange = { brandNameInput = it },
                    label = { Text("نام برند مشتری") },
                    modifier = Modifier.fillMaxWidth().testTag("factory_brand_name_input"),
                    singleLine = true,
                )
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        com.example.afrina.core.persona.AfrinaEditionTier.BASIC,
                        com.example.afrina.core.persona.AfrinaEditionTier.PRO,
                        com.example.afrina.core.persona.AfrinaEditionTier.ENTERPRISE,
                    ).forEach { tier ->
                        OutlinedButton(
                            onClick = { selectedClientTier = tier },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("factory_tier_${tier.name}"),
                        ) {
                            Text("${if (selectedClientTier == tier) "✓ " else ""}${tier.name} (12+)")
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = {
                        if (customerIdInput.isNotBlank() && brandNameInput.isNotBlank()) {
                            onCreateWhiteLabelTwinOrder(customerIdInput, brandNameInput, selectedClientTier, "نفس • $brandNameInput")
                            customerIdInput = ""
                            brandNameInput = ""
                        }
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("create_whitelabel_order_button"),
                ) {
                    Text("ثبت سفارش و ساخت فضای ایزوله مشتری")
                }
                uiState.factorySnapshot.orders.take(3).forEach { ord ->
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "• ${ord.brandName} [${ord.editionTier.name} | ${ord.maxContentRating.name}] -> ${ord.tenantNamespace}",
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
        }

        // 2. Enterprise Isolated Client Project Sandbox
        item {
            AfrinaSurfaceCard(modifier = Modifier.fillMaxWidth().testTag("enterprise_client_dev_card")) {
                Text("فضای کاری ایزوله پروژه کارفرما (Enterprise / Custom)", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = employerNameInput,
                    onValueChange = { employerNameInput = it },
                    label = { Text("نام کارفرما / مستاجر") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = clientProjectNameInput,
                    onValueChange = { clientProjectNameInput = it },
                    label = { Text("نام وب‌سایت، فروشگاه یا اپلیکیشن کارفرما") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = clientRepoInput,
                    onValueChange = { clientRepoInput = it },
                    label = { Text("مسیر یا مخزن ایزوله پروژه کارفرما") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    com.example.afrina.core.factory.ClientProjectType.entries.forEach { pType ->
                        OutlinedButton(
                            onClick = { selectedProjectType = pType },
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text("${if (selectedProjectType == pType) "✓ " else ""}${pType.displayNameFa}")
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = {
                        if (employerNameInput.isNotBlank() && clientProjectNameInput.isNotBlank() && clientRepoInput.isNotBlank()) {
                            onCreateEnterpriseClientProject(employerNameInput, clientProjectNameInput, selectedProjectType, clientRepoInput)
                            clientProjectNameInput = ""
                            clientRepoInput = ""
                        }
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("create_client_project_button"),
                ) {
                    Text("ایجاد پروژه ایزوله کارفرما (با تاریخچه تغییر و بازگشت)")
                }
                uiState.factorySnapshot.clientProjects.take(3).forEach { prj ->
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "• ${prj.projectName} (${prj.projectType.displayNameFa}) | مخزن: ${prj.isolatedRepoIdentifier}",
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
        }

        // 3. Unified NAFAS 9-Domain Specialist Hub
        item {
            AfrinaSurfaceCard(modifier = Modifier.fillMaxWidth().testTag("nafas_9_domains_card")) {
                Text("کنسول ۹ حوزه تخصصی یکپارچه نفس (NAFAS)", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    com.example.afrina.core.nafas.NafasSpecialistDomain.entries.forEach { domain ->
                        OutlinedButton(
                            onClick = { selectedDomain = domain },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("nafas_domain_${domain.code}"),
                        ) {
                            Text("${if (selectedDomain == domain) "✓ " else ""}${domain.titleFa}")
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = domainQueryInput,
                    onValueChange = { domainQueryInput = it },
                    label = { Text("پرسش یا دستور تخصصی برای نفس (${selectedDomain.titleFa})") },
                    modifier = Modifier.fillMaxWidth().testTag("nafas_domain_query_input"),
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = {
                        if (domainQueryInput.isNotBlank()) {
                            onRunNafasSpecialistQuery(
                                selectedDomain,
                                domainQueryInput,
                                com.example.afrina.core.persona.AfrinaEditionTier.FOUNDER_MASTER,
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("run_nafas_domain_button"),
                ) {
                    Text("اجرای هوشمند توسط نفس (با حفاظ ایمنی و رده‌بندی)")
                }
                uiState.lastSpecialistResponse?.let { resp ->
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "حوزه: ${resp.domain.titleFa} | ارائه‌دهنده: ${resp.providerUsed} | شبیه‌سازی: ${resp.isSimulatedAi}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(resp.responseFa, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
