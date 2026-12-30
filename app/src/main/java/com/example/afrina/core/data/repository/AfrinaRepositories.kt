package com.example.afrina.core.data.repository

import android.content.Context
import com.example.afrina.core.ai.CentralAiProviderRouter
import com.example.afrina.core.ai.PersonaDispatcher
import com.example.afrina.core.cloudvideo.CloudVideoBackendTransport
import com.example.afrina.core.cloudvideo.CloudVideoCostBreakdown
import com.example.afrina.core.cloudvideo.VideoGenerationJob
import com.example.afrina.core.cloudvideo.VideoGenerationPort
import com.example.afrina.core.cloudvideo.VideoGenerationProvider
import com.example.afrina.core.cloudvideo.VideoGenerationRequest
import com.example.afrina.core.data.local.AfrinaDatabase
import com.example.afrina.core.data.local.ApprovalEntity
import com.example.afrina.core.data.local.AuditLogEntity
import com.example.afrina.core.domain.AgentRepository
import com.example.afrina.core.domain.AiRouterRepository
import com.example.afrina.core.domain.CloudVideoGenerationRepository
import com.example.afrina.core.domain.CloudVideoSubmitOutcome
import com.example.afrina.core.domain.ImageGenerationRepository
import com.example.afrina.core.domain.ImageGenerationSubmitOutcome
import com.example.afrina.core.domain.NotificationRepository
import com.example.afrina.core.domain.PipelineRepository
import com.example.afrina.core.domain.ProjectRepository
import com.example.afrina.core.domain.VaultCryptoManager
import com.example.afrina.core.domain.VideoCompositionRepository
import com.example.afrina.core.image.ImageCostBreakdown
import com.example.afrina.core.image.ImageGenerationJob
import com.example.afrina.core.image.ImageGenerationPort
import com.example.afrina.core.image.ImageGenerationProvider
import com.example.afrina.core.image.ImageGenerationRequest
import com.example.afrina.core.model.AfrinaPersona
import com.example.afrina.core.model.AfrinaProject
import com.example.afrina.core.model.AgentActivity
import com.example.afrina.core.model.AgentDefinition
import com.example.afrina.core.model.AgentExecutionState
import com.example.afrina.core.model.AgentRole
import com.example.afrina.core.model.AiRouteOutcome
import com.example.afrina.core.model.AiUsageLedgerEntry
import com.example.afrina.core.model.ApprovalRequest
import com.example.afrina.core.model.ApprovalStatus
import com.example.afrina.core.model.AuditLogEntry
import com.example.afrina.core.model.BuildPipelineRun
import com.example.afrina.core.model.CloudNotification
import com.example.afrina.core.model.CostTransparencySummary
import com.example.afrina.core.model.DataClassification
import com.example.afrina.core.model.DeploymentRecord
import com.example.afrina.core.model.DeploymentTarget
import com.example.afrina.core.model.DevTask
import com.example.afrina.core.model.FallbackEvent
import com.example.afrina.core.model.GitHubRepoConnection
import com.example.afrina.core.model.NotificationSeverity
import com.example.afrina.core.model.OwnerSpendingPolicy
import com.example.afrina.core.model.PaidApprovalGrant
import com.example.afrina.core.model.PaidInferenceProposal
import com.example.afrina.core.model.PipelineStatus
import com.example.afrina.core.model.ProjectHealthStatus
import com.example.afrina.core.model.ProviderQuotaStatus
import com.example.afrina.core.model.ProviderTier
import com.example.afrina.core.model.SystemHealthSnapshot
import com.example.afrina.core.model.TaskComplexity
import com.example.afrina.core.model.TaskPriority
import com.example.afrina.core.model.TaskRoutingRequest
import com.example.afrina.core.model.TaskStatus
import com.example.afrina.core.model.UsageCostCategory
import com.example.afrina.core.video.AndroidMediaCodecVideoComposer
import com.example.afrina.core.video.VideoCompositionJob
import com.example.afrina.core.video.VideoCompositionRequest
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

fun ApprovalEntity.toPaidApprovalGrant(): PaidApprovalGrant = PaidApprovalGrant(
    approvalId = id,
    persona = AfrinaPersona.NAFAS,
    targetProviderId = "firebase-ai-logic",
    targetModelId = "gemini-3.5-flash-lite",
    complexity = TaskComplexity.COMPLEX_REASONING,
    requiresCoding = false,
    requiredModalities = emptySet(),
    dataClassification = DataClassification.PUBLIC_OR_SYNTHETIC,
    explicitSensitiveDataAuthorized = false,
    maxApprovedCostUsd = 0.0,
)

object SeedDataInitializer {
    suspend fun ensureSeeded(db: AfrinaDatabase) = Unit
}

