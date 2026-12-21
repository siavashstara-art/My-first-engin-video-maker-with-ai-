package com.example.afrina.feature.social

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.afrina.core.authority.EmergencyControlCenter
import com.example.afrina.core.authority.EmergencyControlState
import com.example.afrina.core.authority.SocialPlatform
import com.example.afrina.core.authority.UniversalAuthoritySystem
import com.example.afrina.core.factory.AfrinaContentFactoryEngine
import com.example.afrina.core.factory.ContentDeliverableType
import com.example.afrina.core.factory.ContentFactoryJob
import com.example.afrina.core.factory.LicensedMediaAssetRecord
import com.example.afrina.core.factory.MediaDiscoveryBatchResult
import com.example.afrina.core.factory.ProductionMode
import com.example.afrina.core.social.AfrinaSocialHubEngine
import com.example.afrina.core.social.PublishingMode
import com.example.afrina.core.social.SocialAccountProfile
import com.example.afrina.core.social.SocialContentItem
import com.example.afrina.core.social.SocialPublishState
import com.example.afrina.core.voice.AndroidSpeechToTextEngine
import com.example.afrina.core.voice.AndroidTextToSpeechOutputPort
import com.example.afrina.core.voice.MicrophonePermissionState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SocialAndFactoryUiState(
    val selectedTab: Int = 0,
    val deliverableType: ContentDeliverableType = ContentDeliverableType.REEL,
    val productionMode: ProductionMode = ProductionMode.PURE_AI_GENERATION,
    val publishingMode: PublishingMode = PublishingMode.APPROVAL,
    val targetPlatform: SocialPlatform = SocialPlatform.INSTAGRAM,
    val commandInput: String = "",
    val selectedPhotoUris: List<String> = emptyList(),
    val isVoiceListening: Boolean = false,
    val livePartialTranscript: String = "",
    val micPermissionGranted: Boolean = false,
    val isProcessing: Boolean = false,
    val feedbackMessage: String? = null,
    val jobs: List<ContentFactoryJob> = emptyList(),
    val assets: List<LicensedMediaAssetRecord> = emptyList(),
    val socialAccounts: List<SocialAccountProfile> = emptyList(),
    val socialItems: List<SocialContentItem> = emptyList(),
    val emergencyState: EmergencyControlState = EmergencyControlState(),
    val clientGrants: List<com.example.afrina.core.authority.ClientDelegatedGrant> = emptyList(),
    val auditRecords: List<com.example.afrina.core.authority.UniversalAuditRecord> = emptyList(),
    val mediaDiscoveryResult: MediaDiscoveryBatchResult? = null,
    val isVocalRecording: Boolean = false,
    val activeRecordingJobId: String? = null,
    val musicCopyrightAudit: com.example.afrina.core.factory.MusicCopyrightAudit? = null,
    val factorySnapshot: com.example.afrina.core.factory.NafasFactorySnapshot = com.example.afrina.core.factory.NafasFactorySnapshot(),
    val lastSpecialistResponse: com.example.afrina.core.nafas.NafasSpecialistResponse? = null,
)

