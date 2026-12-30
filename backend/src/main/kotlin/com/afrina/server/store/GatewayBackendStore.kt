package com.afrina.server.store

import com.afrina.server.config.ServerConfig
import com.afrina.server.errors.AuthenticationException
import com.afrina.server.errors.AuthorizationException
import com.afrina.server.errors.ValidationException
import com.afrina.server.models.ApplicationCredentialIssued
import com.afrina.server.models.ApplicationStatus
import com.afrina.server.models.ApplicationSummary
import com.afrina.server.models.AuthTokenResponse
import com.afrina.server.models.BootstrapOwnerRequest
import com.afrina.server.models.BootstrapOwnerResponse
import com.afrina.server.models.CapabilityStatusSummary
import com.afrina.server.models.CapabilityType
import com.afrina.server.models.ContentRating
import com.afrina.server.models.EditionTier
import com.afrina.server.models.HealthStatusResponse
import com.afrina.server.models.LoginRequest
import com.afrina.server.models.LogoutResponse
import com.afrina.server.models.RefreshTokenRequest
import com.afrina.server.models.Role
import com.afrina.server.models.UserSummary
import com.afrina.server.security.PasswordHasher
import com.afrina.server.security.SecretRedactor
import com.afrina.server.security.TokenCrypto
import com.afrina.server.uaps.ClientDelegatedGrant
import com.afrina.server.uaps.ConnectSocialAccountRequest
import com.afrina.server.uaps.CreateClientGrantRequest
import com.afrina.server.uaps.CreateSocialContentRequest
import com.afrina.server.uaps.PublishSocialContentRequest
import com.afrina.server.uaps.PublishingMode
import com.afrina.server.uaps.SocialAccountSummary
import com.afrina.server.uaps.SocialAnalyticsSummary
import com.afrina.server.uaps.SocialContentSummary
import com.afrina.server.uaps.SocialPlatform
import com.afrina.server.uaps.SocialPublishState
import com.afrina.server.uaps.SocialWorkflowStage
import com.afrina.server.uaps.UapsAuthorityRole
import com.afrina.server.uaps.UapsAuthorizeDecision
import com.afrina.server.uaps.UapsAuthorizeRequest
import com.afrina.server.uaps.UniversalAuditEntry
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

@Serializable
enum class ExecutionLevel {
    LEVEL_1_READ_ANALYZE,
    LEVEL_2_CONTROLLED_ENGINEERING,
    LEVEL_3_FOUNDER_APPROVAL,
}

@Serializable
data class AccessTokenClaims(
    val sub: String,
    val email: String,
    val role: Role,
    val founderVerified: Boolean,
    val appId: String,
    val jti: String,
    val iatEpochSec: Long,
    val expEpochSec: Long,
    val scopes: List<String>,
    val tenantId: String = sub,
)

@Serializable
data class GatewayEvaluationRequest(
    val actionName: String,
    val targetResource: String,
    val level: ExecutionLevel,
    val requiredScope: String,
    val approvalId: String? = null,
    val payloadSummary: String = "",
)

@Serializable
data class GatewayEvaluationResponse(
    val decision: String, // ALLOWED, AWAITING_FOUNDER_APPROVAL, DENIED
    val level: ExecutionLevel,
    val reason: String,
    val approvalId: String? = null,
    val verifiedActorUserId: String? = null,
    val verifiedRole: Role? = null,
)

@Serializable
data class PendingGatewayApproval(
    val approvalId: String,
    val requestedByUserId: String,
    val actionName: String,
    val targetResource: String,
    val requiredScope: String,
    val status: String, // PENDING, APPROVED, REJECTED, CONSUMED
    val createdAtEpochMs: Long,
    val resolvedAtEpochMs: Long? = null,
    val resolvedByUserId: String? = null,
)

@Serializable
data class GatewayAuditRecord(
    val auditId: String,
    val actorUserId: String,
    val actorRole: String,
    val action: String,
    val target: String,
    val outcome: String,
    val timestampEpochMs: Long,
)

@Serializable
data class BackendCapabilityMatrix(
    val founderBootstrapped: Boolean,
    val persistentSigningSecretConfigured: Boolean,
    val geminiKeyConfigured: Boolean,
    val githubTokenConfigured: Boolean,
    val videoProviderConfigured: Boolean,
    val storageBackend: String,
    val activeSessionsCount: Int,
    val revokedTokensCount: Int,
)

internal data class StoredUser(
    val userId: String,
    val email: String,
    val displayName: String,
    val role: Role,
    val editionTier: EditionTier = if (role == Role.OWNER) EditionTier.FOUNDER_MASTER else EditionTier.BASIC,
    val tenantId: String = userId,
    val saltHex: String,
    val passwordHashHex: String,
    val status: String,
    val createdAtEpochMs: Long,
)

internal data class StoredRefreshSession(
    val tokenHash: String,
    val userId: String,
    val appId: String,
    val expiresAtEpochMs: Long,
    var revoked: Boolean = false,
)

/**
 * Thread-safe Founder Authentication, 3-Level Policy Enforcement,
 * Token Expiration/Revocation, and Audit Log store backed by SQLite for genuine persistence.
 */
