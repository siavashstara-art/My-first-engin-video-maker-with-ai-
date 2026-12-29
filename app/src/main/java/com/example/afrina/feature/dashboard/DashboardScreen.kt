package com.example.afrina.feature.dashboard

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.BuildCircle
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.FolderCopy
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.afrina.core.designsystem.AfrinaPalette
import com.example.afrina.core.designsystem.AfrinaSurfaceCard
import com.example.afrina.core.designsystem.KpiMetricTile
import com.example.afrina.core.designsystem.MonoChip
import com.example.afrina.core.designsystem.SectionHeader
import com.example.afrina.core.designsystem.StatusPill
import com.example.afrina.core.designsystem.healthColor
import com.example.afrina.core.designsystem.pipelineColor
import com.example.afrina.core.i18n.LocalAfrinaStrings
import com.example.afrina.core.i18n.LocalAppLanguage
import com.example.afrina.core.model.AppLanguage
import com.example.afrina.core.model.DevTask
import com.example.afrina.core.model.ImplementationOrigin
import com.example.afrina.core.model.PipelineStatus
import com.example.afrina.core.model.ProjectHealthStatus
import com.example.afrina.core.model.TaskStatus

import com.example.afrina.core.avatar.AvatarCustomizationEngine
import com.example.afrina.core.domain.VaultTransportSecretProvider
import com.example.afrina.core.voice.AndroidTextToSpeechOutputPort
import com.example.afrina.feature.avatar3d.MagicFlow60sSheet
import android.net.Uri
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch

@Composable
fun DashboardScreen(
    uiState: DashboardUiState,
    onToggleTask: (DevTask) -> Unit,
    onNavigateProjects: () -> Unit,
    onNavigateAgents: () -> Unit,
    onNavigatePipelines: () -> Unit,
    onNavigateAvatar3D: () -> Unit = {},
    onNavigateVideoStudio: () -> Unit = {},
    onNavigateCodingStudio: () -> Unit = {},
    onNavigateWeddingStudio: () -> Unit = {},
    onNavigateBeautyStudio: () -> Unit = {},
    onNavigateLiveVideoCall: () -> Unit = {},
    onSendPosterToVideo: (Uri) -> Unit = {},
    avatarCustomizationEngine: AvatarCustomizationEngine? = null,
    ttsOutputPort: AndroidTextToSpeechOutputPort? = null,
    vaultSecretProvider: VaultTransportSecretProvider? = null,
    modifier: Modifier = Modifier,
    onMicPermissionResult: (Boolean) -> Unit = {},
    onStartVoiceListening: () -> Unit = {},
    onStopAndSubmitVoice: (String?) -> Unit = {},
    onInterruptSpeech: () -> Unit = {},
    onSubmitTextCommand: (String, Boolean) -> Unit = { _, _ -> },
    onAskWhatNext: () -> Unit = {},
    onConfigurePasscode: (String) -> Unit = {},
    onUnlockFounder: (String) -> Unit = {},
    onRevokeSession: () -> Unit = {},
    onResolveGatewayApproval: (String, Boolean) -> Unit = { _, _ -> },
    onResolveAgentApproval: (String, Boolean) -> Unit = { _, _ -> },
    onActivateCandidate: (String) -> Unit = {},
    onRollbackCandidate: (String) -> Unit = {},
    onCancelMission: (String) -> Unit = {},
    onRefreshDiagnostics: () -> Unit = {},
) {
    val strings = LocalAfrinaStrings.current
    val isFa = LocalAppLanguage.current == AppLanguage.PERSIAN
    var showTechnicalDetails by remember { mutableStateOf(false) }
    var showMagicFlowSheet by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .testTag("dashboard_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // 1. Founder Welcome & Cryptographic Identity Status
        item {
            FounderWelcomeAndAuthCard(
                uiState = uiState,
                onConfigurePasscode = onConfigurePasscode,
                onUnlockFounder = onUnlockFounder,
                onRevokeSession = onRevokeSession,
            )
        }

        // 2. Voice-First Executive Assistant (with RED simulated fallback warning badge)
        item {
            VoiceFirstAssistantCard(
                uiState = uiState,
                onMicPermissionResult = onMicPermissionResult,
                onStartVoiceListening = onStartVoiceListening,
                onStopAndSubmitVoice = onStopAndSubmitVoice,
                onInterruptSpeech = onInterruptSpeech,
                onSubmitTextCommand = onSubmitTextCommand,
            )
        }

        // 3. Clean Flagship Quick-Launch Grid (Working Features Only)
        item {
            FlagshipQuickLaunchGrid(
                isFa = isFa,
                onOpenMagicFlow = { showMagicFlowSheet = true },
                onOpenLive3DCall = onNavigateLiveVideoCall,
                onOpenCodingStudio = onNavigateCodingStudio,
                onScrollToHealthCheck = {
                    scope.launch { listState.animateScrollToItem(3) }
                },
                onOpenWeddingStudio = onNavigateWeddingStudio,
                onOpenBeautyStudio = onNavigateBeautyStudio,
            )
        }

        // 4. One-Tap Real System Health Check
        item {
            RealSystemHealthCheckCard(
                isFa = isFa,
                isFounderVerified = uiState.gatewaySnapshot.isFounderVerified,
                ttsOutputPort = ttsOutputPort,
                vaultSecretProvider = vaultSecretProvider,
            )
        }

        // 5. Secondary Tools, Guides, KPIs, Diagnostics & Projects (kept collapsed for a calm Home screen)
        item {
            OutlinedButton(
                onClick = { showTechnicalDetails = !showTechnicalDetails },
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("technical_details_toggle"),
            ) {
                Icon(
                    imageVector = if (showTechnicalDetails) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    contentDescription = "Toggle secondary tools and technical details",
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    if (showTechnicalDetails) {
                        "بستن امکانات فرعی و جزئیات فنی"
                    } else {
                        "امکانات فرعی، راهنما و جزئیات فنی"
                    }
                )
            }
        }

        if (showTechnicalDetails) {
            item {
                WorkingFeaturesGamifiedGuideCard(
                    onNavigateContentFactory = onNavigateVideoStudio,
                    onNavigateAvatar3D = onNavigateAvatar3D,
                )
            }

        // 3. Primary KPI Metrics (Row 1: Projects & Pending Approvals, Row 2: Open Tasks & Sandboxes)
        item {
            val openTasks = uiState.tasks.count { it.status != TaskStatus.DONE }
            val totalPendingApprovals = uiState.pendingApprovals.size + uiState.gatewaySnapshot.pendingApprovals.size
            Column(
                modifier = Modifier.widthIn(max = 760.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    KpiMetricTile(
                        label = strings.projectsTotalLabel,
                        value = uiState.projects.size.toString(),
                        accent = MaterialTheme.colorScheme.primary,
                        icon = Icons.Outlined.FolderCopy,
                        modifier = Modifier
                            .weight(1f)
                            .clickable(onClick = onNavigateProjects)
                            .testTag("kpi_projects"),
                    )
                    KpiMetricTile(
                        label = strings.approvalsPendingLabel,
                        value = totalPendingApprovals.toString(),
                        accent = if (totalPendingApprovals > 0) AfrinaPalette.OchreWarning else AfrinaPalette.SageHealthy,
                        icon = Icons.Outlined.Security,
                        modifier = Modifier
                            .weight(1f)
                            .clickable(onClick = onNavigateAgents)
                            .testTag("kpi_approvals"),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    KpiMetricTile(
                        label = strings.tasksOpenLabel,
                        value = openTasks.toString(),
                        accent = AfrinaPalette.BronzeSimulated,
                        icon = Icons.Outlined.TaskAlt,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("kpi_tasks"),
                    )
                    KpiMetricTile(
                        label = strings.activeSandboxLabel,
                        value = (uiState.systemHealth?.activeSandboxContainers ?: 0).toString(),
                        accent = AfrinaPalette.MutedSage,
                        icon = Icons.Outlined.Memory,
                        modifier = Modifier
                            .weight(1f)
                            .clickable(onClick = onNavigatePipelines)
                            .testTag("kpi_sandboxes"),
                    )
                }
            }
        }

        // 3.5 Practical Step-by-Step Guide (Executable Capabilities Only)
        item {
            PracticalStepByStepGuideCard(isFa = isFa)
        }

        // 4. Guided Mode ("What should I do next?")
        item {
            GuidedModeCard(
                uiState = uiState,
                onAskWhatNext = onAskWhatNext,
                onSubmitQuickPrompt = { cmd -> onSubmitTextCommand(cmd, false) },
            )
        }

        // 5. Pending Founder Approvals & Isolated Engineering Candidates & Missions
        item {
            FounderApprovalsAndMissionsCard(
                gatewayApprovals = uiState.gatewaySnapshot.pendingApprovals,
                agentApprovals = uiState.pendingApprovals,
                candidates = uiState.engineeringCandidates,
                isFounderVerified = uiState.gatewaySnapshot.isFounderVerified,
                onResolveGatewayApproval = onResolveGatewayApproval,
                onResolveAgentApproval = onResolveAgentApproval,
                onActivateCandidate = onActivateCandidate,
                onRollbackCandidate = onRollbackCandidate,
                activeMissions = uiState.assistantState.activeMissions,
                onCancelMission = onCancelMission,
            )
        }

        // 6. Honest External Service Diagnostics Summary
        item {
            ExternalServiceTruthCard(
                diagnostics = uiState.assistantState.serviceDiagnostics,
                onRefresh = onRefreshDiagnostics,
            )
        }

        // 7. Project Summary (Concise Room DB cards)
        item {
            SectionHeader(
                title = strings.sectionProjectOverview,
                icon = Icons.Outlined.FolderCopy,
                origin = ImplementationOrigin.LOCAL_PERSISTED,
                actionLabel = strings.viewAll,
                onActionClick = onNavigateProjects,
            )
        }
        items(uiState.projects.take(3), key = { it.id }) { project ->
            AfrinaSurfaceCard(
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .clickable(onClick = onNavigateProjects)
                    .testTag("dashboard_project_${project.id}"),
                highlightColor = healthColor(project.healthStatus),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isFa) project.nameFa else project.name,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = project.repoFullName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    StatusPill(
                        label = when (project.healthStatus) {
                            ProjectHealthStatus.HEALTHY -> strings.statusHealthy
                            ProjectHealthStatus.WARNING -> strings.statusWarning
                            ProjectHealthStatus.DEGRADED -> strings.statusDegraded
                            ProjectHealthStatus.IDLE -> strings.statusIdle
                        },
                        color = healthColor(project.healthStatus),
                    )
                }
            }
        }

        // 8. Detailed Telemetry & Tasks (inside expanded secondary tools)
            item {
                AnimatedVisibility(visible = true) {
                    Column(
                        modifier = Modifier.widthIn(max = 760.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        // Active Development Tasks
                        SectionHeader(
                            title = strings.sectionActiveTasks,
                            icon = Icons.Outlined.TaskAlt,
                            origin = ImplementationOrigin.LOCAL_PERSISTED,
                        )
                        AfrinaSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                            uiState.tasks.take(4).forEach { task ->
                                val isDone = task.status == TaskStatus.DONE
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    IconButton(
                                        onClick = { onToggleTask(task) },
                                        modifier = Modifier.testTag("toggle_task_${task.id}"),
                                    ) {
                                        Icon(
                                            imageVector = if (isDone) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                                            contentDescription = strings.taskDoneToggleDesc,
                                            tint = if (isDone) AfrinaPalette.SageHealthy else MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (isFa) task.titleFa else task.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            textDecoration = if (isDone) TextDecoration.LineThrough else null,
                                            color = if (isDone) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                        )
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier.padding(top = 4.dp),
                                        ) {
                                            MonoChip(text = task.priority.name)
                                            task.assignedAgent?.let { MonoChip(text = it.name) }
                                        }
                                    }
                                }
                            }
                        }

                        // Agent Activity
                        SectionHeader(
                            title = strings.sectionAgentActivity,
                            icon = Icons.Outlined.SmartToy,
                            origin = ImplementationOrigin.SIMULATED_PHASE_0,
                            actionLabel = strings.viewAll,
                            onActionClick = onNavigateAgents,
                        )
                        AfrinaSurfaceCard(
                            modifier = Modifier.fillMaxWidth(),
                            highlightColor = AfrinaPalette.TerracottaCopper,
                        ) {
                            uiState.activities.take(3).forEachIndexed { idx, activity ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    MonoChip(text = activity.agentRole.name)
                                    Text(
                                        text = activity.timestampLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = if (isFa) activity.summaryFa else activity.summaryEn,
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                if (idx < uiState.activities.take(3).lastIndex) Spacer(Modifier.height(8.dp))
                            }
                        }

                        // Build & Deploy
                        SectionHeader(
                            title = strings.sectionBuildAndDeploy,
                            icon = Icons.Outlined.BuildCircle,
                            origin = ImplementationOrigin.SIMULATED_PHASE_0,
                            actionLabel = strings.viewAll,
                            onActionClick = onNavigatePipelines,
                        )
                        AfrinaSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                            uiState.latestBuilds.firstOrNull()?.let { latestBuild ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "CI: ${latestBuild.projectName}",
                                            style = MaterialTheme.typography.titleSmall,
                                        )
                                        Text(
                                            text = if (isFa) latestBuild.qualitySummaryFa else latestBuild.qualitySummaryEn,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    StatusPill(
                                        label = pipelineLabel(latestBuild.status, strings),
                                        color = pipelineColor(latestBuild.status),
                                    )
                                }
                            }
                            uiState.githubConnections.firstOrNull()?.let { repo ->
                                Spacer(Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Icon(Icons.Outlined.AccountTree, contentDescription = null)
                                    Text(repo.repoFullName, style = MaterialTheme.typography.labelSmall)
                                    MonoChip(text = "${repo.branch}@${repo.commitSha}")
                                }
                            }
                        }

                        // System Health
                        uiState.systemHealth?.let { health ->
                            SectionHeader(
                                title = strings.sectionSystemHealth,
                                icon = Icons.Outlined.CloudDone,
                                origin = ImplementationOrigin.SIMULATED_PHASE_0,
                            )
                            AfrinaSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = if (isFa) health.controlPlaneStatusFa else health.controlPlaneStatusEn,
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                Spacer(Modifier.height(8.dp))
                                LinearProgressIndicator(
                                    progress = { health.cpuUsagePercent / 100f },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }

    if (showMagicFlowSheet && avatarCustomizationEngine != null) {
        MagicFlow60sSheet(
            isFa = isFa,
            engine = avatarCustomizationEngine,
            onDismiss = { showMagicFlowSheet = false },
            onOpen3DStudio = onNavigateAvatar3D,
            onSendPosterToVideo = onSendPosterToVideo,
        )
    }
}

@Composable
private fun PracticalStepByStepGuideCard(isFa: Boolean) {
    var expanded by remember { mutableStateOf(false) }
    val steps = remember(isFa) {
        if (isFa) {
            listOf(
                "۱. گفتگوی صوتی و متنی با نفس" to "در کارت «دستیار صوتی نفس» روی دکمه میکروفون بزنید یا دستور متنی بنویسید و ارسال کنید؛ پاسخ به‌صورت متنی و گفتاری (TTS) پخش می‌شود.",
                "۲. ساخت ویدیو و ریلز فروش ۶۰ ثانیه‌ای (MP4 واقعی)" to "به تب «استودیو > کارخانه محتوا» بروید، نام محصول، امتیاز و قیمت/CTA را پر کنید و دکمه «ساخت ریلز فروش ۶۰ ثانیه‌ای» را بزنید تا اسکریپت، صداگذاری و فایل MP4 محلی تولید شود.",
                "۳. ریمیکس و ترجمه/زیرنویس فارسی ویدیوهای بدون کپی‌رایت" to "در تب «کارخانه محتوا»، با دکمه «یوتیوب CC» یا «آرشیو آزاد» محتوای دارای مجوز Creative Commons بیابید، سپس عنوان/متن ویدیو را در بخش «ریمیکس، ترجمه فارسی، زیرنویس SRT و صداگذاری» وارد کرده و اجرا کنید.",
                "۴. فروش و تحویل خودکار ویدیو با ربات تلگرام" to "پس از استقرار بک‌اند با توکن ربات و OWNER_TELEGRAM_USER_IDS، مشتری در ربات با /packages پکیج را دیده، با /order_video سفارش ثبت و با /pay فیش را ارسال می‌کند؛ شما با /approve_order تأیید کرده و ویدیو به تلگرام مشتری تحویل می‌شود.",
                "۵. اتصال سالن‌یار، فیس‌گارد و ساخت پیری به API آفرینا" to "به «تنظیمات > سرور مرکزی Control-Plane» بروید و نشانی سرور را ذخیره کنید؛ سپس در کارت «درگاه API برای برنامه‌های دیگر» پریست SalonYar یا FaceGuard را انتخاب و کلید X-Afrina-Api-Key را صادر کرده و به /v1/ai/image با transformationMode=FACE_AGING ارسال کنید.",
                "۶. استایل‌دهی ۳بعدی نفس، لنز، لباس و کارگردانی تبلیغ" to "از منوی بالای صفحه (≡) وارد «استودیوی ظاهر ۳بعدی نفس» شوید؛ رنگ پوست را با لباس هماهنگ کنید، لنز چشم، مدل/رنگ مو، تاج، نقاب، عینک و تاتو را انتخاب کرده و پرامپت پوستر یا سناریوی کارگردانی تبلیغ بسازید.",
            )
        } else {
            listOf(
                "1. Voice & Text Executive Chat" to "Use the microphone button or text box in Voice Assistant to speak with Nafas and receive spoken/written guidance.",
                "2. Generate 60s Sales Reel (Local MP4)" to "Open Studio > Content Factory, enter product details, and tap Create 60s Sales Reel to build script, voiceover, and real MP4.",
                "3. YouTube CC Remix & Persian Subtitles" to "Search YouTube CC / Openverse in Content Factory, then run Remix, Persian Translation, SRT Subtitles & Dubbing.",
                "4. Telegram Video Sales & Delivery" to "Customers browse /packages, place /order_video and /pay; you approve via /approve_order and the video is delivered to Telegram.",
                "5. Connect SalonYar, FaceGuard & Face Aging API" to "Save Backend URL in Settings, issue an X-Afrina-Api-Key for salonyar-app or faceguard-app, and call /v1/ai/image with FACE_AGING.",
                "6. 3D Nafas Styling & Commercial Directing" to "Open 3D Avatar Studio from top menu (≡) to match skin tone to outfit, change eye lenses, hair, crown, veil, sunglasses, tattoos, and direct ad scenarios.",
            )
        }
    }

    AfrinaSurfaceCard(
        modifier = Modifier
            .widthIn(max = 760.dp)
            .testTag("practical_step_guide_card"),
        highlightColor = AfrinaPalette.SageHealthy,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
            ) {
                Icon(
                    imageVector = Icons.Outlined.MenuBook,
                    contentDescription = "Practical Guide",
                    tint = AfrinaPalette.SageHealthy,
                )
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(
                        text = if (isFa) "راهنمای گام‌به‌گام عملی (قابلیت‌های قابل اجرا)" else "Practical Step-by-Step Guide (Ready Features)",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = if (isFa) "۶ دستورالعمل اجرایی بدون نیاز به امکانات تکمیلی" else "6 actionable workflows ready to run right now",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            IconButton(
                onClick = { expanded = !expanded },
                modifier = Modifier.testTag("toggle_practical_guide_button"),
            ) {
                Icon(
                    imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    contentDescription = if (expanded) "Collapse guide" else "Expand guide",
                )
            }
        }
        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                steps.forEach { (title, body) ->
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = body,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

private fun pipelineLabel(
    status: PipelineStatus,
    strings: com.example.afrina.core.i18n.AfrinaStrings,
): String =
    when (status) {
        PipelineStatus.PASSED -> strings.statusPassed
        PipelineStatus.RUNNING -> strings.statusRunning
        PipelineStatus.FAILED -> strings.statusFailed
        PipelineStatus.QUEUED -> strings.statusQueued
    }