class LocalProjectRepository(private val db: AfrinaDatabase) : ProjectRepository {
    private val projectsFlow = MutableStateFlow(
        listOf(
            AfrinaProject(
                id = "proj-1",
                name = "Afrina Mobile App",
                nameFa = "اپلیکیشن موبایل آفرینا",
                slug = "afrina-mobile-app",
                description = "AI video, wedding montage, beauty templates & live lip-sync studio",
                descriptionFa = "استودیوی هوشمند ویدیو، مونتاژ عروس و داماد، زیبایی و لب‌زنی زنده",
                stackTags = listOf("Kotlin", "Compose", "Room", "Firebase AI"),
                healthStatus = ProjectHealthStatus.HEALTHY,
                repoFullName = "afrina-ai/mobile-app",
                defaultBranch = "main",
                lastCommitSha = "7a8b9c0",
                lastBuildStatus = PipelineStatus.PASSED,
                activeEnvironment = "Android",
                updatedAtEpochMs = System.currentTimeMillis(),
            ),
        ),
    )
    private val tasksFlow = MutableStateFlow<List<DevTask>>(emptyList())

    override fun observeProjects(): Flow<List<AfrinaProject>> = projectsFlow
    override fun observeTasks(): Flow<List<DevTask>> = tasksFlow

    override suspend fun createProject(name: String, repoFullName: String, stackTags: List<String>, description: String) {
        val id = "proj-${System.currentTimeMillis()}"
        projectsFlow.value = listOf(
            AfrinaProject(
                id = id,
                name = name,
                nameFa = name,
                slug = name.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').ifBlank { id },
                description = description,
                descriptionFa = description,
                stackTags = stackTags.ifEmpty { listOf("Kotlin", "Compose") },
                healthStatus = ProjectHealthStatus.HEALTHY,
                repoFullName = repoFullName.ifBlank { "afrina-ai/$id" },
                defaultBranch = "main",
                lastCommitSha = "HEAD",
                lastBuildStatus = PipelineStatus.PASSED,
                activeEnvironment = "Local",
                updatedAtEpochMs = System.currentTimeMillis(),
            ),
        ) + projectsFlow.value
    }

    override suspend fun createTask(projectId: String, title: String, priority: TaskPriority, assignedAgent: AgentRole?) {
        val now = System.currentTimeMillis()
        tasksFlow.value = listOf(
            DevTask(
                id = "task-$now",
                projectId = projectId,
                title = title,
                titleFa = title,
                priority = priority,
                status = TaskStatus.OPEN,
                assignedAgent = assignedAgent,
                requiresApproval = priority == TaskPriority.CRITICAL,
                updatedAtEpochMs = now,
            ),
        ) + tasksFlow.value
    }

    override suspend fun updateTaskStatus(taskId: String, newStatus: TaskStatus) {
        val now = System.currentTimeMillis()
        tasksFlow.value = tasksFlow.value.map { if (it.id == taskId) it.copy(status = newStatus, updatedAtEpochMs = now) else it }
    }
}

class SimulatedAgentRepository(
    private val db: AfrinaDatabase,
    private val aiRouterRepository: AiRouterRepository,
) : AgentRepository {
    private val agentsFlow = MutableStateFlow(
        listOf(
            AgentDefinition(
                role = AgentRole.ARCHITECT,
                titleEn = "Lead Architect",
                titleFa = "معمار سیستم",
                purposeEn = "Modular Android & AI orchestration",
                purposeFa = "معماری ماژولار اندروید و هماهنگی هوش مصنوعی",
                allowedTools = listOf("design", "review", "route"),
                requiresHumanGateFor = listOf("deploy", "billing"),
                currentState = AgentExecutionState.IDLE,
                preferredModelId = "gemini-3.5-flash-lite",
            ),
        ),
    )
    private val approvalsFlow = MutableStateFlow<List<ApprovalRequest>>(emptyList())
    private val activitiesFlow = MutableStateFlow<List<AgentActivity>>(emptyList())

    override fun observeAgentCatalog(): Flow<List<AgentDefinition>> = agentsFlow
    override fun observeApprovals(): Flow<List<ApprovalRequest>> = approvalsFlow
    override fun observeActivities(): Flow<List<AgentActivity>> = activitiesFlow

    override suspend fun resolveApproval(approvalId: String, approved: Boolean) {
        approvalsFlow.value = approvalsFlow.value.map {
            if (it.id == approvalId) it.copy(status = if (approved) ApprovalStatus.APPROVED else ApprovalStatus.REJECTED) else it
        }
    }

    override suspend fun triggerSimulatedAgentPlan(projectId: String, role: AgentRole, promptSummary: String) {
        activitiesFlow.value = listOf(
            AgentActivity(
                id = "act-${System.currentTimeMillis()}",
                projectId = projectId,
                agentRole = role,
                summaryEn = "Prepared plan: $promptSummary",
                summaryFa = "برنامه آماده شد: $promptSummary",
                toolInvoked = "planner",
                state = AgentExecutionState.COMPLETED,
                timestampLabel = "همین الان",
            ),
        ) + activitiesFlow.value
    }
}

