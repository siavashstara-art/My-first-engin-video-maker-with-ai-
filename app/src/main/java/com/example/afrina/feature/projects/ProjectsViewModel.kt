package com.example.afrina.feature.projects

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.afrina.core.domain.PersonaArchitectureRepository
import com.example.afrina.core.domain.ProjectRepository
import com.example.afrina.core.integrations.GitHubBranchDto
import com.example.afrina.core.integrations.GitHubExecutionAdapter
import com.example.afrina.core.integrations.GitHubPullRequestDto
import com.example.afrina.core.integrations.GitHubRepoDto
import com.example.afrina.core.integrations.GitHubRepositoryAnalysisReport
import com.example.afrina.core.integrations.GitHubWorkflowRunDto
import com.example.afrina.core.model.AfrinaPersona
import com.example.afrina.core.model.AfrinaProject
import com.example.afrina.core.model.AgentRole
import com.example.afrina.core.model.AiRouteOutcome
import com.example.afrina.core.model.DataClassification
import com.example.afrina.core.model.DevTask
import com.example.afrina.core.model.TaskPriority
import com.example.afrina.core.model.TaskStatus
import com.example.afrina.core.persona.AfrinaEditionTier
import com.example.afrina.core.persona.EditionPermissionPolicy
import com.example.afrina.core.persona.FactoryGovernanceAction
import com.example.afrina.core.strategy.StrategicGovernanceRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class GitHubStudioState(
    val hasToken: Boolean = false,
    val isBusy: Boolean = false,
    val owner: String = "siavashstara-art",
    val repo: String = "My-first-engin-video-maker-with-ai-",
    val repositories: List<GitHubRepoDto> = emptyList(),
    val branches: List<GitHubBranchDto> = emptyList(),
    val workflowRuns: List<GitHubWorkflowRunDto> = emptyList(),
    val analysisReport: GitHubRepositoryAnalysisReport? = null,
    val baseBranch: String = "main",
    val newBranchName: String = "nafas/upgrade-${(System.currentTimeMillis() / 1000) % 100000}",
    val filePath: String = "README.md",
    val fileContent: String = "",
    val upgradeInstruction: String = "",
    val commitMessage: String = "chore(nafas): isolated upgrade proposed by Founder",
    val prTitle: String = "NAFAS Isolated Upgrade",
    val createdPr: GitHubPullRequestDto? = null,
    val statusMessageFa: String? = null,
    val isError: Boolean = false,
)

data class ProjectsUiState(
    val projects: List<AfrinaProject> = emptyList(),
    val tasks: List<DevTask> = emptyList(),
    val searchQuery: String = "",
    val selectedProjectId: String? = null,
    val gitHubStudio: GitHubStudioState = GitHubStudioState(),
)