class GatewayBackendStore(
    private val config: ServerConfig,
    private val clockEpochMs: () -> Long = { System.currentTimeMillis() },
    clearExistingData: Boolean = false,
) : AutoCloseable {
    private val json = Json { ignoreUnknownKeys = true }
    private val sqlite = GatewaySqliteDatabase(config)

    private val usersByEmail = ConcurrentHashMap<String, StoredUser>()
    private val usersById = ConcurrentHashMap<String, StoredUser>()
    private val appsById = ConcurrentHashMap<String, ApplicationSummary>()
    private val refreshSessions = ConcurrentHashMap<String, StoredRefreshSession>()
    private val revokedAccessTokenIds = ConcurrentHashMap<String, Long>()
    private val pendingApprovals = ConcurrentHashMap<String, PendingGatewayApproval>()
    private val auditRecords = java.util.Collections.synchronizedList(mutableListOf<GatewayAuditRecord>())
    private val clientGrants = ConcurrentHashMap<String, ClientDelegatedGrant>()
    private val universalAuditEntries = java.util.Collections.synchronizedList(mutableListOf<UniversalAuditEntry>())
    private val socialAccounts = ConcurrentHashMap<String, SocialAccountSummary>()
    private val socialContentItems = ConcurrentHashMap<String, SocialContentSummary>()

    @Volatile
    private var ownerUserId: String? = null

    init {
        sqlite.initializeSchema(clearExistingData)
        loadStateFromDatabase()
    }

    private fun loadStateFromDatabase() {
        sqlite.withConnection { conn ->
            ownerUserId = sqlite.getMetadata(conn, "owner_user_id")

            val users = sqlite.loadAllUsers(conn)
            for (u in users) {
                usersByEmail[u.email] = u
                usersById[u.userId] = u
                if (ownerUserId == null && u.role == Role.OWNER) {
                    ownerUserId = u.userId
                }
            }

            val apps = sqlite.loadAllApplications(conn)
            for (a in apps) {
                appsById[a.appId] = a
            }

            val sessions = sqlite.loadAllRefreshSessions(conn)
            for (s in sessions) {
                refreshSessions[s.tokenHash] = s
            }

            val revoked = sqlite.loadAllRevokedTokens(conn)
            revokedAccessTokenIds.putAll(revoked)

            val approvals = sqlite.loadAllPendingApprovals(conn)
            for (p in approvals) {
                pendingApprovals[p.approvalId] = p
            }

            val audits = sqlite.loadGatewayAuditRecords(conn)
            auditRecords.addAll(audits)

            val grants = sqlite.loadAllClientGrants(conn)
            for (g in grants) {
                clientGrants[g.grantId] = g
            }

            val univAudits = sqlite.loadUniversalAuditEntries(conn)
            universalAuditEntries.addAll(univAudits)

            val socAccs = sqlite.loadAllSocialAccounts(conn)
            for (sa in socAccs) {
                socialAccounts[sa.accountId] = sa
            }

            val socContent = sqlite.loadAllSocialContent(conn)
            for (sc in socContent) {
                socialContentItems[sc.itemId] = sc
            }
        }
    }

    override fun close() {
        // Safe close callback
    }

    fun bootstrapOwner(req: BootstrapOwnerRequest): BootstrapOwnerResponse {
        if (ownerUserId != null) {
            throw AuthorizationException("Founder account is already bootstrapped.")
        }
        val expectedSecret = config.ownerBootstrapSecret?.takeIf { it.isNotBlank() }
            ?: throw AuthorizationException(
                "Owner bootstrap is disabled until AFRINA_OWNER_BOOTSTRAP_SECRET is configured.",
            )
        val providedBytes = req.bootstrapSecret.orEmpty().toByteArray(Charsets.UTF_8)
        val expectedBytes = expectedSecret.toByteArray(Charsets.UTF_8)
        if (!java.security.MessageDigest.isEqual(providedBytes, expectedBytes)) {
            throw AuthorizationException("Invalid founder bootstrap secret.")
        }
        validateEmailAndPassword(req.email, req.password)
        if (req.displayName.isBlank()) {
            throw ValidationException("Display name must not be blank.")
        }

        val now = clockEpochMs()
        val userId = "usr-founder-${UUID.randomUUID().toString().take(8)}"
        val salt = PasswordHasher.generateSaltHex()
        val hash = PasswordHasher.hashPassword(req.password, salt)
        val user = StoredUser(
            userId = userId,
            email = req.email.trim().lowercase(),
            displayName = req.displayName.trim(),
            role = Role.OWNER,
            editionTier = EditionTier.FOUNDER_MASTER,
            tenantId = "tenant-founder-master",
            saltHex = salt,
            passwordHashHex = hash,
            status = "ACTIVE",
            createdAtEpochMs = now,
        )

        val appId = "app-founder-core"
        val appSummary = ApplicationSummary(
            appId = appId,
            name = req.defaultAppName.ifBlank { "AFRINA Android Core Client" },
            ownerUserId = userId,
            tenantId = user.tenantId,
            editionTier = EditionTier.FOUNDER_MASTER,
            maxContentRating = ContentRating.RATING_18_PLUS,
            status = ApplicationStatus.ACTIVE,
            allowedCapabilities = CapabilityType.entries.toList(),
            rateLimitPerMinute = config.appRateLimitPerMinute,
            dailyQuota = 100_000,
            monthlyQuota = 2_000_000,
            callerUserId = userId,
            callerRole = Role.OWNER,
            createdAtEpochMs = now,
        )

        val auditRecord = GatewayAuditRecord(
            auditId = "baud-${UUID.randomUUID().toString().take(8)}",
            actorUserId = userId,
            actorRole = Role.OWNER.name,
            action = "FOUNDER_BOOTSTRAPPED",
            target = appId,
            outcome = "OWNER_REGISTERED",
            timestampEpochMs = now,
        )

        sqlite.withTransaction { conn ->
            sqlite.insertUser(conn, user)
            sqlite.setMetadata(conn, "owner_user_id", userId)
            sqlite.insertOrUpdateApp(conn, appSummary)
            sqlite.insertGatewayAudit(conn, auditRecord)
        }

        usersByEmail[user.email] = user
        usersById[user.userId] = user
        ownerUserId = userId
        appsById[appId] = appSummary
        synchronized(auditRecords) { auditRecords.add(0, auditRecord) }

        val secret = TokenCrypto.generateOpaqueToken("afsec_")
        return BootstrapOwnerResponse(
            owner = user.toSummary(),
            application = appSummary,
            appClientId = "cli_${appId}",
            appClientSecret = secret,
        )
    }

    fun registerStandardUser(email: String, displayName: String, password: String): UserSummary =
        registerUserWithTier(email, displayName, password, Role.USER, EditionTier.BASIC)

    fun registerDeveloper(
        email: String,
        displayName: String,
        password: String,
        editionTier: EditionTier = EditionTier.BASIC,
    ): UserSummary {
        if (editionTier == EditionTier.FOUNDER_MASTER) {
            throw AuthorizationException("FOUNDER_MASTER edition is strictly reserved for the Founder.")
        }
        return registerUserWithTier(email, displayName, password, Role.DEVELOPER, editionTier)
    }

    fun registerCustomerTenantUser(
        email: String,
        displayName: String,
        password: String,
        editionTier: EditionTier,
        tenantId: String,
    ): UserSummary {
        if (editionTier == EditionTier.FOUNDER_MASTER) {
            throw AuthorizationException("Customer tenant cannot claim FOUNDER_MASTER.")
        }
        return registerUserWithTier(email, displayName, password, Role.USER, editionTier, tenantId)
    }

    private fun registerUserWithTier(
        email: String,
        displayName: String,
        password: String,
        role: Role,
        editionTier: EditionTier,
        tenantId: String? = null,
    ): UserSummary {
        val normalized = email.trim().lowercase()
        validateEmailAndPassword(normalized, password)
        if (usersByEmail.containsKey(normalized)) {
            throw ValidationException("Email '$normalized' is already registered.")
        }
        val now = clockEpochMs()
        val userId = "usr-${UUID.randomUUID().toString().take(8)}"
        val resolvedTenantId = tenantId?.trim()?.ifBlank { null } ?: "tenant-$userId"
        val salt = PasswordHasher.generateSaltHex()
        val hash = PasswordHasher.hashPassword(password, salt)
        val user = StoredUser(
            userId = userId,
            email = normalized,
            displayName = displayName.trim().ifBlank { "AFRINA User" },
            role = role,
            editionTier = editionTier,
            tenantId = resolvedTenantId,
            saltHex = salt,
            passwordHashHex = hash,
            status = "ACTIVE",
            createdAtEpochMs = now,
        )

        val auditRecord = GatewayAuditRecord(
            auditId = "baud-${UUID.randomUUID().toString().take(8)}",
            actorUserId = userId,
            actorRole = role.name,
            action = "USER_REGISTERED_${editionTier.name}",
            target = normalized,
            outcome = "ACTIVE",
            timestampEpochMs = now,
        )

        sqlite.withTransaction { conn ->
            sqlite.insertUser(conn, user)
            sqlite.insertGatewayAudit(conn, auditRecord)
        }

        usersByEmail[normalized] = user
        usersById[userId] = user
        synchronized(auditRecords) { auditRecords.add(0, auditRecord) }
        return user.toSummary()
    }

    fun login(req: LoginRequest, appId: String? = null): AuthTokenResponse {
        val user = usersByEmail[req.email.trim().lowercase()]
            ?: throw AuthenticationException("Invalid credentials.")
        if (!PasswordHasher.verifyPassword(req.password, user.saltHex, user.passwordHashHex)) {
            appendAudit(user.userId, user.role.name, "LOGIN_FAILED", user.email, "INVALID_PASSWORD")
            throw AuthenticationException("Invalid credentials.")
        }
        val resolvedAppId = when {
            user.role == Role.OWNER -> appId ?: "app-founder-core"
            !appId.isNullOrBlank() && appId != "app-founder-core" -> appId
            else -> appsById.values.firstOrNull { it.ownerUserId == user.userId }?.appId ?: "app-${user.tenantId}"
        }
        return issueTokenPair(user, resolvedAppId)
    }

    fun refresh(req: RefreshTokenRequest): AuthTokenResponse {
        val hash = TokenCrypto.sha256Hex(req.refreshToken)
        val session = refreshSessions[hash]
            ?: throw AuthenticationException("Refresh token unrecognized.")
        if (session.revoked) {
            throw AuthenticationException("Refresh session has been revoked.")
        }
        if (clockEpochMs() >= session.expiresAtEpochMs) {
            session.revoked = true
            sqlite.withConnection { conn -> sqlite.updateRefreshSessionRevoked(conn, hash, true) }
            throw AuthenticationException("Refresh token expired.")
        }
        val user = usersById[session.userId]
            ?: throw AuthenticationException("User not found.")
        session.revoked = true
        sqlite.withConnection { conn -> sqlite.updateRefreshSessionRevoked(conn, hash, true) }
        return issueTokenPair(user, session.appId)
    }

    fun logout(bearerToken: String?, refreshToken: String?): LogoutResponse {
        var revoked = false
        if (!bearerToken.isNullOrBlank()) {
            val claims = runCatching { verifyAccessToken(bearerToken) }.getOrNull()
            if (claims != null) {
                val audit = GatewayAuditRecord(
                    auditId = "baud-${UUID.randomUUID().toString().take(8)}",
                    actorUserId = claims.sub,
                    actorRole = claims.role.name,
                    action = "TOKEN_REVOKED",
                    target = claims.jti,
                    outcome = "LOGGED_OUT",
                    timestampEpochMs = clockEpochMs(),
                )
                sqlite.withTransaction { conn ->
                    sqlite.insertRevokedToken(conn, claims.jti, claims.expEpochSec * 1000L)
                    sqlite.insertGatewayAudit(conn, audit)
                }
                revokedAccessTokenIds[claims.jti] = claims.expEpochSec * 1000L
                revoked = true
                synchronized(auditRecords) { auditRecords.add(0, audit) }
            }
        }
        if (!refreshToken.isNullOrBlank()) {
            val hash = TokenCrypto.sha256Hex(refreshToken)
            sqlite.withConnection { conn ->
                sqlite.updateRefreshSessionRevoked(conn, hash, true)
            }
            refreshSessions[hash]?.let {
                it.revoked = true
                revoked = true
            }
        }
        return LogoutResponse(
            loggedOut = true,
            revokedSession = revoked,
        )
    }

    fun verifyAccessToken(rawBearerOrJwt: String): AccessTokenClaims {
        val token = rawBearerOrJwt.removePrefix("Bearer ").trim()
        val payload = TokenCrypto.verifyAndExtractPayload(token, config.tokenSigningSecret)
            ?: throw AuthenticationException("Invalid token signature or format.")
        val claims = runCatching { json.decodeFromString<AccessTokenClaims>(payload) }.getOrNull()
            ?: throw AuthenticationException("Malformed token claims payload.")
        val nowSec = clockEpochMs() / 1000L
        if (nowSec >= claims.expEpochSec) {
            throw AuthenticationException("Access token expired.")
        }
        if (revokedAccessTokenIds.containsKey(claims.jti)) {
            throw AuthenticationException("Access token has been revoked.")
        }
        val user = usersById[claims.sub]
            ?: throw AuthenticationException("User referenced by token no longer exists.")
        if (user.status != "ACTIVE") {
            throw AuthenticationException("User account is inactive.")
        }
        return claims
    }

    fun evaluateGatewayAction(
        claims: AccessTokenClaims,
        request: GatewayEvaluationRequest,
    ): GatewayEvaluationResponse {
        val safeSummary = SecretRedactor.redactText(request.payloadSummary)

        if (request.level == ExecutionLevel.LEVEL_3_FOUNDER_APPROVAL) {
            if (!claims.founderVerified || claims.role != Role.OWNER) {
                val audit = GatewayAuditRecord(
                    auditId = "baud-${UUID.randomUUID().toString().take(8)}",
                    actorUserId = claims.sub,
                    actorRole = claims.role.name,
                    action = "LEVEL_3_DENIED_NON_FOUNDER",
                    target = request.actionName,
                    outcome = "DENIED",
                    timestampEpochMs = clockEpochMs(),
                )
                sqlite.withTransaction { conn ->
                    sqlite.insertGatewayAudit(conn, audit)
                }
                synchronized(auditRecords) { auditRecords.add(0, audit) }
                return GatewayEvaluationResponse(
                    decision = "DENIED",
                    level = request.level,
                    reason = "Level-3 operations are strictly reserved for the verified Founder/Owner.",
                    verifiedActorUserId = claims.sub,
                    verifiedRole = claims.role,
                )
            }

            val suppliedApprovalId = request.approvalId
            if (suppliedApprovalId.isNullOrBlank()) {
                val approvalId = "gw-apr-${UUID.randomUUID().toString().take(8)}"
                val pending = PendingGatewayApproval(
                    approvalId = approvalId,
                    requestedByUserId = claims.sub,
                    actionName = request.actionName,
                    targetResource = SecretRedactor.redactText(request.targetResource),
                    requiredScope = request.requiredScope,
                    status = "PENDING",
                    createdAtEpochMs = clockEpochMs(),
                )
                val audit = GatewayAuditRecord(
                    auditId = "baud-${UUID.randomUUID().toString().take(8)}",
                    actorUserId = claims.sub,
                    actorRole = claims.role.name,
                    action = "LEVEL_3_APPROVAL_REQUIRED",
                    target = request.actionName,
                    outcome = approvalId,
                    timestampEpochMs = clockEpochMs(),
                )
                sqlite.withTransaction { conn ->
                    sqlite.insertOrUpdatePendingApproval(conn, pending)
                    sqlite.insertGatewayAudit(conn, audit)
                }
                pendingApprovals[approvalId] = pending
                synchronized(auditRecords) { auditRecords.add(0, audit) }
                return GatewayEvaluationResponse(
                    decision = "AWAITING_FOUNDER_APPROVAL",
                    level = request.level,
                    reason = "Sensitive Level-3 operation requires explicit Founder approval ($approvalId).",
                    approvalId = approvalId,
                    verifiedActorUserId = claims.sub,
                    verifiedRole = claims.role,
                )
            }

            val approval = pendingApprovals[suppliedApprovalId]
                ?: throw AuthorizationException("Approval '$suppliedApprovalId' does not exist.")
            if (approval.status != "APPROVED") {
                throw AuthorizationException("Approval '$suppliedApprovalId' is '${approval.status}', not APPROVED.")
            }
            if (approval.actionName != request.actionName) {
                throw AuthorizationException("Approval '$suppliedApprovalId' was issued for '${approval.actionName}', not '${request.actionName}'.")
            }
            val consumed = approval.copy(status = "CONSUMED")
            val audit = GatewayAuditRecord(
                auditId = "baud-${UUID.randomUUID().toString().take(8)}",
                actorUserId = claims.sub,
                actorRole = claims.role.name,
                action = "LEVEL_3_EXECUTED",
                target = request.actionName,
                outcome = "CONSUMED_$suppliedApprovalId",
                timestampEpochMs = clockEpochMs(),
            )
            sqlite.withTransaction { conn ->
                sqlite.insertOrUpdatePendingApproval(conn, consumed)
                sqlite.insertGatewayAudit(conn, audit)
            }
            pendingApprovals[suppliedApprovalId] = consumed
            synchronized(auditRecords) { auditRecords.add(0, audit) }
            return GatewayEvaluationResponse(
                decision = "ALLOWED",
                level = request.level,
                reason = "Verified Founder identity and consumed single-use approval '$suppliedApprovalId'. $safeSummary".trim(),
                approvalId = suppliedApprovalId,
                verifiedActorUserId = claims.sub,
                verifiedRole = claims.role,
            )
        }

        val scopeGranted = if (claims.role == Role.OWNER && claims.founderVerified) {
            true
        } else {
            val reqScope = request.requiredScope.trim()
            reqScope.isNotEmpty() && claims.scopes.any { granted ->
                granted == "*" || granted == reqScope || (granted.endsWith(":*") && reqScope.startsWith(granted.dropLast(1)))
            }
        }
        if (!scopeGranted) {
            appendAudit(
                claims.sub,
                claims.role.name,
                "GATEWAY_DENIED_MISSING_SCOPE_${request.level.name}",
                "${request.actionName}:${request.requiredScope}",
                "DENIED",
            )
            return GatewayEvaluationResponse(
                decision = "DENIED",
                level = request.level,
                reason = "Caller lacks required scope '${request.requiredScope}' for ${request.level.name}.",
                verifiedActorUserId = claims.sub,
                verifiedRole = claims.role,
            )
        }

        appendAudit(claims.sub, claims.role.name, "GATEWAY_ALLOWED_${request.level.name}", request.actionName, "GRANTED")
        return GatewayEvaluationResponse(
            decision = "ALLOWED",
            level = request.level,
            reason = "Authorized for ${claims.role.name} (${request.level.name}) with scope '${request.requiredScope}'.",
            verifiedActorUserId = claims.sub,
            verifiedRole = claims.role,
        )
    }

    fun resolveApproval(claims: AccessTokenClaims, approvalId: String, approved: Boolean): PendingGatewayApproval {
        if (!claims.founderVerified || claims.role != Role.OWNER) {
            throw AuthorizationException("Only verified OWNER may approve or reject Level-3 requests.")
        }
        val existing = pendingApprovals[approvalId]
            ?: throw ValidationException("Approval '$approvalId' not found.")
        if (existing.status != "PENDING") {
            throw ValidationException("Approval '$approvalId' already resolved (${existing.status}).")
        }
        val updated = existing.copy(
            status = if (approved) "APPROVED" else "REJECTED",
            resolvedAtEpochMs = clockEpochMs(),
            resolvedByUserId = claims.sub,
        )
        val audit = GatewayAuditRecord(
            auditId = "baud-${UUID.randomUUID().toString().take(8)}",
            actorUserId = claims.sub,
            actorRole = claims.role.name,
            action = "LEVEL_3_DECISION",
            target = approvalId,
            outcome = updated.status,
            timestampEpochMs = clockEpochMs(),
        )
        sqlite.withTransaction { conn ->
            sqlite.insertOrUpdatePendingApproval(conn, updated)
            sqlite.insertGatewayAudit(conn, audit)
        }
        pendingApprovals[approvalId] = updated
        synchronized(auditRecords) { auditRecords.add(0, audit) }
        return updated
    }

    fun listPendingApprovals(claims: AccessTokenClaims): List<PendingGatewayApproval> {
        if (!claims.founderVerified || claims.role != Role.OWNER) {
            throw AuthorizationException("Only verified OWNER may list pending approvals.")
        }
        return pendingApprovals.values.sortedByDescending { it.createdAtEpochMs }
    }

    fun listAuditLogs(claims: AccessTokenClaims, limit: Int = 50): List<GatewayAuditRecord> {
        if (!claims.founderVerified || claims.role != Role.OWNER) {
            throw AuthorizationException("Only verified OWNER may view global audit logs.")
        }
        return synchronized(auditRecords) {
            auditRecords.take(limit.coerceIn(1, 500))
        }
    }

    private fun checkDatabaseConnection(): Boolean = runCatching {
        sqlite.withConnection { conn ->
            !conn.isClosed && conn.isValid(2)
        }
    }.getOrElse { false }

    fun healthStatus(): HealthStatusResponse =
        HealthStatusResponse(
            status = "UP",
            readiness = if (ownerUserId != null) "OWNER_BOOTSTRAPPED" else "AWAITING_FOUNDER_BOOTSTRAP",
            databaseConnected = checkDatabaseConnection(),
            schemaVersion = 1,
            storageBackend = config.storageMode,
            persistentSigningSecretConfigured = config.persistentSigningSecretConfigured,
            defaultOwnerAutoSpendLimitUsd = 0.0,
            capabilities = listOf(
                CapabilityStatusSummary(
                    capability = CapabilityType.IMAGE_GENERATION,
                    providerId = "gemini-server-proxy",
                    available = !config.geminiApiKey.isNullOrBlank(),
                    reason = if (!config.geminiApiKey.isNullOrBlank()) "Configured on server" else "AFRINA_GEMINI_API_KEY not set",
                ),
                CapabilityStatusSummary(
                    capability = CapabilityType.CLOUD_GENERATIVE_VIDEO,
                    providerId = "vertex-veo-proxy",
                    available = !config.videoProviderUrl.isNullOrBlank() && !config.videoProviderKey.isNullOrBlank(),
                    reason = if (!config.videoProviderUrl.isNullOrBlank()) "Configured on server" else "Video provider env not set",
                ),
            ),
            timestampEpochMs = clockEpochMs(),
        )

    fun capabilityMatrix(): BackendCapabilityMatrix =
        BackendCapabilityMatrix(
            founderBootstrapped = ownerUserId != null,
            persistentSigningSecretConfigured = config.persistentSigningSecretConfigured,
            geminiKeyConfigured = !config.geminiApiKey.isNullOrBlank(),
            githubTokenConfigured = !System.getenv("AFRINA_GITHUB_TOKEN").isNullOrBlank(),
            videoProviderConfigured = !config.videoProviderUrl.isNullOrBlank() && !config.videoProviderKey.isNullOrBlank(),
            storageBackend = config.storageMode,
            activeSessionsCount = refreshSessions.count { !it.value.revoked },
            revokedTokensCount = revokedAccessTokenIds.size,
        )

    private fun issueTokenPair(user: StoredUser, appId: String): AuthTokenResponse {
        val nowMs = clockEpochMs()
        val expSec = (nowMs / 1000L) + config.accessTokenTtlSeconds
        val scopes = when (user.role) {
            Role.OWNER -> listOf("owner:all", "gateway:execute:level1", "gateway:execute:level2", "gateway:execute:level3", "uaps:manage", "social:publish")
            Role.ADMIN -> listOf("admin:all", "gateway:execute:level1", "gateway:execute:level2", "uaps:manage", "social:publish")
            Role.DEVELOPER -> listOf("dev:api:consume", "gateway:execute:level1", "gateway:execute:level2", "social:publish")
            Role.SERVICE -> listOf("service:all", "gateway:execute:level1", "gateway:execute:level2")
            Role.USER -> listOf("user:basic", "gateway:execute:level1")
        }
        val claims = AccessTokenClaims(
            sub = user.userId,
            email = user.email,
            role = user.role,
            founderVerified = user.role == Role.OWNER,
            appId = appId,
            jti = UUID.randomUUID().toString(),
            iatEpochSec = nowMs / 1000L,
            expEpochSec = expSec,
            scopes = scopes,
        )
        val accessToken = TokenCrypto.signJwtLikePayload(json.encodeToString(claims), config.tokenSigningSecret)
        val refreshToken = TokenCrypto.generateOpaqueToken("afrt_")
        val refreshHash = TokenCrypto.sha256Hex(refreshToken)
        val session = StoredRefreshSession(
            tokenHash = refreshHash,
            userId = user.userId,
            appId = appId,
            expiresAtEpochMs = nowMs + (config.refreshTokenTtlSeconds * 1000L),
        )
        val audit = GatewayAuditRecord(
            auditId = "baud-${UUID.randomUUID().toString().take(8)}",
            actorUserId = user.userId,
            actorRole = user.role.name,
            action = "TOKEN_ISSUED",
            target = appId,
            outcome = "EXP_${config.accessTokenTtlSeconds}S",
            timestampEpochMs = nowMs,
        )
        sqlite.withTransaction { conn ->
            sqlite.insertOrUpdateRefreshSession(conn, session)
            sqlite.insertGatewayAudit(conn, audit)
        }
        refreshSessions[refreshHash] = session
        synchronized(auditRecords) { auditRecords.add(0, audit) }
        return AuthTokenResponse(
            accessToken = accessToken,
            refreshToken = refreshToken,
            expiresInSeconds = config.accessTokenTtlSeconds,
            user = user.toSummary(),
            appId = appId,
        )
    }

    private fun validateEmailAndPassword(email: String, password: String) {
        if (!email.contains("@") || email.trim().length < 5) {
            throw ValidationException("Invalid email format.")
        }
        if (password.length < 10) {
            throw ValidationException("Password must be at least 10 characters.")
        }
    }

    private fun appendAudit(
        actorUserId: String,
        actorRole: String,
        action: String,
        target: String,
        outcome: String,
    ) {
        val record = GatewayAuditRecord(
            auditId = "baud-${UUID.randomUUID().toString().take(8)}",
            actorUserId = actorUserId,
            actorRole = actorRole,
            action = action,
            target = SecretRedactor.redactText(target).take(120),
            outcome = outcome,
            timestampEpochMs = clockEpochMs(),
        )
        sqlite.withConnection { conn ->
            sqlite.insertGatewayAudit(conn, record)
        }
        synchronized(auditRecords) {
            auditRecords.add(0, record)
        }
    }

    fun grantClientPermission(
        claims: AccessTokenClaims,
        request: CreateClientGrantRequest,
    ): ClientDelegatedGrant {
        if (!claims.founderVerified || claims.role != Role.OWNER) {
            throw AuthorizationException("Only verified FOUNDER_MASTER may issue delegated UAPS grants.")
        }
        val targetUser = usersById[request.clientId.trim()]
            ?: throw ValidationException("Target client ID '${request.clientId}' does not exist.")
        if (targetUser.role == Role.OWNER) {
            throw ValidationException("Founder already retains full sovereign authorization.")
        }

        val now = clockEpochMs()
        val grant = ClientDelegatedGrant(
            grantId = "uaps-gr-${UUID.randomUUID().toString().take(8)}",
            clientId = request.clientId.trim(),
            connectedAccountId = request.connectedAccountId,
            platform = request.platform,
            projectId = request.projectId,
            resource = request.resource.trim(),
            operation = request.operation.trim().uppercase(),
            scope = request.scope.trim(),
            expiresAtEpochMs = request.ttlSeconds?.let { now + it.coerceAtLeast(1L) * 1000L },
            revoked = false,
            grantedByFounderId = claims.sub,
            createdAtEpochMs = now,
        )
        val audit = UniversalAuditEntry(
            auditId = "uaud-${UUID.randomUUID().toString().take(8)}",
            actorId = claims.sub,
            actorRole = UapsAuthorityRole.FOUNDER,
            targetSubject = request.clientId,
            platform = request.platform?.name ?: "UAPS",
            resource = grant.resource,
            operation = "UAPS_GRANT_CREATE",
            authorizationDecision = "ALLOWED",
            grantedScope = grant.scope,
            executionResult = grant.grantId,
            projectId = grant.projectId,
            correlationId = "corr-${UUID.randomUUID().toString().take(8)}",
            timestampEpochMs = now,
        )
        sqlite.withTransaction { conn ->
            sqlite.insertOrUpdateClientGrant(conn, grant)
            sqlite.insertUniversalAudit(conn, audit)
        }
        clientGrants[grant.grantId] = grant
        synchronized(universalAuditEntries) { universalAuditEntries.add(0, audit) }
        return grant
    }

    fun revokeClientPermission(claims: AccessTokenClaims, grantId: String): ClientDelegatedGrant {
        val existing = clientGrants[grantId]
            ?: throw ValidationException("Grant '$grantId' not found.")
        val isFounder = claims.founderVerified && claims.role == Role.OWNER
        if (!isFounder && existing.clientId != claims.sub) {
            recordUniversalAudit(
                actorId = claims.sub,
                actorRole = authorityRoleFor(claims),
                targetSubject = existing.clientId,
                platform = existing.platform?.name ?: "UAPS",
                resource = existing.resource,
                operation = "UAPS_GRANT_REVOKE",
                decision = "DENIED",
                grantedScope = null,
                result = "CROSS_TENANT_FORBIDDEN",
                projectId = existing.projectId,
            )
            throw AuthorizationException("Cannot revoke another client's permission grant.")
        }
        val now = clockEpochMs()
        val updated = existing.copy(revoked = true, revokedAtEpochMs = now)
        val audit = UniversalAuditEntry(
            auditId = "uaud-${UUID.randomUUID().toString().take(8)}",
            actorId = claims.sub,
            actorRole = authorityRoleFor(claims),
            targetSubject = existing.clientId,
            platform = existing.platform?.name ?: "UAPS",
            resource = existing.resource,
            operation = "UAPS_GRANT_REVOKE",
            authorizationDecision = "ALLOWED",
            grantedScope = null,
            executionResult = "REVOKED",
            projectId = existing.projectId,
            correlationId = "corr-${UUID.randomUUID().toString().take(8)}",
            timestampEpochMs = now,
        )
        sqlite.withTransaction { conn ->
            sqlite.insertOrUpdateClientGrant(conn, updated)
            sqlite.insertUniversalAudit(conn, audit)
        }
        clientGrants[grantId] = updated
        synchronized(universalAuditEntries) { universalAuditEntries.add(0, audit) }
        return updated
    }

    fun listClientGrants(claims: AccessTokenClaims): List<ClientDelegatedGrant> {
        val isFounder = claims.founderVerified && claims.role == Role.OWNER
        return clientGrants.values
            .filter { isFounder || it.clientId == claims.sub }
            .sortedByDescending { it.createdAtEpochMs }
    }

    fun authorizeUniversalAction(
        claims: AccessTokenClaims,
        request: UapsAuthorizeRequest,
    ): UapsAuthorizeDecision {
        val now = clockEpochMs()
        val auditId = "uaud-${UUID.randomUUID().toString().take(8)}"
        val corrId = request.correlationId ?: "corr-${UUID.randomUUID().toString().take(8)}"
        val actorRole = authorityRoleFor(claims)

        if (claims.founderVerified && claims.role == Role.OWNER) {
            recordUniversalAudit(
                actorId = claims.sub,
                actorRole = UapsAuthorityRole.FOUNDER,
                targetSubject = request.targetTenantId,
                platform = request.platform,
                resource = request.resource,
                operation = request.operation,
                decision = "ALLOWED",
                grantedScope = "founder:unrestricted",
                result = "SOVEREIGN_AUTHORIZATION",
                projectId = request.projectId,
                correlationId = corrId,
            )
            return UapsAuthorizeDecision(
                allowed = true,
                actorId = claims.sub,
                actorRole = UapsAuthorityRole.FOUNDER,
                targetTenantId = request.targetTenantId,
                grantedScope = "founder:unrestricted",
                reason = "Founder retains sovereign administrative authority across all tenants.",
                auditId = auditId,
            )
        }

        if (request.targetTenantId != claims.tenantId && request.targetTenantId != claims.sub) {
            recordUniversalAudit(
                actorId = claims.sub,
                actorRole = actorRole,
                targetSubject = request.targetTenantId,
                platform = request.platform,
                resource = request.resource,
                operation = request.operation,
                decision = "DENIED",
                grantedScope = null,
                result = "TENANT_ISOLATION_VIOLATION",
                projectId = request.projectId,
                correlationId = corrId,
            )
            return UapsAuthorizeDecision(
                allowed = false,
                actorId = claims.sub,
                actorRole = actorRole,
                targetTenantId = request.targetTenantId,
                grantedScope = null,
                reason = "Cross-tenant access blocked by strict UAPS boundaries.",
                auditId = auditId,
            )
        }

        val grants = clientGrants.values.filter {
            it.clientId == claims.sub &&
                !it.revoked &&
                (it.expiresAtEpochMs == null || it.expiresAtEpochMs > now) &&
                (it.platform == null || it.platform.name.equals(request.platform, ignoreCase = true)) &&
                (it.resource == "*" || it.resource.equals(request.resource, ignoreCase = true)) &&
                (it.operation == "*" || it.operation.equals(request.operation, ignoreCase = true)) &&
                (it.connectedAccountId == null || it.connectedAccountId == request.connectedAccountId)
        }

        val matchingGrant = grants.firstOrNull {
            it.scope == "*" ||
                it.scope.equals(request.requiredScope, ignoreCase = true) ||
                (it.scope.endsWith(":manage_account") && (request.requiredScope.endsWith(":connect") || request.requiredScope.endsWith(":manage_account")))
        }

        if (matchingGrant != null) {
            recordUniversalAudit(
                actorId = claims.sub,
                actorRole = actorRole,
                targetSubject = request.targetTenantId,
                platform = request.platform,
                resource = request.resource,
                operation = request.operation,
                decision = "ALLOWED",
                grantedScope = matchingGrant.scope,
                result = matchingGrant.grantId,
                projectId = request.projectId,
                correlationId = corrId,
            )
            return UapsAuthorizeDecision(
                allowed = true,
                actorId = claims.sub,
                actorRole = actorRole,
                targetTenantId = request.targetTenantId,
                grantedScope = matchingGrant.scope,
                grantId = matchingGrant.grantId,
                reason = "Explicit Founder-delegated permission grant matched.",
                auditId = auditId,
            )
        }

        val defaultScopes = claims.scopes
        val hasScope = defaultScopes.contains("owner:all") ||
            defaultScopes.contains(request.requiredScope) ||
            defaultScopes.contains("social:publish") && request.requiredScope.startsWith("social:")

        val decision = if (hasScope) "ALLOWED" else "DENIED"
        val reason = if (hasScope) "Token role and scope matched." else "Missing required scope '${request.requiredScope}' and no active delegated grant."
        recordUniversalAudit(
            actorId = claims.sub,
            actorRole = actorRole,
            targetSubject = request.targetTenantId,
            platform = request.platform,
            resource = request.resource,
            operation = request.operation,
            decision = decision,
            grantedScope = if (hasScope) request.requiredScope else null,
            result = if (hasScope) "SCOPE_MATCH" else "NO_AUTHORIZATION",
            projectId = request.projectId,
            correlationId = corrId,
        )
        return UapsAuthorizeDecision(
            allowed = hasScope,
            actorId = claims.sub,
            actorRole = actorRole,
            targetTenantId = request.targetTenantId,
            grantedScope = if (hasScope) request.requiredScope else null,
            reason = reason,
            auditId = auditId,
        )
    }

    fun listUniversalAuditEntries(claims: AccessTokenClaims, limit: Int = 100): List<UniversalAuditEntry> {
        val isFounder = claims.founderVerified && claims.role == Role.OWNER
        return synchronized(universalAuditEntries) {
            universalAuditEntries
                .filter { isFounder || it.actorId == claims.sub || it.targetSubject == claims.sub }
                .take(limit)
        }
    }

    fun connectSocialAccount(
        claims: AccessTokenClaims,
        request: ConnectSocialAccountRequest,
        tenantId: String = claims.tenantId,
    ): SocialAccountSummary {
        val effectiveTenantId = if (claims.founderVerified && claims.role == Role.OWNER) tenantId else claims.tenantId
        val decision = authorizeUniversalAction(
            claims,
            UapsAuthorizeRequest(
                targetTenantId = effectiveTenantId,
                platform = request.platform.name,
                projectId = request.projectId,
                resource = "social_account",
                operation = "connect",
                requiredScope = "social:${request.platform.name.lowercase()}:manage_account",
            ),
        )
        if (!decision.allowed) throw AuthorizationException(decision.reason)

        val now = clockEpochMs()
        val account = SocialAccountSummary(
            accountId = "soc-acc-${UUID.randomUUID().toString().take(8)}",
            ownerTenantId = effectiveTenantId,
            platform = request.platform,
            accountHandle = request.accountHandle.trim(),
            displayName = request.displayName.trim().ifBlank { request.accountHandle.trim() },
            externalAccountId = request.externalAccountId.trim(),
            isProfessionalOrChannel = request.isProfessionalOrChannel,
            grantedScopes = request.grantedScopes.ifEmpty { listOf("publish_content", "read_insights") },
            status = "CONNECTED",
            expiresAtEpochMs = request.expiresAtEpochMs,
            projectId = request.projectId,
            createdAtEpochMs = now,
        )
        val audit = UniversalAuditEntry(
            auditId = "uaud-${UUID.randomUUID().toString().take(8)}",
            actorId = claims.sub,
            actorRole = authorityRoleFor(claims),
            targetSubject = account.accountId,
            platform = request.platform.name,
            resource = "SOCIAL_ACCOUNT",
            operation = "CONNECT",
            authorizationDecision = "ALLOWED",
            grantedScope = account.grantedScopes.joinToString(","),
            executionResult = "CONNECTED",
            projectId = account.projectId,
            correlationId = "corr-${UUID.randomUUID().toString().take(8)}",
            timestampEpochMs = now,
        )
        sqlite.withTransaction { conn ->
            sqlite.insertOrUpdateSocialAccount(conn, account)
            sqlite.insertUniversalAudit(conn, audit)
        }
        socialAccounts[account.accountId] = account
        synchronized(universalAuditEntries) { universalAuditEntries.add(0, audit) }
        return account
    }

    fun listSocialAccounts(claims: AccessTokenClaims): List<SocialAccountSummary> {
        val isFounder = claims.founderVerified && claims.role == Role.OWNER
        return socialAccounts.values
            .filter { isFounder || it.ownerTenantId == claims.tenantId }
            .sortedByDescending { it.createdAtEpochMs }
    }

    fun revokeSocialAccount(claims: AccessTokenClaims, accountId: String): SocialAccountSummary {
        val existing = socialAccounts[accountId]
            ?: throw ValidationException("Social account '$accountId' not found.")
        val isFounder = claims.founderVerified && claims.role == Role.OWNER
        if (!isFounder && existing.ownerTenantId != claims.tenantId) {
            throw AuthorizationException("Cannot revoke social account belonging to another tenant.")
        }
        val now = clockEpochMs()
        val updated = existing.copy(status = "REVOKED")
        val audit = UniversalAuditEntry(
            auditId = "uaud-${UUID.randomUUID().toString().take(8)}",
            actorId = claims.sub,
            actorRole = authorityRoleFor(claims),
            targetSubject = accountId,
            platform = existing.platform.name,
            resource = "SOCIAL_ACCOUNT",
            operation = "REVOKE",
            authorizationDecision = "ALLOWED",
            grantedScope = null,
            executionResult = "REVOKED",
            projectId = existing.projectId,
            correlationId = "corr-${UUID.randomUUID().toString().take(8)}",
            timestampEpochMs = now,
        )
        sqlite.withTransaction { conn ->
            sqlite.insertOrUpdateSocialAccount(conn, updated)
            sqlite.insertUniversalAudit(conn, audit)
        }
        socialAccounts[accountId] = updated
        synchronized(universalAuditEntries) { universalAuditEntries.add(0, audit) }
        return updated
    }

    fun createSocialContent(
        claims: AccessTokenClaims,
        request: CreateSocialContentRequest,
        tenantId: String = claims.tenantId,
    ): SocialContentSummary {
        val targetAcc = socialAccounts[request.accountId]
            ?: throw ValidationException("Connected account '${request.accountId}' not found.")
        val isFounder = claims.founderVerified && claims.role == Role.OWNER
        val effectiveTenantId = if (isFounder) tenantId else claims.tenantId
        if (!isFounder && targetAcc.ownerTenantId != effectiveTenantId) {
            throw AuthorizationException("Target social account belongs to another tenant.")
        }

        val now = clockEpochMs()
        val initialState = when (request.publishingMode) {
            PublishingMode.DRAFT -> SocialPublishState.DRAFT
            PublishingMode.APPROVAL -> SocialPublishState.AWAITING_APPROVAL
            PublishingMode.AUTHORIZED_AUTOMATION -> {
                if (request.scheduledAtEpochMs != null && request.scheduledAtEpochMs > now) {
                    SocialPublishState.SCHEDULED
                } else {
                    SocialPublishState.APPROVED
                }
            }
        }

        val item = SocialContentSummary(
            itemId = "soc-item-${UUID.randomUUID().toString().take(8)}",
            ownerTenantId = effectiveTenantId,
            platform = request.platform,
            accountId = request.accountId,
            projectId = request.projectId,
            title = request.title.trim(),
            contentBrief = request.contentBrief.trim(),
            scriptText = request.scriptText.trim(),
            captionText = request.captionText.trim(),
            assetReferences = request.assetReferences,
            publishingMode = request.publishingMode,
            workflowStage = request.workflowStage,
            publishState = initialState,
            scheduledAtEpochMs = request.scheduledAtEpochMs,
            createdAtEpochMs = now,
            updatedAtEpochMs = now,
        )
        sqlite.withConnection { conn ->
            sqlite.insertOrUpdateSocialContent(conn, item)
        }
        socialContentItems[item.itemId] = item
        return item
    }

    fun listSocialContent(claims: AccessTokenClaims): List<SocialContentSummary> {
        val isFounder = claims.founderVerified && claims.role == Role.OWNER
        return socialContentItems.values
            .filter { isFounder || it.ownerTenantId == claims.sub }
            .sortedByDescending { it.createdAtEpochMs }
    }

    fun approveSocialContent(claims: AccessTokenClaims, itemId: String, approved: Boolean): SocialContentSummary {
        val existing = socialContentItems[itemId]
            ?: throw ValidationException("Social content item '$itemId' not found.")
        val decision = authorizeUniversalAction(
            claims,
            UapsAuthorizeRequest(
                targetTenantId = existing.ownerTenantId,
                platform = existing.platform.name,
                connectedAccountId = existing.accountId,
                projectId = existing.projectId,
                resource = "social_content",
                operation = "approve",
                requiredScope = "social:${existing.platform.name.lowercase()}:approve",
            ),
        )
        if (!decision.allowed) throw AuthorizationException(decision.reason)
        val now = clockEpochMs()
        val nextState = when {
            !approved -> SocialPublishState.FAILED
            existing.scheduledAtEpochMs != null -> SocialPublishState.SCHEDULED
            else -> SocialPublishState.APPROVED
        }
        val updated = existing.copy(
            publishState = nextState,
            workflowStage = if (approved) SocialWorkflowStage.APPROVAL else existing.workflowStage,
            approvedByUserId = if (approved) claims.sub else null,
            lastError = if (approved) null else "Rejected by owner.",
            updatedAtEpochMs = now,
        )
        sqlite.withConnection { conn ->
            sqlite.insertOrUpdateSocialContent(conn, updated)
        }
        socialContentItems[itemId] = updated
        return updated
    }

    fun publishSocialContent(
        claims: AccessTokenClaims,
        itemId: String,
        req: PublishSocialContentRequest,
    ): SocialContentSummary {
        val existing = socialContentItems[itemId]
            ?: throw ValidationException("Social content item '$itemId' not found.")
        val account = socialAccounts[existing.accountId]
            ?: throw ValidationException("Connected account '${existing.accountId}' not found.")

        val requiredScope = if (existing.publishingMode == PublishingMode.AUTHORIZED_AUTOMATION) {
            "social:${existing.platform.name.lowercase()}:publish_auto"
        } else {
            "social:${existing.platform.name.lowercase()}:publish"
        }
        val decision = authorizeUniversalAction(
            claims,
            UapsAuthorizeRequest(
                targetTenantId = existing.ownerTenantId,
                platform = existing.platform.name,
                connectedAccountId = existing.accountId,
                projectId = existing.projectId,
                resource = "social_content",
                operation = "publish",
                requiredScope = requiredScope,
            ),
        )
        if (!decision.allowed) throw AuthorizationException(decision.reason)

        val now = clockEpochMs()
        if (account.status == "REVOKED" || (account.expiresAtEpochMs != null && account.expiresAtEpochMs <= now)) {
            val failed = existing.copy(
                publishState = SocialPublishState.FAILED,
                lastError = "Account token is revoked or expired.",
                updatedAtEpochMs = now,
            )
            sqlite.withConnection { conn ->
                sqlite.insertOrUpdateSocialContent(conn, failed)
            }
            socialContentItems[itemId] = failed
            throw AuthorizationException("Connected account credential is revoked or expired.")
        }

        // Draft mode MUST NEVER auto-publish!
        if (existing.publishingMode == PublishingMode.DRAFT || existing.publishState == SocialPublishState.DRAFT) {
            throw ValidationException("DRAFT content cannot be published until moved out of DRAFT and approved.")
        }
        // Approval mode MUST block publication until approved!
        if (existing.publishingMode == PublishingMode.APPROVAL && existing.approvedByUserId == null) {
            throw AuthorizationException("APPROVAL mode blocks publication until explicit owner approval.")
        }

        // Never mark PUBLISHED without actual verified platform ID (or explicit platform rejection)
        val rejection = req.platformRejectedReason?.takeIf { it.isNotBlank() }
        val verifiedId = req.platformVerifiedResponseId?.takeIf { it.isNotBlank() }
        val updated = if (rejection != null || verifiedId == null) {
            existing.copy(
                publishState = SocialPublishState.FAILED,
                lastError = rejection ?: "Platform API did not confirm publication ID.",
                updatedAtEpochMs = now,
            )
        } else {
            existing.copy(
                publishState = SocialPublishState.PUBLISHED,
                workflowStage = SocialWorkflowStage.PUBLISHING,
                publishedExternalId = verifiedId,
                lastError = null,
                updatedAtEpochMs = now,
            )
        }
        sqlite.withConnection { conn ->
            sqlite.insertOrUpdateSocialContent(conn, updated)
        }
        socialContentItems[itemId] = updated
        recordUniversalAudit(
            actorId = claims.sub,
            actorRole = authorityRoleFor(claims),
            targetSubject = itemId,
            platform = existing.platform.name,
            resource = "SOCIAL_CONTENT",
            operation = "PUBLISH",
            decision = if (updated.publishState == SocialPublishState.PUBLISHED) "ALLOWED" else "FAILED",
            grantedScope = requiredScope,
            result = updated.publishState.name,
            projectId = existing.projectId,
        )
        return updated
    }

    fun socialAnalytics(claims: AccessTokenClaims): SocialAnalyticsSummary {
        val isFounder = claims.founderVerified && claims.role == Role.OWNER
        val accounts = socialAccounts.values.filter { isFounder || it.ownerTenantId == claims.tenantId }
        val content = socialContentItems.values.filter { isFounder || it.ownerTenantId == claims.tenantId }
        return SocialAnalyticsSummary(
            tenantId = claims.tenantId,
            totalAccounts = accounts.size,
            activeAccounts = accounts.count { it.status == "CONNECTED" },
            totalContentItems = content.size,
            draftsCount = content.count { it.publishState == SocialPublishState.DRAFT },
            awaitingApprovalCount = content.count { it.publishState == SocialPublishState.AWAITING_APPROVAL },
            scheduledCount = content.count { it.publishState == SocialPublishState.SCHEDULED },
            publishedCount = content.count { it.publishState == SocialPublishState.PUBLISHED },
            failedCount = content.count { it.publishState == SocialPublishState.FAILED },
        )
    }

    private fun authorityRoleFor(claims: AccessTokenClaims): UapsAuthorityRole =
        when {
            claims.founderVerified && claims.role == Role.OWNER -> UapsAuthorityRole.FOUNDER
            claims.role == Role.DEVELOPER -> UapsAuthorityRole.SERVICE
            else -> UapsAuthorityRole.CLIENT
        }

    private fun recordUniversalAudit(
        actorId: String,
        actorRole: UapsAuthorityRole,
        targetSubject: String,
        platform: String,
        resource: String,
        operation: String,
        decision: String,
        grantedScope: String?,
        result: String,
        projectId: String? = null,
        correlationId: String = "corr-${UUID.randomUUID().toString().take(8)}",
    ) {
        val entry = UniversalAuditEntry(
            auditId = "uaud-${UUID.randomUUID().toString().take(8)}",
            actorId = actorId,
            actorRole = actorRole,
            targetSubject = targetSubject,
            platform = platform,
            resource = resource,
            operation = operation,
            authorizationDecision = decision,
            grantedScope = grantedScope,
            executionResult = result,
            projectId = projectId,
            correlationId = correlationId,
            timestampEpochMs = clockEpochMs(),
        )
        sqlite.withConnection { conn ->
            sqlite.insertUniversalAudit(conn, entry)
        }
        synchronized(universalAuditEntries) {
            universalAuditEntries.add(0, entry)
        }
    }

    private fun StoredUser.toSummary() = UserSummary(
        userId = userId,
        email = email,
        displayName = displayName,
        role = role,
        status = status,
        createdAtEpochMs = createdAtEpochMs,
    )

    internal fun nowMs(): Long = clockEpochMs()

    internal fun signingSecret(): ByteArray = config.tokenSigningSecret

    internal fun findUserSummary(userId: String): UserSummary? = usersById[userId]?.toSummary()

    internal fun userEditionTier(userId: String): EditionTier = usersById[userId]?.editionTier ?: EditionTier.BASIC

    internal fun userTenantId(userId: String): String = usersById[userId]?.tenantId ?: userId

    internal fun putApplication(app: ApplicationSummary) {
        sqlite.withConnection { conn ->
            sqlite.insertOrUpdateApp(conn, app)
        }
        appsById[app.appId] = app
    }

    internal fun getApplication(appId: String): ApplicationSummary? = appsById[appId]

    internal fun listApplications(): List<ApplicationSummary> = appsById.values.toList()

    internal fun recordGatewayAudit(actorUserId: String, actorRole: String, action: String, target: String, outcome: String) {
        appendAudit(actorUserId, actorRole, action, target, outcome)
    }

    internal fun recordFactoryOrPlatformUniversalAudit(
        actorId: String,
        actorRole: UapsAuthorityRole,
        targetSubject: String,
        platform: String,
        resource: String,
        operation: String,
        decision: String,
        grantedScope: String?,
        result: String,
        projectId: String? = null,
    ) {
        recordUniversalAudit(
            actorId = actorId,
            actorRole = actorRole,
            targetSubject = targetSubject,
            platform = platform,
            resource = resource,
            operation = operation,
            decision = decision,
            grantedScope = grantedScope,
            result = result,
            projectId = projectId,
        )
    }
}