class SimulatedPipelineRepository(
    private val db: AfrinaDatabase,
    private val vault: VaultCryptoManager,
) : PipelineRepository {
    private val githubFlow = MutableStateFlow(
        listOf(
            GitHubRepoConnection(
                id = "gh-1",
                repoFullName = "afrina-ai/mobile-app",
                branch = "main",
                commitSha = "7a8b9c0",
                syncStatusEn = "Connected & synced",
                syncStatusFa = "متصل و همگام",
                isSimulated = true,
            ),
        ),
    )
    private val buildsFlow = MutableStateFlow(
        listOf(
            BuildPipelineRun(
                id = "build-1",
                projectName = "Afrina Mobile App",
                branch = "main",
                commitSha = "7a8b9c0",
                status = PipelineStatus.PASSED,
                durationSeconds = 24,
                qualitySummaryEn = "Compilation successful",
                qualitySummaryFa = "بیلد با موفقیت انجام شد",
                timestampLabel = "همین الان",
                isSimulated = true,
            ),
        ),
    )
    private val deployFlow = MutableStateFlow(
        listOf(
            DeploymentRecord(
                id = "dep-1",
                projectName = "Afrina Mobile App",
                target = DeploymentTarget.API_CONTAINER,
                versionTag = "1.0.0",
                endpointLabel = "api.afrina.local",
                status = PipelineStatus.PASSED,
                rollbackAvailable = true,
                timestampLabel = "فعال",
                isSimulated = true,
            ),
        ),
    )
    private val healthFlow = MutableStateFlow(
        SystemHealthSnapshot(
            controlPlaneStatusEn = "Operational",
            controlPlaneStatusFa = "عملیاتی و پایدار",
            vpsTargetProfile = "Android ARM64",
            cpuUsagePercent = 24,
            memoryUsagePercent = 41,
            activeSandboxContainers = 2,
            encryptedVaultReady = true,
            aiGatewayProvider = "Firebase AI Logic & Offline Engines",
            isSimulatedTelemetry = true,
        ),
    )

    override fun observeGitHubConnections(): Flow<List<GitHubRepoConnection>> = githubFlow
    override fun observeBuilds(): Flow<List<BuildPipelineRun>> = buildsFlow
    override fun observeDeployments(): Flow<List<DeploymentRecord>> = deployFlow
    override fun observeSystemHealth(): Flow<SystemHealthSnapshot> = healthFlow

    override suspend fun triggerSimulatedBuild(projectName: String, branch: String) {
        buildsFlow.value = listOf(
            BuildPipelineRun(
                id = "build-${System.currentTimeMillis()}",
                projectName = projectName,
                branch = branch,
                commitSha = "HEAD",
                status = PipelineStatus.PASSED,
                durationSeconds = 15,
                qualitySummaryEn = "Build successful",
                qualitySummaryFa = "ساخت موفق",
                timestampLabel = "همین الان",
                isSimulated = true,
            ),
        ) + buildsFlow.value
    }

    override suspend fun triggerSimulatedDeploy(projectName: String, target: DeploymentTarget) {
        deployFlow.value = listOf(
            DeploymentRecord(
                id = "dep-${System.currentTimeMillis()}",
                projectName = projectName,
                target = target,
                versionTag = "1.0.${deployFlow.value.size + 1}",
                endpointLabel = "${target.name.lowercase()}.afrina.local",
                status = PipelineStatus.PASSED,
                rollbackAvailable = true,
                timestampLabel = "جدید",
                isSimulated = true,
            ),
        ) + deployFlow.value
    }
}

class LocalNotificationRepository(private val db: AfrinaDatabase) : NotificationRepository {
    override fun observeNotifications(): Flow<List<CloudNotification>> =
        db.notificationDao().observeAll().map { list ->
            list.map {
                CloudNotification(
                    id = it.id,
                    titleEn = it.titleEn,
                    titleFa = it.titleFa,
                    bodyEn = it.bodyEn,
                    bodyFa = it.bodyFa,
                    severity = runCatching { NotificationSeverity.valueOf(it.severity) }
                        .getOrDefault(NotificationSeverity.INFO),
                    timestampLabel = it.timestampLabel,
                    isRead = it.isRead,
                )
            }
        }

    override fun observeAuditLogs(): Flow<List<AuditLogEntry>> =
        db.auditLogDao().observeRecent().map { list ->
            list.map {
                AuditLogEntry(
                    id = it.id,
                    actor = it.actor,
                    action = it.action,
                    target = it.target,
                    outcome = it.outcome,
                    timestampEpochMs = it.timestampEpochMs,
                )
            }
        }

    override suspend fun markAllRead() = db.notificationDao().markAllRead()

