package com.afrina.server.telegram

import com.afrina.server.errors.AuthenticationException
import com.afrina.server.errors.ValidationException
import com.afrina.server.models.ContentRating
import com.afrina.server.models.CreateContentAiRequest
import com.afrina.server.models.CreateImageGenerationRequest
import com.afrina.server.models.CreateTextReasoningRequest
import com.afrina.server.models.CreateVideoGenerationRequest
import com.afrina.server.models.DataClassification
import com.afrina.server.models.EditionTier
import com.afrina.server.models.GenerationJobResponse
import com.afrina.server.models.JobStatus
import com.afrina.server.models.Role
import com.afrina.server.platform.CallerIdentity
import com.afrina.server.platform.JobAndAiExecutionService
import com.afrina.server.security.MultiDimensionRateLimiter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.Collections
import java.util.LinkedHashMap
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicReference

import java.util.UUID

/**
 * Secure Telegram Webhook Gateway connecting directly into AFRINA's existing backend
 * Assistant, Creative Studio, and Promotional Video Storefront pipeline.
 */
class TelegramWebhookService(
    private val config: TelegramConfig,
    private val transport: TelegramBotTransport,
    private val jobAndAiService: JobAndAiExecutionService,
    private val rateLimiter: MultiDimensionRateLimiter,
    private val asyncScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    private val maxDedupEntries: Int = 2_000,
    private val runAsyncInlineForTest: Boolean = false,
) {
    private val processedUpdates: MutableSet<Long> = Collections.synchronizedSet(
        Collections.newSetFromMap(
            object : LinkedHashMap<Long, Boolean>(256, 0.75f, false) {
                override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, Boolean>?): Boolean =
                    size > maxDedupEntries
            }
        )
    )
    private val chatHistoryByChatId = ConcurrentHashMap<Long, ArrayDeque<String>>()
    private val ordersById = ConcurrentHashMap<String, TelegramVideoOrder>()
    private val lastWebhookOk = AtomicReference<Boolean?>(null)
    private val lastErrorRedacted = AtomicReference<String?>(null)

    private val defaultPackages = listOf(
        TelegramVideoPackage(
            packageId = "REEL_15S",
            titleFa = "ریلز / استوری تبلیغاتی ۱۵ ثانیه‌ای",
            durationSec = 15,
            priceToman = 190_000L,
            descriptionFa = "سناریوی قلاب فروش + زیرنویس فارسی + فایل قابل انتشار اینستاگرام",
        ),
        TelegramVideoPackage(
            packageId = "REEL_30S",
            titleFa = "ریلز معرفی محصول ۳۰ ثانیه‌ای",
            durationSec = 30,
            priceToman = 350_000L,
            descriptionFa = "سناریوی کامل، زیرنویس SRT، دعوت به اقدام و خروجی عمودی ۹:۱۶",
        ),
        TelegramVideoPackage(
            packageId = "AD_60S",
            titleFa = "ویدیوی فروش ۶۰ ثانیه‌ای ۵ مرحله‌ای",
            durationSec = 60,
            priceToman = 590_000L,
            descriptionFa = "قیف فروش کامل ۵ صحنه‌ای + کپشن و هشتگ + خروجی تبلیغاتی",
        ),
    )

    fun validateWebhookSecret(providedHeader: String?) {
        val expected = config.webhookSecretToken
        if (expected.isNullOrBlank()) {
            throw AuthenticationException("Telegram webhook secret is not configured on backend.")
        }
        if (providedHeader.isNullOrBlank()) {
            throw AuthenticationException("Missing X-Telegram-Bot-Api-Secret-Token header.")
        }
        val match = MessageDigest.isEqual(
            expected.toByteArray(StandardCharsets.UTF_8),
            providedHeader.toByteArray(StandardCharsets.UTF_8),
        )
        if (!match) {
            throw AuthenticationException("Invalid Telegram webhook secret token.")
        }
    }

    fun resolveRole(telegramUserId: Long?): TelegramUserRole {
        if (telegramUserId == null) return TelegramUserRole.UNAUTHORIZED
        return when {
            telegramUserId in config.ownerTelegramUserIds -> TelegramUserRole.OWNER
            telegramUserId in config.authorizedTelegramUserIds -> TelegramUserRole.AUTHORIZED_USER
            else -> TelegramUserRole.UNAUTHORIZED
        }
    }

    fun registerWebhook(request: RegisterTelegramWebhookRequest): Result<Unit> {
        val secret = config.webhookSecretToken
        if (secret.isNullOrBlank()) {
            return Result.failure(IllegalStateException("AFRINA_TELEGRAM_WEBHOOK_SECRET is not configured."))
        }
        if (!request.webhookUrl.startsWith("https://", ignoreCase = true)) {
            return Result.failure(ValidationException("Webhook URL must use HTTPS."))
        }
        val res = transport.registerWebhook(
            webhookUrl = request.webhookUrl.trim(),
            secretToken = secret,
            dropPendingUpdates = request.dropPendingUpdates,
        )
        lastWebhookOk.set(res.isSuccess)
        if (res.isFailure) {
            lastErrorRedacted.set(safeErrorText(res.exceptionOrNull()))
        }
        return res
    }

    fun statusSnapshot(): TelegramStatusResponse = TelegramStatusResponse(
        botTokenConfigured = transport.isConfigured(),
        webhookSecretConfigured = !config.webhookSecretToken.isNullOrBlank(),
        ownerIdsCount = config.ownerTelegramUserIds.size,
        authorizedIdsCount = config.authorizedTelegramUserIds.size,
        processedUpdatesTracked = processedUpdates.size,
        activeConversations = chatHistoryByChatId.size,
        usesPaidMiddleware = false,
        lastWebhookRegistrationOk = lastWebhookOk.get(),
        lastErrorRedacted = lastErrorRedacted.get(),
    )

    fun listCustomerOrders(): List<TelegramVideoOrder> =
        ordersById.values.sortedByDescending { it.createdAtEpochMs }

    fun approveCustomerOrder(
        orderId: String,
        approverUserId: Long = config.ownerTelegramUserIds.firstOrNull() ?: 0L,
    ): TelegramVideoOrder {
        val existing = ordersById[orderId.trim()]
            ?: throw ValidationException("Order '$orderId' not found.")
        val now = System.currentTimeMillis()
        val generating = existing.copy(
            status = TelegramOrderStatus.APPROVED_GENERATING,
            statusNote = "Order approved by owner ($approverUserId); generating deliverable...",
            updatedAtEpochMs = now,
        )
        ordersById[existing.orderId] = generating
        safeSendMessage(
            existing.customerChatId,
            "سفارش ${existing.orderId} توسط مدیریت تایید شد و در حال آماده‌سازی است...",
        )

        val ownerCaller = buildCallerIdentity(approverUserId, TelegramUserRole.OWNER)
        // Prefer cloud video generation when configured; cleanly fall back to Creative Studio brief/storyboard package
        // when cloud video backend is offline, and fail honestly only if all upstream providers fail.
        val videoAttempt = runCatching {
            val orderVideoApprovalId = jobAndAiService.createOwnerOrderVideoApproval(ownerCaller)
            jobAndAiService.submitVideoJob(
                caller = ownerCaller,
                req = CreateVideoGenerationRequest(
                    prompt = "Promotional video (${existing.packageId}, ${defaultDurationFor(existing.packageId)}s): ${existing.brief}",
                    durationSeconds = defaultDurationFor(existing.packageId).coerceIn(4, 15),
                    explicitBudgetApprovalId = orderVideoApprovalId,
                    idempotencyKey = "tgord-${existing.orderId}",
                ),
            )
        }
        val finalJobResult = videoAttempt.recoverCatching {
            jobAndAiService.submitContentJob(
                caller = ownerCaller,
                req = CreateContentAiRequest(
                    topic = "پکیج ${existing.packageId}: ${existing.brief}",
                    platform = "INSTAGRAM",
                    language = "fa",
                    tone = "persuasive_sales",
                ),
            )
        }

        return finalJobResult.fold(
            onSuccess = { job ->
                val artifactRef = job.signedDownloadUrl ?: job.outputDownloadPath
                val delivered = if (job.status == JobStatus.COMPLETED && !artifactRef.isNullOrBlank()) {
                    val caption = "تحویل سفارش ${existing.orderId} (${existing.packageId}) — استودیو آفرینا"
                    val sendRes = if (job.capability.name.contains("VIDEO")) {
                        transport.sendVideo(existing.customerChatId, artifactRef, caption)
                    } else {
                        transport.sendDocument(existing.customerChatId, artifactRef, caption)
                    }
                    if (sendRes.isSuccess) {
                        generating.copy(
                            status = TelegramOrderStatus.DELIVERED,
                            generatedJobId = job.jobId,
                            deliveredArtifactRef = artifactRef,
                            statusNote = "Delivered via ${job.capability.name}",
                            updatedAtEpochMs = System.currentTimeMillis(),
                        )
                    } else {
                        val err = safeErrorText(sendRes.exceptionOrNull())
                        generating.copy(
                            status = TelegramOrderStatus.FAILED,
                            generatedJobId = job.jobId,
                            statusNote = "Delivery transport error: $err",
                            updatedAtEpochMs = System.currentTimeMillis(),
                        )
                    }
                } else {
                    generating.copy(
                        status = TelegramOrderStatus.FAILED,
                        generatedJobId = job.jobId,
                        statusNote = job.errorMessage ?: "Job ended with ${job.status}",
                        updatedAtEpochMs = System.currentTimeMillis(),
                    )
                }
                ordersById[existing.orderId] = delivered
                if (delivered.status == TelegramOrderStatus.FAILED) {
                    safeSendMessage(
                        existing.customerChatId,
                        "تولید سفارش ${existing.orderId} با خطا مواجه شد: ${delivered.statusNote}",
                    )
                }
                delivered
            },
            onFailure = { err ->
                val safe = safeErrorText(err)
                val failed = generating.copy(
                    status = TelegramOrderStatus.FAILED,
                    statusNote = "Upstream generation unavailable: $safe",
                    updatedAtEpochMs = System.currentTimeMillis(),
                )
                ordersById[existing.orderId] = failed
                safeSendMessage(
                    existing.customerChatId,
                    "در حال حاضر سرویس تولید خودکار ابری روی سرور در دسترس نیست ($safe). پشتیبانی انسانی سفارش ${existing.orderId} را پیگیری می‌کند.",
                )
                failed
            },
        )
    }

    fun handleWebhookUpdate(
        secretHeader: String?,
        update: TelegramUpdate,
    ): TelegramWebhookAck {
        validateWebhookSecret(secretHeader)

        if (!processedUpdates.add(update.updateId)) {
            return TelegramWebhookAck(
                accepted = true,
                updateId = update.updateId,
                disposition = "DUPLICATE_IGNORED",
                note = "Update ${update.updateId} already processed.",
            )
        }

        val message = update.message ?: update.editedMessage
            ?: return TelegramWebhookAck(
                accepted = true,
                updateId = update.updateId,
                disposition = "IGNORED_NO_MESSAGE",
            )

        val userId = message.from?.id
        val chatId = message.chat.id
        val text = (message.text ?: message.caption).orEmpty().trim()
        val role = resolveRole(userId)

        if (text.isBlank()) {
            return TelegramWebhookAck(
                accepted = true,
                updateId = update.updateId,
                disposition = "IGNORED_EMPTY_TEXT",
            )
        }

        val parts = text.split(Regex("\\s+"), limit = 2)
        val command = parts[0].substringBefore("@").lowercase()
        val arg = parts.getOrNull(1).orEmpty().trim()

        if (command in OWNER_ONLY_COMMANDS && role != TelegramUserRole.OWNER) {
            rateLimiter.checkEndpoint("tg:${userId ?: chatId}", customLimit = config.perUserRateLimitPerMin)
            safeSendMessage(chatId, "Owner permission required for command $command.")
            return TelegramWebhookAck(
                accepted = false,
                updateId = update.updateId,
                disposition = "OWNER_COMMAND_DENIED",
            )
        }

        val isPublicStorefrontCommand = config.customerStorefrontEnabled &&
            userId != null &&
            (command in STOREFRONT_COMMANDS || (role == TelegramUserRole.UNAUTHORIZED && (command == "/start" || command == "/help")))

        if (role == TelegramUserRole.UNAUTHORIZED && !isPublicStorefrontCommand) {
            safeSendMessage(chatId, "Access denied. This Telegram account is not authorized to use AFRINA.")
            return TelegramWebhookAck(
                accepted = false,
                updateId = update.updateId,
                disposition = "UNAUTHORIZED_REJECTED",
                note = "User is not in owner or authorized allowlists.",
            )
        }

        rateLimiter.checkEndpoint("tg:${userId ?: chatId}", customLimit = config.perUserRateLimitPerMin)

        if (isPublicStorefrontCommand && role == TelegramUserRole.UNAUTHORIZED) {
            return handleStorefrontCommand(update.updateId, chatId, userId!!, message.from?.firstName.orEmpty(), command, arg)
        }

        if (command in STOREFRONT_COMMANDS) {
            return handleStorefrontCommand(update.updateId, chatId, userId!!, message.from?.firstName.orEmpty(), command, arg)
        }

        val caller = buildCallerIdentity(userId!!, role)

        return when (command) {
            "/start", "/help" -> {
                val help = buildString {
                    appendLine("AFRINA Assistant Gateway (Free-First, Owner-Controlled)")
                    appendLine("Commands:")
                    appendLine("/ask <message> — Ask central AFRINA Assistant (or send plain text)")
                    appendLine("/image <prompt> — Submit async image generation job")
                    appendLine("/video <brief> — Submit async video generation job")
                    appendLine("/brief <topic> — Submit Creative Studio content brief")
                    appendLine("/job <jobId> — Check async job status")
                    appendLine("/status — View gateway status")
                    appendLine("Storefront: /packages, /order_video, /pay, /my_orders")
                    if (role == TelegramUserRole.OWNER) {
                        appendLine("Owner commands: /owner_status, /owner_policy, /orders, /approve_order <orderId>")
                    }
                }
                safeSendMessage(chatId, help)
                TelegramWebhookAck(accepted = true, updateId = update.updateId, disposition = "HELP_SENT")
            }

            "/status" -> {
                val snap = statusSnapshot()
                safeSendMessage(
                    chatId,
                    "AFRINA status: botReady=${snap.botTokenConfigured}, updatesTracked=${snap.processedUpdatesTracked}, paidMiddleware=false"
                )
                TelegramWebhookAck(accepted = true, updateId = update.updateId, disposition = "STATUS_SENT")
            }

            "/owner_status" -> {
                val jobs = jobAndAiService.listJobs(caller)
                safeSendMessage(
                    chatId,
                    "Owner Status: activeRole=OWNER, totalJobs=${jobs.size}, running=${jobs.count { !it.status.isTerminal }}, failed=${jobs.count { it.status == JobStatus.FAILED }}, orders=${ordersById.size}"
                )
                TelegramWebhookAck(accepted = true, updateId = update.updateId, disposition = "OWNER_STATUS_SENT")
            }

            "/owner_policy" -> {
                safeSendMessage(
                    chatId,
                    "Owner Policy: Free-First enabled, paid auto-spend=$0.00, paid fallback=DISABLED by default, Telegram middleware=NONE."
                )
                TelegramWebhookAck(accepted = true, updateId = update.updateId, disposition = "OWNER_POLICY_SENT")
            }

            "/orders" -> {
                val list = listCustomerOrders()
                val textBody = if (list.isEmpty()) {
                    "هیچ سفارش ویدیوی مشتری ثبت نشده است."
                } else {
                    buildString {
                        appendLine("سفارش‌های فروش ویدیو (${list.size}):")
                        list.take(10).forEach { ord ->
                            appendLine("• ${ord.orderId} | ${ord.packageId} | ${ord.priceToman} T | ${ord.status.name} | ref=${ord.paymentRef ?: "-"}")
                        }
                    }
                }
                safeSendMessage(chatId, textBody)
                TelegramWebhookAck(accepted = true, updateId = update.updateId, disposition = "OWNER_ORDERS_SENT")
            }

            "/approve_order" -> {
                if (arg.isBlank()) {
                    safeSendMessage(chatId, "Usage: /approve_order <orderId>")
                    return TelegramWebhookAck(accepted = true, updateId = update.updateId, disposition = "VALIDATION_MESSAGE")
                }
                return dispatchAsync(update.updateId, chatId, "ORDER_APPROVAL_QUEUED") {
                    runCatching { approveCustomerOrder(arg, userId) }.fold(
                        onSuccess = { ord ->
                            safeSendMessage(
                                chatId,
                                "سفارش ${ord.orderId} پردازش شد. وضعیت نهایی: ${ord.status.name} (${ord.statusNote.orEmpty()})",
                            )
                        },
                        onFailure = { err ->
                            safeSendMessage(chatId, "خطا در تایید سفارش: ${safeErrorText(err)}")
                        },
                    )
                }
            }

            "/job" -> {
                if (arg.isBlank()) {
                    safeSendMessage(chatId, "Usage: /job <jobId>")
                    return TelegramWebhookAck(accepted = true, updateId = update.updateId, disposition = "VALIDATION_MESSAGE")
                }
                val resp = runCatching { jobAndAiService.getJob(caller, arg) }
                resp.fold(
                    onSuccess = { job ->
                        safeSendMessage(chatId, formatJobNotification(job))
                        maybeDeliverMedia(chatId, job)
                    },
                    onFailure = { err ->
                        safeSendMessage(chatId, "Job lookup failed: ${safeErrorText(err)}")
                    },
                )
                TelegramWebhookAck(accepted = true, updateId = update.updateId, disposition = "JOB_STATUS_SENT", jobId = arg)
            }

            "/image" -> {
                if (arg.isBlank()) {
                    safeSendMessage(chatId, "Usage: /image <prompt>")
                    return TelegramWebhookAck(accepted = true, updateId = update.updateId, disposition = "VALIDATION_MESSAGE")
                }
                dispatchAsync(update.updateId, chatId, "IMAGE_JOB_QUEUED") {
                    safeSendMessage(chatId, "Image request received. Processing asynchronously...")
                    runJobAndNotify(chatId) {
                        jobAndAiService.submitImageJob(
                            caller = caller,
                            req = CreateImageGenerationRequest(
                                prompt = arg,
                                idempotencyKey = "tg-${update.updateId}",
                            ),
                        )
                    }
                }
            }

            "/video" -> {
                if (arg.isBlank()) {
                    safeSendMessage(chatId, "Usage: /video <brief>")
                    return TelegramWebhookAck(accepted = true, updateId = update.updateId, disposition = "VALIDATION_MESSAGE")
                }
                dispatchAsync(update.updateId, chatId, "VIDEO_JOB_QUEUED") {
                    safeSendMessage(chatId, "Video brief received. Processing asynchronously...")
                    runJobAndNotify(chatId) {
                        jobAndAiService.submitVideoJob(
                            caller = caller,
                            req = CreateVideoGenerationRequest(
                                prompt = arg,
                                idempotencyKey = "tg-${update.updateId}",
                            ),
                        )
                    }
                }
            }

            "/brief" -> {
                if (arg.isBlank()) {
                    safeSendMessage(chatId, "Usage: /brief <creative studio brief>")
                    return TelegramWebhookAck(accepted = true, updateId = update.updateId, disposition = "VALIDATION_MESSAGE")
                }
                dispatchAsync(update.updateId, chatId, "BRIEF_JOB_QUEUED") {
                    safeSendMessage(chatId, "Creative Studio brief queued. Processing asynchronously...")
                    runJobAndNotify(chatId) {
                        jobAndAiService.submitContentJob(
                            caller = caller,
                            req = CreateContentAiRequest(
                                topic = arg,
                                platform = "TELEGRAM",
                                language = "fa",
                            ),
                        )
                    }
                }
            }

            "/ask" -> {
                if (arg.isBlank()) {
                    safeSendMessage(chatId, "Usage: /ask <question>")
                    return TelegramWebhookAck(accepted = true, updateId = update.updateId, disposition = "VALIDATION_MESSAGE")
                }
                enqueueAssistantPrompt(update.updateId, chatId, caller, arg)
            }

            else -> {
                if (command.startsWith("/")) {
                    safeSendMessage(chatId, "Unknown command $command. Send /help for available commands.")
                    TelegramWebhookAck(accepted = true, updateId = update.updateId, disposition = "UNKNOWN_COMMAND")
                } else {
                    enqueueAssistantPrompt(update.updateId, chatId, caller, text)
                }
            }
        }
    }

    private fun handleStorefrontCommand(
        updateId: Long,
        chatId: Long,
        userId: Long,
        firstName: String,
        command: String,
        arg: String,
    ): TelegramWebhookAck {
        return when (command) {
            "/start", "/help", "/shop", "/packages" -> {
                val catalogText = buildString {
                    appendLine("فروشگاه ویدیوی تبلیغاتی آفرینا")
                    defaultPackages.forEach { pkg ->
                        appendLine("• ${pkg.packageId} — ${pkg.titleFa} (${pkg.priceToman} تومان)")
                        appendLine("  ${pkg.descriptionFa}")
                    }
                    appendLine()
                    appendLine("برای ثبت سفارش بفرستید:")
                    appendLine("/order_video REEL_30S موضوع و متن تبلیغ شما")
                    appendLine("یا برای ریلز سریع:")
                    appendLine("/order_reel موضوع ویدیوی تبلیغاتی شما")
                }
                safeSendMessage(chatId, catalogText)
                TelegramWebhookAck(accepted = true, updateId = updateId, disposition = "STOREFRONT_PACKAGES_SENT")
            }

            "/order_video", "/order_reel" -> {
                if (arg.isBlank()) {
                    safeSendMessage(chatId, "فرمت صحیح: /order_video REEL_30S معرفی فروشگاه و تخفیف ویژه")
                    return TelegramWebhookAck(accepted = true, updateId = updateId, disposition = "VALIDATION_MESSAGE")
                }
                val (pkg, brief) = if (command == "/order_reel") {
                    defaultPackages.first { it.packageId == "REEL_15S" } to arg
                } else {
                    val split = arg.split(Regex("\\s+"), limit = 2)
                    val matched = defaultPackages.firstOrNull { it.packageId.equals(split[0], ignoreCase = true) }
                    if (matched != null) {
                        matched to split.getOrNull(1).orEmpty().trim()
                    } else {
                        defaultPackages.first { it.packageId == "REEL_30S" } to arg
                    }
                }
                if (brief.isBlank()) {
                    safeSendMessage(chatId, "لطفاً موضوع یا متن تبلیغ خود را پس از شناسه پکیج بنویسید.")
                    return TelegramWebhookAck(accepted = true, updateId = updateId, disposition = "VALIDATION_MESSAGE")
                }
                val now = System.currentTimeMillis()
                val orderId = "tgord-${UUID.randomUUID().toString().take(8)}"
                val order = TelegramVideoOrder(
                    orderId = orderId,
                    customerTelegramUserId = userId,
                    customerChatId = chatId,
                    customerName = firstName.ifBlank { "Customer-$userId" },
                    packageId = pkg.packageId,
                    brief = brief,
                    priceToman = pkg.priceToman,
                    status = TelegramOrderStatus.AWAITING_PAYMENT,
                    createdAtEpochMs = now,
                    updatedAtEpochMs = now,
                )
                ordersById[orderId] = order
                safeSendMessage(
                    chatId,
                    buildString {
                        appendLine("سفارش شما ثبت شد:")
                        appendLine("شناسه سفارش: $orderId")
                        appendLine("پکیج: ${pkg.titleFa}")
                        appendLine("مبلغ قابل پرداخت: ${pkg.priceToman} تومان")
                        appendLine("پس از واریز، کد پیگیری را با دستور زیر ارسال کنید:")
                        append("/pay $orderId <کد_پیگیری>")
                    },
                )
                TelegramWebhookAck(accepted = true, updateId = updateId, disposition = "ORDER_CREATED", jobId = orderId)
            }

            "/pay" -> {
                val split = arg.split(Regex("\\s+"), limit = 2)
                val orderId = split.getOrNull(0).orEmpty().trim()
                val paymentRef = split.getOrNull(1).orEmpty().trim()
                if (orderId.isBlank() || paymentRef.isBlank()) {
                    safeSendMessage(chatId, "فرمت صحیح: /pay <orderId> <شماره_پیگیری_پرداخت>")
                    return TelegramWebhookAck(accepted = true, updateId = updateId, disposition = "VALIDATION_MESSAGE")
                }
                val existing = ordersById[orderId]
                if (existing == null || existing.customerTelegramUserId != userId) {
                    safeSendMessage(chatId, "سفارش '$orderId' برای حساب شما یافت نشد.")
                    return TelegramWebhookAck(accepted = false, updateId = updateId, disposition = "ORDER_NOT_FOUND")
                }
                val updated = existing.copy(
                    status = TelegramOrderStatus.PAYMENT_SUBMITTED_AWAITING_OWNER,
                    paymentRef = paymentRef,
                    statusNote = "Customer submitted payment ref; awaiting owner verification.",
                    updatedAtEpochMs = System.currentTimeMillis(),
                )
                ordersById[orderId] = updated
                safeSendMessage(
                    chatId,
                    "رسید پرداخت ($paymentRef) برای سفارش $orderId ثبت شد و برای تایید مدیر ارسال گردید. وضعیت: ${updated.status.name}",
                )
                config.ownerTelegramUserIds.forEach { ownerId ->
                    safeSendMessage(
                        ownerId,
                        "سفارش جدید آماده تایید: $orderId (${updated.packageId} • ${updated.priceToman} T) | رسید: $paymentRef | برای تولید و تحویل بزنید: /approve_order $orderId",
                    )
                }
                TelegramWebhookAck(accepted = true, updateId = updateId, disposition = "PAYMENT_SUBMITTED", jobId = orderId)
            }

            "/order_status" -> {
                val order = ordersById[arg.trim()]
                if (order == null || (order.customerTelegramUserId != userId && userId !in config.ownerTelegramUserIds)) {
                    safeSendMessage(chatId, "سفارش یافت نشد.")
                    return TelegramWebhookAck(accepted = true, updateId = updateId, disposition = "ORDER_NOT_FOUND")
                }
                safeSendMessage(
                    chatId,
                    "وضعیت سفارش ${order.orderId}: ${order.status.name} | پکیج: ${order.packageId} | ${order.statusNote.orEmpty()}",
                )
                TelegramWebhookAck(accepted = true, updateId = updateId, disposition = "ORDER_STATUS_SENT", jobId = order.orderId)
            }

            "/my_orders" -> {
                val mine = ordersById.values.filter { it.customerTelegramUserId == userId }
                val msg = if (mine.isEmpty()) {
                    "شما هنوز سفارشی ثبت نکرده‌اید. برای مشاهده پکیج‌ها /packages را بفرستید."
                } else {
                    mine.joinToString("\n") { "• ${it.orderId} (${it.packageId}): ${it.status.name}" }
                }
                safeSendMessage(chatId, msg)
                TelegramWebhookAck(accepted = true, updateId = updateId, disposition = "MY_ORDERS_SENT")
            }

            else -> TelegramWebhookAck(accepted = true, updateId = updateId, disposition = "IGNORED")
        }
    }

    private fun defaultDurationFor(packageId: String): Int =
        defaultPackages.firstOrNull { it.packageId == packageId }?.durationSec ?: 15

    private fun enqueueAssistantPrompt(
        updateId: Long,
        chatId: Long,
        caller: CallerIdentity,
        userPrompt: String,
    ): TelegramWebhookAck {
        val contextPrompt = appendAndBuildContext(chatId, "User: $userPrompt")
        return dispatchAsync(updateId, chatId, "ASSISTANT_QUEUED") {
            val result = runCatching {
                jobAndAiService.submitTextReasoning(
                    caller = caller,
                    req = CreateTextReasoningRequest(
                        prompt = contextPrompt,
                        dataClassification = DataClassification.PUBLIC_OR_SYNTHETIC,
                        requestedContentRating = ContentRating.RATING_ALL,
                    ),
                )
            }
            result.fold(
                onSuccess = { job ->
                    if (job.status == JobStatus.COMPLETED) {
                        val reply = job.stageMessage.ifBlank { "Completed (job ${job.jobId})." }
                        appendAndBuildContext(chatId, "Assistant: ${reply.take(280)}")
                        safeSendMessage(chatId, reply)
                    } else if (job.status == JobStatus.FAILED) {
                        safeSendMessage(chatId, "Assistant request failed (job ${job.jobId}): ${job.stageMessage}")
                    } else {
                        safeSendMessage(chatId, formatJobNotification(job))
                    }
                },
                onFailure = { err ->
                    safeSendMessage(chatId, "Unable to process request: ${safeErrorText(err)}")
                },
            )
        }
    }

    private fun runJobAndNotify(chatId: Long, block: () -> GenerationJobResponse) {
        val result = runCatching(block)
        result.fold(
            onSuccess = { job ->
                safeSendMessage(chatId, formatJobNotification(job))
                maybeDeliverMedia(chatId, job)
            },
            onFailure = { err ->
                safeSendMessage(chatId, "Job failed: ${safeErrorText(err)}")
            },
        )
    }

    private fun maybeDeliverMedia(chatId: Long, job: GenerationJobResponse) {
        if (job.status != JobStatus.COMPLETED) return
        val mediaRef = job.signedDownloadUrl ?: job.outputDownloadPath ?: return
        val caption = "AFRINA job ${job.jobId} completed."
        val delivery = when {
            job.capability.name.contains("IMAGE") -> transport.sendPhoto(chatId, mediaRef, caption)
            job.capability.name.contains("VIDEO") -> transport.sendVideo(chatId, mediaRef, caption)
            else -> transport.sendDocument(chatId, mediaRef, caption)
        }
        if (delivery.isFailure) {
            val safe = safeErrorText(delivery.exceptionOrNull())
            lastErrorRedacted.set(safe)
            safeSendMessage(chatId, "Output ready at job ${job.jobId}, but media delivery failed: $safe")
        }
    }

    private fun dispatchAsync(
        updateId: Long,
        chatId: Long,
        disposition: String,
        work: () -> Unit,
    ): TelegramWebhookAck {
        if (runAsyncInlineForTest) {
            work()
        } else {
            asyncScope.launch {
                runCatching { work() }.onFailure { err ->
                    lastErrorRedacted.set(safeErrorText(err))
                    safeSendMessage(chatId, "Background processing error: ${safeErrorText(err)}")
                }
            }
        }
        return TelegramWebhookAck(
            accepted = true,
            updateId = updateId,
            disposition = disposition,
        )
    }

    private fun appendAndBuildContext(chatId: Long, line: String): String {
        val queue = chatHistoryByChatId.computeIfAbsent(chatId) { ArrayDeque() }
        synchronized(queue) {
            queue.addLast(line.take(400))
            while (queue.size > 6) queue.removeFirst()
            return queue.joinToString("\n")
        }
    }

    private fun safeSendMessage(chatId: Long, text: String) {
        val res = transport.sendMessage(chatId, text)
        if (res.isFailure) {
            lastErrorRedacted.set(safeErrorText(res.exceptionOrNull()))
        }
    }

    private fun buildCallerIdentity(telegramUserId: Long, role: TelegramUserRole): CallerIdentity {
        val isOwner = role == TelegramUserRole.OWNER
        return CallerIdentity(
            userId = "tg-$telegramUserId",
            tenantId = if (isOwner) "founder-primary" else "tg-user-$telegramUserId",
            appId = "telegram-gateway",
            role = if (isOwner) Role.OWNER else Role.USER,
            editionTier = if (isOwner) EditionTier.FOUNDER_MASTER else EditionTier.BASIC,
            founderVerified = isOwner,
            authMethod = "TELEGRAM_WEBHOOK",
        )
    }

    private fun formatJobNotification(job: GenerationJobResponse): String = buildString {
        append("Job ${job.jobId} [${job.capability.name}] — Status: ${job.status.name} (${job.progressPercent}%)")
        if (job.stageMessage.isNotBlank()) {
            append(" | ${safeErrorText(IllegalStateException(job.stageMessage))}")
        }
    }

    private fun safeErrorText(err: Throwable?): String {
        val msg = err?.message ?: "unexpected error"
        val token = config.botToken
        var cleaned = if (!token.isNullOrBlank()) msg.replace(token, "[REDACTED_BOT_TOKEN]") else msg
        cleaned = cleaned.replace(Regex("""bot\d+:[A-Za-z0-9_-]{20,}"""), "bot[REDACTED_BOT_TOKEN]")
        return cleaned.take(260)
    }

    companion object {
        private val OWNER_ONLY_COMMANDS = setOf(
            "/owner_status",
            "/owner_pending",
            "/owner_policy",
            "/orders",
            "/approve_order",
        )
        private val STOREFRONT_COMMANDS = setOf(
            "/shop",
            "/packages",
            "/order_video",
            "/order_reel",
            "/pay",
            "/order_status",
            "/my_orders",
        )
    }
}
