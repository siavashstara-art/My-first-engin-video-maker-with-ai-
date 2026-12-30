package com.afrina.server

import com.afrina.server.config.ServerConfig
import com.afrina.server.models.ApplicationStatus
import com.afrina.server.models.ApplicationSummary
import com.afrina.server.models.BootstrapOwnerRequest
import com.afrina.server.models.CapabilityType
import com.afrina.server.models.ContentRating
import com.afrina.server.models.EditionTier
import com.afrina.server.models.LoginRequest
import com.afrina.server.models.Role
import com.afrina.server.store.ExecutionLevel
import com.afrina.server.store.GatewayBackendStore
import com.afrina.server.store.GatewayEvaluationRequest
import com.afrina.server.uaps.ConnectSocialAccountRequest
import com.afrina.server.uaps.CreateClientGrantRequest
import com.afrina.server.uaps.CreateSocialContentRequest
import com.afrina.server.uaps.PublishingMode
import com.afrina.server.uaps.SocialPlatform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.sql.DriverManager

class DatabaseRestartSurvivalTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `Test A - Store creation and schema initialization`() {
        val dbFile = File(tempFolder.root, "test_schema.db")
        val config = ServerConfig(
            jdbcUrl = "jdbc:sqlite:${dbFile.absolutePath}",
            tokenSigningSecret = "test-secret-key-must-be-at-least-32-bytes-long!".toByteArray(),
            accessTokenTtlSeconds = 3600,
            refreshTokenTtlSeconds = 86400,
        )

        val store = GatewayBackendStore(config, clearExistingData = true)
        val health = store.healthStatus()
        assertTrue(health.databaseConnected)
        assertEquals(1, health.schemaVersion)
        assertEquals("AWAITING_FOUNDER_BOOTSTRAP", health.readiness)
        store.close()