class ProjectsViewModel(
    private val projectRepository: ProjectRepository,
    private val gitHubAdapter: GitHubExecutionAdapter? = null,
    private val strategicRepository: StrategicGovernanceRepository? = null,
    private val personaRepository: PersonaArchitectureRepository? = null,
) : ViewModel() {

    private val searchQuery = MutableStateFlow("")
    private val selectedProjectId = MutableStateFlow<String?>(null)
    private val gitHubStudioState = MutableStateFlow(
        GitHubStudioState(hasToken = gitHubAdapter?.hasConfiguredToken() == true)
    )

    val uiState: StateFlow<ProjectsUiState> = combine(
        projectRepository.observeProjects(),
        projectRepository.observeTasks(),
        searchQuery,
        selectedProjectId,
        gitHubStudioState,
    ) { projects, tasks, query, selectedId, ghState ->
        val filtered = if (query.isBlank()) {
            projects
        } else {
            val q = query.trim().lowercase()
            projects.filter {
                it.name.lowercase().contains(q) ||
                    it.nameFa.lowercase().contains(q) ||
                    it.repoFullName.lowercase().contains(q)
            }
        }
        ProjectsUiState(
            projects = filtered,
            tasks = tasks,
            searchQuery = query,
            selectedProjectId = selectedId,
            gitHubStudio = ghState.copy(hasToken = gitHubAdapter?.hasConfiguredToken() == true),
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ProjectsUiState(
            gitHubStudio = GitHubStudioState(hasToken = gitHubAdapter?.hasConfiguredToken() == true)
        ),
    )

    fun onSearchQueryChanged(query: String) {
        searchQuery.value = query
    }

    fun selectProject(projectId: String?) {
        selectedProjectId.value = projectId
    }

    fun createProject(name: String, repo: String, stackCsv: String, description: String) {
        if (name.isBlank()) return
        val tags = stackCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        viewModelScope.launch {
            projectRepository.createProject(name, repo, tags, description)
        }
    }

    fun createTask(projectId: String, title: String) {
        if (title.isBlank()) return
        viewModelScope.launch {
            projectRepository.createTask(
                projectId = projectId,
                title = title,
                priority = TaskPriority.HIGH,
                assignedAgent = AgentRole.PROGRAMMER,
            )
        }
    }

    fun toggleTask(task: DevTask) {
        viewModelScope.launch {
            val next = if (task.status == TaskStatus.DONE) TaskStatus.OPEN else TaskStatus.DONE
            projectRepository.updateTaskStatus(task.id, next)
        }
    }

    fun updateGitHubField(transform: (GitHubStudioState) -> GitHubStudioState) {
        gitHubStudioState.value = transform(gitHubStudioState.value)
    }

    fun selectGitHubRepository(repo: GitHubRepoDto) {
        val parts = repo.fullName.split("/")
        if (parts.size == 2) {
            gitHubStudioState.value = gitHubStudioState.value.copy(
                owner = parts[0],
                repo = parts[1],
                baseBranch = repo.defaultBranch,
                statusMessageFa = "مخزن ${repo.fullName} انتخاب شد.",
                isError = false,
            )
        }
    }

    fun loadGitHubRepositories() {
        val adapter = gitHubAdapter ?: return
        gitHubStudioState.value = gitHubStudioState.value.copy(isBusy = true, statusMessageFa = null, isError = false)
        viewModelScope.launch {
            adapter.listAuthorizedRepositories().fold(
                onSuccess = { list ->
                    gitHubStudioState.value = gitHubStudioState.value.copy(
                        isBusy = false,
                        hasToken = adapter.hasConfiguredToken(),
                        repositories = list,
                        statusMessageFa = "${list.size} مخزن مجاز از گیت‌هاب دریافت شد.",
                        isError = false,
                    )
                },
                onFailure = { err ->
                    gitHubStudioState.value = gitHubStudioState.value.copy(
                        isBusy = false,
                        hasToken = adapter.hasConfiguredToken(),
                        statusMessageFa = err.message ?: "خطا در دریافت مخازن گیت‌هاب",
                        isError = true,
                    )
                },
            )
        }
    }

    fun inspectGitHubRepoAndRuns() {
        val adapter = gitHubAdapter ?: return
        val cur = gitHubStudioState.value
        val owner = cur.owner.trim()
        val repo = cur.repo.trim()
        if (owner.isBlank() || repo.isBlank()) return
        gitHubStudioState.value = cur.copy(isBusy = true, statusMessageFa = "در حال بررسی زنده مخزن و Workflow ها...", isError = false)
        viewModelScope.launch {
            val reportRes = adapter.inspectRepositoryAndDiagnoseBuild(owner, repo)
            val branchesRes = adapter.listBranches(owner, repo)
            val runsRes = adapter.listLatestWorkflowRuns(owner, repo)
            reportRes.fold(
                onSuccess = { report ->
                    gitHubStudioState.value = gitHubStudioState.value.copy(
                        isBusy = false,
                        analysisReport = report,
                        baseBranch = report.defaultBranch,
                        branches = branchesRes.getOrDefault(emptyList()),
                        workflowRuns = runsRes.getOrDefault(emptyList()),
                        statusMessageFa = report.summaryFa,
                        isError = false,
                    )
                },
                onFailure = { err ->
                    gitHubStudioState.value = gitHubStudioState.value.copy(
                        isBusy = false,
                        statusMessageFa = err.message ?: "خطا در بررسی مخزن گیت‌هاب",
                        isError = true,
                    )
                },
            )
        }
    }

    fun rerunGitHubWorkflow(runId: Long) {
        val adapter = gitHubAdapter ?: return
        val cur = gitHubStudioState.value
        gitHubStudioState.value = cur.copy(isBusy = true, statusMessageFa = "در حال ارسال درخواست اجرای مجدد #$runId...", isError = false)
        viewModelScope.launch {
            adapter.rerunFailedWorkflow(cur.owner.trim(), cur.repo.trim(), runId).fold(
                onSuccess = {
                    gitHubStudioState.value = gitHubStudioState.value.copy(
                        isBusy = false,
                        statusMessageFa = "اجرای مجدد Workflow شماره #$runId در گیت‌هاب آغاز شد.",
                        isError = false,
                    )
                },
                onFailure = { err ->
                    gitHubStudioState.value = gitHubStudioState.value.copy(
                        isBusy = false,
                        statusMessageFa = err.message ?: "خطا در اجرای مجدد Workflow",
                        isError = true,
                    )
                },
            )
        }
    }

    fun loadGitHubFile() {
        val adapter = gitHubAdapter ?: return
        val cur = gitHubStudioState.value
        val path = cur.filePath.trim()
        if (path.isBlank()) return
        gitHubStudioState.value = cur.copy(isBusy = true, statusMessageFa = "در حال دریافت فایل $path...", isError = false)
        viewModelScope.launch {
            adapter.readFileContentText(cur.owner.trim(), cur.repo.trim(), path, ref = cur.baseBranch.ifBlank { null }).fold(
                onSuccess = { (_, text) ->
                    gitHubStudioState.value = gitHubStudioState.value.copy(
                        isBusy = false,
                        fileContent = text,
                        statusMessageFa = "فایل $path با موفقیت خوانده شد (${text.length} نویسه).",
                        isError = false,
                    )
                },
                onFailure = { err ->
                    gitHubStudioState.value = gitHubStudioState.value.copy(
                        isBusy = false,
                        statusMessageFa = err.message ?: "خطا در خواندن فایل",
                        isError = true,
                    )
                },
            )
        }
    }

    fun draftCodeUpgradeWithNafas() {
        val repo = personaRepository ?: run {
            gitHubStudioState.value = gitHubStudioState.value.copy(
                statusMessageFa = "سرویس هوش مصنوعی مرکزی متصل نیست.",
                isError = true,
            )
            return
        }
        val cur = gitHubStudioState.value
        if (cur.upgradeInstruction.isBlank()) {
            gitHubStudioState.value = cur.copy(
                statusMessageFa = "لطفاً ابتدا توضیح تغییر یا ارتقای مورد نظر را بنویسید.",
                isError = true,
            )
            return
        }
        gitHubStudioState.value = cur.copy(isBusy = true, statusMessageFa = "در حال دریافت پیشنهاد واقعی کد از خانم نفس...", isError = false)
        viewModelScope.launch {
            val prompt = buildString {
                append("You are Madam Nafas assisting the Founder on an isolated GitHub branch.\n")
                append("Repository: ${cur.owner}/${cur.repo}\n")
                append("Target file: ${cur.filePath}\n")
                append("Requested upgrade or bugfix: ${cur.upgradeInstruction}\n")
                append("Return only the updated file content if possible, without fabricating build results.\n")
                if (cur.fileContent.isNotBlank()) {
                    append("\n--- CURRENT FILE CONTENT ---\n")
                    append(cur.fileContent.take(6000))
                }
            }
            when (val outcome = repo.interactWithPersona(
                persona = AfrinaPersona.NAFAS,
                taskTitle = "Isolated GitHub Code Upgrade Proposal",
                prompt = prompt,
                dataClassification = DataClassification.PROJECT_CODE,
                explicitSensitiveDataAuthorized = false,
                allowLocalOpenWeight = true,
            )) {
                is AiRouteOutcome.Success -> {
                    val drafted = outcome.outputEn.ifBlank { outcome.outputFa }
                    gitHubStudioState.value = gitHubStudioState.value.copy(
                        isBusy = false,
                        fileContent = drafted,
                        statusMessageFa = "پیش‌نویس واقعی از ارائه‌دهنده (${outcome.providerId}) دریافت شد. پیش از ساخت PR آن را بازبینی کنید.",
                        isError = false,
                    )
                }
                is AiRouteOutcome.PaidApprovalRequired -> {
                    gitHubStudioState.value = gitHubStudioState.value.copy(
                        isBusy = false,
                        statusMessageFa = outcome.proposal.reasonFa,
                        isError = true,
                    )
                }
                is AiRouteOutcome.PrivacyAuthorizationRequired -> {
                    gitHubStudioState.value = gitHubStudioState.value.copy(
                        isBusy = false,
                        statusMessageFa = outcome.messageFa,
                        isError = true,
                    )
                }
                is AiRouteOutcome.PausedQuotaOrProviderUnavailable -> {
                    gitHubStudioState.value = gitHubStudioState.value.copy(
                        isBusy = false,
                        statusMessageFa = outcome.messageFa,
                        isError = true,
                    )
                }
            }
        }
    }

    fun submitIsolatedBranchAndPr() {
        val adapter = gitHubAdapter ?: return
        val cur = gitHubStudioState.value
        val owner = cur.owner.trim()
        val repo = cur.repo.trim()
        val branch = cur.newBranchName.trim().ifBlank { "nafas/upgrade-${System.currentTimeMillis() / 1000}" }
        val filePath = cur.filePath.trim()
        if (owner.isBlank() || repo.isBlank() || filePath.isBlank() || cur.fileContent.isBlank()) {
            gitHubStudioState.value = cur.copy(
                statusMessageFa = "نام مخزن، مسیر فایل و محتوای فایل برای ساخت Pull Request الزامی است.",
                isError = true,
            )
            return
        }

        val gov = EditionPermissionPolicy.evaluateFactoryOrClientAction(
            tier = AfrinaEditionTier.FOUNDER_MASTER,
            action = FactoryGovernanceAction.PROPOSE_ISOLATED_UPGRADE_PR,
            actorTenantId = "master",
            targetTenantId = "master",
            targetPathOrModule = "$owner/$repo/$filePath",
            inIsolatedClientWorkspace = branch != cur.baseBranch && branch != "main",
            employerApproved = true,
        )
        if (!gov.allowed) {
            gitHubStudioState.value = cur.copy(statusMessageFa = gov.reasonFa, isError = true)
            return
        }

        gitHubStudioState.value = cur.copy(isBusy = true, statusMessageFa = "در حال ساخت شاخه ایزوله $branch و ثبت PR...", isError = false)
        viewModelScope.launch {
            val baseSha = cur.branches.firstOrNull { it.name == cur.baseBranch }?.commit?.sha
                ?: adapter.listBranches(owner, repo).getOrNull()?.firstOrNull { it.name == cur.baseBranch }?.commit?.sha
                ?: cur.analysisReport?.latestCommitSha
            if (baseSha.isNullOrBlank()) {
                gitHubStudioState.value = gitHubStudioState.value.copy(
                    isBusy = false,
                    statusMessageFa = "شناسه کامیت پایه (base SHA) یافت نشد؛ ابتدا «بررسی مخزن» را بزنید یا توکن گیت‌هاب را بررسی کنید.",
                    isError = true,
                )
                return@launch
            }

            val prRes = adapter.createIsolatedBranchAndPullRequest(
                owner = owner,
                repo = repo,
                baseBranch = cur.baseBranch,
                newBranch = branch,
                baseSha = baseSha,
                filePath = filePath,
                fileContentText = cur.fileContent,
                commitMessage = cur.commitMessage.ifBlank { "chore(nafas): isolated update to $filePath" },
                prTitle = cur.prTitle.ifBlank { "NAFAS Isolated Update ($filePath)" },
                prBody = "Proposed via Afrina Mother App (Founder-approved isolated branch `$branch`).\n\nRequest: ${cur.upgradeInstruction.ifBlank { "Manual isolated edit" }}",
            )
            prRes.fold(
                onSuccess = { pr ->
                    runCatching {
                        strategicRepository?.proposeIsolatedCandidate(
                            titleEn = "GitHub PR #${pr.number}: ${pr.title}",
                            titleFa = "درخواست ادغام گیت‌هاب #${pr.number}: ${pr.title}",
                            summaryEn = "$owner/$repo branch=$branch file=$filePath url=${pr.htmlUrl}",
                            targetModule = repo,
                        )
                    }
                    gitHubStudioState.value = gitHubStudioState.value.copy(
                        isBusy = false,
                        createdPr = pr,
                        statusMessageFa = "Pull Request شماره #${pr.number} با موفقیت روی شاخه ایزوله ساخته شد. ادغام نهایی نیازمند تایید شما در گیت‌هاب است.",
                        isError = false,
                    )
                },
                onFailure = { err ->
                    gitHubStudioState.value = gitHubStudioState.value.copy(
                        isBusy = false,
                        statusMessageFa = err.message ?: "خطا در ساخت Pull Request",
                        isError = true,
                    )
                },
            )
        }
    }
}
