package com.example.afrina.feature.coding

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Chat
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DownloadDone
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.afrina.core.designsystem.AfrinaPalette
import com.example.afrina.core.designsystem.StatusPill
import com.example.afrina.core.i18n.LocalAppLanguage
import com.example.afrina.core.model.AppLanguage

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NafasCodingStudioScreen(
    uiState: NafasCodingStudioUiState,
    onBack: () -> Unit,
    onChatInputChange: (String) -> Unit,
    onSendChat: (String?) -> Unit,
    onErrorLogChange: (String) -> Unit,
    onApplyExtractedFiles: (List<ParsedGeneratedFile>) -> Unit,
    onCreateNewFile: (String) -> Unit,
    onSelectFile: (String) -> Unit,
    onEditFileContent: (String) -> Unit,
    onSaveActiveFile: () -> Unit,
    onDeleteActiveFile: () -> Unit,
    onShareActiveFile: () -> Unit,
    onUpdateGitHubState: ((NafasCodingStudioUiState) -> NafasCodingStudioUiState) -> Unit,
    onLoadRepos: () -> Unit,
    onSelectRepo: (com.example.afrina.core.integrations.GitHubRepoDto) -> Unit,
    onCreateRepo: (Boolean) -> Unit,
    onBrowseDir: (String) -> Unit,
    onOpenGitHubFile: (com.example.afrina.core.integrations.GitHubContentDto) -> Unit,
    onDiagnoseGitHub: () -> Unit,
    onRerunWorkflow: (Long) -> Unit,
    onPushWorkspace: () -> Unit,
    onDismissBanner: () -> Unit,
    onLoadAppTemplate: (NafasAppTemplate) -> Unit = {},
) {
    BackHandler(onBack = onBack)
    val isFa = LocalAppLanguage.current == AppLanguage.PERSIAN
    var selectedTab by remember { mutableIntStateOf(0) }
    var showNewFileDialog by remember { mutableStateOf(false) }

    val tabTitles = if (isFa) {
        listOf("گفتگو با نفس", "محیط کد (${uiState.workspaceFiles.size})", "گیت‌هاب و باگ")
    } else {
        listOf("Chat & Build", "Editor (${uiState.workspaceFiles.size})", "GitHub & CI")
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = if (isFa) "محیط کدنویسی تخصصی خانم نفس" else "Nafas Coding Studio",
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                        )
                        Text(
                            text = if (uiState.hasGitHubToken) {
                                if (isFa) "گیت‌هاب متصل • ${uiState.owner}/${uiState.repoName}" else "GitHub Ready • ${uiState.owner}/${uiState.repoName}"
                            } else {
                                if (isFa) "فضای کاری محلی فعال • توکن گیت‌هاب نیاز است" else "Local Workspace • GitHub token needed"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("coding_studio_back_button"),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            PrimaryTabRow(selectedTabIndex = selectedTab) {
                tabTitles.forEachIndexed { idx, label ->
                    Tab(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        text = { Text(label, maxLines = 1) },
                        icon = {
                            Icon(
                                imageVector = when (idx) {
                                    0 -> Icons.Outlined.Chat
                                    1 -> Icons.Outlined.Code
                                    else -> Icons.Outlined.CloudUpload
                                },
                                contentDescription = label,
                            )
                        },
                        modifier = Modifier.testTag("coding_tab_$idx"),
                    )
                }
            }

            AnimatedVisibility(visible = uiState.statusBannerFa != null) {
                Surface(
                    color = if (uiState.statusIsError) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.primaryContainer
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = uiState.statusBannerFa.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = onDismissBanner) {
                            Icon(Icons.Outlined.Close, contentDescription = "Dismiss")
                        }
                    }
                }
            }

            when (selectedTab) {
                0 -> CodingChatTab(
                    uiState = uiState,
                    isFa = isFa,
                    onChatInputChange = onChatInputChange,
                    onSendChat = onSendChat,
                    onApplyExtractedFiles = { files ->
                        onApplyExtractedFiles(files)
                        selectedTab = 1
                    },
                    onLoadAppTemplate = { tpl ->
                        onLoadAppTemplate(tpl)
                        selectedTab = 1
                    },
                )
                1 -> CodingEditorTab(
                    uiState = uiState,
                    isFa = isFa,
                    onNewFileClick = { showNewFileDialog = true },
                    onSelectFile = onSelectFile,
                    onEditFileContent = onEditFileContent,
                    onErrorLogChange = onErrorLogChange,
                    onSave = onSaveActiveFile,
                    onDelete = onDeleteActiveFile,
                    onShare = onShareActiveFile,
                    onAskNafasToDebug = {
                        val activeName = uiState.activeFile?.relativePath ?: "file"
                        onSendChat(
                            if (isFa) {
                                "فایل $activeName و خطای پیوست‌شده را بررسی کن، باگ‌ها را پیدا کن و نسخه اصلاح‌شده را با فرمت فایل کامل برگردان."
                            } else {
                                "Review $activeName and the attached error log, fix all bugs, and return the complete corrected file(s)."
                            }
                        )
                        selectedTab = 0
                    },
                    onGoToGitHub = { selectedTab = 2 },
                )
                else -> NafasCodingGitHubTab(
                    uiState = uiState,
                    isFa = isFa,
                    onUpdateState = onUpdateGitHubState,
                    onLoadRepos = onLoadRepos,
                    onSelectRepo = onSelectRepo,
                    onCreateRepo = onCreateRepo,
                    onBrowseDir = onBrowseDir,
                    onOpenFileInEditor = { entry ->
                        onOpenGitHubFile(entry)
                        if (entry.type != "dir") selectedTab = 1
                    },
                    onDiagnoseGitHub = onDiagnoseGitHub,
                    onRerunWorkflow = onRerunWorkflow,
                    onPushWorkspace = onPushWorkspace,
                    onSendBugsToChat = {
                        onSendChat(
                            if (isFa) {
                                "خطاهای بیلد گیت‌هاب که در بخش لاگ ثبت شدند را تحلیل کن و راهکار دقیق و کد اصلاح‌شده را بنویس."
                            } else {
                                "Analyze the GitHub CI build errors in the attached log and provide the exact fix and updated files."
                            }
                        )
                        selectedTab = 0
                    },
                )
            }
        }
    }

    if (showNewFileDialog) {
        var fileNameDraft by remember { mutableStateOf("index.html") }
        AlertDialog(
            onDismissRequest = { showNewFileDialog = false },
            title = { Text(if (isFa) "ایجاد فایل جدید" else "New Workspace File") },
            text = {
                OutlinedTextField(
                    value = fileNameDraft,
                    onValueChange = { fileNameDraft = it },
                    singleLine = true,
                    label = { Text(if (isFa) "مسیر و نام فایل (مثلاً src/app.py)" else "File path (e.g. src/app.py)") },
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    enabled = fileNameDraft.isNotBlank(),
                    onClick = {
                        onCreateNewFile(fileNameDraft)
                        showNewFileDialog = false
                    },
                ) {
                    Text(if (isFa) "ایجاد" else "Create")
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewFileDialog = false }) {
                    Text(if (isFa) "انصراف" else "Cancel")
                }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CodingChatTab(
    uiState: NafasCodingStudioUiState,
    isFa: Boolean,
    onChatInputChange: (String) -> Unit,
    onSendChat: (String?) -> Unit,
    onApplyExtractedFiles: (List<ParsedGeneratedFile>) -> Unit,
    onLoadAppTemplate: (NafasAppTemplate) -> Unit,
) {
    val listState = rememberLazyListState()
    LaunchedEffect(uiState.messages.size) {
        if (uiState.messages.isNotEmpty()) {
            listState.animateScrollToItem(uiState.messages.lastIndex)
        }
    }

    val quickPrompts = if (isFa) {
        listOf(
            "یک صفحه وب مدرن معرفی کسب‌وکار با HTML و CSS بساز",
            "یک اسکریپت پایتون برای مدیریت لیست کارها بساز",
            "کد فایل فعلی را بررسی و بهینه‌سازی کن",
        )
    } else {
        listOf(
            "Build a modern landing page with HTML & CSS",
            "Create a Python todo manager CLI app",
            "Review and optimize my active file",
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Text(
            text = if (isFa) "قالب‌های آماده پروژه (شروع سریع با یک لمس):" else "Starter App Templates (1-Tap):",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp),
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(NafasAppTemplates.all, key = { it.id }) { tpl ->
                FilledTonalButton(
                    onClick = { onLoadAppTemplate(tpl) },
                    modifier = Modifier.testTag("coding_template_${tpl.id}"),
                ) {
                    Text(if (isFa) tpl.titleFa else tpl.titleEn, maxLines = 1)
                }
            }
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(quickPrompts) { prompt ->
                FilterChip(
                    selected = false,
                    onClick = { onSendChat(prompt) },
                    label = { Text(prompt, maxLines = 1) },
                )
            }
        }

        if (uiState.isChatBusy) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(uiState.messages, key = { it.id }) { msg ->
                val containerColor = when {
                    msg.isError -> MaterialTheme.colorScheme.errorContainer
                    msg.isFromUser -> MaterialTheme.colorScheme.primaryContainer
                    else -> MaterialTheme.colorScheme.surfaceVariant
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (msg.isFromUser) Arrangement.End else Arrangement.Start,
                ) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = containerColor),
                        modifier = Modifier.fillMaxWidth(0.92f),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = if (msg.isFromUser) (if (isFa) "شما" else "You") else (if (isFa) "خانم نفس (برنامه‌نویس)" else "Madam Nafas"),
                                    style = MaterialTheme.typography.labelMedium,
                                )
                                msg.providerLabel?.let { label ->
                                    StatusPill(
                                        label = label.take(26),
                                        color = if (msg.isError) AfrinaPalette.RustAlert else AfrinaPalette.SageHealthy,
                                        mono = true,
                                    )
                                }
                            }
                            Text(
                                text = msg.text,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            if (msg.extractedFiles.isNotEmpty()) {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    msg.extractedFiles.forEach { file ->
                                        StatusPill(label = file.relativePath, color = MaterialTheme.colorScheme.primary, mono = true)
                                    }
                                }
                                Button(
                                    onClick = { onApplyExtractedFiles(msg.extractedFiles) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("coding_import_files_${msg.id}"),
                                ) {
                                    Icon(Icons.Outlined.DownloadDone, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        if (isFa) {
                                            "افزودن ${msg.extractedFiles.size} فایل به محیط کد"
                                        } else {
                                            "Import ${msg.extractedFiles.size} file(s) to Editor"
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Surface(tonalElevation = 3.dp, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = uiState.chatInput,
                    onValueChange = onChatInputChange,
                    placeholder = {
                        Text(if (isFa) "بگویید چه برنامه‌ای بسازم یا متن ارور را بنویسید..." else "Describe an app to build or paste an error...")
                    },
                    maxLines = 4,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("coding_chat_input"),
                )
                IconButton(
                    enabled = !uiState.isChatBusy && uiState.chatInput.isNotBlank(),
                    onClick = { onSendChat(null) },
                    modifier = Modifier.testTag("coding_chat_send_button"),
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CodingEditorTab(
    uiState: NafasCodingStudioUiState,
    isFa: Boolean,
    onNewFileClick: () -> Unit,
    onSelectFile: (String) -> Unit,
    onEditFileContent: (String) -> Unit,
    onErrorLogChange: (String) -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
    onShare: () -> Unit,
    onAskNafasToDebug: () -> Unit,
    onGoToGitHub: () -> Unit,
) {
    val active = uiState.activeFile
    var showErrorBox by remember { mutableStateOf(uiState.errorLogDraft.isNotBlank()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            item {
                FilledTonalButton(
                    onClick = onNewFileClick,
                    modifier = Modifier.testTag("coding_new_file_button"),
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text(if (isFa) "فایل جدید" else "New File")
                }
            }
            items(uiState.workspaceFiles, key = { it.relativePath }) { file ->
                val label = if (file.isModified) "${file.relativePath} *" else file.relativePath
                FilterChip(
                    selected = active?.relativePath == file.relativePath,
                    onClick = { onSelectFile(file.relativePath) },
                    label = { Text(label, maxLines = 1) },
                )
            }
        }

        if (active == null) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = if (isFa) "هنوز فایلی در محیط کد وجود ندارد" else "No files in workspace yet",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        text = if (isFa) {
                            "از تب «گفتگو با نفس» یک برنامه سفارش دهید، با دکمه «فایل جدید» کد بنویسید یا از تب «گیت‌هاب و باگ» فایل‌های مخزن خودتان را باز کنید."
                        } else {
                            "Ask Nafas to build an app in Chat, create a New File, or pull files from GitHub."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Button(
                    onClick = onSave,
                    modifier = Modifier.testTag("coding_save_file_button"),
                ) {
                    Icon(Icons.Outlined.Save, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text(if (isFa) "ذخیره" else "Save")
                }
                FilledTonalButton(
                    onClick = onAskNafasToDebug,
                    modifier = Modifier.testTag("coding_debug_with_nafas_button"),
                ) {
                    Icon(Icons.Outlined.AutoFixHigh, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text(if (isFa) "رفع باگ با نفس" else "Debug with Nafas")
                }
                OutlinedButton(
                    onClick = { showErrorBox = !showErrorBox },
                ) {
                    Icon(Icons.Outlined.BugReport, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text(if (isFa) "لاگ خطا" else "Error Log")
                }
                IconButton(onClick = onShare) {
                    Icon(Icons.Outlined.Share, contentDescription = "Share File")
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Outlined.Delete, contentDescription = "Delete File")
                }
            }

            AnimatedVisibility(visible = showErrorBox) {
                OutlinedTextField(
                    value = uiState.errorLogDraft,
                    onValueChange = onErrorLogChange,
                    label = { Text(if (isFa) "متن ارور یا لاگ بیلد (پیوست برای رفع باگ)" else "Paste error or build log") },
                    minLines = 2,
                    maxLines = 5,
                    textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            OutlinedTextField(
                value = active.content,
                onValueChange = onEditFileContent,
                label = { Text("${active.relativePath} (${active.language})") },
                textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp, lineHeight = 19.sp),
                minLines = 14,
                maxLines = 30,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("coding_editor_textfield"),
            )

            Button(
                onClick = onGoToGitHub,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Outlined.CloudUpload, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(if (isFa) "ارسال پروژه به گیت‌هاب / ساخت ریپازیتوری" else "Push to GitHub / Create Repo")
            }
        }
    }
}