        // Inspect sqlite directly
        DriverManager.getConnection("jdbc:sqlite:${dbFile.absolutePath}").use { conn ->
            conn.createStatement().use { stmt ->
                stmt.executeQuery("SELECT meta_value FROM server_metadata WHERE meta_key = 'schema_version';").use { rs ->
                    assertTrue(rs.next())
                    assertEquals("1", rs.getString(1))
                }
            }
        }
    }

    @Test
    fun `Tests B through G - Full entity lifecycle survival and mutations across three consecutive restarts`() {
        val dbFile = File(tempFolder.root, "survival_cycle.db")
        val config = ServerConfig(
            jdbcUrl = "jdbc:sqlite:${dbFile.absolutePath}",
            tokenSigningSecret = "test-secret-key-must-be-at-least-32-bytes-long!".toByteArray(),
            ownerBootstrapSecret = "master-secret",
            accessTokenTtlSeconds = 3600,
            refreshTokenTtlSeconds = 86400,
        )

        var clockMs = 1_700_000_000_000L

        // =========================================================================
        // STORE INSTANCE 1: Create all 12 entities (Mission 1 Test B)
        // =========================================================================
        var approvalId1: String
        var grantId1: String
        var socialAccountId1: String
        var socialItemId1: String
        var ownerUserId: String
        var regularUserId: String
        var ownerRefreshToken: String
        val devAppId = "app-dev-portal-1"

        GatewayBackendStore(config, clearExistingData = true, clockEpochMs = { clockMs }).use { store1 ->
            // 1. Founder bootstrap (Entity 1: User, Entity 12: Owner/Founder State, Entity 3: App)
            val bootRes = store1.bootstrapOwner(
                BootstrapOwnerRequest(
                    email = "founder@afrina.test",
                    displayName = "Sovereign Founder",
                    password = "FounderPassword!123",
                    bootstrapSecret = "master-secret",
                )
            )
            ownerUserId = bootRes.owner.userId

            val ownerLogin = store1.login(LoginRequest(email = "founder@afrina.test", password = "FounderPassword!123"))
            ownerRefreshToken = ownerLogin.refreshToken
            val ownerClaims = store1.verifyAccessToken(ownerLogin.accessToken)

            // 2. Register regular user (Entity 1 & 2: User and Email index)
            val regUser = store1.registerStandardUser(
                email = "regular@afrina.test",
                displayName = "Regular Citizen",
                password = "CitizenPassword!123",
            )
            regularUserId = regUser.userId

            // 3. Register dev user & client application (Entity 3: Application)
            val devUser = store1.registerDeveloper(
                email = "developer@afrina.test",
                displayName = "Dev Engineer",
                password = "DevPassword!123",
                editionTier = EditionTier.PRO,
            )
            val devToken = store1.login(LoginRequest(email = "developer@afrina.test", password = "DevPassword!123"))
            val devClaims = store1.verifyAccessToken(devToken.accessToken)

            val customApp = ApplicationSummary(
                appId = devAppId,
                name = "Customer Pro Portal",
                ownerUserId = devUser.userId,
                tenantId = devUser.userId,
                editionTier = EditionTier.PRO,
                maxContentRating = ContentRating.RATING_12_PLUS,
                status = ApplicationStatus.ACTIVE,
                allowedCapabilities = listOf(CapabilityType.IMAGE_GENERATION),
                rateLimitPerMinute = 120,
                dailyQuota = 5000,
                monthlyQuota = 150000,
                callerUserId = devUser.userId,
                callerRole = Role.DEVELOPER,
                createdAtEpochMs = clockMs,
            )
            store1.putApplication(customApp)

            // 4. Client delegated grant (Entity 8: Client Delegated Grants)
            val grant = store1.grantClientPermission(
                claims = ownerClaims,
                request = CreateClientGrantRequest(
                    clientId = regularUserId,
                    platform = SocialPlatform.INSTAGRAM,
                    resource = "social_account",
                    operation = "connect",
                    scope = "social:instagram:manage_account",
                    ttlSeconds = 7200,
                )
            )
            grantId1 = grant.grantId

            // 5. Connect social account as Regular user using grant (Entity 10: Social Accounts)
            val regLogin = store1.login(LoginRequest(email = "regular@afrina.test", password = "CitizenPassword!123"))
            val regClaims = store1.verifyAccessToken(regLogin.accessToken)
            val socialAcc = store1.connectSocialAccount(
                claims = regClaims,
                request = ConnectSocialAccountRequest(
                    platform = SocialPlatform.INSTAGRAM,
                    accountHandle = "@persian_cinema",
                    displayName = "Persian Cinema",
                    externalAccountId = "ext-ig-123",
                    isProfessionalOrChannel = true,
                )
            )
            socialAccountId1 = socialAcc.accountId

            // 6. Create social content item (Entity 11: Social Content Items)
            val socialItem = store1.createSocialContent(
                claims = regClaims,
                request = CreateSocialContentRequest(
                    platform = SocialPlatform.INSTAGRAM,
                    accountId = socialAccountId1,
                    title = "New Episode",
                    contentBrief = "Cinema review brief",
                    scriptText = "Review script",
                    captionText = "#cinema #review",
                    publishingMode = PublishingMode.APPROVAL,
                )
            )
            socialItemId1 = socialItem.itemId

            // 7. Request sensitive Level 3 operation -> Pending Approval (Entity 6: Pending Approvals)
            val evalRes = store1.evaluateGatewayAction(
                claims = ownerClaims,
                request = GatewayEvaluationRequest(
                    actionName = "kernel.upgrade_core",
                    targetResource = "core/kernel",
                    level = ExecutionLevel.LEVEL_3_FOUNDER_APPROVAL,
                    requiredScope = "kernel:upgrade",
                    payloadSummary = "Deploy Kernel 2.0",
                )
            )
            assertEquals("AWAITING_FOUNDER_APPROVAL", evalRes.decision)
            approvalId1 = evalRes.approvalId ?: throw AssertionError("approvalId must not be null")

            // 8. Revoke access token (Entity 5: Revoked Token IDs)
            store1.logout(bearerToken = devToken.accessToken, refreshToken = null)
        } // Store 1 closed / shutdown (Mission 1 Test C)

        // =========================================================================
        // STORE INSTANCE 2: Hydrate state and verify identical entities (Mission 1 Tests D & E)
        // =========================================================================
        GatewayBackendStore(config, clearExistingData = false, clockEpochMs = { clockMs }).use { store2 ->
            val health = store2.healthStatus()
            assertEquals("UP", health.status)
            assertEquals("OWNER_BOOTSTRAPPED", health.readiness) // Proves founder sovereignty persisted!

            val matrix = store2.capabilityMatrix()
            assertTrue(matrix.founderBootstrapped)
            assertTrue(matrix.activeSessionsCount >= 2)
            assertTrue(matrix.revokedTokensCount >= 1)

            // Verify login with pre-existing hashed credentials
            val ownerRelogin = store2.login(LoginRequest(email = "founder@afrina.test", password = "FounderPassword!123"))
            assertEquals(ownerUserId, ownerRelogin.user.userId)
            val ownerClaims2 = store2.verifyAccessToken(ownerRelogin.accessToken)
            assertEquals(Role.OWNER, ownerClaims2.role)
            assertTrue(ownerClaims2.founderVerified)

            // Verify registered dev application persisted
            val app = store2.getApplication(devAppId)
            assertNotNull(app)
            assertEquals("Customer Pro Portal", app!!.name)
            assertEquals(5000, app.dailyQuota)

            // Verify client grant persisted
            val grants = store2.listClientGrants(ownerClaims2)
            assertTrue(grants.any { it.grantId == grantId1 && !it.revoked })

            // Verify social account persisted
            val regRelogin = store2.login(LoginRequest(email = "regular@afrina.test", password = "CitizenPassword!123"))
            val regClaims2 = store2.verifyAccessToken(regRelogin.accessToken)
            val accounts = store2.listSocialAccounts(regClaims2)
            assertTrue(accounts.any { it.accountId == socialAccountId1 && it.accountHandle == "@persian_cinema" })

            // Verify social content persisted
            val contentList = store2.listSocialContent(regClaims2)
            val loadedContent = contentList.firstOrNull { it.itemId == socialItemId1 }
            assertNotNull(loadedContent)
            assertEquals("New Episode", loadedContent!!.title)

            // Verify pending approval persisted
            val approvals = store2.listPendingApprovals(ownerClaims2)
            assertTrue(approvals.any { it.approvalId == approvalId1 && it.status == "PENDING" })

            // Verify audit records persisted
            val audits = store2.listAuditLogs(ownerClaims2)
            assertTrue(audits.isNotEmpty())

            // ---------------------------------------------------------------------
            // Perform Mutations in Store Instance 2 (Mission 1 Test F)
            // ---------------------------------------------------------------------
            // Mutation 1: Revoke refresh session
            val logoutRes = store2.logout(bearerToken = null, refreshToken = ownerRefreshToken)
            assertTrue(logoutRes.loggedOut)
            assertTrue(logoutRes.revokedSession)

            // Mutation 2: Resolve pending approval
            store2.resolveApproval(ownerClaims2, approvalId1, approved = true)

            // Mutation 3: Approve social content item
            val approvedContent = store2.approveSocialContent(ownerClaims2, socialItemId1, approved = true)
            assertEquals("APPROVED", approvedContent.publishState.name)

            // Mutation 4: Revoke delegated client grant
            val revokedGrant = store2.revokeClientPermission(ownerClaims2, grantId1)
            assertTrue(revokedGrant.revoked)
        } // Store 2 closed

        // =========================================================================
        // STORE INSTANCE 3: Verify mutations survived second restart (Mission 1 Test G)
        // =========================================================================
        GatewayBackendStore(config, clearExistingData = false, clockEpochMs = { clockMs }).use { store3 ->
            val ownerRelogin = store3.login(LoginRequest(email = "founder@afrina.test", password = "FounderPassword!123"))
            val ownerClaims3 = store3.verifyAccessToken(ownerRelogin.accessToken)

            // Verify pending approval mutation survived
            val approvals = store3.listPendingApprovals(ownerClaims3)
            val resolvedAppr = approvals.firstOrNull { it.approvalId == approvalId1 }
            assertNotNull(resolvedAppr)
            assertEquals("APPROVED", resolvedAppr!!.status)
            assertEquals(ownerUserId, resolvedAppr.resolvedByUserId)

            // Verify social content mutation survived
            val content = store3.listSocialContent(ownerClaims3).firstOrNull { it.itemId == socialItemId1 }
            assertNotNull(content)
            assertEquals("APPROVED", content!!.publishState.name)

            // Verify client grant revocation survived
            val grant = store3.listClientGrants(ownerClaims3).firstOrNull { it.grantId == grantId1 }
            assertNotNull(grant)
            assertTrue(grant!!.revoked)
        }
    }

    @Test
    fun `Test H - Invalid or unwriteable database path fails honestly without silent fallback`() {
        val blockerFile = File(tempFolder.root, "not_a_dir.txt").apply { writeText("blocking file") }
        val impossibleConfig = ServerConfig(
            jdbcUrl = "jdbc:sqlite:${blockerFile.absolutePath}/sub_dir/unwriteable.sqlite",
            tokenSigningSecret = "test-secret-key-must-be-at-least-32-bytes-long!".toByteArray(),
        )

        try {
            GatewayBackendStore(impossibleConfig, clearExistingData = false)
            fail("Expected initialization to fail on invalid database path")
        } catch (e: Exception) {
            // Must fail honestly with an exception (e.g. SQLiteException or SQLException)
            assertTrue(
                "Exception must indicate filesystem or sqlite failure: ${e.message}",
                e.message != null && (e.message!!.contains("SQL") || e.message!!.contains("path") || e.message!!.contains("error") || e.message!!.contains("open") || e.message!!.contains("directory"))
            )
        }
    }
}
