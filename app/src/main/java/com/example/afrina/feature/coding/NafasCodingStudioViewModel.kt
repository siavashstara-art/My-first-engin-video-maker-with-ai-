package com.example.afrina.feature.coding

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.afrina.core.domain.PersonaArchitectureRepository
import com.example.afrina.core.integrations.GitHubContentDto
import com.example.afrina.core.integrations.GitHubExecutionAdapter
import com.example.afrina.core.integrations.GitHubPullRequestDto
import com.example.afrina.core.integrations.GitHubRepoDto
import com.example.afrina.core.integrations.GitHubRepositoryAnalysisReport
import com.example.afrina.core.integrations.GitHubWorkflowRunDto
import com.example.afrina.core.model.AfrinaPersona
import com.example.afrina.core.model.AiRouteOutcome
import com.example.afrina.core.model.DataClassification
import com.example.afrina.core.strategy.StrategicGovernanceRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

data class NafasCodingStudioUiState(
    val messages: List<CodingChatMessage> = emptyList(),
    val chatInput: String = "",
    val isChatBusy: Boolean = false,
    val workspaceFiles: List<WorkspaceCodeFile> = emptyList(),
    val activeFilePath: String? = null,
    val errorLogDraft: String = "",
    // GitHub state
    val hasGitHubToken: Boolean = false,
    val isGitHubBusy: Boolean = false,
    val owner: String = "siavashstara-art",
    val repoName: String = "My-first-engin-video-maker-with-ai-",
    val baseBranch: String = "main",
    val newBranchName: String = "nafas/code-${(System.currentTimeMillis() / 1000) % 100000}",
    val pushAsPullRequest: Boolean = true,
    val commitMessage: String = "feat(nafas): generated/updated project via Coding Studio",
    val prTitle: String = "NAFAS Coding Studio Update",
    val newRepoName: String = "",
    val newRepoDescription: String = "Built with Madam Nafas Coding Studio in Afrina",
    val newRepoPrivate: Boolean = true,
    val repositories: List<GitHubRepoDto> = emptyList(),
    val currentDirPath: String = "",
    val dirEntries: List<GitHubContentDto> = emptyList(),
    val workflowRuns: List<GitHubWorkflowRunDto> = emptyList(),
    val diagnosisReport: GitHubRepositoryAnalysisReport? = null,
    val createdRepoUrl: String? = null,
    val createdPr: GitHubPullRequestDto? = null,
    val statusBannerFa: String? = null,
    val statusIsError: Boolean = false,
) {
    val activeFile: WorkspaceCodeFile?
        get() = workspaceFiles.firstOrNull { it.relativePath == activeFilePath } ?: workspaceFiles.firstOrNull()
}

