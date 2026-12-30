package com.example.afrina.core.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface ProjectDao {
    @Query("SELECT * FROM projects ORDER BY updatedAtEpochMs DESC")
    fun observeAll(): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects ORDER BY updatedAtEpochMs DESC")
    suspend fun getAll(): List<ProjectEntity>

    @Upsert
    suspend fun upsert(item: ProjectEntity)
}

@Dao
interface DevTaskDao {
    @Query("SELECT * FROM dev_tasks")
    fun observeAll(): Flow<List<DevTaskEntity>>

    @Upsert
    suspend fun upsert(item: DevTaskEntity)
}

@Dao
interface ApprovalDao {
    @Query("SELECT * FROM approval_requests ORDER BY createdAtEpochMs DESC")
    fun observeAll(): Flow<List<ApprovalEntity>>

    @Query("SELECT * FROM approval_requests ORDER BY createdAtEpochMs DESC")
    suspend fun getAll(): List<ApprovalEntity>

    @Upsert
    suspend fun upsert(item: ApprovalEntity)

    @Query("UPDATE approval_requests SET status = :status WHERE id = :approvalId")
    suspend fun updateStatus(approvalId: String, status: String)
}

@Dao
interface AgentActivityDao {
    @Query("SELECT * FROM agent_activities ORDER BY createdAtEpochMs DESC")
    fun observeAll(): Flow<List<AgentActivityEntity>>

    @Upsert
    suspend fun upsert(item: AgentActivityEntity)
}

@Dao
interface NotificationDao {
    @Query("SELECT * FROM notifications ORDER BY createdAtEpochMs DESC")
    fun observeAll(): Flow<List<NotificationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: NotificationEntity)

    @Upsert
    suspend fun upsert(item: NotificationEntity)

    @Query("UPDATE notifications SET isRead = 1")
    suspend fun markAllRead()
}

@Dao
interface AuditLogDao {
    @Query("SELECT * FROM audit_logs ORDER BY timestampEpochMs DESC LIMIT 200")
    fun observeRecent(): Flow<List<AuditLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: AuditLogEntity)

    @Upsert
    suspend fun upsert(item: AuditLogEntity)
}

@Dao
interface AiUsageLedgerDao {
    @Query("SELECT * FROM ai_usage_ledger ORDER BY timestampEpochMs DESC")
    fun observeAll(): Flow<List<AiUsageLedgerEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: AiUsageLedgerEntity)
}

@Dao
interface PaidInferenceApprovalDao {
    @Query("SELECT * FROM paid_inference_approvals ORDER BY updatedAtEpochMs DESC")
    fun observeAll(): Flow<List<PaidInferenceApprovalEntity>>

    @Upsert
    suspend fun upsert(item: PaidInferenceApprovalEntity)
}

@Dao
interface PersonaIdentityDao {
    @Query("SELECT * FROM persona_identities WHERE tenantKey = :tenantKey")
    suspend fun getForTenant(tenantKey: String): List<PersonaIdentityConfigEntity>

    @Query("SELECT * FROM persona_identities WHERE tenantKey = :tenantKey AND persona = :persona LIMIT 1")
    suspend fun getOne(tenantKey: String, persona: String): PersonaIdentityConfigEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: PersonaIdentityConfigEntity)

    @Upsert
    suspend fun upsert(item: PersonaIdentityConfigEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRevision(item: PersonaIdentityRevisionEntity)

    @Query("SELECT * FROM persona_identity_revisions WHERE tenantKey = :tenantKey AND persona = :persona ORDER BY version DESC")
    suspend fun getRevisions(tenantKey: String, persona: String): List<PersonaIdentityRevisionEntity>
}

@Dao
interface IdentityMediaAssetDao {
    @Query("SELECT * FROM identity_media_assets WHERE ownerTenantKey = :tenantKey")
    fun observeForTenant(tenantKey: String): Flow<List<IdentityMediaAssetEntity>>