    override suspend fun recordAudit(actor: String, action: String, target: String, outcome: String) {
        val now = System.currentTimeMillis()
        db.auditLogDao().insert(
            AuditLogEntity(
                id = "aud-$now-${action.hashCode()}",
                actor = actor,
                action = action,
                target = target,
                outcome = outcome,
                timestampEpochMs = now,
            ),
        )
    }
}

class AiRouterRepositoryImpl(
    private val db: AfrinaDatabase,
    private val router: CentralAiProviderRouter,
    private val dispatcher: PersonaDispatcher,
) : AiRouterRepository {
    private val quotasFlow = MutableStateFlow(router.providerStatuses())
    private val spendingFlow = MutableStateFlow(OwnerSpendingPolicy())
    private val ledgerFlow = MutableStateFlow<List<AiUsageLedgerEntry>>(emptyList())
    private val costSummaryFlow = MutableStateFlow(CostTransparencySummary())
    private val paidApprovalsFlow = MutableStateFlow<List<PaidInferenceProposal>>(emptyList())
    private val fallbackFlow = MutableStateFlow<List<FallbackEvent>>(emptyList())
    private val latestOutcomeFlow = MutableStateFlow<AiRouteOutcome?>(null)

    override fun observeProviderStatuses(): Flow<List<ProviderQuotaStatus>> = quotasFlow
    override fun observeSpendingPolicy(): Flow<OwnerSpendingPolicy> = spendingFlow
    override fun observeUsageLedger(): Flow<List<AiUsageLedgerEntry>> = ledgerFlow
    override fun observeCostSummary(): Flow<CostTransparencySummary> = costSummaryFlow
    override fun observePaidApprovals(): Flow<List<PaidInferenceProposal>> = paidApprovalsFlow
    override fun observeFallbackEvents(): Flow<List<FallbackEvent>> = fallbackFlow
    override fun observeLatestOutcome(): Flow<AiRouteOutcome?> = latestOutcomeFlow

    override suspend fun executePersonaTask(request: TaskRoutingRequest): AiRouteOutcome {
        val outcome = router.routeAndExecute(request)
        latestOutcomeFlow.value = outcome
        quotasFlow.value = router.providerStatuses()
        return outcome
    }

    override suspend fun approvePaidInference(proposalId: String) {
        paidApprovalsFlow.value = paidApprovalsFlow.value.map {
            if (it.id == proposalId) it.copy(status = ApprovalStatus.APPROVED) else it
        }
    }

    override suspend fun rejectPaidInference(proposalId: String) {
        paidApprovalsFlow.value = paidApprovalsFlow.value.map {
            if (it.id == proposalId) it.copy(status = ApprovalStatus.REJECTED) else it
        }
    }

    override suspend fun executeApprovedPaidTask(proposalId: String): AiRouteOutcome {
        val prop = paidApprovalsFlow.value.firstOrNull { it.id == proposalId }
            ?: return latestOutcomeFlow.value ?: AiRouteOutcome.Success(
                persona = AfrinaPersona.NAFAS,
                providerId = "offline",
                modelId = "none",
                tier = ProviderTier.FREE_CLOUD,
                usageCategory = UsageCostCategory.FREE_TIER,
                outputEn = "Proposal not found.",
                outputFa = "درخواست یافت نشد.",
                inputTokens = 0,
                outputTokens = 0,
                estimatedApiCostUsd = 0.0,
                estimatedInfraCostUsd = 0.0,
                fallbackTriggered = false,
                isSimulatedExecution = false,
            )
        val outcome = router.routeAndExecute(
            TaskRoutingRequest(
                persona = prop.persona,
                taskTitle = prop.taskTitle,
                prompt = prop.taskTitle,
                complexity = TaskComplexity.COMPLEX_REASONING,
                explicitPaidApprovalId = prop.id,
            ),
        )
        latestOutcomeFlow.value = outcome
        return outcome
    }

    override suspend fun simulateExhaustPrimaryQuota() {
        val firstId = router.providerStatuses().firstOrNull()?.providerId ?: return
        router.setSimulatedQuota(firstId, 0)
        quotasFlow.value = router.providerStatuses()
    }

    override suspend fun resetSimulatedQuotas() {
        router.providerStatuses().forEach { status ->
            router.setSimulatedQuota(status.providerId, status.dailyFreeLimit)
        }
        quotasFlow.value = router.providerStatuses()
    }
}

