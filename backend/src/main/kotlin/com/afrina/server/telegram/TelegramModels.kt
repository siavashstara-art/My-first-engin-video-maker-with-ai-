package com.afrina.server.telegram

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Official Telegram Bot API DTOs (minimal subset needed for webhook delivery).
 * Zero paid middleware required.
 */
@Serializable
data class TelegramUpdate(
    @SerialName("update_id") val updateId: Long,
    val message: TelegramIncomingMessage? = null,
    @SerialName("edited_message") val editedMessage: TelegramIncomingMessage? = null,
)

@Serializable
data class TelegramIncomingMessage(
    @SerialName("message_id") val messageId: Long,
    val from: TelegramUser? = null,
    val chat: TelegramChat,
    val date: Long = 0L,
    val text: String? = null,
    val caption: String? = null,
)

@Serializable
data class TelegramUser(
    val id: Long,
    @SerialName("is_bot") val isBot: Boolean = false,
    @SerialName("first_name") val firstName: String = "",
    val username: String? = null,
)

@Serializable
data class TelegramChat(
    val id: Long,
    val type: String = "private",
    val title: String? = null,
)

@Serializable
data class TelegramWebhookAck(
    val accepted: Boolean,
    val updateId: Long,
    val disposition: String,
    val jobId: String? = null,
    val note: String? = null,
)

@Serializable
data class RegisterTelegramWebhookRequest(
    val webhookUrl: String,
    val dropPendingUpdates: Boolean = false,
)

@Serializable
data class TelegramStatusResponse(
    val botTokenConfigured: Boolean,
    val webhookSecretConfigured: Boolean,
    val ownerIdsCount: Int,
    val authorizedIdsCount: Int,
    val processedUpdatesTracked: Int,
    val activeConversations: Int,
    val usesPaidMiddleware: Boolean = false,
    val lastWebhookRegistrationOk: Boolean? = null,
    val lastErrorRedacted: String? = null,
)

@Serializable
data class TelegramApiEnvelope(
    val ok: Boolean = false,
    val description: String? = null,
    @SerialName("error_code") val errorCode: Int? = null,
)

@Serializable
data class TelegramSendMessageRequest(
    @SerialName("chat_id") val chatId: Long,
    val text: String,
)

@Serializable
data class TelegramSendPhotoRequest(
    @SerialName("chat_id") val chatId: Long,
    val photo: String,
    val caption: String? = null,
)

@Serializable
data class TelegramSendVideoRequest(
    @SerialName("chat_id") val chatId: Long,
    val video: String,
    val caption: String? = null,
)

@Serializable
data class TelegramSendDocumentRequest(
    @SerialName("chat_id") val chatId: Long,
    val document: String,
    val caption: String? = null,
)

@Serializable
data class TelegramSetWebhookRequest(
    val url: String,
    @SerialName("secret_token") val secretToken: String,
    @SerialName("drop_pending_updates") val dropPendingUpdates: Boolean = false,
    @SerialName("allowed_updates") val allowedUpdates: List<String> = listOf("message", "edited_message"),
)

@Serializable
enum class TelegramOrderStatus {
    AWAITING_PAYMENT,
    PAYMENT_SUBMITTED_AWAITING_OWNER,
    APPROVED_GENERATING,
    DELIVERED,
    FAILED,
}

@Serializable
data class TelegramVideoPackage(
    val packageId: String,
    val titleFa: String,
    val durationSec: Int,
    val priceToman: Long,
    val descriptionFa: String,
)

@Serializable
data class TelegramVideoOrder(
    val orderId: String,
    val customerTelegramUserId: Long,
    val customerChatId: Long,
    val customerName: String,
    val packageId: String,
    val brief: String,
    val priceToman: Long,
    val status: TelegramOrderStatus,
    val paymentRef: String? = null,
    val generatedJobId: String? = null,
    val deliveredArtifactRef: String? = null,
    val statusNote: String? = null,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
)

enum class TelegramUserRole {
    OWNER,
    AUTHORIZED_USER,
    UNAUTHORIZED,
}

data class TelegramConfig(
    val botToken: String? = System.getenv("AFRINA_TELEGRAM_BOT_TOKEN")?.takeIf { it.isNotBlank() },
    val webhookSecretToken: String? = System.getenv("AFRINA_TELEGRAM_WEBHOOK_SECRET")?.takeIf { it.isNotBlank() },
    val ownerTelegramUserIds: Set<Long> = parseIdSet(System.getenv("AFRINA_TELEGRAM_OWNER_IDS")),
    val authorizedTelegramUserIds: Set<Long> = parseIdSet(System.getenv("AFRINA_TELEGRAM_AUTHORIZED_IDS")),
    val botApiBaseUrl: String = System.getenv("AFRINA_TELEGRAM_API_BASE")?.takeIf { it.isNotBlank() }
        ?: "https://api.telegram.org",
    val perUserRateLimitPerMin: Int = System.getenv("AFRINA_TELEGRAM_RL_PER_MIN")?.toIntOrNull()?.coerceAtLeast(1) ?: 20,
    val customerStorefrontEnabled: Boolean = System.getenv("AFRINA_TELEGRAM_STOREFRONT_ENABLED")
        ?.lowercase()?.let { it != "false" && it != "0" } ?: true,
) {
    companion object {
        fun parseIdSet(raw: String?): Set<Long> =
            raw.orEmpty()
                .split(",")
                .mapNotNull { it.trim().toLongOrNull() }
                .toSet()
    }
}
