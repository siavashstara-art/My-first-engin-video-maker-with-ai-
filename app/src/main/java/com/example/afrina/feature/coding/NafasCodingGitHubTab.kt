package com.example.afrina.feature.coding

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.afrina.core.designsystem.AfrinaPalette
import com.example.afrina.core.designsystem.AfrinaSurfaceCard
import com.example.afrina.core.integrations.GitHubContentDto
import com.example.afrina.core.integrations.GitHubRepoDto

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NafasCodingGitHubTab(
    uiState: NafasCodingStudioUiState,
    isFa: Boolean,
    onUpdateState: ((NafasCodingStudioUiState) -> NafasCodingStudioUiState) -> Unit,
    onLoadRepos: () -> Unit,
    onSelectRepo: (GitHubRepoDto) -> Unit,
    onCreateRepo: (Boolean) -> Unit,
    onBrowseDir: (String) -> Unit,
    onOpenFileInEditor: (GitHubContentDto) -> Unit,
    onDiagnoseGitHub: () -> Unit,
    onRerunWorkflow: (Long) -> Unit,
    onPushWorkspace: () -> Unit,
    onSendBugsToChat: () -> Unit,
) {
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (uiState.isGitHubBusy) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        // 1. Create Brand-New GitHub Repository & Push Entire Workspace
        AfrinaSurfaceCard(highlightColor = AfrinaPalette.SageHealthy) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (isFa) "۱. ساخت ریپازیتوری جدید در گیت‌هاب" else "1. Create New GitHub Repository",
                    style = MaterialTheme.typography.titleMedium,
                )
                OutlinedTextField(
                    value = uiState.newRepoName,
                    onValueChange = { v -> onUpdateState { it.copy(newRepoName = v) } },
                    singleLine = true,
                    label = { Text(if (isFa) "نام ریپازیتوری جدید (انگلیسی بدون فاصله)" else "New repository name") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("coding_new_repo_name"),
                )
                OutlinedTextField(
                    value = uiState.newRepoDescription,
                    onValueChange = { v -> onUpdateState { it.copy(newRepoDescription = v) } },
                    singleLine = true,
                    label = { Text(if (isFa) "توضیحات پروژه" else "Description") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = if (isFa) "مخزن خصوصی (Private)" else "Private repository",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Switch(
                        checked = uiState.newRepoPrivate,
                        onCheckedChange = { checked -> onUpdateState { it.copy(newRepoPrivate = checked) } },
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    FilledTonalButton(
                        enabled = !uiState.isGitHubBusy,
                        onClick = { onCreateRepo(false) },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Outlined.CreateNewFolder, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text(if (isFa) "فقط ساخت ریپو" else "Create Only", maxLines = 1)
                    }
                    Button(
                        enabled = !uiState.isGitHubBusy,
                        onClick = { onCreateRepo(true) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("coding_create_repo_and_push_button"),
                    ) {
                        Icon(Icons.Outlined.CloudUpload, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text(if (isFa) "ساخت و ارسال کدها" else "Create & Push", maxLines = 1)
                    }
                }
                uiState.createdRepoUrl?.let { url ->
                    OutlinedButton(
                        onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Outlined.OpenInBrowser, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (isFa) "باز کردن ریپازیتوری جدید در مرورگر" else "Open New Repo in Browser")
                    }
                }
            }
        }

        // 2. Push Workspace Files to Existing Repository (Isolated PR or Branch)
        AfrinaSurfaceCard(highlightColor = MaterialTheme.colorScheme.primary) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (isFa) "۲. ارسال فایل‌های محیط کد (${uiState.workspaceFiles.size} فایل) و مدیریت مخزن" else "2. Push Workspace (${uiState.workspaceFiles.size} files) & Inspect Repo",
                    style = MaterialTheme.typography.titleMedium,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = uiState.owner,
                        onValueChange = { v -> onUpdateState { it.copy(owner = v) } },
                        singleLine = true,
                        label = { Text(if (isFa) "مالک" else "Owner") },
                        modifier = Modifier.weight(0.45f),
                    )
                    OutlinedTextField(
                        value = uiState.repoName,
                        onValueChange = { v -> onUpdateState { it.copy(repoName = v) } },
                        singleLine = true,
                        label = { Text(if (isFa) "مخزن" else "Repo") },
                        modifier = Modifier.weight(0.55f),
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FilledTonalButton(enabled = !uiState.isGitHubBusy, onClick = onLoadRepos) {
                        Icon(Icons.Outlined.CloudDownload, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text(if (isFa) "لیست مخازن" else "Load Repos")
                    }
                    FilledTonalButton(enabled = !uiState.isGitHubBusy, onClick = { onBrowseDir("") }) {
                        Icon(Icons.Outlined.Folder, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text(if (isFa) "مرور فایل‌ها" else "Browse Files")
                    }
                    Button(
                        enabled = !uiState.isGitHubBusy,
                        onClick = onDiagnoseGitHub,
                        modifier = Modifier.testTag("coding_diagnose_ci_button"),
                    ) {
                        Icon(Icons.Outlined.BugReport, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text(if (isFa) "بررسی باگ و CI" else "Diagnose CI")
                    }
                }

                if (uiState.repositories.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(uiState.repositories, key = { it.id }) { repo ->
                            FilterChip(
                                selected = repo.name == uiState.repoName && repo.fullName.startsWith(uiState.owner),
                                onClick = { onSelectRepo(repo) },
                                label = { Text(repo.fullName, maxLines = 1) },
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = if (isFa) "ارسال روی شاخه ایزوله + Pull Request (امن‌تر)" else "Push as Isolated Branch + PR",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Switch(
                        checked = uiState.pushAsPullRequest,
                        onCheckedChange = { checked -> onUpdateState { it.copy(pushAsPullRequest = checked) } },
                    )
                }

                if (uiState.pushAsPullRequest) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = uiState.newBranchName,
                            onValueChange = { v -> onUpdateState { it.copy(newBranchName = v) } },
                            singleLine = true,
                            label = { Text(if (isFa) "نام شاخه جدید" else "Branch") },
                            modifier = Modifier.weight(0.5f),
                        )
                        OutlinedTextField(
                            value = uiState.prTitle,
                            onValueChange = { v -> onUpdateState { it.copy(prTitle = v) } },
                            singleLine = true,
                            label = { Text(if (isFa) "عنوان PR" else "PR Title") },
                            modifier = Modifier.weight(0.5f),
                        )
                    }
                }

                Button(
                    enabled = !uiState.isGitHubBusy && uiState.workspaceFiles.isNotEmpty(),
                    onClick = onPushWorkspace,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("coding_push_workspace_button"),
                ) {
                    Icon(Icons.Outlined.CloudUpload, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (isFa) {
                            if (uiState.pushAsPullRequest) "ارسال ${uiState.workspaceFiles.size} فایل و ساخت PR" else "ارسال مستقیم ${uiState.workspaceFiles.size} فایل به ${uiState.baseBranch}"
                        } else {
                            if (uiState.pushAsPullRequest) "Push ${uiState.workspaceFiles.size} File(s) & Open PR" else "Push ${uiState.workspaceFiles.size} File(s)"
                        }
                    )
                }

                uiState.createdPr?.let { pr ->
                    if (pr.htmlUrl.isNotBlank()) {
                        OutlinedButton(
                            onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(pr.htmlUrl))) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Outlined.OpenInBrowser, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(if (isFa) "باز کردن Pull Request #${pr.number}" else "Open PR #${pr.number}")
                        }
                    }
                }
            }
        }

        // 3. Repository File Browser
        if (uiState.dirEntries.isNotEmpty()) {
            AfrinaSurfaceCard {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (isFa) "فایل‌های مخزن: /${uiState.currentDirPath}" else "Files: /${uiState.currentDirPath}",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        if (uiState.currentDirPath.isNotBlank()) {
                            OutlinedButton(onClick = {
                                val parent = uiState.currentDirPath.substringBeforeLast('/', "")
                                onBrowseDir(parent)
                            }) {
                                Text(if (isFa) "بازگشت" else "Up")
                            }
                        }
                    }
                    uiState.dirEntries.take(25).forEach { entry ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenFileInEditor(entry) }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = if (entry.type == "dir") Icons.Outlined.Folder else Icons.Outlined.Description,
                                contentDescription = entry.type,
                                tint = if (entry.type == "dir") AfrinaPalette.OchreWarning else MaterialTheme.colorScheme.primary,
                            )
                            Text(entry.name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            Text(
                                text = if (entry.type == "dir") (if (isFa) "پوشه" else "DIR") else (if (isFa) "ویرایش" else "Open"),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    }
                }
            }
        }

        // 4. CI Diagnosis & Bug Fixing
        uiState.diagnosisReport?.let { report ->
            AfrinaSurfaceCard(highlightColor = if (report.issuesFound.isEmpty()) AfrinaPalette.SageHealthy else MaterialTheme.colorScheme.error) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (isFa) "گزارش خطایابی و CI" else "CI Diagnosis Report",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(report.summaryFa, style = MaterialTheme.typography.bodySmall)
                    report.issuesFound.forEach { issue ->
                        Text(
                            text = "• ${issue.titleFa}\n  ${issue.suggestedFixFa}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    if (report.issuesFound.isNotEmpty()) {
                        FilledTonalButton(onClick = onSendBugsToChat, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Outlined.AutoFixHigh, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(if (isFa) "ارسال خطاها به گفتگوی نفس برای رفع باگ" else "Send Errors to Nafas to Fix")
                        }
                    }
                    uiState.workflowRuns.take(3).forEach { run ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "#${run.id} • ${run.conclusion ?: run.status ?: "unknown"}",
                                style = MaterialTheme.typography.bodySmall,
                            )
                            OutlinedButton(enabled = !uiState.isGitHubBusy, onClick = { onRerunWorkflow(run.id) }) {
                                Icon(Icons.Outlined.Refresh, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text(if (isFa) "اجرای مجدد" else "Rerun")
                            }
                        }
                    }
                }
            }
        }
    }
}
