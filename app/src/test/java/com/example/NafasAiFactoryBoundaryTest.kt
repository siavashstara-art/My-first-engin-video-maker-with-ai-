package com.example

import com.example.afrina.core.factory.ClientProjectType
import com.example.afrina.core.factory.NafasAiFactoryEngine
import com.example.afrina.core.model.AfrinaPersona
import com.example.afrina.core.persona.AfrinaEditionTier
import com.example.afrina.core.persona.ContentRating
import com.example.afrina.core.persona.EditionPermissionPolicy
import com.example.afrina.core.persona.FactoryGovernanceAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NafasAiFactoryBoundaryTest {

    @Test
    fun `immutable founder sovereignty blocks basic pro and enterprise from factory ecosystem ai and core code`() {
        val factory = NafasAiFactoryEngine()

        // 1. Only FOUNDER_MASTER may create white-label twins in AFRINA AI FACTORY
        listOf(AfrinaEditionTier.BASIC, AfrinaEditionTier.PRO, AfrinaEditionTier.ENTERPRISE).forEach { nonFounder ->
            val attempt = factory.createWhiteLabelTwinOrder(
                actorEditionTier = nonFounder,
                actorTenantId = "tenant:customer:rogue",
                customerId = "newco",
                brandName = "NewCo AI",
                targetEditionTier = AfrinaEditionTier.BASIC,
            )
            assertTrue("Expected failure for $nonFounder", attempt.isFailure)
            assertTrue(attempt.exceptionOrNull() is SecurityException)

            val coreDecision = EditionPermissionPolicy.evaluateFactoryOrClientAction(
                tier = nonFounder,
                action = FactoryGovernanceAction.MODIFY_AFRINA_CORE_SYSTEM,
                actorTenantId = "tenant:customer:rogue",
                targetTenantId = "tenant:master_owner",
                targetPathOrModule = "app/core/security/Vault.kt",
                inIsolatedClientWorkspace = true,
                employerApproved = true,
            )
            assertFalse(coreDecision.allowed)

            val aiCreateDecision = EditionPermissionPolicy.evaluateFactoryOrClientAction(
                tier = nonFounder,
                action = FactoryGovernanceAction.CREATE_ECOSYSTEM_AI_OR_PERSONA,
                actorTenantId = "tenant:customer:rogue",
                targetTenantId = "tenant:master_owner",
            )
            assertFalse(aiCreateDecision.allowed)
        }

        // 2. Founder CANNOT mint a FOUNDER_MASTER white-label clone for customers
        val masterCloneAttempt = factory.createWhiteLabelTwinOrder(
            actorEditionTier = AfrinaEditionTier.FOUNDER_MASTER,
            actorTenantId = "tenant:master_owner",
            customerId = "client-x",
            brandName = "Client X",
            targetEditionTier = AfrinaEditionTier.FOUNDER_MASTER,
        )
        assertTrue(masterCloneAttempt.isFailure)

        // 3. Founder creates valid isolated ENTERPRISE edition order capped at 12+
        val validOrder = factory.createWhiteLabelTwinOrder(
            actorEditionTier = AfrinaEditionTier.FOUNDER_MASTER,
            actorTenantId = "tenant:master_owner",
            customerId = "pars-store",
            brandName = "Pars Commerce",
            targetEditionTier = AfrinaEditionTier.ENTERPRISE,
            preservedAvatarPreset = AfrinaPersona.AVA,
        ).getOrThrow()

        assertEquals(ContentRating.RATING_12_PLUS, validOrder.maxContentRating)
        assertEquals("tenant:customer:pars-store", validOrder.tenantNamespace)
        assertTrue(validOrder.coreModificationLocked)
        assertTrue(validOrder.ecosystemAiCreationLocked)
    }

    @Test
    fun `enterprise isolated client development supports e-commerce websites apps bugfixes and rollback while blocking afrina core`() {
        val factory = NafasAiFactoryEngine()

        // Pro cannot create client dev projects
        val proAttempt = factory.createEnterpriseClientProject(
            actorEditionTier = AfrinaEditionTier.PRO,
            actorTenantId = "tenant:customer:pro1",
            targetTenantId = "tenant:customer:pro1",
            employerName = "Pro Co",
            projectName = "Site",
            projectType = ClientProjectType.WEBSITE,
            isolatedRepoIdentifier = "pro/site",
            employerApproved = true,
        )
        assertTrue(proAttempt.isFailure)

        // Enterprise creates an isolated E-Commerce project for its own employer
        val project = factory.createEnterpriseClientProject(
            actorEditionTier = AfrinaEditionTier.ENTERPRISE,
            actorTenantId = "tenant:customer:employer1",
            targetTenantId = "tenant:customer:employer1",
            employerName = "Employer 1",
            projectName = "Employer E-Commerce App",
            projectType = ClientProjectType.ECOMMERCE,
            isolatedRepoIdentifier = "employer1/shop-android-web",
            employerApproved = true,
        ).getOrThrow()

        // Code change without employer approval fails
        assertTrue(
            factory.applyClientCodeChange(
                actorEditionTier = AfrinaEditionTier.ENTERPRISE,
                actorTenantId = "tenant:customer:employer1",
                projectId = project.projectId,
                targetFilePath = "src/checkout/Payment.kt",
                summary = "Unapproved edit",
                patchNotes = "diff",
                employerApproved = false,
            ).isFailure
        )

        // Cross-tenant enterprise actor fails
        assertTrue(
            factory.applyClientCodeChange(
                actorEditionTier = AfrinaEditionTier.ENTERPRISE,
                actorTenantId = "tenant:customer:employer2",
                projectId = project.projectId,
                targetFilePath = "src/checkout/Payment.kt",
                summary = "Cross tenant edit",
                patchNotes = "diff",
                employerApproved = true,
            ).isFailure
        )

        // Protected AFRINA core path fails even with employer approval
        assertTrue(
            factory.applyClientCodeChange(
                actorEditionTier = AfrinaEditionTier.ENTERPRISE,
                actorTenantId = "tenant:customer:employer1",
                projectId = project.projectId,
                targetFilePath = "afrina-core/core/persona/EditionPermissionPolicy.kt",
                summary = "Modify AFRINA governance",
                patchNotes = "diff",
                employerApproved = true,
            ).isFailure
        )

        // Valid isolated client revisions & rollback succeed
        val v1 = factory.applyClientCodeChange(
            actorEditionTier = AfrinaEditionTier.ENTERPRISE,
            actorTenantId = "tenant:customer:employer1",
            projectId = project.projectId,
            targetFilePath = "src/shop/CatalogScreen.kt",
            summary = "Build catalog UI",
            patchNotes = "v1",
            employerApproved = true,
        ).getOrThrow()
        assertEquals(1, v1.version)

        val v2 = factory.applyClientCodeChange(
            actorEditionTier = AfrinaEditionTier.ENTERPRISE,
            actorTenantId = "tenant:customer:employer1",
            projectId = project.projectId,
            targetFilePath = "src/shop/CatalogScreen.kt",
            summary = "Fix filter bug",
            patchNotes = "v2",
            employerApproved = true,
        ).getOrThrow()
        assertEquals(2, v2.version)

        val v3Rollback = factory.rollbackClientProject(
            actorEditionTier = AfrinaEditionTier.ENTERPRISE,
            actorTenantId = "tenant:customer:employer1",
            projectId = project.projectId,
            targetVersion = 1,
            employerApproved = true,
        ).getOrThrow()
        assertEquals(3, v3Rollback.version)
        assertEquals(1, v3Rollback.rolledBackFromVersion)
    }

    @Test
    fun `content rating enforcement keeps 18 plus exclusive to founder master`() {
        assertTrue(EditionPermissionPolicy.evaluateContentRating(AfrinaEditionTier.FOUNDER_MASTER, ContentRating.RATING_18_PLUS).allowed)
        listOf(AfrinaEditionTier.BASIC, AfrinaEditionTier.PRO, AfrinaEditionTier.ENTERPRISE).forEach { clientTier ->
            assertTrue(EditionPermissionPolicy.evaluateContentRating(clientTier, ContentRating.RATING_12_PLUS).allowed)
            assertFalse(EditionPermissionPolicy.evaluateContentRating(clientTier, ContentRating.RATING_16_PLUS).allowed)
            assertFalse(EditionPermissionPolicy.evaluateContentRating(clientTier, ContentRating.RATING_18_PLUS).allowed)
        }
    }
}
