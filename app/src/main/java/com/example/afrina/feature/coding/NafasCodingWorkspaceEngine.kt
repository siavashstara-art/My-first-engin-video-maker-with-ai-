package com.example.afrina.feature.coding

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File

data class WorkspaceCodeFile(
    val relativePath: String,
    val content: String,
    val language: String = NafasCodingWorkspaceEngine.guessLanguage(relativePath),
    val isModified: Boolean = false,
)

data class ParsedGeneratedFile(
    val relativePath: String,
    val content: String,
    val language: String,
)

data class CodingChatMessage(
    val id: String,
    val isFromUser: Boolean,
    val text: String,
    val providerLabel: String? = null,
    val isError: Boolean = false,
    val extractedFiles: List<ParsedGeneratedFile> = emptyList(),
    val timestampEpochMs: Long = System.currentTimeMillis(),
)

/**
 * Manages a persistent, sandboxed multi-file coding workspace inside filesDir/nafas_coding_workspace/
 * (zero broad storage permissions) and extracts structured code files from Madam Nafas's replies.
 */
object NafasCodingWorkspaceEngine {

    private const val WORKSPACE_DIR_NAME = "nafas_coding_workspace"

    fun workspaceRoot(context: Context): File =
        File(context.filesDir, WORKSPACE_DIR_NAME).apply { mkdirs() }

    /**
     * Prevents path traversal (e.g., ../../etc/passwd) and normalizes slashes.
     */
    fun sanitizeRelativePath(rawPath: String): String {
        val cleaned = rawPath
            .replace('\\', '/')
            .trim()
            .trimStart('/')
            .split("/")
            .filter { it.isNotBlank() && it != "." && it != ".." }
            .joinToString("/")
        return cleaned.ifBlank { "main.txt" }
    }

    fun loadWorkspaceFiles(context: Context): List<WorkspaceCodeFile> {
        val root = workspaceRoot(context)
        val collected = root.walkTopDown()
            .filter { it.isFile }
            .mapNotNull { file ->
                runCatching {
                    val rel = file.relativeTo(root).path.replace('\\', '/')
                    WorkspaceCodeFile(
                        relativePath = rel,
                        content = file.readText(Charsets.UTF_8),
                        language = guessLanguage(rel),
                        isModified = false,
                    )
                }.getOrNull()
            }
            .sortedBy { it.relativePath.lowercase() }
            .toList()
        return collected
    }

    fun saveWorkspaceFile(context: Context, relativePath: String, content: String): WorkspaceCodeFile {
        val safePath = sanitizeRelativePath(relativePath)
        val root = workspaceRoot(context)
        val target = File(root, safePath)
        check(target.canonicalPath.startsWith(root.canonicalPath)) {
            "مسیر فایل خارج از فضای کاری مجاز است."
        }
        target.parentFile?.mkdirs()
        target.writeText(content, Charsets.UTF_8)
        return WorkspaceCodeFile(
            relativePath = safePath,
            content = content,
            language = guessLanguage(safePath),
            isModified = false,
        )
    }

    fun deleteWorkspaceFile(context: Context, relativePath: String): Boolean {
        val safePath = sanitizeRelativePath(relativePath)
        val root = workspaceRoot(context)
        val target = File(root, safePath)
        if (!target.canonicalPath.startsWith(root.canonicalPath)) return false
        return target.exists() && target.delete()
    }

    fun shareWorkspaceFile(context: Context, relativePath: String, content: String) {
        val saved = saveWorkspaceFile(context, relativePath, content)
        val file = File(workspaceRoot(context), saved.relativePath)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, saved.relativePath)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, saved.relativePath))
    }

    /**
     * Extracts fenced code blocks from LLM output.
     * Supports:
     *   ```kotlin:app/Main.kt
     *   ```file:index.html
     *   ```python
     *   # FILE: app.py
     *   ...
     *   ```
     */
    fun extractCodeFilesFromReply(replyText: String): List<ParsedGeneratedFile> {
        val regex = Regex("```([^\\n`]*)\\n([\\s\\S]*?)```")
        val results = mutableListOf<ParsedGeneratedFile>()
        var untitledCounter = 1
        regex.findAll(replyText).forEach { match ->
            val header = match.groupValues[1].trim()
            val body = match.groupValues[2].trimEnd()
            if (body.isBlank()) return@forEach

            var lang = "text"
            var path: String? = null

            if (":" in header) {
                val left = header.substringBefore(":").trim().lowercase()
                val right = header.substringAfter(":").trim()
                if (left == "file" || left == "path") {
                    path = right
                    lang = guessLanguage(right)
                } else if (right.contains('.') || right.contains('/')) {
                    lang = left.ifBlank { guessLanguage(right) }
                    path = right
                }
            } else if (header.isNotBlank()) {
                lang = header.lowercase()
            }

            if (path == null) {
                val firstLine = body.lineSequence().firstOrNull().orEmpty().trim()
                val fileMarker = Regex("^(?://|#|<!--|/\\*)\\s*(?:FILE|FILENAME|PATH)\\s*:\\s*([^\\s*>-]+)")
                    .find(firstLine)
                if (fileMarker != null) {
                    path = fileMarker.groupValues[1].trim()
                }
            }

            val ext = when (lang) {
                "kotlin", "kt" -> "kt"
                "java" -> "java"
                "python", "py" -> "py"
                "javascript", "js" -> "js"
                "typescript", "ts" -> "ts"
                "html" -> "html"
                "css" -> "css"
                "json" -> "json"
                "xml" -> "xml"
                "markdown", "md" -> "md"
                "yaml", "yml" -> "yml"
                "sh", "bash" -> "sh"
                "gradle", "kts" -> "gradle.kts"
                else -> "txt"
            }

            val finalPath = sanitizeRelativePath(path ?: "nafas_file_${untitledCounter++}.$ext")
            val finalLang = if (lang == "text") guessLanguage(finalPath) else lang
            results.add(ParsedGeneratedFile(finalPath, body, finalLang))
        }
        return results
    }

    fun guessLanguage(path: String): String {
        val lower = path.lowercase()
        return when {
            lower.endsWith(".kt") || lower.endsWith(".kts") -> "kotlin"
            lower.endsWith(".java") -> "java"
            lower.endsWith(".py") -> "python"
            lower.endsWith(".js") || lower.endsWith(".mjs") -> "javascript"
            lower.endsWith(".ts") || lower.endsWith(".tsx") -> "typescript"
            lower.endsWith(".html") || lower.endsWith(".htm") -> "html"
            lower.endsWith(".css") -> "css"
            lower.endsWith(".json") -> "json"
            lower.endsWith(".xml") -> "xml"
            lower.endsWith(".md") -> "markdown"
            lower.endsWith(".yml") || lower.endsWith(".yaml") -> "yaml"
            lower.endsWith(".sh") -> "bash"
            else -> "text"
        }
    }
}