    @Query("SELECT * FROM identity_media_assets WHERE ownerTenantKey = :tenantKey")
    suspend fun getForTenant(tenantKey: String): List<IdentityMediaAssetEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: IdentityMediaAssetEntity)

    @Upsert
    suspend fun upsert(item: IdentityMediaAssetEntity)

    @Query("UPDATE identity_media_assets SET explicitLikenessOrVoiceAuthorized = 0 WHERE id = :assetId AND ownerTenantKey = :tenantKey")
    suspend fun revokeAuthorization(assetId: String, tenantKey: String)

    @Query("DELETE FROM identity_media_assets WHERE id = :assetId AND ownerTenantKey = :tenantKey")
    suspend fun deleteById(assetId: String, tenantKey: String)
}

@Dao
interface DigitalTwinDao {
    @Query("SELECT * FROM digital_twin_profiles WHERE tenantKey = :tenantKey LIMIT 1")
    suspend fun getForTenant(tenantKey: String): DigitalTwinProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: DigitalTwinProfileEntity)

    @Upsert
    suspend fun upsert(item: DigitalTwinProfileEntity)
}

@Dao
interface CustomerOnboardingDao {
    @Query("SELECT * FROM customer_onboardings")
    suspend fun getAll(): List<CustomerOnboardingEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: CustomerOnboardingEntity)

    @Upsert
    suspend fun upsert(item: CustomerOnboardingEntity)
}

@Dao
interface SharedMemoryDao {
    @Query("SELECT * FROM shared_memories WHERE tenantKey = :tenantKey ORDER BY updatedAtEpochMs DESC")
    suspend fun getForTenant(tenantKey: String): List<SharedMemoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: SharedMemoryEntity)

    @Upsert
    suspend fun upsert(item: SharedMemoryEntity)

    @Query("DELETE FROM shared_memories WHERE id = :memoryId")
    suspend fun deleteById(memoryId: String)
}

@Dao
interface VideoCompositionJobDao {
    @Query("SELECT * FROM video_composition_jobs ORDER BY updatedAtEpochMs DESC")
    fun observeAll(): Flow<List<VideoCompositionJobEntity>>

    @Upsert
    suspend fun upsert(item: VideoCompositionJobEntity)

    @Query("DELETE FROM video_composition_jobs WHERE jobId = :jobId")
    suspend fun deleteById(jobId: String)
}

@Dao
interface ImageGenerationJobDao {
    @Query("SELECT * FROM image_generation_jobs ORDER BY updatedAtEpochMs DESC")
    fun observeAll(): Flow<List<ImageGenerationJobEntity>>

    @Query("SELECT * FROM image_generation_jobs ORDER BY updatedAtEpochMs DESC")
    suspend fun getAll(): List<ImageGenerationJobEntity>

    @Upsert
    suspend fun upsert(item: ImageGenerationJobEntity)

    @Query("DELETE FROM image_generation_jobs WHERE jobId = :jobId")
    suspend fun deleteById(jobId: String)
}

@Dao
interface CloudVideoGenerationJobDao {
    @Query("SELECT * FROM cloud_video_generation_jobs ORDER BY updatedAtEpochMs DESC")
    fun observeAll(): Flow<List<CloudVideoGenerationJobEntity>>

    @Upsert
    suspend fun upsert(item: CloudVideoGenerationJobEntity)

    @Query("DELETE FROM cloud_video_generation_jobs WHERE jobId = :jobId")
    suspend fun deleteById(jobId: String)
}

@Dao
interface StrategicPolicyMemoryDao {
    @Query("SELECT * FROM strategic_policy_memory ORDER BY policyKey ASC")
    fun observeAll(): Flow<List<StrategicPolicyMemoryEntity>>

    @Query("SELECT COUNT(*) FROM strategic_policy_memory")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<StrategicPolicyMemoryEntity>)

    @Upsert
    suspend fun upsert(item: StrategicPolicyMemoryEntity)
}

