package com.example.afrina.navigation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BuildCircle
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.FaceRetouchingNatural
import androidx.compose.material.icons.outlined.FolderCopy
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.MovieCreation
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.afrina.core.designsystem.AfrinaPalette
import com.example.afrina.core.designsystem.AfrinaSurfaceCard
import com.example.afrina.core.designsystem.StatusPill
import com.example.afrina.core.i18n.LocalAfrinaStrings
import com.example.afrina.core.i18n.LocalAppLanguage
import com.example.afrina.core.model.AppLanguage
import com.example.afrina.core.model.CloudNotification
import com.example.afrina.core.model.NotificationSeverity
import com.example.afrina.feature.agents.AgentsScreen
import com.example.afrina.feature.agents.AgentsViewModel
import com.example.afrina.feature.dashboard.DashboardScreen
import com.example.afrina.feature.dashboard.DashboardViewModel
import com.example.afrina.feature.pipelines.PipelinesScreen
import com.example.afrina.feature.pipelines.PipelinesViewModel
import com.example.afrina.feature.projects.ProjectsScreen
import com.example.afrina.feature.projects.ProjectsViewModel
import com.example.afrina.feature.settings.SettingsScreen
import com.example.afrina.feature.settings.SettingsViewModel
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import com.example.afrina.feature.cloudvideo.CloudVideoStudioScreen
import com.example.afrina.feature.cloudvideo.CloudVideoStudioViewModel
import com.example.afrina.feature.image.ImageStudioScreen
import com.example.afrina.feature.image.ImageStudioViewModel
import com.example.afrina.feature.video.VideoStudioScreen
import com.example.afrina.feature.video.VideoStudioViewModel
import com.example.afrina.feature.social.SocialAndFactoryScreen
import com.example.afrina.feature.social.SocialAndFactoryViewModel
import com.example.afrina.core.avatar.AvatarCustomizationEngine
import com.example.afrina.feature.avatar3d.Afrina3DStudioScreen
import com.example.afrina.feature.coding.NafasCodingStudioScreen
import com.example.afrina.feature.coding.NafasCodingStudioViewModel
import com.example.afrina.feature.wedding.WeddingMontageStudioScreen
import com.example.afrina.feature.beauty.BeautySalonStudioScreen
import com.example.afrina.feature.livecall.LiveVideoCallStudioScreen
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.foundation.clickable
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.layout.width
import com.example.afrina.core.domain.PersonaArchitectureRepository
import com.example.afrina.core.domain.VaultTransportSecretProvider
import com.example.afrina.core.voice.AndroidSpeechToTextEngine
import com.example.afrina.core.voice.AndroidTextToSpeechOutputPort