class LocalVideoCompositionRepository(
    private val context: Context,
    private val db: AfrinaDatabase,
    private val composer: AndroidMediaCodecVideoComposer,
) : VideoCompositionRepository {
    private val jobsFlow = MutableStateFlow<List<VideoCompositionJob>>(emptyList())
    override fun observeJobs(): Flow<List<VideoCompositionJob>> = jobsFlow

    override suspend fun submitComposition(request: VideoCompositionRequest): Result<String> {
        val now = System.currentTimeMillis()
        val jobId = request.jobId.ifBlank { "vid_$now" }
        val audioAttached = request.audioTrack != null
        val audioStatus = if (audioAttached) {
            com.example.afrina.core.video.AudioMuxStatus.AUDIO_MUXED_AAC
        } else {
            com.example.afrina.core.video.AudioMuxStatus.NO_AUDIO_REQUESTED
        }
        val job = VideoCompositionJob(
            jobId = jobId,
            title = request.title,
            status = com.example.afrina.core.video.VideoJobStatus.RUNNING,
            progress = 0f,
            stageLabelEn = "Composition running",
            stageLabelFa = "در حال ترکیب ویدیو",
            orientation = request.orientation,
            imageCount = request.images.size,
            audioAttached = audioAttached,
            audioStatus = audioStatus,
            createdAtEpochMs = now,
            updatedAtEpochMs = now,
        )
        persist(job)
        jobsFlow.value = listOf(job) + jobsFlow.value.filterNot { it.jobId == jobId }
        return Result.success(jobId)
    }

    override suspend fun cancelJob(jobId: String): Boolean {
        val existing = jobsFlow.value.firstOrNull { it.jobId == jobId } ?: return false
        val updated = existing.copy(
            status = com.example.afrina.core.video.VideoJobStatus.CANCELLED,
            stageLabelEn = "Cancelled",
            stageLabelFa = "لغو شد",
            updatedAtEpochMs = System.currentTimeMillis(),
        )
        persist(updated)
        jobsFlow.value = jobsFlow.value.map { if (it.jobId == jobId) updated else it }
        return true
    }

    override suspend fun deleteJob(jobId: String): Boolean {
        val before = jobsFlow.value.size
        jobsFlow.value = jobsFlow.value.filterNot { it.jobId == jobId }
        if (jobsFlow.value.size < before) {
            db.videoCompositionJobDao().deleteById(jobId)
            return true
        }
        return false
    }

    private suspend fun persist(job: VideoCompositionJob) {
        db.videoCompositionJobDao().upsert(
            com.example.afrina.core.data.local.VideoCompositionJobEntity(
                jobId = job.jobId,
                title = job.title,
                status = job.status.name,
                progress = job.progress.toDouble(),
                stageLabelEn = job.stageLabelEn,
                stageLabelFa = job.stageLabelFa,
                executionMode = job.executionMode.name,
                engineLabel = job.engineLabel,
                orientation = job.orientation.name,
                imageCount = job.imageCount,
                audioAttached = if (job.audioAttached) 1 else 0,
                audioStatus = job.audioStatus.name,
                outputUriString = job.outputMetadata?.outputUriString,
                filePath = job.outputMetadata?.filePath,
                fileSizeBytes = job.outputMetadata?.fileSizeBytes,
                durationMs = job.outputMetadata?.durationMs,
                width = job.outputMetadata?.width,
                height = job.outputMetadata?.height,
                hasVideoTrack = job.outputMetadata?.hasVideoTrack,
                hasAudioTrack = job.outputMetadata?.hasAudioTrack,
                videoMimeType = job.outputMetadata?.videoMimeType,
                audioMimeType = job.outputMetadata?.audioMimeType,
                verifiedAtEpochMs = job.outputMetadata?.verifiedAtEpochMs,
                errorMessage = job.errorMessage,
                createdAtEpochMs = job.createdAtEpochMs,
                updatedAtEpochMs = job.updatedAtEpochMs,
            ),
        )
    }
}