@Dao
interface ProviderNetworkDao {
    @Query("SELECT * FROM provider_network_entries ORDER BY updatedAtEpochMs DESC")
    fun observeAll(): Flow<List<ProviderNetworkEntryEntity>>

    @Query("SELECT * FROM provider_network_entries WHERE capability = :capability")
    suspend fun getForCapability(capability: String): List<ProviderNetworkEntryEntity>

    @Query("SELECT COUNT(*) FROM provider_network_entries")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<ProviderNetworkEntryEntity>)

    @Upsert
    suspend fun upsert(item: ProviderNetworkEntryEntity)
}

@Dao
interface ExternalDependencyRoadmapDao {
    @Query("SELECT * FROM external_dependency_roadmaps ORDER BY updatedAtEpochMs DESC")
    fun observeAll(): Flow<List<ExternalDependencyRoadmapEntity>>

    @Query("SELECT * FROM external_dependency_roadmaps WHERE dependencyId = :id LIMIT 1")
    suspend fun getById(id: String): ExternalDependencyRoadmapEntity?

    @Query("SELECT COUNT(*) FROM external_dependency_roadmaps")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<ExternalDependencyRoadmapEntity>)

    @Upsert
    suspend fun upsert(item: ExternalDependencyRoadmapEntity)
}

@Dao
interface EngineeringCandidateDao {
    @Query("SELECT * FROM engineering_candidates ORDER BY updatedAtEpochMs DESC")
    fun observeAll(): Flow<List<EngineeringCandidateEntity>>

    @Query("SELECT * FROM engineering_candidates WHERE candidateId = :id LIMIT 1")
    suspend fun getById(id: String): EngineeringCandidateEntity?

    @Upsert
    suspend fun upsert(item: EngineeringCandidateEntity)
}

@Dao
interface InterventionFindingDao {
    @Query("SELECT * FROM intervention_findings ORDER BY lastSeenEpochMs DESC")
    fun observeAll(): Flow<List<InterventionFindingEntity>>

    @Query("SELECT * FROM intervention_findings WHERE fingerprintKey = :fingerprint LIMIT 1")
    suspend fun findActiveByFingerprint(fingerprint: String): InterventionFindingEntity?

    @Upsert
    suspend fun upsert(item: InterventionFindingEntity)
}

@Dao
interface UapsClientGrantDao {
    @Query("SELECT * FROM uaps_client_grants ORDER BY createdAtEpochMs DESC")
    fun observeAll(): Flow<List<UapsClientGrantEntity>>

    @Query("SELECT * FROM uaps_client_grants ORDER BY createdAtEpochMs DESC")
    suspend fun getAll(): List<UapsClientGrantEntity>

    @Query("SELECT * FROM uaps_client_grants WHERE grantId = :grantId LIMIT 1")
    suspend fun getById(grantId: String): UapsClientGrantEntity?

    @Query("SELECT * FROM uaps_client_grants WHERE clientId = :clientId")
    suspend fun getForClient(clientId: String): List<UapsClientGrantEntity>

    @Upsert
    suspend fun upsert(item: UapsClientGrantEntity)
}

@Dao
interface UapsAuditDao {
    @Query("SELECT * FROM uaps_audit_entries ORDER BY timestampEpochMs DESC LIMIT 200")
    fun observeRecent(): Flow<List<UapsAuditEntity>>

    @Query("SELECT * FROM uaps_audit_entries ORDER BY timestampEpochMs DESC LIMIT 200")
    suspend fun getRecentOrdered(): List<UapsAuditEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: UapsAuditEntity)

    @Upsert
    suspend fun upsert(item: UapsAuditEntity)
}

@Dao
interface SocialAccountDao {
    @Query("SELECT * FROM social_accounts ORDER BY updatedAtEpochMs DESC")
    fun observeAll(): Flow<List<SocialAccountEntity>>

    @Query("SELECT * FROM social_accounts ORDER BY updatedAtEpochMs DESC")
    suspend fun getAll(): List<SocialAccountEntity>