enum class AfrinaDestination(val route: String, val icon: ImageVector, val showInPrimaryBar: Boolean = true) {
    Dashboard("dashboard", Icons.Outlined.Dashboard, showInPrimaryBar = true),
    Projects("projects", Icons.Outlined.FolderCopy, showInPrimaryBar = true),
    Agents("agents", Icons.Outlined.SmartToy, showInPrimaryBar = true),
    VideoStudio("video", Icons.Outlined.MovieCreation, showInPrimaryBar = true),
    Pipelines("pipelines", Icons.Outlined.BuildCircle, showInPrimaryBar = false),
    Settings("settings", Icons.Outlined.Settings, showInPrimaryBar = true),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AfrinaRootShell(
    dashboardViewModel: DashboardViewModel,
    projectsViewModel: ProjectsViewModel,
    agentsViewModel: AgentsViewModel,
    videoStudioViewModel: VideoStudioViewModel,
    imageStudioViewModel: ImageStudioViewModel,
    cloudVideoStudioViewModel: CloudVideoStudioViewModel,
    socialAndFactoryViewModel: SocialAndFactoryViewModel,
    pipelinesViewModel: PipelinesViewModel,
    settingsViewModel: SettingsViewModel,
    avatarCustomizationEngine: AvatarCustomizationEngine? = null,
    codingStudioViewModel: NafasCodingStudioViewModel? = null,
    personaRepository: PersonaArchitectureRepository? = null,
    speechToTextEngine: AndroidSpeechToTextEngine? = null,
    textToSpeechOutputPort: AndroidTextToSpeechOutputPort? = null,
    vaultSecretProvider: VaultTransportSecretProvider? = null,
) {
    val strings = LocalAfrinaStrings.current
    val isFa = LocalAppLanguage.current == AppLanguage.PERSIAN
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: AfrinaDestination.Dashboard.route

    val dashboardState by dashboardViewModel.uiState.collectAsStateWithLifecycle()
    val projectsState by projectsViewModel.uiState.collectAsStateWithLifecycle()
    val agentsState by agentsViewModel.uiState.collectAsStateWithLifecycle()
    val videoStudioState by videoStudioViewModel.uiState.collectAsStateWithLifecycle()
    val imageStudioState by imageStudioViewModel.uiState.collectAsStateWithLifecycle()
    val cloudVideoStudioState by cloudVideoStudioViewModel.uiState.collectAsStateWithLifecycle()
    val socialAndFactoryState by socialAndFactoryViewModel.uiState.collectAsStateWithLifecycle()
    val pipelinesState by pipelinesViewModel.uiState.collectAsStateWithLifecycle()
    val settingsState by settingsViewModel.uiState.collectAsStateWithLifecycle()

    var showNotifications by remember { mutableStateOf(false) }
    var showCapabilitiesMenu by remember { mutableStateOf(false) }
    var studioTabIndex by remember { mutableStateOf(0) }

    val navigateTo: (AfrinaDestination) -> Unit = { dest ->
        navController.navigate(dest.route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun labelFor(dest: AfrinaDestination): String = when (dest) {
        AfrinaDestination.Dashboard -> strings.navDashboard
        AfrinaDestination.Projects -> strings.navProjects
        AfrinaDestination.Agents -> strings.navAgents
        AfrinaDestination.VideoStudio -> strings.navVideoStudio
        AfrinaDestination.Pipelines -> strings.navPipelines
        AfrinaDestination.Settings -> strings.navSettings
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                Column {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.background,
                            titleContentColor = MaterialTheme.colorScheme.onBackground,
                        ),
                        title = {
                            Column {
                                Text(
                                    text = strings.appTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = strings.appSubtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        },
                        actions = {
                            IconButton(
                                onClick = { showCapabilitiesMenu = true },
                                modifier = Modifier.testTag("capabilities_menu_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Menu,
                                    contentDescription = if (isFa) "منوی قابلیت‌های در دست احداث و آینده" else "Capabilities Menu",
                                    tint = MaterialTheme.colorScheme.onBackground,
                                )
                            }
                            IconButton(
                                onClick = { showNotifications = true },
                                modifier = Modifier.testTag("notifications_button"),
                            ) {
                                BadgedBox(
                                    badge = {
                                        if (dashboardState.unreadNotificationsCount > 0) {
                                            Badge(
                                                containerColor = MaterialTheme.colorScheme.primary,
                                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                            ) {
                                                Text(dashboardState.unreadNotificationsCount.toString())
                                            }
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Notifications,
                                        contentDescription = strings.notificationsTitle,
                                        tint = MaterialTheme.colorScheme.onBackground,
                                    )
                                }
                            }
                        },
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
                }
            },
            bottomBar = {
                if (!useRail) {
                    Column {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 0.dp,
                        ) {
                            val navItemColors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            AfrinaDestination.entries.filter { it.showInPrimaryBar }.forEach { dest ->
                                val selected = currentRoute == dest.route
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateTo(dest) },
                                    colors = navItemColors,
                                    icon = { Icon(dest.icon, contentDescription = labelFor(dest)) },
                                    label = {
                                        Text(
                                            text = labelFor(dest),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    },
                                    modifier = Modifier.testTag("nav_${dest.route}"),
                                )
                            }
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useRail) {
                    NavigationRail(
                        modifier = Modifier.fillMaxHeight(),
                        containerColor = MaterialTheme.colorScheme.surface,
                    ) {
                        val railColors = NavigationRailItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(12.dp))
                        AfrinaDestination.entries.filter { it.showInPrimaryBar }.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTo(dest) },
                                colors = railColors,
                                icon = { Icon(dest.icon, contentDescription = labelFor(dest)) },
                                label = { Text(labelFor(dest)) },
                                modifier = Modifier.testTag("rail_${dest.route}"),
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    NavHost(
                        navController = navController,
                        startDestination = AfrinaDestination.Dashboard.route,
                    ) {
                        composable(AfrinaDestination.Dashboard.route) {
                            DashboardScreen(
                                uiState = dashboardState,
                                onToggleTask = dashboardViewModel::toggleTaskCompletion,
                                onNavigateProjects = { navigateTo(AfrinaDestination.Projects) },
                                onNavigateAgents = { navigateTo(AfrinaDestination.Agents) },
                                onNavigatePipelines = { navigateTo(AfrinaDestination.Pipelines) },
                                onNavigateAvatar3D = { navController.navigate("avatar_3d") },
                                onNavigateVideoStudio = { navigateTo(AfrinaDestination.VideoStudio) },
                                onNavigateCodingStudio = { navController.navigate("coding_studio") },
                                onNavigateWeddingStudio = { navController.navigate("wedding_studio") },
                                onNavigateBeautyStudio = { navController.navigate("beauty_studio") },
                                onNavigateLiveVideoCall = { navController.navigate("live_video_call") },
                                onSendPosterToVideo = { posterUri ->
                                    videoStudioViewModel.addSelectedImages(listOf(posterUri))
                                    studioTabIndex = 1
                                    navigateTo(AfrinaDestination.VideoStudio)
                                },
                                avatarCustomizationEngine = avatarCustomizationEngine,
                                ttsOutputPort = textToSpeechOutputPort,
                                vaultSecretProvider = vaultSecretProvider,
                                onMicPermissionResult = dashboardViewModel::onMicrophonePermissionChanged,
                                onStartVoiceListening = dashboardViewModel::startVoiceListening,
                                onStopAndSubmitVoice = dashboardViewModel::stopAndSubmitVoice,
                                onInterruptSpeech = dashboardViewModel::interruptSpeech,
                                onSubmitTextCommand = dashboardViewModel::submitTextCommand,
                                onAskWhatNext = dashboardViewModel::askWhatNext,
                                onConfigurePasscode = dashboardViewModel::configureAndUnlockFounder,
                                onUnlockFounder = dashboardViewModel::unlockFounderSession,
                                onRevokeSession = dashboardViewModel::revokeFounderSession,
                                onResolveGatewayApproval = dashboardViewModel::resolveGatewayApproval,
                                onResolveAgentApproval = dashboardViewModel::resolveAgentApproval,
                                onActivateCandidate = dashboardViewModel::activateCandidateWithFounderGate,
                                onRollbackCandidate = dashboardViewModel::rollbackCandidate,
                                onCancelMission = dashboardViewModel::cancelActiveMission,
                                onRefreshDiagnostics = dashboardViewModel::refreshAssistantAndDiagnostics,
                            )
                        }
                        composable(AfrinaDestination.Projects.route) {
                            ProjectsScreen(
                                uiState = projectsState,
                                onSearchChange = projectsViewModel::onSearchQueryChanged,
                                onCreateProject = projectsViewModel::createProject,
                                onCreateTask = projectsViewModel::createTask,
                                onToggleTask = projectsViewModel::toggleTask,
                                onUpdateGitHubField = projectsViewModel::updateGitHubField,
                                onSelectGitHubRepo = projectsViewModel::selectGitHubRepository,
                                onLoadGitHubRepos = projectsViewModel::loadGitHubRepositories,
                                onInspectGitHubRepo = projectsViewModel::inspectGitHubRepoAndRuns,
                                onRerunGitHubWorkflow = projectsViewModel::rerunGitHubWorkflow,
                                onLoadGitHubFile = projectsViewModel::loadGitHubFile,
                                onDraftWithNafas = projectsViewModel::draftCodeUpgradeWithNafas,
                                onSubmitGitHubPr = projectsViewModel::submitIsolatedBranchAndPr,
                                onOpenCodingStudio = { navController.navigate("coding_studio") },
                            )
                        }
                        composable(AfrinaDestination.Agents.route) {
                            AgentsScreen(
                                uiState = agentsState,
                                onResolveApproval = agentsViewModel::resolveApproval,
                                onSimulateAgent = agentsViewModel::triggerSimulatedRun,
                                onSelectPersona = agentsViewModel::selectPersona,
                                onSelectComplexity = agentsViewModel::selectComplexity,
                                onSelectClassification = agentsViewModel::selectClassification,
                                onToggleVideoModality = agentsViewModel::toggleVideoModality,
                                onToggleLocalOpenWeight = agentsViewModel::toggleLocalOpenWeight,
                                onRunRouterTask = agentsViewModel::runSimulatedRouterTask,
                                onExhaustPrimaryQuota = agentsViewModel::simulateExhaustPrimaryQuota,
                                onResetQuotas = agentsViewModel::resetSimulatedQuotas,
                                onApprovePaidInference = agentsViewModel::approvePaidInference,
                                onRejectPaidInference = agentsViewModel::rejectPaidInference,
                                onExecuteApprovedPaidTask = agentsViewModel::executeApprovedPaidTask,
                                onToggleAffectiveFreeze = agentsViewModel::toggleAffectiveFreeze,
                                onResetAffectiveState = agentsViewModel::resetAffectiveState,
                            )
                        }
                        composable(AfrinaDestination.VideoStudio.route) {
                            Column(modifier = Modifier.fillMaxSize()) {
                                SingleChoiceSegmentedButtonRow(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 8.dp),
                                ) {
                                    SegmentedButton(
                                        selected = studioTabIndex == 0,
                                        onClick = { studioTabIndex = 0 },
                                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 3),
                                        modifier = Modifier.testTag("studio_mode_content_factory"),
                                    ) {
                                        Text(
                                            text = strings.studioTabContentFactoryLabel,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    SegmentedButton(
                                        selected = studioTabIndex == 1,
                                        onClick = { studioTabIndex = 1 },
                                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 3),
                                        modifier = Modifier.testTag("studio_mode_video"),
                                    ) {
                                        Text(
                                            text = strings.studioTabVideoLabel,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    SegmentedButton(
                                        selected = studioTabIndex == 2,
                                        onClick = { studioTabIndex = 2 },
                                        shape = SegmentedButtonDefaults.itemShape(index = 2, count = 3),
                                        modifier = Modifier.testTag("studio_mode_image"),
                                    ) {
                                        Text(
                                            text = strings.studioTabImageLabel,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                    when (studioTabIndex) {
                                        0 -> {
                                            SocialAndFactoryScreen(
                                                uiState = socialAndFactoryState,
                                                onSelectTab = socialAndFactoryViewModel::selectTab,
                                                onSelectDeliverableType = socialAndFactoryViewModel::selectDeliverableType,
                                                onSelectProductionMode = socialAndFactoryViewModel::selectProductionMode,
                                                onSelectPublishingMode = socialAndFactoryViewModel::selectPublishingMode,
                                                onSelectPlatform = socialAndFactoryViewModel::selectPlatform,
                                                onSetMicrophonePermission = socialAndFactoryViewModel::setMicrophonePermission,
                                                onStartVoiceRecording = socialAndFactoryViewModel::startVoiceRecording,
                                                onStopVoiceAndSubmit = socialAndFactoryViewModel::stopVoiceAndSubmit,
                                                onCreateContentFromCommand = socialAndFactoryViewModel::createContentFromCommand,
                                                onExportJobMp4 = socialAndFactoryViewModel::exportJobMp4,
                                                onStageJobToSocial = socialAndFactoryViewModel::stageJobToSocial,
                                                onSearchMedia = socialAndFactoryViewModel::searchMedia,
                                                onConnectSocialAccount = socialAndFactoryViewModel::connectSocialAccount,
                                                onApproveSocialItem = socialAndFactoryViewModel::approveSocialItem,
                                                onPublishSocialItem = socialAndFactoryViewModel::publishSocialItem,
                                                onTriggerEmergencyStop = socialAndFactoryViewModel::triggerEmergencyStop,
                                                onResumeWorkflows = socialAndFactoryViewModel::resumeWorkflows,
                                                onPhotoUrisPicked = socialAndFactoryViewModel::setSelectedPhotoUris,
                                                onStartCreatorVocalRecording = socialAndFactoryViewModel::startCreatorVocalRecording,
                                                onStopCreatorVocalRecording = socialAndFactoryViewModel::stopCreatorVocalRecording,
                                                onSynthesizeStudioDubbing = socialAndFactoryViewModel::synthesizeStudioDubbing,
                                                onAuditMusicCopyright = socialAndFactoryViewModel::auditMusicCopyrightForJob,
                                                onCreateWhiteLabelTwinOrder = socialAndFactoryViewModel::createWhiteLabelTwinOrder,
                                                onCreateEnterpriseClientProject = socialAndFactoryViewModel::createEnterpriseClientProject,
                                                onRunNafasSpecialistQuery = socialAndFactoryViewModel::runNafasSpecialistDomainQuery,
                                                onCreateSalesReel60s = socialAndFactoryViewModel::createSalesReel60s,
                                                onTranslateAndDubEnglish = socialAndFactoryViewModel::translateAndDubEnglishSource,
                                            )
                                        }
                                        1 -> {
                                            VideoStudioScreen(
                                                uiState = videoStudioState,
                                                onTitleChange = videoStudioViewModel::updateTitle,
                                                onAddImages = videoStudioViewModel::addSelectedImages,
                                                onMoveSlide = videoStudioViewModel::moveSlide,
                                                onRemoveSlide = videoStudioViewModel::removeSlide,
                                                onSlideCaptionChange = videoStudioViewModel::updateSlideCaption,
                                                onSlideBRollOverlayChange = videoStudioViewModel::setSlideBRollOverlay,
                                                onOrientationChange = videoStudioViewModel::setOrientation,
                                                onPerImageDurationChange = videoStudioViewModel::setPerImageDurationMs,
                                                onTransitionChange = videoStudioViewModel::setTransitionType,
                                                onKenBurnsChange = videoStudioViewModel::setKenBurnsEnabled,
                                                onGlobalCaptionChange = videoStudioViewModel::setGlobalCaption,
                                                onSubtitlePositionChange = videoStudioViewModel::setSubtitlePosition,
                                                onSubtitleAlignmentChange = videoStudioViewModel::setSubtitleAlignment,
                                                onSubtitleFontSizeChange = videoStudioViewModel::setSubtitleFontSizeSp,
                                                onSubtitleBoldChange = videoStudioViewModel::setSubtitleBold,
                                                onKineticCaptionsChange = videoStudioViewModel::setKineticCaptionsEnabled,
                                                onKineticHighlightColorChange = videoStudioViewModel::setKineticHighlightColor,
                                                onBeatSyncChange = videoStudioViewModel::setBeatSyncEnabled,
                                                onBpmChange = videoStudioViewModel::setBpm,
                                                onSnapDurationToBeat = videoStudioViewModel::snapDurationToBeat,
                                                onToneDialChange = videoStudioViewModel::setToneDial,
                                                onApplyToneScript = videoStudioViewModel::applyToneScript,
                                                onAutoMatchBRoll = videoStudioViewModel::autoMatchSmartBRoll,
                                                onAddTimedCue = videoStudioViewModel::addTimedCue,
                                                onRemoveTimedCue = videoStudioViewModel::removeTimedCue,
                                                onAudioSelected = videoStudioViewModel::loadSelectedAudio,
                                                onClearAudio = videoStudioViewModel::clearAudio,
                                                onAudioVolumeChange = videoStudioViewModel::updateAudioVolume,
                                                onAudioTrimChange = videoStudioViewModel::updateAudioTrim,
                                                onAudioFadesChange = videoStudioViewModel::updateAudioFades,
                                                onAudioLoopChange = videoStudioViewModel::toggleAudioLoop,
                                                onSeekPreviewMs = videoStudioViewModel::setPreviewTimeMs,
                                                onTogglePreviewPlay = videoStudioViewModel::togglePreviewPlayback,
                                                onStopPreviewPlay = videoStudioViewModel::stopPreviewPlayback,
                                                onExportClick = videoStudioViewModel::startExport,
                                                onCancelJob = videoStudioViewModel::cancelJob,
                                                onDeleteJob = videoStudioViewModel::deleteJob,
                                                onSaveJobToUri = videoStudioViewModel::copyJobMp4ToUri,
                                                onDismissFeedback = videoStudioViewModel::dismissFeedback,
                                            )
                                        }
                                        else -> {
                                            ImageStudioScreen(
                                                uiState = imageStudioState,
                                                onPromptChange = imageStudioViewModel::updatePrompt,
                                                onNegativePromptChange = imageStudioViewModel::updateNegativePrompt,
                                                onSelectPersona = imageStudioViewModel::selectPersona,
                                                onSelectModel = imageStudioViewModel::selectModel,
                                                onSelectAspectRatio = imageStudioViewModel::selectAspectRatio,
                                                onSelectResolution = imageStudioViewModel::selectResolution,
                                                onSelectClassification = imageStudioViewModel::selectDataClassification,
                                                onSensitiveConsentChange = imageStudioViewModel::setSensitiveDataAuthorized,
                                                onSubmitClick = imageStudioViewModel::submitImageRequest,
                                                onApproveAndExecuteJob = imageStudioViewModel::approveAndExecuteJob,
                                                onRejectJobBudget = imageStudioViewModel::rejectJobBudget,
                                                onCancelJob = imageStudioViewModel::cancelJob,
                                                onDeleteJob = imageStudioViewModel::deleteJob,
                                                onSaveImageToUri = imageStudioViewModel::copyImageToUri,
                                                onUseImageInVideo = { uri ->
                                                    videoStudioViewModel.addSelectedImages(listOf(uri))
                                                    studioTabIndex = 1
                                                },
                                                onDismissFeedback = imageStudioViewModel::dismissFeedback,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        composable(AfrinaDestination.Pipelines.route) {
                            androidx.activity.compose.BackHandler { navController.popBackStack() }
                            PipelinesScreen(
                                uiState = pipelinesState,
                                onSimulateBuild = pipelinesViewModel::simulateBuild,
                                onSimulateDeploy = pipelinesViewModel::simulateDryRunDeploy,
                            )
                        }
                        composable(AfrinaDestination.Settings.route) {
                            SettingsScreen(
                                uiState = settingsState,
                                onLanguageSelected = settingsViewModel::setLanguage,
                                onThemeSelected = settingsViewModel::setTheme,
                                onSaveCredential = settingsViewModel::saveCredential,
                                onClearCredential = settingsViewModel::clearCredential,
                                onSaveGitHubToken = settingsViewModel::saveGitHubToken,
                                onClearGitHubToken = settingsViewModel::clearGitHubToken,
                                onConfigureFounderPasscode = settingsViewModel::configureFounderPasscode,
                                onUnlockFounderSession = settingsViewModel::unlockFounderSession,
                                onRevokeFounderSession = settingsViewModel::revokeFounderSession,
                                onRefreshDiagnostics = settingsViewModel::refreshDiagnostics,
                                onSaveBackendUrl = settingsViewModel::saveBackendUrl,
                                onClearBackendUrl = settingsViewModel::clearBackendUrl,
                                onTestBackendConnection = { settingsViewModel.testBackendConnection() },
                                onRegisterExternalApp = settingsViewModel::registerExternalClientApp,
                                onDismissIssuedExternalKey = settingsViewModel::dismissIssuedExternalKey,
                            )
                        }
                        composable("cloud_video") {
                            CloudVideoStudioScreen(
                                uiState = cloudVideoStudioState,
                                onPromptChange = cloudVideoStudioViewModel::updatePrompt,
                                onMotionChange = cloudVideoStudioViewModel::updateMotionGuidance,
                                onStyleChange = cloudVideoStudioViewModel::updateStyleGuidance,
                                onReferenceImagePicked = cloudVideoStudioViewModel::setReferenceImageUri,
                                onSelectPersona = cloudVideoStudioViewModel::selectPersona,
                                onSelectModel = cloudVideoStudioViewModel::selectModel,
                                onSelectAspectRatio = cloudVideoStudioViewModel::selectAspectRatio,
                                onSelectDurationSeconds = cloudVideoStudioViewModel::selectDurationSeconds,
                                onSelectResolution = cloudVideoStudioViewModel::selectResolution,
                                onSelectClassification = cloudVideoStudioViewModel::selectDataClassification,
                                onSensitiveConsentChange = cloudVideoStudioViewModel::setSensitiveDataAuthorized,
                                onSubmitClick = cloudVideoStudioViewModel::submitCloudVideoRequest,
                                onApproveAndExecuteJob = cloudVideoStudioViewModel::approveAndExecuteJob,
                                onRejectJobBudget = cloudVideoStudioViewModel::rejectJobBudget,
                                onCancelJob = cloudVideoStudioViewModel::cancelJob,
                                onDeleteJob = cloudVideoStudioViewModel::deleteJob,
                                onSaveVideoToUri = cloudVideoStudioViewModel::copyVideoToUri,
                                onDismissFeedback = cloudVideoStudioViewModel::dismissFeedback,
                                onBack = { navController.popBackStack() },
                            )
                        }
                        composable("avatar_3d") {
                            val context = androidx.compose.ui.platform.LocalContext.current
                            val resolvedEngine = remember(avatarCustomizationEngine, context) {
                                avatarCustomizationEngine ?: AvatarCustomizationEngine(context)
                            }
                            Afrina3DStudioScreen(
                                engine = resolvedEngine,
                                onBack = { navController.popBackStack() },
                                onGeneratePosterPrompt = { posterPrompt ->
                                    imageStudioViewModel.updatePrompt(posterPrompt)
                                    studioTabIndex = 2
                                    navController.popBackStack()
                                    navigateTo(AfrinaDestination.VideoStudio)
                                },
                                onSendDirectorPlanToFactory = { brand, script ->
                                    val st = resolvedEngine.getState(com.example.afrina.core.model.AfrinaPersona.NAFAS)
                                    socialAndFactoryViewModel.spawnCustomAvatarAndAdCampaign(
                                        brandOrApp = brand,
                                        basePersona = st?.persona ?: com.example.afrina.core.model.AfrinaPersona.NAFAS,
                                        skinToneSummary = st?.skinTone?.labelFa ?: "گندمی گرم",
                                        eyeLensSummary = st?.eyeLensColor?.labelFa ?: "قهوه‌ای طبیعی",
                                        hairSummary = "${st?.hairStyle?.labelFa ?: ""} (${st?.hairColor?.labelFa ?: ""})",
                                        wardrobeAndAccessoriesSummary = st?.currentOutfit?.nameFa ?: "رسمی",
                                        directedAdScenario = script,
                                    )
                                },
                                onSendPosterToVideo = { posterUri ->
                                    videoStudioViewModel.addSelectedImages(listOf(posterUri))
                                    studioTabIndex = 1
                                    navController.popBackStack()
                                    navigateTo(AfrinaDestination.VideoStudio)
                                },
                                personaRepository = personaRepository,
                                speechToTextEngine = speechToTextEngine,
                                textToSpeechOutputPort = textToSpeechOutputPort,
                            )
                        }
                        if (codingStudioViewModel != null) {
                            composable("coding_studio") {
                                val codingState by codingStudioViewModel.uiState.collectAsStateWithLifecycle()
                                NafasCodingStudioScreen(
                                    uiState = codingState,
                                    onBack = { navController.popBackStack() },
                                    onChatInputChange = codingStudioViewModel::updateChatInput,
                                    onSendChat = codingStudioViewModel::sendChatMessage,
                                    onErrorLogChange = codingStudioViewModel::updateErrorLogDraft,
                                    onApplyExtractedFiles = codingStudioViewModel::applyExtractedFilesToWorkspace,
                                    onCreateNewFile = { path -> codingStudioViewModel.createNewWorkspaceFile(path) },
                                    onSelectFile = codingStudioViewModel::selectActiveFile,
                                    onEditFileContent = codingStudioViewModel::editActiveFileContent,
                                    onSaveActiveFile = codingStudioViewModel::saveActiveFileToDisk,
                                    onDeleteActiveFile = codingStudioViewModel::deleteActiveFile,
                                    onShareActiveFile = codingStudioViewModel::shareActiveFile,
                                    onUpdateGitHubState = codingStudioViewModel::updateGitHubState,
                                    onLoadRepos = codingStudioViewModel::loadGitHubRepos,
                                    onSelectRepo = codingStudioViewModel::selectGitHubRepo,
                                    onCreateRepo = codingStudioViewModel::createNewGitHubRepo,
                                    onBrowseDir = codingStudioViewModel::browseGitHubDirectory,
                                    onOpenGitHubFile = codingStudioViewModel::openGitHubFileIntoWorkspace,
                                    onDiagnoseGitHub = codingStudioViewModel::diagnoseGitHubBuildAndBugs,
                                    onRerunWorkflow = codingStudioViewModel::rerunWorkflow,
                                    onPushWorkspace = codingStudioViewModel::pushWorkspaceFilesToGitHub,
                                    onDismissBanner = codingStudioViewModel::dismissBanner,
                                    onLoadAppTemplate = codingStudioViewModel::loadAppTemplate,
                                )
                            }
                        }
                        composable("wedding_studio") {
                            WeddingMontageStudioScreen(
                                onBack = { navController.popBackStack() },
                                onSendToVideoStudio = { uri ->
                                    videoStudioViewModel.addSelectedImages(listOf(uri))
                                    studioTabIndex = 1
                                    navController.popBackStack()
                                    navigateTo(AfrinaDestination.VideoStudio)
                                },
                            )
                        }
                        composable("beauty_studio") {
                            BeautySalonStudioScreen(
                                onBack = { navController.popBackStack() },
                            )
                        }
                        composable("live_video_call") {
                            LiveVideoCallStudioScreen(
                                onBack = { navController.popBackStack() },
                                onOpen3DStage = { navController.navigate("avatar_3d") },
                                speechToTextEngine = speechToTextEngine,
                                textToSpeechOutputPort = textToSpeechOutputPort,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCapabilitiesMenu) {
        CapabilitiesMenuSheet(
            isFa = isFa,
            onOpenCloudVideo = {
                showCapabilitiesMenu = false
                navController.navigate("cloud_video")
            },
            onOpenSocialHub = {
                showCapabilitiesMenu = false
                socialAndFactoryViewModel.selectTab(2)
                studioTabIndex = 0
                navigateTo(AfrinaDestination.VideoStudio)
            },
            onOpenPipelines = {
                showCapabilitiesMenu = false
                navigateTo(AfrinaDestination.Pipelines)
            },
            onOpenAvatar3D = {
                showCapabilitiesMenu = false
                navController.navigate("avatar_3d")
            },
            onOpenCodingStudio = {
                showCapabilitiesMenu = false
                navController.navigate("coding_studio")
            },
            onOpenWeddingStudio = {
                showCapabilitiesMenu = false
                navController.navigate("wedding_studio")
            },
            onOpenBeautyStudio = {
                showCapabilitiesMenu = false
                navController.navigate("beauty_studio")
            },
            onOpenLiveVideoCall = {
                showCapabilitiesMenu = false
                navController.navigate("live_video_call")
            },
            onDismiss = { showCapabilitiesMenu = false },
        )
    }

    if (showNotifications) {
        NotificationsSheet(
            notifications = dashboardState.notifications,
            isFa = isFa,
            onMarkAllRead = dashboardViewModel::markNotificationsRead,
            onDismiss = { showNotifications = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NotificationsSheet(
    notifications: List<CloudNotification>,
    isFa: Boolean,
    onMarkAllRead: () -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalAfrinaStrings.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = MaterialTheme.shapes.large,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = strings.notificationsTitle,
                    style = MaterialTheme.typography.titleMedium,
                )
                TextButton(onClick = onMarkAllRead) {
                    Text(strings.markAllRead)
                }
            }
            if (notifications.isEmpty()) {
                Text(
                    text = strings.noNotifications,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(notifications, key = { it.id }) { item ->
                        val sevColor = when (item.severity) {
                            NotificationSeverity.SUCCESS -> AfrinaPalette.SageHealthy
                            NotificationSeverity.WARNING -> AfrinaPalette.OchreWarning
                            NotificationSeverity.CRITICAL -> AfrinaPalette.RustAlert
                            NotificationSeverity.INFO -> AfrinaPalette.TerracottaCopper
                        }
                        AfrinaSurfaceCard(highlightColor = sevColor) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = if (isFa) item.titleFa else item.titleEn,
                                    style = MaterialTheme.typography.titleSmall,
                                    modifier = Modifier.weight(1f),
                                )
                                StatusPill(label = item.timestampLabel, color = sevColor, mono = true)
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = if (isFa) item.bodyFa else item.bodyEn,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CapabilitiesMenuSheet(
    isFa: Boolean,
    onOpenCloudVideo: () -> Unit,
    onOpenSocialHub: () -> Unit,
    onOpenPipelines: () -> Unit,
    onOpenAvatar3D: () -> Unit,
    onOpenCodingStudio: () -> Unit,
    onOpenWeddingStudio: () -> Unit = {},
    onOpenBeautyStudio: () -> Unit = {},
    onOpenLiveVideoCall: () -> Unit = {},
    onDismiss: () -> Unit,
) {
    var selectedFutureNote by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = MaterialTheme.shapes.large,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Text(
                    text = if (isFa) "منوی ابزارهای ویژه، در حال تکمیل و برنامه‌های آینده" else "Studio Tools, In-Progress & Future Menu",
                    style = MaterialTheme.typography.titleMedium,
                )
            }

            // 1. Live 3D Avatar Styling Studio (Executable OpenGL ES)
            item {
                AfrinaSurfaceCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenAvatar3D)
                        .testTag("menu_avatar_3d_item"),
                    highlightColor = AfrinaPalette.SageHealthy,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Outlined.FaceRetouchingNatural, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (isFa) "استودیوی ۳بعدی ظاهر نفس و کارگردانی تبلیغ" else "Nafas 3D Appearance & Ad Directing",
                                style = MaterialTheme.typography.titleSmall,
                            )
                        }
                        StatusPill(label = if (isFa) "قابل اجرا" else "Ready", color = AfrinaPalette.SageHealthy)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (isFa) {
                            "تغییر رنگ پوست هم‌خوان با لباس، لنز چشم، مدل و رنگ مو، تاج، نقاب، عینک آفتابی، تاتو موقت و تولید سناریو و آواتار سفارشی."
                        } else {
                            "Customize skin tone matching outfit, eye lenses, hair style/color, crown, veil, sunglasses, tattoos & ad scripts."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            item {
                AfrinaSurfaceCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenCodingStudio)
                        .testTag("menu_coding_studio_item"),
                    highlightColor = AfrinaPalette.SageHealthy,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Outlined.Code, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (isFa) "محیط کدنویسی تخصصی خانم نفس (IDE و گیت‌هاب)" else "Nafas Coding Studio (IDE & GitHub)",
                                style = MaterialTheme.typography.titleSmall,
                            )
                        }
                        StatusPill(label = if (isFa) "قابل اجرا" else "Ready", color = AfrinaPalette.SageHealthy)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (isFa) {
                            "گفتگو برای ساخت برنامه چندفایلی، ویرایشگر کد، رفع باگ و خطای بیلد، ساخت ریپازیتوری جدید و ارسال به گیت‌هاب."
                        } else {
                            "Chat to build multi-file apps, edit code, debug CI errors, create GitHub repos & push PRs."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            item {
                AfrinaSurfaceCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenWeddingStudio)
                        .testTag("menu_wedding_studio_item"),
                    highlightColor = AfrinaPalette.ChampagneGold,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Outlined.Favorite, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (isFa) "استودیوی مونتاژ عکس عروس و داماد" else "Wedding & Couple Montage Studio",
                                style = MaterialTheme.typography.titleSmall,
                            )
                        }
                        StatusPill(label = if (isFa) "قابل اجرا" else "Ready", color = AfrinaPalette.SageHealthy)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (isFa) {
                            "قرار دادن عکس عروس و داماد در صحنه ماشین عروس، ورود به تالار و تشویق حضار، پیست رقص و سفره عقد."
                        } else {
                            "Compose bride & groom portraits into bridal car, hall entrance, dance floor, and sofreh aghd scenes."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            item {
                AfrinaSurfaceCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenBeautyStudio)
                        .testTag("menu_beauty_studio_item"),
                    highlightColor = AfrinaPalette.MutedSage,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Outlined.Storefront, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (isFa) "قالب ویزیتور، آرایشگاه قبل/بعد و مشاوره کلینیک" else "Storefront Templates, Salon & Clinic Studio",
                                style = MaterialTheme.typography.titleSmall,
                            )
                        }
                        StatusPill(label = if (isFa) "قابل اجرا" else "Ready", color = AfrinaPalette.SageHealthy)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (isFa) {
                            "شخصی‌سازی سربرگ آرایشگاه، مزون و بوتیک، نمایش قبل/بعد مجازی، بلور و شطرنجی کردن چهره و راهنمای مشاوره‌ای تناسب."
                        } else {
                            "Custom shop headers, virtual salon before/after, face blur/pixelate anonymization, and proportion guides."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            item {
                AfrinaSurfaceCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenLiveVideoCall)
                        .testTag("menu_live_video_call_item"),
                    highlightColor = AfrinaPalette.TerracottaCopper,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Outlined.RecordVoiceOver, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (isFa) "استودیوی لب‌زنی و تماس تصویری زنده هوش مصنوعی" else "Live AI Video Call & Lip-Sync Studio",
                                style = MaterialTheme.typography.titleSmall,
                            )
                        }
                        StatusPill(label = if (isFa) "آنلاین/آفلاین" else "Live", color = AfrinaPalette.SageHealthy)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (isFa) {
                            "مکالمه تصویری زنده با حرکت هماهنگ لب، پلک، ابرو، تکان سر و نفس‌کشیدن — پشتیبانی هم‌زمان از Firebase AI و حالت آفلاین."
                        } else {
                            "Real-time animated presenter with phoneme-to-viseme lip-sync, blinks, breathing & head nods (online + offline)."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // 2. در حال کار و تکمیل
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (isFa) "در حال کار و تکمیل" else "Work in Progress",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    StatusPill(
                        label = if (isFa) "در حال کار و تکمیل" else "In Progress",
                        color = AfrinaPalette.OchreWarning,
                    )
                }
            }
            item {
                AfrinaSurfaceCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenCloudVideo)
                        .testTag("menu_cloud_video_item"),
                    highlightColor = AfrinaPalette.OchreWarning,
                ) {
                    Text(
                        text = if (isFa) "استودیوی ویدیوی ابری (Veo 2 / 3)" else "Cloud Video Studio (Veo)",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        text = if (isFa) "نیازمند تکمیل درگاه OAuth2 و تایید بودجه یا اتصال سرور GPU شخصی ۲۴ گیگابایتی." else "Requires OAuth2 gateway + budget approval or 24GB GPU backend.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            item {
                AfrinaSurfaceCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenSocialHub)
                        .testTag("menu_social_hub_item"),
                    highlightColor = AfrinaPalette.OchreWarning,
                ) {
                    Text(
                        text = if (isFa) "انتشار خودکار سوشال هاب (اینستاگرام و یوتیوب)" else "Social Hub Auto-Publishing (IG / YouTube)",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        text = if (isFa) "صف پیش‌نویس آماده است؛ اتصال رسمی انتشار خودکار به Meta Graph و YouTube در حال تکمیل." else "Staging queue works; official Meta Graph & YouTube OAuth publishing is in progress.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            item {
                AfrinaSurfaceCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenPipelines)
                        .testTag("menu_pipelines_item"),
                    highlightColor = AfrinaPalette.OchreWarning,
                ) {
                    Text(
                        text = if (isFa) "پایپ‌لاین ساخت و استقرار خودکار (CI/CD)" else "Automated Build & Deploy Pipelines",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        text = if (isFa) "شبیه‌ساز پایپ‌لاین آماده است؛ اجرای مستقیم ساخت APK در گیت‌هاب اکشنز نیازمند توکن PAT است." else "Pipeline preview ready; direct APK workflow triggers require GitHub PAT.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // 3. برنامه‌های آینده
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (isFa) "برنامه‌های آینده" else "Future Plans",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    StatusPill(
                        label = if (isFa) "برنامه‌های آینده" else "Future Plans",
                        color = AfrinaPalette.BronzeSimulated,
                    )
                }
            }
            item {
                AfrinaSurfaceCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clickable {
                            selectedFutureNote = if (isFa) {
                                "تماس تصویری زنده با لب‌سینک ریل‌تایم و پرو مجازی لباس از گالری روی عکس واقعی نیازمند سرور استریم GPU ۲۴ گیگابایتی (LivePortrait + IDM-VTON / WebRTC) است که در فاز بعدی روی VPS اختصاصی فعال می‌شود. هم‌اکنون می‌توانید ظاهر ۳بعدی نفس را تغییر داده و پرامپت پوستر آن را بسازید."
                            } else {
                                "Live video call & real-time gallery garment neural try-on require a dedicated 24GB GPU streaming server (LivePortrait + IDM-VTON)."
                            }
                        },
                    highlightColor = AfrinaPalette.BronzeSimulated,
                ) {
                    Text(
                        text = if (isFa) "تماس تصویری زنده با نفس و پرو لباس از گالری" else "Live Video Call & Gallery Garment Try-On",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        text = if (isFa) "نیازمند سرور GPU ۲۴ گیگابایتی و وب‌سوکت استریم تصویر زنده." else "Planned for dedicated 24GB GPU streaming server.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            item {
                AfrinaSurfaceCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clickable {
                            selectedFutureNote = if (isFa) {
                                "اتصال خودکار پلتفرم‌های داخلی آپارات، بله و روبیکا در فاز آینده پس از صدور API رسمی پنل‌های مربوطه اضافه خواهد شد. در حال حاضر تلگرام به‌طور کامل در سرور بک‌اند پشتیبانی می‌شود."
                            } else {
                                "Aparat, Bale, and Rubika automation are planned for future release. Telegram storefront is active in :backend."
                            }
                        },
                    highlightColor = AfrinaPalette.BronzeSimulated,
                ) {
                    Text(
                        text = if (isFa) "اتصال خودکار آپارات، بله و روبیکا" else "Aparat, Bale & Rubika Auto-Publish",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        text = if (isFa) "در لیست توسعه آینده پس از تکمیل درگاه‌های بین‌المللی." else "Scheduled in upcoming roadmap phase.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            selectedFutureNote?.let { note ->
                item {
                    AfrinaSurfaceCard(highlightColor = AfrinaPalette.BronzeSimulated) {
                        Text(
                            text = note,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}