class NafasCodingStudioViewModel(
    private val appContext: Context,
    private val personaRepository: PersonaArchitectureRepository,
    private val gitHubAdapter: GitHubExecutionAdapter,
    private val strategicRepository: StrategicGovernanceRepository? = null,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        NafasCodingStudioUiState(
            hasGitHubToken = gitHubAdapter.hasConfiguredToken(),
            messages = listOf(
                CodingChatMessage(
                    id = "welcome",
                    isFromUser = false,
                    text = "سلام؛ من خانم نفس، دستیار متخصص برنامه‌نویسی شما هستم. هر برنامه، وب‌سایت یا اسکریپتی که می‌خواهید را توضیح دهید یا متن خطا و باگ را بفرستید تا کد را آماده کنم، آن را به فایل‌های پروژه تبدیل کنم و در صورت داشتن توکن گیت‌هاب، ریپازیتوری بسازم یا روی شاخه ایزوله ارسال کنم.",
                    providerLabel = "NAFAS Coding Studio",
                )
            ),
        )
    )
    val uiState: StateFlow<NafasCodingStudioUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                NafasCodingWorkspaceEngine.loadWorkspaceFiles(appContext)
            }
            _uiState.value = _uiState.value.copy(
                workspaceFiles = loaded,
                activeFilePath = loaded.firstOrNull()?.relativePath,
                hasGitHubToken = gitHubAdapter.hasConfiguredToken(),
            )
        }
    }

    fun updateChatInput(text: String) {
        _uiState.value = _uiState.value.copy(chatInput = text)
    }

    fun updateErrorLogDraft(text: String) {
        _uiState.value = _uiState.value.copy(errorLogDraft = text)
    }

    fun updateGitHubState(transform: (NafasCodingStudioUiState) -> NafasCodingStudioUiState) {
        _uiState.value = transform(_uiState.value)
    }

    fun dismissBanner() {
        _uiState.value = _uiState.value.copy(statusBannerFa = null, statusIsError = false)
    }

    fun sendChatMessage(overridePrompt: String? = null) {
        val text = (overridePrompt ?: _uiState.value.chatInput).trim()
        if (text.isBlank() || _uiState.value.isChatBusy) return

        val userMsg = CodingChatMessage(
            id = "u-${UUID.randomUUID().toString().take(8)}",
            isFromUser = true,
            text = text,
        )
        val cur = _uiState.value
        _uiState.value = cur.copy(
            messages = cur.messages + userMsg,
            chatInput = if (overridePrompt == null) "" else cur.chatInput,
            isChatBusy = true,
            statusBannerFa = null,
        )

        viewModelScope.launch {
            val recentHistory = cur.messages.takeLast(6).joinToString("\n") { m ->
                val who = if (m.isFromUser) "Founder" else "Nafas"
                "$who: ${m.text.take(600)}"
            }
            val activeFile = cur.activeFile
            val workspaceList = cur.workspaceFiles.joinToString(", ") { it.relativePath }.ifBlank { "(empty)" }
            val systemPrompt = buildString {
                append("You are Madam Nafas (خانم نفس), a senior software engineer & coding specialist inside Afrina Coding Studio.\n")
                append("Reply clearly in the user's language (Persian if the user writes Persian).\n")
                append("Whenever you write or fix code files, format EVERY file in its own fenced block with its exact path using ```lang:path/to/file.ext\\n...code...``` so the studio can import all files automatically.\n")
                append("Never claim you ran tests, built an APK, or pushed to GitHub — the user triggers real GitHub actions in the GitHub tab.\n")
                append("Current workspace files: $workspaceList\n")
                if (activeFile != null) {
                    append("Currently open file (${activeFile.relativePath}):\n${activeFile.content.take(3500)}\n")
                }
                if (cur.errorLogDraft.isNotBlank()) {
                    append("Attached error/build log:\n${cur.errorLogDraft.take(2000)}\n")
                }
                append("\n--- CONVERSATION ---\n$recentHistory\nFounder: $text")
            }

            when (val outcome = personaRepository.interactWithPersona(
                persona = AfrinaPersona.NAFAS,
                taskTitle = "NAFAS Coding Studio Chat",
                prompt = systemPrompt,
                dataClassification = DataClassification.PROJECT_CODE,
                explicitSensitiveDataAuthorized = false,
                allowLocalOpenWeight = true,
            )) {
                is AiRouteOutcome.Success -> {
                    val replyText = outcome.outputFa.ifBlank { outcome.outputEn }
                    val extracted = NafasCodingWorkspaceEngine.extractCodeFilesFromReply(replyText)
                    val honestLabel = if (outcome.isSimulatedExecution) {
                        "⚠ پاسخ شبیه‌سازی‌شده • ${outcome.providerId}"
                    } else {
                        "✓ هوش مصنوعی واقعی • ${outcome.providerId} • ${outcome.modelId}"
                    }
                    val assistantMsg = CodingChatMessage(
                        id = "a-${UUID.randomUUID().toString().take(8)}",
                        isFromUser = false,
                        text = replyText,
                        providerLabel = honestLabel,
                        isError = outcome.isSimulatedExecution,
                        extractedFiles = extracted,
                    )
                    _uiState.value = _uiState.value.copy(
                        messages = _uiState.value.messages + assistantMsg,
                        isChatBusy = false,
                    )
                }
                is AiRouteOutcome.PaidApprovalRequired -> appendErrorReply(outcome.proposal.reasonFa)
                is AiRouteOutcome.PrivacyAuthorizationRequired -> appendErrorReply(outcome.messageFa)
                is AiRouteOutcome.PausedQuotaOrProviderUnavailable -> appendErrorReply(outcome.messageFa)
            }
        }
    }

    private fun appendErrorReply(reasonFa: String) {
        val msg = CodingChatMessage(
            id = "e-${UUID.randomUUID().toString().take(8)}",
            isFromUser = false,
            text = reasonFa,
            isError = true,
            providerLabel = "وضعیت واقعی سرویس",
        )
        _uiState.value = _uiState.value.copy(
            messages = _uiState.value.messages + msg,
            isChatBusy = false,
        )
    }

    fun applyExtractedFilesToWorkspace(files: List<ParsedGeneratedFile>) {
        if (files.isEmpty()) return
        viewModelScope.launch {
            val savedList = withContext(Dispatchers.IO) {
                files.forEach { parsed ->
                    NafasCodingWorkspaceEngine.saveWorkspaceFile(appContext, parsed.relativePath, parsed.content)
                }
                NafasCodingWorkspaceEngine.loadWorkspaceFiles(appContext)
            }
            _uiState.value = _uiState.value.copy(
                workspaceFiles = savedList,
                activeFilePath = files.first().relativePath,
                statusBannerFa = "${files.size} فایل با موفقیت در محیط کد ذخیره شد.",
                statusIsError = false,
            )
        }
    }

    fun loadAppTemplate(template: NafasAppTemplate) {
        viewModelScope.launch {
            val savedList = withContext(Dispatchers.IO) {
                template.files.forEach { (path, content) ->
                    NafasCodingWorkspaceEngine.saveWorkspaceFile(appContext, path, content)
                }
                NafasCodingWorkspaceEngine.loadWorkspaceFiles(appContext)
            }
            _uiState.value = _uiState.value.copy(
                workspaceFiles = savedList,
                activeFilePath = template.files.keys.firstOrNull(),
                statusBannerFa = "قالب آماده «${template.titleFa}» (${template.files.size} فایل) بارگذاری شد.",
                statusIsError = false,
            )
        }
    }

    fun createNewWorkspaceFile(rawPath: String, initialContent: String = "") {
        val safePath = NafasCodingWorkspaceEngine.sanitizeRelativePath(rawPath)
        viewModelScope.launch {
            val updated = withContext(Dispatchers.IO) {
                NafasCodingWorkspaceEngine.saveWorkspaceFile(appContext, safePath, initialContent)
                NafasCodingWorkspaceEngine.loadWorkspaceFiles(appContext)
            }
            _uiState.value = _uiState.value.copy(
                workspaceFiles = updated,
                activeFilePath = safePath,
                statusBannerFa = "فایل $safePath ساخته شد.",
                statusIsError = false,
            )
        }
    }

    fun selectActiveFile(path: String) {
        _uiState.value = _uiState.value.copy(activeFilePath = path)
    }

    fun editActiveFileContent(newContent: String) {
        val activePath = _uiState.value.activeFile?.relativePath ?: return
        val updated = _uiState.value.workspaceFiles.map { file ->
            if (file.relativePath == activePath) file.copy(content = newContent, isModified = true) else file
        }
        _uiState.value = _uiState.value.copy(workspaceFiles = updated)
    }

    fun saveActiveFileToDisk() {
        val active = _uiState.value.activeFile ?: return
        viewModelScope.launch {
            val updated = withContext(Dispatchers.IO) {
                NafasCodingWorkspaceEngine.saveWorkspaceFile(appContext, active.relativePath, active.content)
                NafasCodingWorkspaceEngine.loadWorkspaceFiles(appContext)
            }
            _uiState.value = _uiState.value.copy(
                workspaceFiles = updated,
                activeFilePath = active.relativePath,
                statusBannerFa = "فایل ${active.relativePath} ذخیره شد.",
                statusIsError = false,
            )
        }
    }

    fun deleteActiveFile() {
        val active = _uiState.value.activeFile ?: return
        viewModelScope.launch {
            val updated = withContext(Dispatchers.IO) {
                NafasCodingWorkspaceEngine.deleteWorkspaceFile(appContext, active.relativePath)
                NafasCodingWorkspaceEngine.loadWorkspaceFiles(appContext)
            }
            _uiState.value = _uiState.value.copy(
                workspaceFiles = updated,
                activeFilePath = updated.firstOrNull()?.relativePath,
                statusBannerFa = "فایل ${active.relativePath} حذف شد.",
                statusIsError = false,
            )
        }
    }

    fun shareActiveFile() {
        val active = _uiState.value.activeFile ?: return
        runCatching {
            NafasCodingWorkspaceEngine.shareWorkspaceFile(appContext, active.relativePath, active.content)
        }.onFailure { err ->
            _uiState.value = _uiState.value.copy(
                statusBannerFa = "خطا در اشتراک‌گذاری فایل: ${err.message}",
                statusIsError = true,
            )
        }
    }

    fun loadGitHubRepos() {
        _uiState.value = _uiState.value.copy(isGitHubBusy = true, statusBannerFa = null)
        viewModelScope.launch {
            gitHubAdapter.listAuthorizedRepositories().fold(
                onSuccess = { list ->
                    _uiState.value = _uiState.value.copy(
                        isGitHubBusy = false,
                        hasGitHubToken = gitHubAdapter.hasConfiguredToken(),
                        repositories = list,
                        statusBannerFa = "${list.size} ریپازیتوری از گیت‌هاب دریافت شد.",
                        statusIsError = false,
                    )
                },
                onFailure = { err ->
                    _uiState.value = _uiState.value.copy(
                        isGitHubBusy = false,
                        hasGitHubToken = gitHubAdapter.hasConfiguredToken(),
                        statusBannerFa = err.message ?: "خطا در دریافت ریپازیتوری‌ها",
                        statusIsError = true,
                    )
                },
            )
        }
    }

    fun selectGitHubRepo(repo: GitHubRepoDto) {
        val parts = repo.fullName.split("/")
        if (parts.size == 2) {
            _uiState.value = _uiState.value.copy(
                owner = parts[0],
                repoName = parts[1],
                baseBranch = repo.defaultBranch,
                currentDirPath = "",
                statusBannerFa = "مخزن ${repo.fullName} انتخاب شد.",
                statusIsError = false,
            )
            browseGitHubDirectory("")
        }
    }

    fun createNewGitHubRepo(pushCurrentWorkspace: Boolean) {
        val cur = _uiState.value
        val name = cur.newRepoName.trim()
        if (name.isBlank()) {
            _uiState.value = cur.copy(statusBannerFa = "نام ریپازیتوری جدید را وارد کنید.", statusIsError = true)
            return
        }
        _uiState.value = cur.copy(isGitHubBusy = true, statusBannerFa = "در حال ساخت ریپازیتوری $name در گیت‌هاب...", statusIsError = false)
        viewModelScope.launch {
            gitHubAdapter.createRepository(
                name = name,
                description = cur.newRepoDescription,
                isPrivate = cur.newRepoPrivate,
            ).fold(
                onSuccess = { created ->
                    val parts = created.fullName.split("/")
                    val newOwner = parts.getOrNull(0) ?: cur.owner
                    val newRepo = parts.getOrNull(1) ?: created.name
                    _uiState.value = _uiState.value.copy(
                        isGitHubBusy = false,
                        owner = newOwner,
                        repoName = newRepo,
                        baseBranch = created.defaultBranch,
                        createdRepoUrl = created.htmlUrl,
                        pushAsPullRequest = false,
                        statusBannerFa = "ریپازیتوری ${created.fullName} در گیت‌هاب ساخته شد!",
                        statusIsError = false,
                    )
                    if (pushCurrentWorkspace && _uiState.value.workspaceFiles.isNotEmpty()) {
                        pushWorkspaceFilesToGitHub()
                    }
                },
                onFailure = { err ->
                    _uiState.value = _uiState.value.copy(
                        isGitHubBusy = false,
                        statusBannerFa = err.message ?: "خطا در ساخت ریپازیتوری",
                        statusIsError = true,
                    )
                },
            )
        }
    }

    fun browseGitHubDirectory(path: String) {
        val cur = _uiState.value
        _uiState.value = cur.copy(isGitHubBusy = true, currentDirPath = path)
        viewModelScope.launch {
            gitHubAdapter.listDirectory(cur.owner.trim(), cur.repoName.trim(), path, ref = cur.baseBranch.ifBlank { null }).fold(
                onSuccess = { entries ->
                    _uiState.value = _uiState.value.copy(
                        isGitHubBusy = false,
                        dirEntries = entries,
                        statusBannerFa = "محتوای مسیر «/${path.trim('/')}» دریافت شد (${entries.size} مورد).",
                        statusIsError = false,
                    )
                },
                onFailure = { err ->
                    _uiState.value = _uiState.value.copy(
                        isGitHubBusy = false,
                        statusBannerFa = err.message ?: "خطا در خواندن پوشه گیت‌هاب",
                        statusIsError = true,
                    )
                },
            )
        }
    }

    fun openGitHubFileIntoWorkspace(entry: GitHubContentDto) {
        if (entry.type == "dir") {
            browseGitHubDirectory(entry.path)
            return
        }
        val cur = _uiState.value
        _uiState.value = cur.copy(isGitHubBusy = true)
        viewModelScope.launch {
            gitHubAdapter.readFileContentText(cur.owner.trim(), cur.repoName.trim(), entry.path, ref = cur.baseBranch.ifBlank { null }).fold(
                onSuccess = { (_, text) ->
                    val updated = withContext(Dispatchers.IO) {
                        NafasCodingWorkspaceEngine.saveWorkspaceFile(appContext, entry.path, text)
                        NafasCodingWorkspaceEngine.loadWorkspaceFiles(appContext)
                    }
                    _uiState.value = _uiState.value.copy(
                        isGitHubBusy = false,
                        workspaceFiles = updated,
                        activeFilePath = NafasCodingWorkspaceEngine.sanitizeRelativePath(entry.path),
                        statusBannerFa = "فایل ${entry.path} از گیت‌هاب وارد محیط کد شد.",
                        statusIsError = false,
                    )
                },
                onFailure = { err ->
                    _uiState.value = _uiState.value.copy(
                        isGitHubBusy = false,
                        statusBannerFa = err.message ?: "خطا در خواندن فایل",
                        statusIsError = true,
                    )
                },
            )
        }
    }

    fun diagnoseGitHubBuildAndBugs() {
        val cur = _uiState.value
        _uiState.value = cur.copy(isGitHubBusy = true, statusBannerFa = "در حال بررسی خطاهای بیلد و CI...", statusIsError = false)
        viewModelScope.launch {
            val reportRes = gitHubAdapter.inspectRepositoryAndDiagnoseBuild(cur.owner.trim(), cur.repoName.trim())
            val runsRes = gitHubAdapter.listLatestWorkflowRuns(cur.owner.trim(), cur.repoName.trim())
            reportRes.fold(
                onSuccess = { report ->
                    val errorSummary = report.issuesFound.joinToString("\n") { "- ${it.titleFa}: ${it.evidence}" }
                    _uiState.value = _uiState.value.copy(
                        isGitHubBusy = false,
                        diagnosisReport = report,
                        workflowRuns = runsRes.getOrDefault(emptyList()),
                        errorLogDraft = if (errorSummary.isNotBlank()) errorSummary else _uiState.value.errorLogDraft,
                        statusBannerFa = report.summaryFa,
                        statusIsError = false,
                    )
                },
                onFailure = { err ->
                    _uiState.value = _uiState.value.copy(
                        isGitHubBusy = false,
                        statusBannerFa = err.message ?: "خطا در تحلیل مخزن",
                        statusIsError = true,
                    )
                },
            )
        }
    }

    fun rerunWorkflow(runId: Long) {
        val cur = _uiState.value
        _uiState.value = cur.copy(isGitHubBusy = true)
        viewModelScope.launch {
            gitHubAdapter.rerunFailedWorkflow(cur.owner.trim(), cur.repoName.trim(), runId).fold(
                onSuccess = {
                    _uiState.value = _uiState.value.copy(
                        isGitHubBusy = false,
                        statusBannerFa = "اجرای مجدد بیلد #$runId ارسال شد.",
                        statusIsError = false,
                    )
                },
                onFailure = { err ->
                    _uiState.value = _uiState.value.copy(
                        isGitHubBusy = false,
                        statusBannerFa = err.message ?: "خطا در اجرای مجدد بیلد",
                        statusIsError = true,
                    )
                },
            )
        }
    }

    fun pushWorkspaceFilesToGitHub() {
        val cur = _uiState.value
        if (cur.workspaceFiles.isEmpty()) {
            _uiState.value = cur.copy(statusBannerFa = "ابتدا حداقل یک فایل در محیط کد ایجاد یا وارد کنید.", statusIsError = true)
            return
        }
        val targetBranch = if (cur.pushAsPullRequest) {
            cur.newBranchName.trim().ifBlank { "nafas/code-${System.currentTimeMillis() / 1000}" }
        } else {
            cur.baseBranch.trim().ifBlank { "main" }
        }

        _uiState.value = cur.copy(isGitHubBusy = true, statusBannerFa = "در حال ارسال ${cur.workspaceFiles.size} فایل به گیت‌هاب...", statusIsError = false)
        viewModelScope.launch {
            val savedFiles = withContext(Dispatchers.IO) {
                cur.workspaceFiles.forEach {
                    NafasCodingWorkspaceEngine.saveWorkspaceFile(appContext, it.relativePath, it.content)
                }
                NafasCodingWorkspaceEngine.loadWorkspaceFiles(appContext)
            }
            val pairs = savedFiles.map { it.relativePath to it.content }
            gitHubAdapter.commitFilesToBranch(
                owner = cur.owner.trim(),
                repo = cur.repoName.trim(),
                targetBranch = targetBranch,
                baseBranch = cur.baseBranch.trim(),
                createNewBranch = cur.pushAsPullRequest && targetBranch != cur.baseBranch,
                files = pairs,
                commitMessage = cur.commitMessage,
                openPullRequestTitle = if (cur.pushAsPullRequest) cur.prTitle.ifBlank { "NAFAS Coding Studio Update" } else null,
                openPullRequestBody = "Created/updated ${pairs.size} file(s) from Madam Nafas Coding Studio in Afrina.",
            ).fold(
                onSuccess = { pr ->
                    if (pr != null) {
                        runCatching {
                            strategicRepository?.proposeIsolatedCandidate(
                                titleEn = "Coding Studio PR #${pr.number}: ${pr.title}",
                                titleFa = "PR محیط کدنویسی #${pr.number}: ${pr.title}",
                                summaryEn = "${cur.owner}/${cur.repoName} (${pairs.size} files) url=${pr.htmlUrl}",
                                targetModule = cur.repoName,
                            )
                        }
                    }
                    _uiState.value = _uiState.value.copy(
                        isGitHubBusy = false,
                        workspaceFiles = savedFiles,
                        createdPr = pr ?: _uiState.value.createdPr,
                        statusBannerFa = if (pr != null) {
                            "${pairs.size} فایل ارسال و Pull Request #${pr.number} ساخته شد!"
                        } else {
                            "${pairs.size} فایل با موفقیت روی شاخه $targetBranch ارسال شد!"
                        },
                        statusIsError = false,
                    )
                },
                onFailure = { err ->
                    _uiState.value = _uiState.value.copy(
                        isGitHubBusy = false,
                        statusBannerFa = err.message ?: "خطا در ارسال فایل‌ها به گیت‌هاب",
                        statusIsError = true,
                    )
                },
            )
        }
    }
}