    @Query("SELECT * FROM social_accounts WHERE ownerTenantId = :tenantId")
    suspend fun getForTenant(tenantId: String): List<SocialAccountEntity>

    @Query("SELECT * FROM social_accounts WHERE accountId = :id LIMIT 1")
    suspend fun getById(id: String): SocialAccountEntity?

    @Upsert
    suspend fun upsert(item: SocialAccountEntity)
}

@Dao
interface SocialContentItemDao {
    @Query("SELECT * FROM social_content_items ORDER BY updatedAtEpochMs DESC")
    fun observeAll(): Flow<List<SocialContentItemEntity>>

    @Query("SELECT * FROM social_content_items ORDER BY updatedAtEpochMs DESC")
    suspend fun getAll(): List<SocialContentItemEntity>

    @Query("SELECT * FROM social_content_items WHERE ownerTenantId = :tenantId")
    suspend fun getForTenant(tenantId: String): List<SocialContentItemEntity>

    @Query("SELECT * FROM social_content_items WHERE itemId = :id LIMIT 1")
    suspend fun getById(id: String): SocialContentItemEntity?

    @Upsert
    suspend fun upsert(item: SocialContentItemEntity)
}

@Dao
interface FactoryMediaAssetDao {
    @Query("SELECT * FROM factory_media_assets ORDER BY createdAtEpochMs DESC")
    fun observeAll(): Flow<List<FactoryMediaAssetEntity>>

    @Query("SELECT * FROM factory_media_assets ORDER BY createdAtEpochMs DESC")
    suspend fun getAll(): List<FactoryMediaAssetEntity>

    @Query("SELECT * FROM factory_media_assets WHERE assetId = :id LIMIT 1")
    suspend fun getById(id: String): FactoryMediaAssetEntity?

    @Upsert
    suspend fun upsert(item: FactoryMediaAssetEntity)
}

@Dao
interface ContentFactoryJobDao {
    @Query("SELECT * FROM factory_jobs ORDER BY updatedAtEpochMs DESC")
    fun observeAll(): Flow<List<ContentFactoryJobEntity>>

    @Query("SELECT * FROM factory_jobs ORDER BY updatedAtEpochMs DESC")
    suspend fun getAll(): List<ContentFactoryJobEntity>

    @Query("SELECT * FROM factory_jobs WHERE jobId = :id LIMIT 1")
    suspend fun getById(id: String): ContentFactoryJobEntity?

    @Upsert
    suspend fun upsert(item: ContentFactoryJobEntity)
}

@Dao
interface AdaptiveLearningDao {
    @Query("SELECT * FROM adaptive_learning_state WHERE stateKey = :stateKey LIMIT 1")
    suspend fun getState(stateKey: String): AdaptiveLearningStateEntity?

    @Query("SELECT * FROM adaptive_feedback_records ORDER BY createdAtEpochMs DESC")
    suspend fun getAllFeedback(): List<AdaptiveFeedbackRecordEntity>

    @Query("SELECT * FROM adaptive_correction_history ORDER BY createdAtEpochMs DESC")
    suspend fun getAllCorrections(): List<AdaptiveCorrectionHistoryEntity>

    @Query("SELECT * FROM adaptive_learned_patterns ORDER BY updatedAtEpochMs DESC")
    suspend fun getAllPatterns(): List<AdaptiveLearnedPatternEntity>

    @Query("SELECT * FROM adaptive_snapshots ORDER BY version DESC")
    suspend fun getAllSnapshots(): List<AdaptiveSnapshotEntity>

    @Upsert
    suspend fun upsertState(item: AdaptiveLearningStateEntity)

    @Upsert
    suspend fun upsertFeedback(item: AdaptiveFeedbackRecordEntity)

    @Upsert
    suspend fun upsertCorrection(item: AdaptiveCorrectionHistoryEntity)

    @Upsert
    suspend fun upsertPattern(item: AdaptiveLearnedPatternEntity)

    @Upsert
    suspend fun upsertSnapshot(item: AdaptiveSnapshotEntity)
}
