package com.afrina.server.store

import com.afrina.server.config.ServerConfig
import com.afrina.server.models.ApplicationStatus
import com.afrina.server.models.ApplicationSummary
import com.afrina.server.models.CapabilityType
import com.afrina.server.models.ContentRating
import com.afrina.server.models.EditionTier
import com.afrina.server.models.Role
import com.afrina.server.uaps.ClientDelegatedGrant
import com.afrina.server.uaps.PublishingMode
import com.afrina.server.uaps.SocialAccountSummary
import com.afrina.server.uaps.SocialContentSummary
import com.afrina.server.uaps.SocialPlatform
import com.afrina.server.uaps.SocialPublishState
import com.afrina.server.uaps.SocialWorkflowStage
import com.afrina.server.uaps.UapsAuthorityRole
import com.afrina.server.uaps.UniversalAuditEntry
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.sql.Connection
import java.sql.DriverManager

/**
 * Dedicated SQLite persistence layer for GatewayBackendStore.
 * Enforces real prepared statements, transactions, schema versioning,
 * and reliable crash-restart durability.
 */
internal class GatewaySqliteDatabase(
    private val config: ServerConfig,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val lock = Any()

    init {
        ensureParentDirectory()
    }

    private fun ensureParentDirectory() {
        val url = config.jdbcUrl
        if (url.startsWith("jdbc:sqlite:")) {
            val dbPath = url.removePrefix("jdbc:sqlite:")
            if (dbPath.isNotEmpty() && dbPath != ":memory:" && !dbPath.startsWith("file:")) {
                val dbFile = File(dbPath)
                dbFile.parentFile?.let { if (!it.exists()) it.mkdirs() }
            }
        }
    }

    fun <T> withConnection(block: (Connection) -> T): T = synchronized(lock) {
        val conn = DriverManager.getConnection(config.jdbcUrl, config.dbUser, config.dbPassword)
        try {
            conn.createStatement().use { stmt ->
                stmt.execute("PRAGMA busy_timeout = 5000;")
                stmt.execute("PRAGMA foreign_keys = ON;")
            }
            block(conn)
        } finally {
            runCatching { conn.close() }
        }
    }

    fun <T> withTransaction(block: (Connection) -> T): T = withConnection { conn ->
        val originalAutoCommit = conn.autoCommit
        try {
            conn.autoCommit = false
            val result = block(conn)
            conn.commit()
            result
        } catch (e: Throwable) {
            runCatching { conn.rollback() }
            throw e
        } finally {
            runCatching { conn.autoCommit = originalAutoCommit }
        }
    }

    fun initializeSchema(clearExisting: Boolean = false) = withTransaction { conn ->
        if (clearExisting) {
            val tables = listOf(
                "social_content",
                "social_accounts",
                "universal_audit_entries",
                "client_grants",
                "gateway_audit_records",
                "pending_approvals",
                "revoked_tokens",
                "refresh_sessions",
                "applications",
                "users",
                "server_metadata"
            )
            for (t in tables) {
                conn.createStatement().use { stmt ->
                    stmt.execute("DROP TABLE IF EXISTS $t;")
                }
            }
        }

        conn.createStatement().use { stmt ->
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS server_metadata (
                    meta_key TEXT PRIMARY KEY,
                    meta_value TEXT NOT NULL
                );
            """.trimIndent())

            stmt.execute("""
                CREATE TABLE IF NOT EXISTS users (
                    user_id TEXT PRIMARY KEY,
                    email TEXT NOT NULL UNIQUE,
                    display_name TEXT NOT NULL,
                    role TEXT NOT NULL,
                    edition_tier TEXT NOT NULL,
                    tenant_id TEXT NOT NULL,
                    salt_hex TEXT NOT NULL,
                    password_hash_hex TEXT NOT NULL,
                    status TEXT NOT NULL,
                    created_at_epoch_ms INTEGER NOT NULL
                );
            """.trimIndent())
            stmt.execute("CREATE UNIQUE INDEX IF NOT EXISTS idx_users_email ON users(email);")

            stmt.execute("""
                CREATE TABLE IF NOT EXISTS applications (
                    app_id TEXT PRIMARY KEY,
                    name TEXT NOT NULL,
                    owner_user_id TEXT NOT NULL,
                    tenant_id TEXT NOT NULL,
                    edition_tier TEXT NOT NULL,
                    max_content_rating TEXT NOT NULL,
                    status TEXT NOT NULL,
                    allowed_capabilities TEXT NOT NULL,
                    rate_limit_per_minute INTEGER NOT NULL,
                    daily_quota INTEGER NOT NULL,
                    monthly_quota INTEGER NOT NULL,
                    caller_user_id TEXT,
                    caller_role TEXT,
                    created_at_epoch_ms INTEGER NOT NULL
                );
            """.trimIndent())

            stmt.execute("""
                CREATE TABLE IF NOT EXISTS refresh_sessions (
                    token_hash TEXT PRIMARY KEY,
                    user_id TEXT NOT NULL,
                    app_id TEXT NOT NULL,
                    expires_at_epoch_ms INTEGER NOT NULL,
                    revoked INTEGER NOT NULL DEFAULT 0
                );
            """.trimIndent())

            stmt.execute("""
                CREATE TABLE IF NOT EXISTS revoked_tokens (
                    token_id TEXT PRIMARY KEY,
                    expires_at_epoch_ms INTEGER NOT NULL
                );
            """.trimIndent())

            stmt.execute("""
                CREATE TABLE IF NOT EXISTS pending_approvals (
                    approval_id TEXT PRIMARY KEY,
                    requested_by_user_id TEXT NOT NULL,
                    action_name TEXT NOT NULL,
                    target_resource TEXT NOT NULL,
                    required_scope TEXT NOT NULL,
                    status TEXT NOT NULL,
                    created_at_epoch_ms INTEGER NOT NULL,
                    resolved_at_epoch_ms INTEGER,
                    resolved_by_user_id TEXT
                );
            """.trimIndent())

            stmt.execute("""
                CREATE TABLE IF NOT EXISTS gateway_audit_records (
                    audit_id TEXT PRIMARY KEY,
                    actor_user_id TEXT NOT NULL,
                    actor_role TEXT NOT NULL,
                    action TEXT NOT NULL,
                    target TEXT NOT NULL,
                    outcome TEXT NOT NULL,
                    timestamp_epoch_ms INTEGER NOT NULL
                );
            """.trimIndent())
            stmt.execute("CREATE INDEX IF NOT EXISTS idx_gw_audit_ts ON gateway_audit_records(timestamp_epoch_ms DESC);")

            stmt.execute("""
                CREATE TABLE IF NOT EXISTS client_grants (
                    grant_id TEXT PRIMARY KEY,
                    client_id TEXT NOT NULL,
                    connected_account_id TEXT,
                    platform TEXT,
                    project_id TEXT,
                    resource TEXT NOT NULL,
                    operation TEXT NOT NULL,
                    scope TEXT NOT NULL,
                    expires_at_epoch_ms INTEGER,
                    revoked INTEGER NOT NULL DEFAULT 0,
                    granted_by_founder_id TEXT NOT NULL,
                    created_at_epoch_ms INTEGER NOT NULL,
                    revoked_at_epoch_ms INTEGER
                );
            """.trimIndent())

            stmt.execute("""
                CREATE TABLE IF NOT EXISTS universal_audit_entries (
                    audit_id TEXT PRIMARY KEY,
                    actor_id TEXT NOT NULL,
                    actor_role TEXT NOT NULL,
                    target_subject TEXT NOT NULL,
                    platform TEXT NOT NULL,
                    resource TEXT NOT NULL,
                    operation TEXT NOT NULL,
                    authorization_decision TEXT NOT NULL,
                    granted_scope TEXT,
                    execution_result TEXT NOT NULL,
                    project_id TEXT,
                    correlation_id TEXT NOT NULL,
                    timestamp_epoch_ms INTEGER NOT NULL
                );
            """.trimIndent())
            stmt.execute("CREATE INDEX IF NOT EXISTS idx_univ_audit_ts ON universal_audit_entries(timestamp_epoch_ms DESC);")

            stmt.execute("""
                CREATE TABLE IF NOT EXISTS social_accounts (
                    account_id TEXT PRIMARY KEY,
                    owner_tenant_id TEXT NOT NULL,
                    platform TEXT NOT NULL,
                    account_handle TEXT NOT NULL,
                    display_name TEXT NOT NULL,
                    external_account_id TEXT NOT NULL,
                    is_professional INTEGER NOT NULL DEFAULT 0,
                    granted_scopes TEXT NOT NULL,
                    status TEXT NOT NULL,
                    expires_at_epoch_ms INTEGER,
                    project_id TEXT,
                    created_at_epoch_ms INTEGER NOT NULL
                );
            """.trimIndent())

            stmt.execute("""
                CREATE TABLE IF NOT EXISTS social_content (
                    item_id TEXT PRIMARY KEY,
                    owner_tenant_id TEXT NOT NULL,
                    platform TEXT NOT NULL,
                    account_id TEXT NOT NULL,
                    project_id TEXT,
                    title TEXT NOT NULL,
                    content_brief TEXT NOT NULL,
                    script_text TEXT NOT NULL,
                    caption_text TEXT NOT NULL,
                    asset_references TEXT NOT NULL,
                    publishing_mode TEXT NOT NULL,
                    workflow_stage TEXT NOT NULL,
                    publish_state TEXT NOT NULL,
                    scheduled_at_epoch_ms INTEGER,
                    approval_id TEXT,
                    approved_by_user_id TEXT,
                    published_external_id TEXT,
                    last_error TEXT,
                    created_at_epoch_ms INTEGER NOT NULL,
                    updated_at_epoch_ms INTEGER NOT NULL
                );
            """.trimIndent())

            stmt.execute("INSERT OR REPLACE INTO server_metadata (meta_key, meta_value) VALUES ('schema_version', '1');")
        }
    }

    // --- Metadata ---

    fun getMetadata(conn: Connection, key: String): String? {
        val sql = "SELECT meta_value FROM server_metadata WHERE meta_key = ?;"
        conn.prepareStatement(sql).use { ps ->
            ps.setString(1, key)
            ps.executeQuery().use { rs ->
                return if (rs.next()) rs.getString("meta_value") else null
            }
        }
    }

    fun setMetadata(conn: Connection, key: String, value: String) {
        val sql = "INSERT OR REPLACE INTO server_metadata (meta_key, meta_value) VALUES (?, ?);"
        conn.prepareStatement(sql).use { ps ->
            ps.setString(1, key)
            ps.setString(2, value)
            ps.executeUpdate()
        }
    }

    // --- Users ---

    fun insertUser(conn: Connection, user: StoredUser) {
        val sql = """
            INSERT INTO users (
                user_id, email, display_name, role, edition_tier,
                tenant_id, salt_hex, password_hash_hex, status, created_at_epoch_ms
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?);
        """.trimIndent()
        conn.prepareStatement(sql).use { ps ->
            ps.setString(1, user.userId)
            ps.setString(2, user.email)
            ps.setString(3, user.displayName)
            ps.setString(4, user.role.name)
            ps.setString(5, user.editionTier.name)
            ps.setString(6, user.tenantId)
            ps.setString(7, user.saltHex)
            ps.setString(8, user.passwordHashHex)
            ps.setString(9, user.status)
            ps.setLong(10, user.createdAtEpochMs)
            ps.executeUpdate()
        }
    }

    fun loadAllUsers(conn: Connection): List<StoredUser> {
        val sql = "SELECT * FROM users;"
        val list = mutableListOf<StoredUser>()
        conn.createStatement().use { stmt ->
            stmt.executeQuery(sql).use { rs ->
                while (rs.next()) {
                    list.add(
                        StoredUser(
                            userId = rs.getString("user_id"),
                            email = rs.getString("email"),
                            displayName = rs.getString("display_name"),
                            role = Role.valueOf(rs.getString("role")),
                            editionTier = EditionTier.valueOf(rs.getString("edition_tier")),
                            tenantId = rs.getString("tenant_id"),
                            saltHex = rs.getString("salt_hex"),
                            passwordHashHex = rs.getString("password_hash_hex"),
                            status = rs.getString("status"),
                            createdAtEpochMs = rs.getLong("created_at_epoch_ms"),
                        )
                    )
                }
            }
        }
        return list
    }

    // --- Applications ---

    fun insertOrUpdateApp(conn: Connection, app: ApplicationSummary) {
        val sql = """
            INSERT OR REPLACE INTO applications (
                app_id, name, owner_user_id, tenant_id, edition_tier,
                max_content_rating, status, allowed_capabilities,
                rate_limit_per_minute, daily_quota, monthly_quota,
                caller_user_id, caller_role, created_at_epoch_ms
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?);
        """.trimIndent()
        conn.prepareStatement(sql).use { ps ->
            ps.setString(1, app.appId)
            ps.setString(2, app.name)
            ps.setString(3, app.ownerUserId)
            ps.setString(4, app.tenantId)
            ps.setString(5, app.editionTier.name)
            ps.setString(6, app.maxContentRating.name)
            ps.setString(7, app.status.name)
            ps.setString(8, json.encodeToString(app.allowedCapabilities.map { it.name }))
            ps.setInt(9, app.rateLimitPerMinute)
            ps.setInt(10, app.dailyQuota)
            ps.setInt(11, app.monthlyQuota)
            ps.setString(12, app.callerUserId)
            ps.setString(13, app.callerRole?.name)
            ps.setLong(14, app.createdAtEpochMs)
            ps.executeUpdate()
        }
    }

    fun loadAllApplications(conn: Connection): List<ApplicationSummary> {
        val sql = "SELECT * FROM applications;"
        val list = mutableListOf<ApplicationSummary>()
        conn.createStatement().use { stmt ->
            stmt.executeQuery(sql).use { rs ->
                while (rs.next()) {
                    val capsJson = rs.getString("allowed_capabilities")
                    val caps = runCatching {
                        json.decodeFromString<List<String>>(capsJson).map { CapabilityType.valueOf(it) }
                    }.getOrElse { CapabilityType.entries.toList() }

                    list.add(
                        ApplicationSummary(
                            appId = rs.getString("app_id"),
                            name = rs.getString("name"),
                            ownerUserId = rs.getString("owner_user_id"),
                            tenantId = rs.getString("tenant_id"),
                            editionTier = EditionTier.valueOf(rs.getString("edition_tier")),
                            maxContentRating = ContentRating.valueOf(rs.getString("max_content_rating")),
                            status = ApplicationStatus.valueOf(rs.getString("status")),
                            allowedCapabilities = caps,
                            rateLimitPerMinute = rs.getInt("rate_limit_per_minute"),
                            dailyQuota = rs.getInt("daily_quota"),
                            monthlyQuota = rs.getInt("monthly_quota"),
                            callerUserId = rs.getString("caller_user_id"),
                            callerRole = rs.getString("caller_role")?.let { runCatching { Role.valueOf(it) }.getOrNull() },
                            createdAtEpochMs = rs.getLong("created_at_epoch_ms"),
                        )
                    )
                }
            }
        }
        return list
    }

    // --- Refresh Sessions ---

    fun insertOrUpdateRefreshSession(conn: Connection, session: StoredRefreshSession) {
        val sql = """
            INSERT OR REPLACE INTO refresh_sessions (
                token_hash, user_id, app_id, expires_at_epoch_ms, revoked
            ) VALUES (?, ?, ?, ?, ?);
        """.trimIndent()
        conn.prepareStatement(sql).use { ps ->
            ps.setString(1, session.tokenHash)
            ps.setString(2, session.userId)
            ps.setString(3, session.appId)
            ps.setLong(4, session.expiresAtEpochMs)
            ps.setInt(5, if (session.revoked) 1 else 0)
            ps.executeUpdate()
        }
    }

    fun updateRefreshSessionRevoked(conn: Connection, tokenHash: String, revoked: Boolean) {
        val sql = "UPDATE refresh_sessions SET revoked = ? WHERE token_hash = ?;"
        conn.prepareStatement(sql).use { ps ->
            ps.setInt(1, if (revoked) 1 else 0)
            ps.setString(2, tokenHash)
            ps.executeUpdate()
        }
    }

    fun loadAllRefreshSessions(conn: Connection): List<StoredRefreshSession> {
        val sql = "SELECT * FROM refresh_sessions;"
        val list = mutableListOf<StoredRefreshSession>()
        conn.createStatement().use { stmt ->
            stmt.executeQuery(sql).use { rs ->
                while (rs.next()) {
                    list.add(
                        StoredRefreshSession(
                            tokenHash = rs.getString("token_hash"),
                            userId = rs.getString("user_id"),
                            appId = rs.getString("app_id"),
                            expiresAtEpochMs = rs.getLong("expires_at_epoch_ms"),
                            revoked = rs.getInt("revoked") == 1,
                        )
                    )
                }
            }
        }
        return list
    }

    // --- Revoked Tokens ---

    fun insertRevokedToken(conn: Connection, tokenId: String, expiresAtMs: Long) {
        val sql = "INSERT OR REPLACE INTO revoked_tokens (token_id, expires_at_epoch_ms) VALUES (?, ?);"
        conn.prepareStatement(sql).use { ps ->
            ps.setString(1, tokenId)
            ps.setLong(2, expiresAtMs)
            ps.executeUpdate()
        }
    }

    fun loadAllRevokedTokens(conn: Connection): Map<String, Long> {
        val sql = "SELECT token_id, expires_at_epoch_ms FROM revoked_tokens;"
        val map = mutableMapOf<String, Long>()
        conn.createStatement().use { stmt ->
            stmt.executeQuery(sql).use { rs ->
                while (rs.next()) {
                    map[rs.getString("token_id")] = rs.getLong("expires_at_epoch_ms")
                }
            }
        }
        return map
    }

    // --- Pending Approvals ---

    fun insertOrUpdatePendingApproval(conn: Connection, approval: PendingGatewayApproval) {
        val sql = """
            INSERT OR REPLACE INTO pending_approvals (
                approval_id, requested_by_user_id, action_name,
                target_resource, required_scope, status,
                created_at_epoch_ms, resolved_at_epoch_ms, resolved_by_user_id
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?);
        """.trimIndent()
        conn.prepareStatement(sql).use { ps ->
            ps.setString(1, approval.approvalId)
            ps.setString(2, approval.requestedByUserId)
            ps.setString(3, approval.actionName)
            ps.setString(4, approval.targetResource)
            ps.setString(5, approval.requiredScope)
            ps.setString(6, approval.status)
            ps.setLong(7, approval.createdAtEpochMs)
            if (approval.resolvedAtEpochMs != null) ps.setLong(8, approval.resolvedAtEpochMs) else ps.setNull(8, java.sql.Types.INTEGER)
            if (approval.resolvedByUserId != null) ps.setString(9, approval.resolvedByUserId) else ps.setNull(9, java.sql.Types.VARCHAR)
            ps.executeUpdate()
        }
    }

    fun loadAllPendingApprovals(conn: Connection): List<PendingGatewayApproval> {
        val sql = "SELECT * FROM pending_approvals;"
        val list = mutableListOf<PendingGatewayApproval>()
        conn.createStatement().use { stmt ->
            stmt.executeQuery(sql).use { rs ->
                while (rs.next()) {
                    val resolvedAt = rs.getLong("resolved_at_epoch_ms").takeIf { !rs.wasNull() }
                    val resolvedBy = rs.getString("resolved_by_user_id")
                    list.add(
                        PendingGatewayApproval(
                            approvalId = rs.getString("approval_id"),
                            requestedByUserId = rs.getString("requested_by_user_id"),
                            actionName = rs.getString("action_name"),
                            targetResource = rs.getString("target_resource"),
                            requiredScope = rs.getString("required_scope"),
                            status = rs.getString("status"),
                            createdAtEpochMs = rs.getLong("created_at_epoch_ms"),
                            resolvedAtEpochMs = resolvedAt,
                            resolvedByUserId = resolvedBy,
                        )
                    )
                }
            }
        }
        return list
    }

    // --- Gateway Audit Records ---

    fun insertGatewayAudit(conn: Connection, record: GatewayAuditRecord) {
        val sql = """
            INSERT INTO gateway_audit_records (
                audit_id, actor_user_id, actor_role, action, target, outcome, timestamp_epoch_ms
            ) VALUES (?, ?, ?, ?, ?, ?, ?);
        """.trimIndent()
        conn.prepareStatement(sql).use { ps ->
            ps.setString(1, record.auditId)
            ps.setString(2, record.actorUserId)
            ps.setString(3, record.actorRole)
            ps.setString(4, record.action)
            ps.setString(5, record.target)
            ps.setString(6, record.outcome)
            ps.setLong(7, record.timestampEpochMs)
            ps.executeUpdate()
        }
    }

    fun loadGatewayAuditRecords(conn: Connection, limit: Int = 500): List<GatewayAuditRecord> {
        val sql = "SELECT * FROM gateway_audit_records ORDER BY timestamp_epoch_ms DESC LIMIT ?;"
        val list = mutableListOf<GatewayAuditRecord>()
        conn.prepareStatement(sql).use { ps ->
            ps.setInt(1, limit)
            ps.executeQuery().use { rs ->
                while (rs.next()) {
                    list.add(
                        GatewayAuditRecord(
                            auditId = rs.getString("audit_id"),
                            actorUserId = rs.getString("actor_user_id"),
                            actorRole = rs.getString("actor_role"),
                            action = rs.getString("action"),
                            target = rs.getString("target"),
                            outcome = rs.getString("outcome"),
                            timestampEpochMs = rs.getLong("timestamp_epoch_ms"),
                        )
                    )
                }
            }
        }
        return list
    }

    // --- Client Grants ---

    fun insertOrUpdateClientGrant(conn: Connection, grant: ClientDelegatedGrant) {
        val sql = """
            INSERT OR REPLACE INTO client_grants (
                grant_id, client_id, connected_account_id, platform, project_id,
                resource, operation, scope, expires_at_epoch_ms, revoked,
                granted_by_founder_id, created_at_epoch_ms, revoked_at_epoch_ms
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?);
        """.trimIndent()
        conn.prepareStatement(sql).use { ps ->
            ps.setString(1, grant.grantId)
            ps.setString(2, grant.clientId)
            if (grant.connectedAccountId != null) ps.setString(3, grant.connectedAccountId) else ps.setNull(3, java.sql.Types.VARCHAR)
            if (grant.platform != null) ps.setString(4, grant.platform.name) else ps.setNull(4, java.sql.Types.VARCHAR)
            if (grant.projectId != null) ps.setString(5, grant.projectId) else ps.setNull(5, java.sql.Types.VARCHAR)
            ps.setString(6, grant.resource)
            ps.setString(7, grant.operation)
            ps.setString(8, grant.scope)
            if (grant.expiresAtEpochMs != null) ps.setLong(9, grant.expiresAtEpochMs) else ps.setNull(9, java.sql.Types.INTEGER)
            ps.setInt(10, if (grant.revoked) 1 else 0)
            ps.setString(11, grant.grantedByFounderId)
            ps.setLong(12, grant.createdAtEpochMs)
            if (grant.revokedAtEpochMs != null) ps.setLong(13, grant.revokedAtEpochMs) else ps.setNull(13, java.sql.Types.INTEGER)
            ps.executeUpdate()
        }
    }

    fun loadAllClientGrants(conn: Connection): List<ClientDelegatedGrant> {
        val sql = "SELECT * FROM client_grants;"
        val list = mutableListOf<ClientDelegatedGrant>()
        conn.createStatement().use { stmt ->
            stmt.executeQuery(sql).use { rs ->
                while (rs.next()) {
                    val platformStr = rs.getString("platform")
                    val platform = platformStr?.let { SocialPlatform.valueOf(it) }
                    val expiresAt = rs.getLong("expires_at_epoch_ms").takeIf { !rs.wasNull() }
                    val revokedAt = rs.getLong("revoked_at_epoch_ms").takeIf { !rs.wasNull() }

                    list.add(
                        ClientDelegatedGrant(
                            grantId = rs.getString("grant_id"),
                            clientId = rs.getString("client_id"),
                            connectedAccountId = rs.getString("connected_account_id"),
                            platform = platform,
                            projectId = rs.getString("project_id"),
                            resource = rs.getString("resource"),
                            operation = rs.getString("operation"),
                            scope = rs.getString("scope"),
                            expiresAtEpochMs = expiresAt,
                            revoked = rs.getInt("revoked") == 1,
                            grantedByFounderId = rs.getString("granted_by_founder_id"),
                            createdAtEpochMs = rs.getLong("created_at_epoch_ms"),
                            revokedAtEpochMs = revokedAt,
                        )
                    )
                }
            }
        }
        return list
    }

    // --- Universal Audit Entries ---

    fun insertUniversalAudit(conn: Connection, entry: UniversalAuditEntry) {
        val sql = """
            INSERT INTO universal_audit_entries (
                audit_id, actor_id, actor_role, target_subject, platform,
                resource, operation, authorization_decision, granted_scope,
                execution_result, project_id, correlation_id, timestamp_epoch_ms
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?);
        """.trimIndent()
        conn.prepareStatement(sql).use { ps ->
            ps.setString(1, entry.auditId)
            ps.setString(2, entry.actorId)
            ps.setString(3, entry.actorRole.name)
            ps.setString(4, entry.targetSubject)
            ps.setString(5, entry.platform)
            ps.setString(6, entry.resource)
            ps.setString(7, entry.operation)
            ps.setString(8, entry.authorizationDecision)
            if (entry.grantedScope != null) ps.setString(9, entry.grantedScope) else ps.setNull(9, java.sql.Types.VARCHAR)
            ps.setString(10, entry.executionResult)
            if (entry.projectId != null) ps.setString(11, entry.projectId) else ps.setNull(11, java.sql.Types.VARCHAR)
            ps.setString(12, entry.correlationId)
            ps.setLong(13, entry.timestampEpochMs)
            ps.executeUpdate()
        }
    }

    fun loadUniversalAuditEntries(conn: Connection, limit: Int = 1000): List<UniversalAuditEntry> {
        val sql = "SELECT * FROM universal_audit_entries ORDER BY timestamp_epoch_ms DESC LIMIT ?;"
        val list = mutableListOf<UniversalAuditEntry>()
        conn.prepareStatement(sql).use { ps ->
            ps.setInt(1, limit)
            ps.executeQuery().use { rs ->
                while (rs.next()) {
                    list.add(
                        UniversalAuditEntry(
                            auditId = rs.getString("audit_id"),
                            actorId = rs.getString("actor_id"),
                            actorRole = UapsAuthorityRole.valueOf(rs.getString("actor_role")),
                            targetSubject = rs.getString("target_subject"),
                            platform = rs.getString("platform"),
                            resource = rs.getString("resource"),
                            operation = rs.getString("operation"),
                            authorizationDecision = rs.getString("authorization_decision"),
                            grantedScope = rs.getString("granted_scope"),
                            executionResult = rs.getString("execution_result"),
                            projectId = rs.getString("project_id"),
                            correlationId = rs.getString("correlation_id"),
                            timestampEpochMs = rs.getLong("timestamp_epoch_ms"),
                        )
                    )
                }
            }
        }
        return list
    }

    // --- Social Accounts ---

    fun insertOrUpdateSocialAccount(conn: Connection, account: SocialAccountSummary) {
        val sql = """
            INSERT OR REPLACE INTO social_accounts (
                account_id, owner_tenant_id, platform, account_handle,
                display_name, external_account_id, is_professional,
                granted_scopes, status, expires_at_epoch_ms, project_id,
                created_at_epoch_ms
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?);
        """.trimIndent()
        conn.prepareStatement(sql).use { ps ->
            ps.setString(1, account.accountId)
            ps.setString(2, account.ownerTenantId)
            ps.setString(3, account.platform.name)
            ps.setString(4, account.accountHandle)
            ps.setString(5, account.displayName)
            ps.setString(6, account.externalAccountId)
            ps.setInt(7, if (account.isProfessionalOrChannel) 1 else 0)
            ps.setString(8, json.encodeToString(account.grantedScopes))
            ps.setString(9, account.status)
            if (account.expiresAtEpochMs != null) ps.setLong(10, account.expiresAtEpochMs) else ps.setNull(10, java.sql.Types.INTEGER)
            if (account.projectId != null) ps.setString(11, account.projectId) else ps.setNull(11, java.sql.Types.VARCHAR)
            ps.setLong(12, account.createdAtEpochMs)
            ps.executeUpdate()
        }
    }

    fun deleteSocialAccount(conn: Connection, accountId: String) {
        val sql = "DELETE FROM social_accounts WHERE account_id = ?;"
        conn.prepareStatement(sql).use { ps ->
            ps.setString(1, accountId)
            ps.executeUpdate()
        }
    }

    fun loadAllSocialAccounts(conn: Connection): List<SocialAccountSummary> {
        val sql = "SELECT * FROM social_accounts;"
        val list = mutableListOf<SocialAccountSummary>()
        conn.createStatement().use { stmt ->
            stmt.executeQuery(sql).use { rs ->
                while (rs.next()) {
                    val expiresAt = rs.getLong("expires_at_epoch_ms").takeIf { !rs.wasNull() }
                    val scopesJson = rs.getString("granted_scopes")
                    val scopes = runCatching { json.decodeFromString<List<String>>(scopesJson) }.getOrElse { emptyList() }

                    list.add(
                        SocialAccountSummary(
                            accountId = rs.getString("account_id"),
                            ownerTenantId = rs.getString("owner_tenant_id"),
                            platform = SocialPlatform.valueOf(rs.getString("platform")),
                            accountHandle = rs.getString("account_handle"),
                            displayName = rs.getString("display_name"),
                            externalAccountId = rs.getString("external_account_id"),
                            isProfessionalOrChannel = rs.getInt("is_professional") == 1,
                            grantedScopes = scopes,
                            status = rs.getString("status"),
                            expiresAtEpochMs = expiresAt,
                            projectId = rs.getString("project_id"),
                            createdAtEpochMs = rs.getLong("created_at_epoch_ms"),
                        )
                    )
                }
            }
        }
        return list
    }

    // --- Social Content ---

    fun insertOrUpdateSocialContent(conn: Connection, content: SocialContentSummary) {
        val sql = """
            INSERT OR REPLACE INTO social_content (
                item_id, owner_tenant_id, platform, account_id, project_id,
                title, content_brief, script_text, caption_text,
                asset_references, publishing_mode, workflow_stage,
                publish_state, scheduled_at_epoch_ms, approval_id,
                approved_by_user_id, published_external_id, last_error,
                created_at_epoch_ms, updated_at_epoch_ms
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?);
        """.trimIndent()
        conn.prepareStatement(sql).use { ps ->
            ps.setString(1, content.itemId)
            ps.setString(2, content.ownerTenantId)
            ps.setString(3, content.platform.name)
            ps.setString(4, content.accountId)
            if (content.projectId != null) ps.setString(5, content.projectId) else ps.setNull(5, java.sql.Types.VARCHAR)
            ps.setString(6, content.title)
            ps.setString(7, content.contentBrief)
            ps.setString(8, content.scriptText)
            ps.setString(9, content.captionText)
            ps.setString(10, json.encodeToString(content.assetReferences))
            ps.setString(11, content.publishingMode.name)
            ps.setString(12, content.workflowStage.name)
            ps.setString(13, content.publishState.name)
            if (content.scheduledAtEpochMs != null) ps.setLong(14, content.scheduledAtEpochMs) else ps.setNull(14, java.sql.Types.INTEGER)
            if (content.approvalId != null) ps.setString(15, content.approvalId) else ps.setNull(15, java.sql.Types.VARCHAR)
            if (content.approvedByUserId != null) ps.setString(16, content.approvedByUserId) else ps.setNull(16, java.sql.Types.VARCHAR)
            if (content.publishedExternalId != null) ps.setString(17, content.publishedExternalId) else ps.setNull(17, java.sql.Types.VARCHAR)
            if (content.lastError != null) ps.setString(18, content.lastError) else ps.setNull(18, java.sql.Types.VARCHAR)
            ps.setLong(19, content.createdAtEpochMs)
            ps.setLong(20, content.updatedAtEpochMs)
            ps.executeUpdate()
        }
    }

    fun deleteSocialContent(conn: Connection, itemId: String) {
        val sql = "DELETE FROM social_content WHERE item_id = ?;"
        conn.prepareStatement(sql).use { ps ->
            ps.setString(1, itemId)
            ps.executeUpdate()
        }
    }

    fun loadAllSocialContent(conn: Connection): List<SocialContentSummary> {
        val sql = "SELECT * FROM social_content;"
        val list = mutableListOf<SocialContentSummary>()
        conn.createStatement().use { stmt ->
            stmt.executeQuery(sql).use { rs ->
                while (rs.next()) {
                    val scheduled = rs.getLong("scheduled_at_epoch_ms").takeIf { !rs.wasNull() }
                    val assetsJson = rs.getString("asset_references")
                    val assets = runCatching { json.decodeFromString<List<String>>(assetsJson) }.getOrElse { emptyList() }
                    list.add(
                        SocialContentSummary(
                            itemId = rs.getString("item_id"),
                            ownerTenantId = rs.getString("owner_tenant_id"),
                            platform = SocialPlatform.valueOf(rs.getString("platform")),
                            accountId = rs.getString("account_id"),
                            projectId = rs.getString("project_id"),
                            title = rs.getString("title"),
                            contentBrief = rs.getString("content_brief"),
                            scriptText = rs.getString("script_text"),
                            captionText = rs.getString("caption_text"),
                            assetReferences = assets,
                            publishingMode = PublishingMode.valueOf(rs.getString("publishing_mode")),
                            workflowStage = SocialWorkflowStage.valueOf(rs.getString("workflow_stage")),
                            publishState = SocialPublishState.valueOf(rs.getString("publish_state")),
                            scheduledAtEpochMs = scheduled,
                            approvalId = rs.getString("approval_id"),
                            approvedByUserId = rs.getString("approved_by_user_id"),
                            publishedExternalId = rs.getString("published_external_id"),
                            lastError = rs.getString("last_error"),
                            createdAtEpochMs = rs.getLong("created_at_epoch_ms"),
                            updatedAtEpochMs = rs.getLong("updated_at_epoch_ms"),
                        )
                    )
                }
            }
        }
        return list
    }
}
