package com.afrina.server.telegram

import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/**
 * Direct Telegram Bot API transport (official api.telegram.org).
 * Zero paid middleware, and strictly redacts bot tokens from all errors and logs.
 */
interface TelegramBotTransport {
    fun isConfigured(): Boolean
    fun registerWebhook(webhookUrl: String, secretToken: String, dropPendingUpdates: Boolean = false): Result<Unit>
    fun sendMessage(chatId: Long, text: String): Result<Unit>
    fun sendPhoto(chatId: Long, photoUrlOrFileId: String, caption: String? = null): Result<Unit>
    fun sendVideo(chatId: Long, videoUrlOrFileId: String, caption: String? = null): Result<Unit>
    fun sendDocument(chatId: Long, documentUrlOrFileId: String, caption: String? = null): Result<Unit>
}

class OkHttpTelegramBotTransport(
    private val config: TelegramConfig,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build(),
) : TelegramBotTransport {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    override fun isConfigured(): Boolean = !config.botToken.isNullOrBlank()

    override fun registerWebhook(
        webhookUrl: String,
        secretToken: String,
        dropPendingUpdates: Boolean,
    ): Result<Unit> = runCatching {
        require(webhookUrl.startsWith("https://", ignoreCase = true)) {
            "Telegram webhook URL must use HTTPS."
        }
        require(secretToken.length >= 16) {
            "Telegram webhook secret_token must be at least 16 characters."
        }
        val payload = json.encodeToString(
            TelegramSetWebhookRequest.serializer(),
            TelegramSetWebhookRequest(
                url = webhookUrl.trim(),
                secretToken = secretToken,
                dropPendingUpdates = dropPendingUpdates,
            ),
        )
        postTelegram("setWebhook", payload)
    }

    override fun sendMessage(chatId: Long, text: String): Result<Unit> = runCatching {
        val safeText = redactBotToken(text.take(4_000))
        val payload = json.encodeToString(
            TelegramSendMessageRequest.serializer(),
            TelegramSendMessageRequest(chatId = chatId, text = safeText),
        )
        postTelegram("sendMessage", payload)
    }

    override fun sendPhoto(chatId: Long, photoUrlOrFileId: String, caption: String?): Result<Unit> = runCatching {
        val payload = json.encodeToString(
            TelegramSendPhotoRequest.serializer(),
            TelegramSendPhotoRequest(
                chatId = chatId,
                photo = photoUrlOrFileId.trim(),
                caption = caption?.let { redactBotToken(it.take(1_000)) },
            ),
        )
        postTelegram("sendPhoto", payload)
    }

    override fun sendVideo(chatId: Long, videoUrlOrFileId: String, caption: String?): Result<Unit> = runCatching {
        val payload = json.encodeToString(
            TelegramSendVideoRequest.serializer(),
            TelegramSendVideoRequest(
                chatId = chatId,
                video = videoUrlOrFileId.trim(),
                caption = caption?.let { redactBotToken(it.take(1_000)) },
            ),
        )
        postTelegram("sendVideo", payload)
    }

    override fun sendDocument(chatId: Long, documentUrlOrFileId: String, caption: String?): Result<Unit> = runCatching {
        val payload = json.encodeToString(
            TelegramSendDocumentRequest.serializer(),
            TelegramSendDocumentRequest(
                chatId = chatId,
                document = documentUrlOrFileId.trim(),
                caption = caption?.let { redactBotToken(it.take(1_000)) },
            ),
        )
        postTelegram("sendDocument", payload)
    }

    private fun postTelegram(method: String, jsonBody: String) {
        val token = config.botToken?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("AFRINA_TELEGRAM_BOT_TOKEN is not configured on backend.")
        val base = config.botApiBaseUrl.trimEnd('/')
        val url = "$base/bot$token/$method"
        val req = Request.Builder()
            .url(url)
            .post(jsonBody.toRequestBody(jsonMedia))
            .build()
        try {
            client.newCall(req).execute().use { resp ->
                val rawBody = resp.body?.string().orEmpty()
                val envelope = runCatching { json.decodeFromString(TelegramApiEnvelope.serializer(), rawBody) }.getOrNull()
                if (!resp.isSuccessful || envelope?.ok == false) {
                    val desc = redactBotToken(envelope?.description ?: "HTTP ${resp.code}")
                    throw IllegalStateException("Telegram API $method failed: $desc")
                }
            }
        } catch (ex: Exception) {
            throw IllegalStateException(redactBotToken(ex.message ?: "Telegram transport error"))
        }
    }

    fun redactBotToken(input: String): String {
        val token = config.botToken
        var out = input
        if (!token.isNullOrBlank()) {
            out = out.replace(token, "[REDACTED_BOT_TOKEN]")
        }
        return out.replace(Regex("""bot\d+:[A-Za-z0-9_-]{20,}"""), "bot[REDACTED_BOT_TOKEN]")
    }
}