class LocalImageGenerationRepository(
    private val context: Context,
    private val db: AfrinaDatabase,
    private val personaAiRouter: CentralAiProviderRouter,
    private val imagePort: ImageGenerationPort,
) : ImageGenerationRepository {
    private val jobsFlow = MutableStateFlow<List<ImageGenerationJob>>(emptyList())
    private val policyFlow = MutableStateFlow(OwnerSpendingPolicy())
    override fun providerMetadata(): ImageGenerationProvider = imagePort.activeProvider()
    override fun observeSpendingPolicy(): Flow<OwnerSpendingPolicy> = policyFlow
    override fun observeJobs(): Flow<List<ImageGenerationJob>> = jobsFlow
    override fun estimateCost(request: ImageGenerationRequest): ImageCostBreakdown = imagePort.estimateCost(request)

    override suspend fun submitImageJob(request: ImageGenerationRequest): Result<ImageGenerationSubmitOutcome> {
        val validated = imagePort.validate(request).getOrElse { return Result.failure(it) }
        val cost = imagePort.estimateCost(validated)
        val now = System.currentTimeMillis()
        val jobId = validated.jobId.ifBlank { "img_$now" }
        val explicitApproval = validated.explicitBudgetApprovalId?.takeIf { it.isNotBlank() }
        val requiresApproval = explicitApproval == null && cost.estimatedCostUsd > policyFlow.value.currentAutoSpendLimitUsd
        val status = if (requiresApproval) {
            com.example.afrina.core.image.ImageGenerationStatus.AWAITING_BUDGET_APPROVAL
        } else {
            com.example.afrina.core.image.ImageGenerationStatus.QUEUED
        }
        val job = ImageGenerationJob(
            jobId = jobId,
            title = validated.title.ifBlank { validated.prompt.take(48) },
            prompt = validated.prompt,
            negativePrompt = validated.negativePrompt,
            persona = validated.persona,
            aspectRatio = validated.aspectRatio,
            resolution = validated.resolution,
            providerId = imagePort.activeProvider().providerId,
            modelId = validated.modelId,
            status = status,
            progress = 0f,
            stageLabelEn = if (requiresApproval) "Awaiting budget approval" else "Queued",
            stageLabelFa = if (requiresApproval) "در انتظار تأیید بودجه" else "در صف اجرا",
            executionMode = imagePort.activeProvider().executionMode,
            costBreakdown = cost,
            approvalId = explicitApproval,
            dataClassification = validated.dataClassification,
            outputMetadata = null,
            errorMessage = null,
            createdAtEpochMs = now,
            updatedAtEpochMs = now,
        )
        persist(job)
        jobsFlow.value = listOf(job) + jobsFlow.value.filterNot { it.jobId == jobId }
        return Result.success(
            ImageGenerationSubmitOutcome(
                jobId = jobId,
                requiresBudgetApproval = requiresApproval,
                estimatedCostUsd = cost.estimatedCostUsd,
                approvalId = explicitApproval,
            ),
        )
    }

    override suspend fun approveJobBudget(jobId: String): Boolean {
        val existing = jobsFlow.value.firstOrNull { it.jobId == jobId } ?: return false
        val updated = existing.copy(
            status = com.example.afrina.core.image.ImageGenerationStatus.QUEUED,
            approvalId = existing.approvalId ?: "apr_img_$jobId",
            stageLabelEn = "Approved and queued",
            stageLabelFa = "تأیید و در صف اجرا",
            updatedAtEpochMs = System.currentTimeMillis(),
        )
        persist(updated)
        jobsFlow.value = jobsFlow.value.map { if (it.jobId == jobId) updated else it }
        return true
    }

    override suspend fun executeApprovedJob(jobId: String): Result<Unit> {
        val existing = jobsFlow.value.firstOrNull { it.jobId == jobId }
            ?: return Result.failure(IllegalArgumentException("Image job not found: $jobId"))
        if (existing.approvalId.isNullOrBlank()) {
            return Result.failure(IllegalStateException("Image job lacks owner approval: $jobId"))
        }
        return Result.success(Unit)
    }

    override suspend fun approveAndExecuteJob(jobId: String): Result<Unit> {
        if (!approveJobBudget(jobId)) {
            return Result.failure(IllegalArgumentException("Image job not found: $jobId"))
        }
        return executeApprovedJob(jobId)
    }

    override suspend fun rejectJobBudget(jobId: String): Boolean = markCancelled(jobId, "Budget rejected", "بودجه رد شد")
    override suspend fun cancelJob(jobId: String): Boolean = markCancelled(jobId, "Cancelled", "لغو شد")

    override suspend fun deleteJob(jobId: String): Boolean {
        val before = jobsFlow.value.size
        jobsFlow.value = jobsFlow.value.filterNot { it.jobId == jobId }
        if (jobsFlow.value.size < before) {
            db.imageGenerationJobDao().deleteById(jobId)
            return true
        }
        return false
    }

    private suspend fun markCancelled(jobId: String, labelEn: String, labelFa: String): Boolean {
        val existing = jobsFlow.value.firstOrNull { it.jobId == jobId } ?: return false
        val updated = existing.copy(
            status = com.example.afrina.core.image.ImageGenerationStatus.CANCELLED,
            stageLabelEn = labelEn,
            stageLabelFa = labelFa,
            updatedAtEpochMs = System.currentTimeMillis(),
        )
        persist(updated)
        jobsFlow.value = jobsFlow.value.map { if (it.jobId == jobId) updated else it }
        return true
    }

    private suspend fun persist(job: ImageGenerationJob) {
        db.imageGenerationJobDao().upsert(
            com.example.afrina.core.data.local.ImageGenerationJobEntity(
                jobId = job.jobId,
                title = job.title,
                prompt = job.prompt,
                negativePrompt = job.negativePrompt,
                persona = job.persona.name,
                aspectRatio = job.aspectRatio.name,
                resolution = job.resolution.name,
                providerId = job.providerId,
                modelId = job.modelId,
                status = job.status.name,
                progress = job.progress.toDouble(),
                stageLabelEn = job.stageLabelEn,
                stageLabelFa = job.stageLabelFa,
                executionMode = job.executionMode.name,
                estimatedCostUsd = job.costBreakdown.estimatedCostUsd,
                actualChargedCostUsd = job.costBreakdown.actualChargedCostUsd,
                actualCostAvailableFromProvider = job.costBreakdown.actualCostAvailableFromProvider,
                pricingNoteEn = job.costBreakdown.pricingNoteEn,
                pricingNoteFa = job.costBreakdown.pricingNoteFa,
                approvalId = job.approvalId,
                dataClassification = job.dataClassification.name,
                explicitSensitiveAuthorized = false,
                outputUriString = job.outputMetadata?.outputUriString,
                filePath = job.outputMetadata?.filePath,
                fileSizeBytes = job.outputMetadata?.fileSizeBytes,
                width = job.outputMetadata?.width,
                height = job.outputMetadata?.height,
                mimeType = job.outputMetadata?.mimeType,
                sha256Hex = job.outputMetadata?.sha256Hex,
                verifiedAtEpochMs = job.outputMetadata?.verifiedAtEpochMs,
                errorMessage = job.errorMessage,
                createdAtEpochMs = job.createdAtEpochMs,
                updatedAtEpochMs = job.updatedAtEpochMs,
            ),
        )
    }
}

