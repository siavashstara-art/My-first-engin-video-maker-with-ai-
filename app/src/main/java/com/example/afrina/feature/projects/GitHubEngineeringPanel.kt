package com.example.afrina.feature.projects

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.RocketLaunch
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import com.example.afrina.core.designsystem.AfrinaPalette
import com.example.afrina.core.designsystem.AfrinaSurfaceCard
import com.example.afrina.core.designsystem.StatusPill
import com.example.afrina.core.integrations.GitHubRepoDto

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GitHubEngineeringPanel(
    state: GitHubStudioState,
    isFa: Boolean,
    onUpdateField: ((GitHubStudioState) -> GitHubStudioState) -> Unit,
    onSelectRepo: (GitHubRepoDto) -> Unit,
    onLoadRepos: () -> Unit,
    onInspectRepo: () -> Unit,
    onRerunWorkflow: (Long) -> Unit,
    onLoadFile: () -> Unit,
    onDraftWithNafas: () -> Unit,
    onSubmitPr: () -> Unit,
    onOpenCodingStudio: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var expanded by remember { mutableStateOf(true) }

    AfrinaSurfaceCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("github_engineering_panel"),
        highlightColor = if (state.hasToken) AfrinaPalette.SageHealthy else AfrinaPalette.BronzeSimulated,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f),
            ) {
                Icon(Icons.Outlined.Code, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column {
                    Text(
                        text = if (isFa) "استودیو گیت‌هاب و ارتقای ایزوله (PR)" else "GitHub & Isolated Upgrade Studio",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    StatusPill(
                        label = if (state.hasToken) {
                            if (isFa) "توکن متصل • آماده اجرا" else "Token Ready • Live API"
                        } else {
                            if (isFa) "نیازمند توکن گیت‌هاب در تنظیمات" else "Token Needed in Settings"
                        },
                        color = if (state.hasToken) AfrinaPalette.SageHealthy else AfrinaPalette.BronzeSimulated,
                    )
                }
            }
            IconButton(
                onClick = { expanded = !expanded },
                modifier = Modifier.testTag("toggle_github_studio_expand"),
            ) {
                Icon(
                    imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    contentDescription = if (expanded) "Collapse" else "Expand",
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
                if (state.isBusy) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                Button(
                    onClick = onOpenCodingStudio,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("open_nafas_coding_studio_button"),
                ) {
                    Icon(Icons.Outlined.Code, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(if (isFa) "باز کردن محیط کدنویسی کامل خانم نفس (IDE)" else "Open Full Nafas Coding Studio (IDE)")
                }

                Text(
                    text = if (isFa) {
                        "تغییرات فقط روی شاخه ایزوله و Pull Request ثبت می‌شوند تا برنامه اصلی و پروژه‌های شما بدون تأیید شما و CI تغییر نکنند."
                    } else {
                        "Changes go strictly to an isolated branch & Pull Request — main is never overwritten without CI and Founder approval."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    OutlinedTextField(
                        value = state.owner,
                        onValueChange = { v -> onUpdateField { it.copy(owner = v) } },
                        singleLine = true,
                        label = { Text(if (isFa) "مالک (Owner)" else "Owner") },
                        modifier = Modifier.weight(0.45f),
                    )
                    OutlinedTextField(
                        value = state.repo,
                        onValueChange = { v -> onUpdateField { it.copy(repo = v) } },
                        singleLine = true,
                        label = { Text(if (isFa) "مخزن (Repo)" else "Repository") },
                        modifier = Modifier.weight(0.55f),
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FilledTonalButton(
                        enabled = !state.isBusy,
                        onClick = onLoadRepos,
                        modifier = Modifier.testTag("gh_load_repos_button"),
                    ) {
                        Icon(Icons.Outlined.CloudDownload, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (isFa) "لیست مخازن" else "Load Repos")
                    }
                    Button(
                        enabled = !state.isBusy,
                        onClick = onInspectRepo,
                        modifier = Modifier.testTag("gh_inspect_repo_button"),
                    ) {
                        Icon(Icons.Outlined.BugReport, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (isFa) "بررسی و تحلیل CI" else "Inspect & Diagnose")
                    }
                }

                if (state.repositories.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(state.repositories, key = { it.id }) { repo ->
                            FilterChip(
                                selected = repo.name == state.repo && repo.fullName.startsWith(state.owner),
                                onClick = { onSelectRepo(repo) },
                                label = { Text(repo.fullName, maxLines = 1) },
                            )
                        }
                    }
                }

                if (state.workflowRuns.isNotEmpty()) {
                    HorizontalDivider()
                    Text(
                        text = if (isFa) "آخرین اجراهای بیلد (GitHub Actions)" else "Recent Workflow Runs",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    state.workflowRuns.take(3).forEach { run ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "#${run.id} • ${run.name ?: "Workflow"}",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                                Text(
                                    text = "${run.headBranch ?: "-"} • ${run.conclusion ?: run.status ?: "unknown"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (run.conclusion == "success") AfrinaPalette.SageHealthy else MaterialTheme.colorScheme.error,
                                )
                            }
                            OutlinedButton(
                                enabled = !state.isBusy,
                                onClick = { onRerunWorkflow(run.id) },
                                modifier = Modifier.testTag("gh_rerun_workflow_${run.id}"),
                            ) {
                                Icon(Icons.Outlined.Refresh, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text(if (isFa) "اجرای مجدد" else "Rerun")
                            }
                        }
                    }
                }

                state.analysisReport?.let { report ->
                    if (report.issuesFound.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            report.issuesFound.take(4).forEach { issue ->
                                Text(
                                    text = "• ${issue.titleFa}: ${issue.suggestedFixFa}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                }

                HorizontalDivider()
                Text(
                    text = if (isFa) "ویرایش یا ارتقای فایل در شاخه ایزوله" else "Edit / Upgrade File on Isolated Branch",
                    style = MaterialTheme.typography.titleSmall,
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    OutlinedTextField(
                        value = state.filePath,
                        onValueChange = { v -> onUpdateField { it.copy(filePath = v) } },
                        singleLine = true,
                        label = { Text(if (isFa) "مسیر فایل" else "File Path") },
                        modifier = Modifier.weight(1f),
                    )
                    FilledTonalButton(
                        enabled = !state.isBusy,
                        onClick = onLoadFile,
                        modifier = Modifier.testTag("gh_load_file_button"),
                    ) {
                        Text(if (isFa) "خواندن" else "Load")
                    }
                }

                OutlinedTextField(
                    value = state.upgradeInstruction,
                    onValueChange = { v -> onUpdateField { it.copy(upgradeInstruction = v) } },
                    label = { Text(if (isFa) "توضیح ارتقا یا رفع باگ مورد نظر شما" else "Requested upgrade or bugfix") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedButton(
                    enabled = !state.isBusy,
                    onClick = onDraftWithNafas,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("gh_draft_with_nafas_button"),
                ) {
                    Icon(Icons.Outlined.AutoFixHigh, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(if (isFa) "تنظیم پیش‌نویس کد با هوش خانم نفس" else "Draft Patch via Nafas AI")
                }

                OutlinedTextField(
                    value = state.fileContent,
                    onValueChange = { v -> onUpdateField { it.copy(fileContent = v) } },
                    label = { Text(if (isFa) "محتوای فایل برای ثبت در شاخه ایزوله" else "File content for isolated PR") },
                    minLines = 3,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    OutlinedTextField(
                        value = state.newBranchName,
                        onValueChange = { v -> onUpdateField { it.copy(newBranchName = v) } },
                        singleLine = true,
                        label = { Text(if (isFa) "شاخه جدید" else "New Branch") },
                        modifier = Modifier.weight(0.5f),
                    )
                    OutlinedTextField(
                        value = state.prTitle,
                        onValueChange = { v -> onUpdateField { it.copy(prTitle = v) } },
                        singleLine = true,
                        label = { Text(if (isFa) "عنوان PR" else "PR Title") },
                        modifier = Modifier.weight(0.5f),
                    )
                }

                Button(
                    enabled = !state.isBusy,
                    onClick = onSubmitPr,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("gh_create_pr_button"),
                ) {
                    Icon(Icons.Outlined.RocketLaunch, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(if (isFa) "ساخت شاخه ایزوله و ثبت Pull Request واقعی" else "Create Branch & Submit Real PR")
                }

                state.createdPr?.let { pr ->
                    if (pr.htmlUrl.isNotBlank()) {
                        OutlinedButton(
                            onClick = {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(pr.htmlUrl))
                                context.startActivity(intent)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("gh_open_pr_browser_button"),
                        ) {
                            Icon(Icons.Outlined.OpenInBrowser, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(if (isFa) "باز کردن Pull Request #${pr.number} در مرورگر" else "Open PR #${pr.number} in Browser")
                        }
                    }
                }

                state.statusMessageFa?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (state.isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}