class SocialAndFactoryViewModel(
    private val contentFactoryEngine: AfrinaContentFactoryEngine,
    private val socialHubEngine: AfrinaSocialHubEngine,
    private val uaps: UniversalAuthoritySystem,
    private val emergencyControl: EmergencyControlCenter,
    private val ttsOutputPort: AndroidTextToSpeechOutputPort,
    private val sttEngine: AndroidSpeechToTextEngine,
    context: android.content.Context? = null,
    private val nafasAiFactoryEngine: com.example.afrina.core.factory.NafasAiFactoryEngine = com.example.afrina.core.factory.NafasAiFactoryEngine(),
    private val nafasSpecialistCoordinator: com.example.afrina.core.nafas.NafasSpecialistCoordinator? = null,
) : ViewModel() {

    val vocalRecorder = context?.let { com.example.afrina.core.factory.CreatorVocalRecorder(it) }

    private val selectedTabFlow = MutableStateFlow(0)
    private val deliverableFlow = MutableStateFlow(ContentDeliverableType.REEL)
    private val productionModeFlow = MutableStateFlow(ProductionMode.PURE_AI_GENERATION)
    private val publishingModeFlow = MutableStateFlow(PublishingMode.APPROVAL)
    private val platformFlow = MutableStateFlow(SocialPlatform.INSTAGRAM)
    private val photoUrisFlow = MutableStateFlow<List<String>>(emptyList())
    private val processingFlow = MutableStateFlow(false)
    private val feedbackFlow = MutableStateFlow<String?>(null)
    private val micGrantedFlow = MutableStateFlow(false)
    private val discoveryResultFlow = MutableStateFlow<MediaDiscoveryBatchResult?>(null)
    private val vocalRecordingFlow = MutableStateFlow(false)
    private val activeRecordingJobIdFlow = MutableStateFlow<String?>(null)
    private val musicCopyrightAuditFlow = MutableStateFlow<com.example.afrina.core.factory.MusicCopyrightAudit?>(null)
    private val lastSpecialistResponseFlow = MutableStateFlow<com.example.afrina.core.nafas.NafasSpecialistResponse?>(null)

    init {
        viewModelScope.launch {
            contentFactoryEngine.hydrateFromDatabase()
            socialHubEngine.hydrateFromDatabase()
            uaps.hydrateFromDatabase()
        }
    }

    val uiState: StateFlow<SocialAndFactoryUiState> = combine(
        selectedTabFlow,
        deliverableFlow,
        productionModeFlow,
        publishingModeFlow,
        platformFlow,
        photoUrisFlow,
        processingFlow,
        feedbackFlow,
        micGrantedFlow,
        discoveryResultFlow,
        contentFactoryEngine.observeJobs(),
        contentFactoryEngine.observeAssets(),
        socialHubEngine.observeAllAccountsRaw(),
        socialHubEngine.observeAllContentRaw(),
        emergencyControl.observeState(),
        uaps.observeClientGrants(),
        uaps.observeUniversalAudits(),
        sttEngine.livePartialFlow,
        vocalRecordingFlow,
        activeRecordingJobIdFlow,
        musicCopyrightAuditFlow,
        nafasAiFactoryEngine.observeSnapshot(),
        lastSpecialistResponseFlow,
    ) { args ->
        val tab = args[0] as Int
        val del = args[1] as ContentDeliverableType
        val pMode = args[2] as ProductionMode
        val pubMode = args[3] as PublishingMode
        val plt = args[4] as SocialPlatform
        val uris = args[5] as List<String>
        val proc = args[6] as Boolean
        val fdb = args[7] as String?
        val mic = args[8] as Boolean
        val disc = args[9] as MediaDiscoveryBatchResult?
        val jobs = args[10] as List<ContentFactoryJob>
        val assets = args[11] as List<LicensedMediaAssetRecord>
        val accounts = args[12] as List<SocialAccountProfile>
        val items = args[13] as List<SocialContentItem>
        val emg = args[14] as EmergencyControlState
        val grants = args[15] as List<com.example.afrina.core.authority.ClientDelegatedGrant>
        val audits = args[16] as List<com.example.afrina.core.authority.UniversalAuditRecord>
        val partial = args[17] as com.example.afrina.core.voice.SpeechRecognitionPartial?
        val vocalActive = args[18] as Boolean
        val recJobId = args[19] as String?
        val musicAudit = args[20] as com.example.afrina.core.factory.MusicCopyrightAudit?
        val factorySnap = args[21] as com.example.afrina.core.factory.NafasFactorySnapshot
        val specResp = args[22] as com.example.afrina.core.nafas.NafasSpecialistResponse?

        SocialAndFactoryUiState(
            selectedTab = tab,
            deliverableType = del,
            productionMode = pMode,
            publishingMode = pubMode,
            targetPlatform = plt,
            selectedPhotoUris = uris,
            isProcessing = proc,
            feedbackMessage = fdb,
            micPermissionGranted = mic,
            mediaDiscoveryResult = disc,
            jobs = jobs,
            assets = assets,
            socialAccounts = accounts,
            socialItems = items,
            emergencyState = emg,
            clientGrants = grants,
            auditRecords = audits,
            livePartialTranscript = partial?.text.orEmpty(),
            isVoiceListening = partial != null,
            isVocalRecording = vocalActive,
            activeRecordingJobId = recJobId,
            musicCopyrightAudit = musicAudit,
            factorySnapshot = factorySnap,
            lastSpecialistResponse = specResp,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SocialAndFactoryUiState(),
    )

    fun selectTab(index: Int) {
        selectedTabFlow.value = index
    }

    fun selectDeliverableType(type: ContentDeliverableType) {
        deliverableFlow.value = type
        platformFlow.value = type.defaultPlatform
    }

    fun selectProductionMode(mode: ProductionMode) {
        productionModeFlow.value = mode
    }

    fun selectPublishingMode(mode: PublishingMode) {
        publishingModeFlow.value = mode
    }

    fun selectPlatform(platform: SocialPlatform) {
        platformFlow.value = platform
    }

    fun setSelectedPhotoUris(uris: List<Uri>) {
        photoUrisFlow.value = uris.map { it.toString() }
    }

    fun dismissFeedback() {
        feedbackFlow.value = null
    }

    fun setMicrophonePermission(granted: Boolean) {
        micGrantedFlow.value = granted
    }

    fun startVoiceRecording() {
        viewModelScope.launch {
            sttEngine.beginStream("fa-IR")
        }
    }

    fun stopVoiceAndSubmit(transcriptOverride: String?, rawCommand: String) {
        viewModelScope.launch {
            runCatching { sttEngine.finalizeUtterance("stt-session") }
            val text = transcriptOverride?.trim()?.takeIf { it.isNotBlank() }
                ?: sttEngine.livePartialFlow.value?.text?.trim()
                ?: rawCommand.trim()
            if (text.isNotBlank()) {
                createContentFromCommand(text, isVoice = true)
            }
        }
    }

    fun createContentFromCommand(commandText: String, isVoice: Boolean = false) {
        if (commandText.isBlank()) return
        viewModelScope.launch {
            processingFlow.value = true
            feedbackFlow.value = null
            val actor = uaps.currentFounderActor()
            val res = contentFactoryEngine.createFromVoiceOrTextCommand(
                actor = actor,
                targetTenantId = "founder-primary",
                rawCommand = commandText,
                explicitDeliverableType = deliverableFlow.value,
                explicitPlatform = platformFlow.value,
                explicitProductionMode = productionModeFlow.value,
                localImageUriStrings = photoUrisFlow.value,
                publishingMode = publishingModeFlow.value,
                isVoiceInput = isVoice,
            )
            processingFlow.value = false
            feedbackFlow.value = res.fold(
                onSuccess = { job -> "محتوای «${job.title}» با موفقیت ساخته شد (${job.deliverableType.displayNameFa})." },
                onFailure = { err -> err.message ?: "خطا در ساخت محتوا" },
            )
        }
    }

    fun createSalesReel60s(
        productName: String,
        offerHighlight: String,
        callToAction: String,
        autoSynthesizeDubbing: Boolean = false,
    ) {
        if (productName.isBlank()) return
        viewModelScope.launch {
            processingFlow.value = true
            feedbackFlow.value = null
            deliverableFlow.value = ContentDeliverableType.SALES_REEL_60S
            val actor = uaps.currentFounderActor()
            val res = contentFactoryEngine.createSalesReel60s(
                actor = actor,
                targetTenantId = "founder-primary",
                productOrServiceName = productName,
                offerHighlight = offerHighlight,
                callToAction = callToAction,
                targetPlatform = platformFlow.value,
                productionMode = productionModeFlow.value,
                localImageUriStrings = photoUrisFlow.value,
                publishingMode = publishingModeFlow.value,
                autoSynthesizeDubbing = autoSynthesizeDubbing,
            )
            processingFlow.value = false
            feedbackFlow.value = res.fold(
                onSuccess = { job ->
                    val totalSec = ((job.scriptPlan?.scenes?.sumOf { it.durationMs } ?: 60_000L) / 1_000L).toInt()
                    "ریلز فروش ${totalSec} ثانیه‌ای «${job.title}» با ۵ صحنه و زیرنویس SRT ساخته شد."
                },
                onFailure = { err -> err.message ?: "خطا در ساخت ریلز فروش ۶۰ ثانیه‌ای" },
            )
        }
    }

    fun exportJobMp4(jobId: String) {
        viewModelScope.launch {
            processingFlow.value = true
            val actor = uaps.currentFounderActor()
            val res = contentFactoryEngine.exportJobToLocalMp4(actor, jobId, photoUrisFlow.value)
            processingFlow.value = false
            feedbackFlow.value = res.fold(
                onSuccess = { "فایل MP4 720p با موفقیت رندر شد." },
                onFailure = { err -> err.message ?: "خطا در رندر ویدیو" },
            )
        }
    }

    fun stageJobToSocial(jobId: String, accountId: String) {
        viewModelScope.launch {
            processingFlow.value = true
            val actor = uaps.currentFounderActor()
            val res = contentFactoryEngine.stageJobToSocialHub(
                actor = actor,
                jobId = jobId,
                accountId = accountId,
                publishingMode = publishingModeFlow.value,
            )
            processingFlow.value = false
            feedbackFlow.value = res.fold(
                onSuccess = { item -> "محتوا به سوشال هاب منتقل شد (وضعیت: ${item.publishState.name})." },
                onFailure = { err -> err.message ?: "خطا در انتقال به سوشال هاب" },
            )
        }
    }

    fun searchMedia(source: com.example.afrina.core.factory.AssetSourceKind, query: String) {
        viewModelScope.launch {
            processingFlow.value = true
            val actor = uaps.currentFounderActor()
            val res = contentFactoryEngine.searchExternalLicensedMedia(
                actor = actor,
                targetTenantId = "founder-primary",
                source = source,
                query = query,
            )
            processingFlow.value = false
            res.onSuccess { batch ->
                discoveryResultFlow.value = batch
                feedbackFlow.value = batch.statusNoteFa.ifBlank { "${batch.assets.size} دارایی رسانه‌ای از منبع یافت شد." }
            }.onFailure { err ->
                feedbackFlow.value = err.message ?: "خطا در جستجوی رسانه"
            }
        }
    }

    fun translateAndDubEnglishSource(
        englishSourceText: String,
        selectedAssetId: String? = null,
    ) {
        if (englishSourceText.isBlank()) return
        viewModelScope.launch {
            processingFlow.value = true
            feedbackFlow.value = null
            val actor = uaps.currentFounderActor()
            val res = contentFactoryEngine.translateAndDubEnglishContent(
                actor = actor,
                targetTenantId = "founder-primary",
                englishSourceText = englishSourceText,
                explicitDeliverableType = deliverableFlow.value,
                explicitPlatform = platformFlow.value,
                selectedAssetIds = listOfNotNull(selectedAssetId),
                localImageUriStrings = photoUrisFlow.value,
                publishingMode = publishingModeFlow.value,
            )
            processingFlow.value = false
            feedbackFlow.value = res.fold(
                onSuccess = { job ->
                    "ریمیکس و ترجمه/زیرنویس فارسی «${job.title}» (${job.scriptGenerationOrigin}) با فایل صوتی و زیرنویس SRT آماده شد."
                },
                onFailure = { err -> err.message ?: "خطا در ترجمه و ریمیکس محتوا" },
            )
        }
    }

    fun connectSocialAccount(platform: SocialPlatform, handle: String, secret: String, isPro: Boolean) {
        viewModelScope.launch {
            processingFlow.value = true
            val actor = uaps.currentFounderActor()
            val res = socialHubEngine.connectAccount(
                actor = actor,
                targetTenantId = "founder-primary",
                platform = platform,
                accountHandle = handle,
                displayName = handle,
                externalAccountId = "ext-${handle.hashCode()}",
                rawSecretCredential = secret,
                isProfessionalOrChannel = isPro,
            )
            processingFlow.value = false
            feedbackFlow.value = res.fold(
                onSuccess = { "حساب با موفقیت متصل شد." },
                onFailure = { err -> err.message ?: "خطا در اتصال حساب" },
            )
        }
    }

    fun approveSocialItem(itemId: String, approved: Boolean) {
        viewModelScope.launch {
            val actor = uaps.currentFounderActor()
            socialHubEngine.approveContentItem(actor, itemId, approved)
        }
    }

    fun publishSocialItem(itemId: String) {
        viewModelScope.launch {
            processingFlow.value = true
            val actor = uaps.currentFounderActor()
            val res = socialHubEngine.publishContentItem(actor, itemId)
            processingFlow.value = false
            feedbackFlow.value = res.fold(
                onSuccess = { "محتوا با موفقیت در پلتفرم منتشر شد." },
                onFailure = { err -> err.message ?: "خطا در انتشار محتوا" },
            )
        }
    }

    fun startCreatorVocalRecording(jobId: String) {
        val rec = vocalRecorder ?: return
        activeRecordingJobIdFlow.value = jobId
        vocalRecordingFlow.value = true
        rec.startRecording(jobId)
        feedbackFlow.value = "شروع ضبط صدای خود روی پروژه..."
    }

    fun stopCreatorVocalRecording(jobId: String) {
        val rec = vocalRecorder ?: return
        val fileRes = rec.stopRecording()
        vocalRecordingFlow.value = false
        activeRecordingJobIdFlow.value = null
        val file = fileRes.getOrNull()
        feedbackFlow.value = if (file != null && file.exists()) "صدای شما با موفقیت ضبط و روی ویدیو تنظیم شد." else "خطا در ذخیره صدای ضبط شده."
    }

    fun synthesizeStudioDubbing(jobId: String) {
        viewModelScope.launch {
            processingFlow.value = true
            val actor = uaps.currentFounderActor()
            val res = contentFactoryEngine.synthesizeStudioDubbing(actor, jobId)
            processingFlow.value = false
            feedbackFlow.value = res.fold(
                onSuccess = { "دوبله و زیرنویس انگلیسی/فارسی با موفقیت سنتز شد." },
                onFailure = { err -> err.message ?: "خطا در سنتز دوبله" },
            )
        }
    }

    fun auditMusicCopyrightForJob(jobId: String) {
        viewModelScope.launch {
            val job = contentFactoryEngine.getJob(jobId)
            if (job != null) {
                val assets = job.selectedAssetIds.mapNotNull { contentFactoryEngine.getAsset(it) }
                val audioAsset = assets.firstOrNull { it.mediaKind == com.example.afrina.core.factory.AssetMediaKind.AUDIO }
                val audit = if (audioAsset != null) {
                    com.example.afrina.core.factory.CopyrightAndRightsIntelligence.evaluateMusicTrackCopyright(
                        trackTitle = audioAsset.title,
                        sourceKind = audioAsset.sourceKind,
                        licenseType = audioAsset.licenseType,
                        artist = audioAsset.originalCreator,
                    )
                } else {
                    com.example.afrina.core.factory.CopyrightAndRightsIntelligence.evaluateMusicTrackCopyright(
                        trackTitle = "Default Royalty-Free Ambient Beat",
                        sourceKind = com.example.afrina.core.factory.AssetSourceKind.AFRINA_AI_GENERATED,
                        licenseType = com.example.afrina.core.factory.AssetLicenseType.ROYALTY_FREE,
                        artist = "Afrina Studio",
                    )
                }
                musicCopyrightAuditFlow.value = audit
                feedbackFlow.value = "بررسی کپی‌رایت موسیقی: ${audit.warningFa}"
            }
        }
    }

    fun triggerEmergencyStop() {
        viewModelScope.launch {
            val actor = uaps.currentFounderActor()
            val res = emergencyControl.stopAllPublishing(actor, reason = "توقف اضطراری توسط بنیان‌گذار از استودیو")
            feedbackFlow.value = res.fold(
                onSuccess = { rep -> "توقف اضطراری اعمال شد: ${rep.cancelledJobIds.size} کار متوقف شد." },
                onFailure = { err -> err.message ?: "خطا در توقف اضطراری" },
            )
        }
    }

    fun resumeWorkflows() {
        viewModelScope.launch {
            val actor = uaps.currentFounderActor()
            emergencyControl.resumePublishingWorkflows(actor)
            feedbackFlow.value = "جریان‌های انتشار و اتوماسیون ازسرگیری شدند."
        }
    }

    fun createWhiteLabelTwinOrder(
        customerId: String,
        brandName: String,
        editionTier: com.example.afrina.core.persona.AfrinaEditionTier,
        customAssistantName: String = "نفس اختصاصی",
    ) {
        val res = nafasAiFactoryEngine.createWhiteLabelTwinOrder(
            actorEditionTier = com.example.afrina.core.persona.AfrinaEditionTier.FOUNDER_MASTER,
            actorTenantId = "tenant:master_owner",
            customerId = customerId,
            brandName = brandName,
            targetEditionTier = editionTier,
            customAssistantName = customAssistantName,
        )
        feedbackFlow.value = res.fold(
            onSuccess = { ord ->
                "سفارش همزاد اختصاصی ${ord.brandName} (${ord.editionTier.name} | سقف ${ord.maxContentRating.name}) ثبت شد."
            },
            onFailure = { err -> err.message ?: "خطا در ثبت سفارش کارخانه" },
        )
    }

    fun createEnterpriseClientProject(
        employerName: String,
        projectName: String,
        projectType: com.example.afrina.core.factory.ClientProjectType,
        isolatedRepo: String,
    ) {
        val res = nafasAiFactoryEngine.createEnterpriseClientProject(
            actorEditionTier = com.example.afrina.core.persona.AfrinaEditionTier.ENTERPRISE,
            actorTenantId = "tenant:customer:$employerName",
            targetTenantId = "tenant:customer:$employerName",
            employerName = employerName,
            projectName = projectName,
            projectType = projectType,
            isolatedRepoIdentifier = isolatedRepo,
            employerApproved = true,
        )
        feedbackFlow.value = res.fold(
            onSuccess = { prj -> "پروژه ایزوله کارفرما «${prj.projectName}» (${prj.projectType.displayNameFa}) ایجاد شد." },
            onFailure = { err -> err.message ?: "خطا در ایجاد پروژه کارفرما" },
        )
    }

    fun runNafasSpecialistDomainQuery(
        domain: com.example.afrina.core.nafas.NafasSpecialistDomain,
        query: String,
        editionTier: com.example.afrina.core.persona.AfrinaEditionTier = com.example.afrina.core.persona.AfrinaEditionTier.FOUNDER_MASTER,
    ) {
        val coordinator = nafasSpecialistCoordinator ?: run {
            feedbackFlow.value = "هماهنگ‌کننده ۹ حوزه نفس هنوز متصل نشده است."
            return
        }
        viewModelScope.launch {
            processingFlow.value = true
            val resp = coordinator.handleSpecialistQuery(
                request = com.example.afrina.core.nafas.NafasSpecialistQueryRequest(
                    query = query,
                    editionTier = editionTier,
                    requestedContentRating = editionTier.maxAllowedContentRating,
                ),
                explicitDomain = domain,
            )
            lastSpecialistResponseFlow.value = resp
            processingFlow.value = false
            feedbackFlow.value = "پاسخ نفس در حوزه ${domain.titleFa} [${resp.providerUsed}] آماده شد."
        }
    }

    fun spawnCustomAvatarAndAdCampaign(
        brandOrApp: String,
        basePersona: com.example.afrina.core.model.AfrinaPersona,
        skinToneSummary: String,
        eyeLensSummary: String,
        hairSummary: String,
        wardrobeAndAccessoriesSummary: String,
        directedAdScenario: String,
    ) {
        viewModelScope.launch {
            val res = nafasAiFactoryEngine.createCustomAvatarAndAdBlueprint(
                actorEditionTier = com.example.afrina.core.persona.AfrinaEditionTier.FOUNDER_MASTER,
                actorTenantId = "tenant:master_owner",
                targetBrandOrApp = brandOrApp,
                avatarDisplayName = "آواتار اختصاصی $brandOrApp",
                basePersona = basePersona,
                skinToneSummary = skinToneSummary,
                eyeLensSummary = eyeLensSummary,
                hairSummary = hairSummary,
                wardrobeAndAccessoriesSummary = wardrobeAndAccessoriesSummary,
                directedAdScenario = directedAdScenario,
            )
            res.fold(
                onSuccess = { bp ->
                    contentFactoryEngine.createFromVoiceOrTextCommand(
                        actor = uaps.currentFounderActor(),
                        targetTenantId = "master",
                        rawCommand = "تولید تبلیغ و ریلز فروش برای ${bp.targetBrandOrApp} با آواتار ${bp.avatarDisplayName}:\n${bp.directedAdScenario}",
                        explicitDeliverableType = ContentDeliverableType.SALES_REEL_60S,
                        explicitProductionMode = ProductionMode.HYBRID_PRODUCTION,
                        isVoiceInput = false,
                    )
                    feedbackFlow.value = "آواتار ${bp.avatarDisplayName} (${bp.blueprintId}) و سناریوی کارگردانی تبلیغ آن با موفقیت در کارخانه محتوا ثبت شد."
                },
                onFailure = { err ->
                    feedbackFlow.value = err.message ?: "خطا در ساخت آواتار و سناریوی تبلیغ"
                },
            )
        }
    }
}
