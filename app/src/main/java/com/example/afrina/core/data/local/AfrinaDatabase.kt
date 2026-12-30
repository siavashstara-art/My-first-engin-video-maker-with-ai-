package com.example.afrina.core.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration

@Database(
    entities = [
        ProjectEntity::class,
        DevTaskEntity::class,
        ApprovalEntity::class,
        AgentActivityEntity::class,
        NotificationEntity::class,
        AuditLogEntity::class,
        AiUsageLedgerEntity::class,
        PaidInferenceApprovalEntity::class,
        PersonaIdentityConfigEntity::class,
        PersonaIdentityRevisionEntity::class,
        IdentityMediaAssetEntity::class,
        DigitalTwinProfileEntity::class,
        CustomerOnboardingEntity::class,
        SharedMemoryEntity::class,
        VideoCompositionJobEntity::class,
        ImageGenerationJobEntity::class,
        CloudVideoGenerationJobEntity::class,
        StrategicPolicyMemoryEntity::class,
        ProviderNetworkEntryEntity::class,
        ExternalDependencyRoadmapEntity::class,
        EngineeringCandidateEntity::class,
        InterventionFindingEntity::class,
        UapsClientGrantEntity::class,
        UapsAuditEntity::class,
        SocialAccountEntity::class,
        SocialContentItemEntity::class,
        FactoryMediaAssetEntity::class,
        ContentFactoryJobEntity::class,
        AdaptiveLearningStateEntity::class,
        AdaptiveFeedbackRecordEntity::class,
        AdaptiveCorrectionHistoryEntity::class,
        AdaptiveLearnedPatternEntity::class,
        AdaptiveSnapshotEntity::class,
    ],
    version = 9,
    exportSchema = true,
)
abstract class AfrinaDatabase : RoomDatabase() {
    abstract fun projectDao(): ProjectDao
    abstract fun devTaskDao(): DevTaskDao
    abstract fun approvalDao(): ApprovalDao
    abstract fun agentActivityDao(): AgentActivityDao
    abstract fun notificationDao(): NotificationDao
    abstract fun auditLogDao(): AuditLogDao
    abstract fun aiUsageLedgerDao(): AiUsageLedgerDao
    abstract fun paidInferenceApprovalDao(): PaidInferenceApprovalDao
    abstract fun personaIdentityDao(): PersonaIdentityDao
    abstract fun identityMediaAssetDao(): IdentityMediaAssetDao
    abstract fun digitalTwinDao(): DigitalTwinDao
    abstract fun customerOnboardingDao(): CustomerOnboardingDao
    abstract fun sharedMemoryDao(): SharedMemoryDao
    abstract fun videoCompositionJobDao(): VideoCompositionJobDao
    abstract fun imageGenerationJobDao(): ImageGenerationJobDao
    abstract fun cloudVideoGenerationJobDao(): CloudVideoGenerationJobDao
    abstract fun strategicPolicyMemoryDao(): StrategicPolicyMemoryDao
    abstract fun providerNetworkDao(): ProviderNetworkDao
    abstract fun externalDependencyRoadmapDao(): ExternalDependencyRoadmapDao
    abstract fun engineeringCandidateDao(): EngineeringCandidateDao
    abstract fun interventionFindingDao(): InterventionFindingDao
    abstract fun uapsClientGrantDao(): UapsClientGrantDao
    abstract fun uapsAuditDao(): UapsAuditDao
    abstract fun socialAccountDao(): SocialAccountDao
    abstract fun socialContentItemDao(): SocialContentItemDao
    abstract fun factoryMediaAssetDao(): FactoryMediaAssetDao
    abstract fun contentFactoryJobDao(): ContentFactoryJobDao
    abstract fun adaptiveLearningDao(): AdaptiveLearningDao

    companion object {
        const val DB_NAME = "afrina_core.db"
        val MIGRATION_8_9: Migration get() = AfrinaMigrations.MIGRATION_8_9

        fun build(context: Context, dbName: String = DB_NAME): AfrinaDatabase {
            return Room.databaseBuilder(context.applicationContext, AfrinaDatabase::class.java, dbName)
                .addMigrations(*AfrinaMigrations.ALL)
                .build()
        }
    }
}