class LocalCloudVideoGenerationRepository(
    private val context: Context,
    private val db: AfrinaDatabase,
    private val personaAiRouter: CentralAiProviderRouter,
    private val videoPort: VideoGenerationPort,
    private val backendTransport: CloudVideoBackendTransport,
) : CloudVideoGenerationRepository {
    private val jobsFlow = MutableStateFlow<List<VideoGenerationJob>>(emptyList())
    private val policyFlow = MutableStateFlow(OwnerSpendingPolicy())
    override fun providerMetadata(): VideoGenerationProvider = videoPort.activeProvider()
    override fun transportMetadata(): CloudVideoBackendTransport = backendTransport
    override fun observeSpendingPolicy(): Flow<OwnerSpendingPolicy> = policyFlow
    override fun observeJobs(): Flow<List<VideoGenerationJob>> = jobsFlow
    override fun estimateCost(request: VideoGenerationRequest): CloudVideoCostBreakdown = videoPort.estimateCost(request)

    override suspend fun submitCloudVideoJob(request: VideoGenerationRequest): Result<CloudVideoSubmitOutcome> {
        val validated = videoPort.validate(request).getOrElse { return Result.failure(it) }
        val cost = videoPort.estimateCost(validated)
        val now = System.currentTimeMillis()
        val jobId = validated.jobId.ifBlank { "cvid_$now" }
        val explicitApproval = validated.explicitBudgetApprovalId?.takeIf { it.isNotBlank() }
        val requiresApproval = explicitApproval == null && cost.estimatedCostUsd > policyFlow.value.currentAutoSpendLimitUsd
        val status = if (requiresApproval) {
            com.example.afrina.core.cloudvideo.VideoGenerationStatus.PENDING_APPROVAL
        } else {
            com.example.afrina.core.cloudvideo.VideoGenerationStatus.QUEUED
        }
        val job = VideoGenerationJob(
            jobId = jobId,
            idempotencyKey = validated.idempotencyKey.ifBlank { jobId },
            providerJobId = null,
            title = validated.title.ifBlank { validated.prompt.take(48) },
            prompt = validated.prompt,
            mode = validated.effectiveMode,
            referenceImageUriString = validated.referenceImageUriString,
            motionGuidance = validated.motionGuidance,
            styleGuidance = validated.styleGuidance,
            persona = validated.persona,
            aspectRatio = validated.aspectRatio,
            durationSeconds = validated.durationSeconds,
            resolution = validated.resolution,
            providerId = videoPort.activeProvider().providerId,
            modelId = validated.modelId,
            status = status,
            awaitingBudgetApproval = requiresApproval,
            progressFraction = null,
            progressAvailable = false,
            stageLabelEn = if (requiresApproval) "Awaiting budget approval" else "Queued",
            stageLabelFa = if (requiresApproval) "در انتظار تأیید بودجه" else "در صف اجرا",
            executionMode = videoPort.activeProvider().executionMode,
            retryCount = 0,
            maxRetries = 3,
            costBreakdown = cost,
            approvalId = explicitApproval,
            dataClassification = validated.dataClassification,
            outputMetadata = null,
            errorMessage = null,
            createdAtEpochMs = now,
            updatedAtEpochMs = now,
        )
        persist(job)
        jobsFlow.value = listOf(job) + jobsFlow.value.filterNot { it.jobId == jobId }
        return Result.success(
            CloudVideoSubmitOutcome(
                jobId = jobId,
                requiresBudgetApproval = requiresApproval,
                estimatedCostUsd = cost.estimatedCostUsd,
                approvalId = explicitApproval,
                deduplicated = false,
            ),
        )
    }

    override suspend fun approveJobBudget(jobId: String): Boolean {
        val existing = jobsFlow.value.firstOrNull { it.jobId == jobId } ?: return false
        val updated = existing.copy(
            status = com.example.afrina.core.cloudvideo.VideoGenerationStatus.APPROVED,
            awaitingBudgetApproval = false,
            approvalId = existing.approvalId ?: "apr_cv_$jobId",
            stageLabelEn = "Approved",
            stageLabelFa = "تأیید شد",
            updatedAtEpochMs = System.currentTimeMillis(),
        )
        persist(updated)
        jobsFlow.value = jobsFlow.value.map { if (it.jobId == jobId) updated else it }
        return true
    }

    override suspend fun executeApprovedJob(jobId: String): Result<Unit> {
        val existing = jobsFlow.value.firstOrNull { it.jobId == jobId }
            ?: return Result.failure(IllegalArgumentException("Cloud video job not found: $jobId"))
        if (existing.approvalId.isNullOrBlank()) {
            return Result.failure(IllegalStateException("Cloud video job lacks owner approval: $jobId"))
        }
        return Result.success(Unit)
    }

    override suspend fun approveAndExecuteJob(jobId: String): Result<Unit> {
        if (!approveJobBudget(jobId)) {
            return Result.failure(IllegalArgumentException("Cloud video job not found: $jobId"))
        }
        return executeApprovedJob(jobId)
    }

    override suspend fun rejectJobBudget(jobId: String): Boolean = markCancelled(jobId, "Budget rejected", "بودجه رد شد")
    override suspend fun cancelJob(jobId: String): Boolean = markCancelled(jobId, "Cancelled", "لغو شد")

    override suspend fun deleteJob(jobId: String): Boolean {
        val before = jobsFlow.value.size
        jobsFlow.value = jobsFlow.value.filterNot { it.jobId == jobId }
        if (jobsFlow.value.size < before) {
            db.cloudVideoGenerationJobDao().deleteById(jobId)
            return true
        }
        return false
    }

    override suspend fun recoverInterruptedJobs(): Int = 0

    private suspend fun markCancelled(jobId: String, labelEn: String, labelFa: String): Boolean {
        val existing = jobsFlow.value.firstOrNull { it.jobId == jobId } ?: return false
        val updated = existing.copy(
            status = com.example.afrina.core.cloudvideo.VideoGenerationStatus.CANCELLED,
            awaitingBudgetApproval = false,
            stageLabelEn = labelEn,
            stageLabelFa = labelFa,
            updatedAtEpochMs = System.currentTimeMillis(),
        )
        persist(updated)
        jobsFlow.value = jobsFlow.value.map { if (it.jobId == jobId) updated else it }
        return true
    }

    private suspend fun persist(job: VideoGenerationJob) {
        db.cloudVideoGenerationJobDao().upsert(
            com.example.afrina.core.data.local.CloudVideoGenerationJobEntity(
                jobId = job.jobId,
                idempotencyKey = job.idempotencyKey,
                providerJobId = job.providerJobId,
                title = job.title,
                prompt = job.prompt,
                mode = job.mode.name,
                referenceImageUriString = job.referenceImageUriString,
                motionGuidance = job.motionGuidance,
                styleGuidance = job.styleGuidance,
                persona = job.persona.name,
                aspectRatio = job.aspectRatio.name,
                durationSeconds = job.durationSeconds,
                resolution = job.resolution.name,
                providerId = job.providerId,
                modelId = job.modelId,
                status = job.status.name,
                awaitingBudgetApproval = if (job.awaitingBudgetApproval) 1 else 0,
                progressFraction = job.progressFraction?.toDouble(),
                progressAvailable = if (job.progressAvailable) 1 else 0,
                stageLabelEn = job.stageLabelEn,
                stageLabelFa = job.stageLabelFa,
                executionMode = job.executionMode.name,
                retryCount = job.retryCount,
                maxRetries = job.maxRetries,
                estimatedCostUsd = job.costBreakdown.estimatedCostUsd,
                actualChargedCostUsd = job.costBreakdown.actualChargedCostUsd,
                actualCostAvailableFromProvider = job.costBreakdown.actualCostAvailableFromProvider,
                pricingNoteEn = job.costBreakdown.pricingNoteEn,
                pricingNoteFa = job.costBreakdown.pricingNoteFa,
                approvalId = job.approvalId,
                dataClassification = job.dataClassification.name,
                explicitSensitiveAuthorized = false,
                outputUriString = job.outputMetadata?.outputUriString,
                filePath = job.outputMetadata?.filePath,
                fileSizeBytes = job.outputMetadata?.fileSizeBytes,
                durationMs = job.outputMetadata?.durationMs,
                width = job.outputMetadata?.width,
                height = job.outputMetadata?.height,
                hasAudioTrack = job.outputMetadata?.hasAudioTrack,
                videoMimeType = job.outputMetadata?.videoMimeType,
                sha256Hex = job.outputMetadata?.sha256Hex,
                verifiedAtEpochMs = job.outputMetadata?.verifiedAtEpochMs,
                errorMessage = job.errorMessage,
                createdAtEpochMs = job.createdAtEpochMs,
                updatedAtEpochMs = job.updatedAtEpochMs,
            ),
        )
    }
}
