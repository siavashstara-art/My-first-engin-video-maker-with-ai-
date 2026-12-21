package com.example

import android.content.Context
import android.content.Intent
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.afrina.core.authority.EmergencyControlCenter
import com.example.afrina.core.authority.UniversalAuthoritySystem
import com.example.afrina.core.data.local.AfrinaDatabase
import com.example.afrina.core.factory.AfrinaContentFactoryEngine
import com.example.afrina.core.factory.ContentDeliverableType
import com.example.afrina.core.factory.LicensedMediaDiscoveryClient
import com.example.afrina.core.factory.VoiceTextContentCommandParser
import com.example.afrina.core.gateway.FounderExecutionGateway
import com.example.afrina.core.integrations.MobileConciergeManager
import com.example.afrina.core.domain.VaultCryptoManager
import com.example.afrina.core.domain.VaultTransportSecretProvider
import com.example.afrina.core.persona.CentralPersonaOrchestrator
import com.example.afrina.core.persona.AfrinaEdition
import com.example.afrina.core.persona.SharedMemoryManager
import com.example.afrina.core.social.AfrinaSocialHubEngine
import com.example.afrina.core.social.RealSocialPlatformTransport
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SocialEducationAndConciergeTest {

    private class InMemoryTestVault : VaultCryptoManager, VaultTransportSecretProvider {
        private val map = linkedMapOf<String, String>()
        override fun isHardwareVaultAvailable(): Boolean = true
        override fun hasStoredCredential(alias: String): Boolean = map.containsKey(alias)
        override fun storeEncryptedCredential(alias: String, plaintext: String): Result<Unit> {
            map[alias] = plaintext
            return Result.success(Unit)
        }
        override fun readDecryptedCredentialMasked(alias: String): String? = map[alias]
        override fun deleteCredential(alias: String) {
            map.remove(alias)
        }
        override fun readCredentialForAuthorizedTransport(alias: String): String? = map[alias]
    }

    @Test
    fun `educational social content and ad campaign parse and generate full Persian scripts`() = runTest {
        val eduParsed = VoiceTextContentCommandParser.parse("آموزش شبکه اجتماعی برای رشد پیج اینستاگرام")
        assertEquals(ContentDeliverableType.SOCIAL_EDUCATIONAL_CAROUSEL, eduParsed.deliverableType)

        val adParsed = VoiceTextContentCommandParser.parse("کمپین تبلیغاتی برند پوشاک")
        assertEquals(ContentDeliverableType.AD_CAMPAIGN_SPOT, adParsed.deliverableType)

        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AfrinaDatabase::class.java).allowMainThreadQueries().build()
        try {
            val vault = InMemoryTestVault()
            val gateway = FounderExecutionGateway(vault, vault, db.auditLogDao(), db.approvalDao())
            gateway.configureFounderPasscode("Founder#1234")
            gateway.authenticateWithFounderPasscode("Founder#1234").getOrThrow()
            val uaps = UniversalAuthoritySystem(gateway, db.uapsClientGrantDao(), db.uapsAuditDao(), db.auditLogDao())
            val emergency = EmergencyControlCenter(uaps)
            val mem = SharedMemoryManager()
            val router = com.example.afrina.core.data.repository.AiRouterRepositoryImpl(
                db = db,
                router = com.example.afrina.core.ai.CentralAiProviderRouter(emptyList()),
                dispatcher = com.example.afrina.core.ai.PersonaDispatcher(
                    com.example.afrina.core.ai.CentralAiProviderRouter(emptyList())
                ),
            )
            val orchestrator = CentralPersonaOrchestrator(
                edition = AfrinaEdition.MASTER_OWNER,
                aiRouterRepository = router,
                auditLogDao = db.auditLogDao(),
                memoryManager = mem,
            )
            val socialHub = AfrinaSocialHubEngine(
                uaps = uaps,
                vaultCryptoManager = vault,
                transport = RealSocialPlatformTransport(vault),
                accountDao = db.socialAccountDao(),
                contentDao = db.socialContentItemDao(),
                personaRepository = orchestrator,
            )
            val factory = AfrinaContentFactoryEngine(
                uaps = uaps,
                emergencyControl = emergency,
                discoveryClient = LicensedMediaDiscoveryClient(vault),
                socialHubEngine = socialHub,
                assetDao = db.factoryMediaAssetDao(),
                jobDao = db.contentFactoryJobDao(),
                context = context,
            )

            val eduJob = factory.createFromVoiceOrTextCommand(
                actor = uaps.currentFounderActor(),
                targetTenantId = "founder-primary",
                rawCommand = "آموزش تولید محتوای شبکه‌های اجتماعی",
            ).getOrThrow()
            assertEquals(ContentDeliverableType.SOCIAL_EDUCATIONAL_CAROUSEL, eduJob.deliverableType)
            assertEquals(5, eduJob.scriptPlan?.scenes?.size)

            val adJob = factory.createFromVoiceOrTextCommand(
                actor = uaps.currentFounderActor(),
                targetTenantId = "founder-primary",
                rawCommand = "کمپین تبلیغاتی سالن زیبایی",
            ).getOrThrow()
            assertEquals(ContentDeliverableType.AD_CAMPAIGN_SPOT, adJob.deliverableType)
            assertEquals(4, adJob.scriptPlan?.scenes?.size)
        } finally {
            db.close()
        }
    }

    @Test
    fun `mobile concierge builds Play-safe Intents and diagnoses unfinished code errors`() {
        val shareIntent = MobileConciergeManager.buildShareTextIntent("Hello Nafas", "Title")
        assertEquals(Intent.ACTION_CHOOSER, shareIntent.action)

        val webIntent = MobileConciergeManager.buildWebIntent("afrina.ai")
        assertEquals(Intent.ACTION_VIEW, webIntent.action)
        assertEquals("https://afrina.ai", webIntent.dataString)

        val diag = MobileConciergeManager.diagnoseUnfinishedCodeOrError("Kotlin compiler: NAMED_PARAMETER_NOT_FOUND No parameter with name 'modelId'")
        assertTrue(diag.actionableStepsFa.isNotEmpty())
        assertTrue(diag.issueCategory.contains("پارامتر"))
    }
}
