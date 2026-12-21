package com.example.afrina.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.afrina.core.assistant.FounderExecutiveAssistant
import com.example.afrina.core.domain.NotificationRepository
import com.example.afrina.core.domain.PreferencesRepository
import com.example.afrina.core.domain.VaultCryptoManager
import com.example.afrina.core.gateway.ExternalServiceDiagnostic
import com.example.afrina.core.gateway.FounderExecutionGateway
import com.example.afrina.core.gateway.GatewayStateSnapshot
import com.example.afrina.core.integrations.ControlPlaneBackendClient
import com.example.afrina.core.integrations.GoogleCloudFirebaseDiagnosticAdapter
import com.example.afrina.core.model.AppLanguage
import com.example.afrina.core.model.AuditLogEntry
import com.example.afrina.core.model.ThemePreference
import com.example.afrina.core.model.UserPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsUiState(
    val preferences: UserPreferences = UserPreferences(),
    val hardwareVaultReady: Boolean = false,
    val maskedStoredToken: String? = null,
    val maskedGitHubToken: String? = null,
    val configuredBackendUrl: String = "",
    val backendHealthSummaryFa: String? = null,
    val gatewaySnapshot: GatewayStateSnapshot = GatewayStateSnapshot(),
    val serviceDiagnostics: List<ExternalServiceDiagnostic> = emptyList(),
    val lastSecurityFeedbackFa: String? = null,
    val auditLogs: List<AuditLogEntry> = emptyList(),
    val isRegisteringExternalApp: Boolean = false,
    val externalAppRegistrationStatusFa: String? = null,
    val issuedExternalAppKey: String? = null,
    val issuedExternalAppId: String? = null,
    val externalAppsCatalogSummaryFa: String? = null,
)

class SettingsViewModel(
    private val preferencesRepository: PreferencesRepository,
    private val vaultCryptoManager: VaultCryptoManager,
    private val notificationRepository: NotificationRepository,
    private val founderExecutionGateway: FounderExecutionGateway? = null,
    private val diagnosticsAdapter: GoogleCloudFirebaseDiagnosticAdapter? = null,
    private val founderExecutiveAssistant: FounderExecutiveAssistant? = null,
    private val controlPlaneBackendClient: ControlPlaneBackendClient? = null,
) : ViewModel() {

    private val maskedTokenState = MutableStateFlow(
        vaultCryptoManager.readDecryptedCredentialMasked(CREDENTIAL_ALIAS)
    )
    private val maskedGitHubTokenState = MutableStateFlow(
        vaultCryptoManager.readDecryptedCredentialMasked(FounderExecutionGateway.GITHUB_TOKEN_ALIAS)
    )
    private val diagnosticsState = MutableStateFlow(
        diagnosticsAdapter?.runFullDiagnostics().orEmpty()
    )
    private val backendUrlState = MutableStateFlow(
        founderExecutionGateway?.let {
            vaultCryptoManager.readDecryptedCredentialMasked(FounderExecutionGateway.BACKEND_URL_ALIAS)
        }.orEmpty()
    )
    private val backendHealthState = MutableStateFlow<String?>(null)
    private val securityFeedbackState = MutableStateFlow<String?>(null)
    private val externalAppState = MutableStateFlow(ExternalAppRegistrationBundle())
    private val gatewayFlow = founderExecutionGateway?.observeSnapshot()
        ?: MutableStateFlow(GatewayStateSnapshot())

    val uiState: StateFlow<SettingsUiState> = combine(
        preferencesRepository.observePreferences(),
        maskedTokenState,
        maskedGitHubTokenState,
        gatewayFlow,
        combine(
            diagnosticsState,
            securityFeedbackState,
            notificationRepository.observeAuditLogs(),
            backendUrlState,
            combine(backendHealthState, externalAppState) { health, ext -> health to ext },
        ) { diag, fb, logs, backendUrl, healthAndExt ->
            ExtraSettingsBundle(diag, fb, logs, backendUrl, healthAndExt.first, healthAndExt.second)
        },
    ) { prefs, masked, ghMasked, gwSnap, extra ->
        SettingsUiState(
            preferences = prefs,
            hardwareVaultReady = vaultCryptoManager.isHardwareVaultAvailable(),
            maskedStoredToken = masked,
            maskedGitHubToken = ghMasked,
            configuredBackendUrl = extra.backendUrl,
            backendHealthSummaryFa = extra.backendHealth,
            gatewaySnapshot = gwSnap,
            serviceDiagnostics = extra.diag,
            lastSecurityFeedbackFa = extra.fb,
            auditLogs = extra.logs,
            isRegisteringExternalApp = extra.externalApp.isRegistering,
            externalAppRegistrationStatusFa = extra.externalApp.statusFa,
            issuedExternalAppKey = extra.externalApp.issuedKey,
            issuedExternalAppId = extra.externalApp.issuedAppId,
            externalAppsCatalogSummaryFa = extra.externalApp.catalogSummaryFa,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SettingsUiState(),
    )

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch {
            preferencesRepository.setLanguage(language)
            notificationRepository.recordAudit(
                actor = "Founder",
                action = "SWITCH_LANGUAGE",
                target = language.code,
                outcome = "PERSISTED_DATASTORE",
            )
        }
    }

    fun setTheme(theme: ThemePreference) {
        viewModelScope.launch {
            preferencesRepository.setTheme(theme)
        }
    }

    fun saveCredential(rawSecret: String) {
        if (rawSecret.isBlank()) return
        viewModelScope.launch {
            val result = vaultCryptoManager.storeEncryptedCredential(CREDENTIAL_ALIAS, rawSecret.trim())
            if (result.isSuccess) {
                maskedTokenState.value = vaultCryptoManager.readDecryptedCredentialMasked(CREDENTIAL_ALIAS)
                notificationRepository.recordAudit(
                    actor = "Founder",
                    action = "STORE_ENCRYPTED_CREDENTIAL",
                    target = CREDENTIAL_ALIAS,
                    outcome = "KEYSTORE_AES256_GCM",
                )
            }
        }
    }

    fun clearCredential() {
        viewModelScope.launch {
            vaultCryptoManager.deleteCredential(CREDENTIAL_ALIAS)
            maskedTokenState.value = null
            notificationRepository.recordAudit(
                actor = "Founder",
                action = "DELETE_CREDENTIAL",
                target = CREDENTIAL_ALIAS,
                outcome = "PURGED",
            )
        }
    }

    fun saveGitHubToken(rawToken: String) {
        if (rawToken.isBlank()) return
        viewModelScope.launch {
            val gw = founderExecutionGateway
            val res = if (gw != null) {
                gw.storeExternalCredential(FounderExecutionGateway.GITHUB_TOKEN_ALIAS, rawToken.trim())
            } else {
                vaultCryptoManager.storeEncryptedCredential(FounderExecutionGateway.GITHUB_TOKEN_ALIAS, rawToken.trim())
            }
            if (res.isSuccess) {
                maskedGitHubTokenState.value = vaultCryptoManager.readDecryptedCredentialMasked(
                    FounderExecutionGateway.GITHUB_TOKEN_ALIAS
                )
                securityFeedbackState.value = "توکن گیت‌هاب با رمزنگاری Keystore ذخیره شد."
                refreshDiagnostics()
            } else {
                securityFeedbackState.value = res.exceptionOrNull()?.message ?: "خطا در ذخیره توکن گیت‌هاب."
            }
        }
    }

    fun clearGitHubToken() {
        viewModelScope.launch {
            founderExecutionGateway?.clearExternalCredential(FounderExecutionGateway.GITHUB_TOKEN_ALIAS)
                ?: vaultCryptoManager.deleteCredential(FounderExecutionGateway.GITHUB_TOKEN_ALIAS)
            maskedGitHubTokenState.value = null
            securityFeedbackState.value = "توکن گیت‌هاب از گاوصندوق حذف شد."
            refreshDiagnostics()
        }
    }

    fun configureFounderPasscode(passcode: String) {
        if (passcode.isBlank()) return
        viewModelScope.launch {
            val gw = founderExecutionGateway ?: return@launch
            val cfg = gw.configureFounderPasscode(passcode)
            if (cfg.isSuccess) {
                gw.authenticateWithFounderPasscode(passcode)
                securityFeedbackState.value = "رمز بنیان‌گذار ثبت و نشست فعلی تأیید شد."
                refreshDiagnostics()
            } else {
                securityFeedbackState.value = cfg.exceptionOrNull()?.message
            }
        }
    }

    fun unlockFounderSession(passcode: String) {
        if (passcode.isBlank()) return
        viewModelScope.launch {
            val gw = founderExecutionGateway ?: return@launch
            val res = gw.authenticateWithFounderPasscode(passcode)
            securityFeedbackState.value = res.fold(
                onSuccess = { "هویت بنیان‌گذار با توکن امضاشده تأیید شد." },
                onFailure = { it.message ?: "رمز اشتباه است." },
            )
            refreshDiagnostics()
        }
    }

    fun revokeFounderSession() {
        viewModelScope.launch {
            founderExecutionGateway?.revokeActiveSession("Revoked from Settings")
            securityFeedbackState.value = "توکن دسترسی بنیان‌گذار باطل شد."
            refreshDiagnostics()
        }
    }

    fun saveBackendUrl(rawUrl: String) {
        val cleaned = rawUrl.trim().trimEnd('/')
        if (cleaned.isBlank()) return
        viewModelScope.launch {
            val gw = founderExecutionGateway
            val res = if (gw != null) {
                gw.storeExternalCredential(FounderExecutionGateway.BACKEND_URL_ALIAS, cleaned)
            } else {
                vaultCryptoManager.storeEncryptedCredential(FounderExecutionGateway.BACKEND_URL_ALIAS, cleaned)
            }
            if (res.isSuccess) {
                backendUrlState.value = cleaned
                testBackendConnection(cleaned)
            } else {
                backendHealthState.value = res.exceptionOrNull()?.message ?: "خطا در ذخیره آدرس بک‌اند."
            }
        }
    }

    fun testBackendConnection(explicitUrl: String? = null) {
        viewModelScope.launch {
            val url = (explicitUrl ?: backendUrlState.value).trim()
            val client = controlPlaneBackendClient
            if (client == null || url.isBlank()) {
                backendHealthState.value = "آدرس سرور بک‌اند وارد نشده است."
                return@launch
            }
            val healthRes = client.checkHealth(url)
            backendHealthState.value = healthRes.fold(
                onSuccess = { h -> "متصل و سالم (${h.service}: ${h.status})" },
                onFailure = { err -> "پاسخ زنده دریافت نشد: ${err.message}" },
            )
            refreshDiagnostics()
        }
    }

    fun clearBackendUrl() {
        viewModelScope.launch {
            founderExecutionGateway?.clearExternalCredential(FounderExecutionGateway.BACKEND_URL_ALIAS)
                ?: vaultCryptoManager.deleteCredential(FounderExecutionGateway.BACKEND_URL_ALIAS)
            backendUrlState.value = ""
            backendHealthState.value = "آدرس سرور بک‌اند حذف شد."
            refreshDiagnostics()
        }
    }

    fun registerExternalClientApp(
        appId: String,
        appName: String,
        founderEmail: String,
        founderPassword: String,
    ) {
        val cleanAppId = appId.trim().lowercase().replace(" ", "-")
        val cleanAppName = appName.trim().ifBlank { cleanAppId }
        val url = backendUrlState.value.trim()
        val client = controlPlaneBackendClient
        if (cleanAppId.isBlank()) {
            externalAppState.value = externalAppState.value.copy(
                statusFa = "شناسه برنامه (مثلاً salonyar-app یا faceguard-app) الزامی است.",
            )
            return
        }
        if (client == null || url.isBlank()) {
            externalAppState.value = externalAppState.value.copy(
                statusFa = "ابتدا نشانی سرور Control-Plane (:backend) را در بخش بالا ذخیره کنید تا کلید زنده X-Afrina-Api-Key صادر شود.",
            )
            return
        }
        viewModelScope.launch {
            externalAppState.value = externalAppState.value.copy(
                isRegistering = true,
                statusFa = "در حال احراز هویت و ثبت $cleanAppId در درگاه API...",
            )
            val storedBearer = (vaultCryptoManager as? com.example.afrina.core.domain.VaultTransportSecretProvider)
                ?.readCredentialForAuthorizedTransport(CREDENTIAL_ALIAS)
                .orEmpty()
            val bearerResult = if (founderEmail.isNotBlank() && founderPassword.isNotBlank()) {
                client.loginFounder(url, founderEmail, founderPassword).map { it.accessToken }
            } else if (storedBearer.isNotBlank()) {
                Result.success(storedBearer)
            } else {
                Result.failure(IllegalStateException("ایمیل و رمز بنیان‌گذار در بک‌اند یا توکن Control-Plane برای صدور کلید نیاز است."))
            }

            val accessToken = bearerResult.getOrElse { err ->
                externalAppState.value = externalAppState.value.copy(
                    isRegistering = false,
                    statusFa = err.message ?: "خطا در ورود به بک‌اند",
                )
                return@launch
            }

            val createdRes = client.createExternalClientApp(
                baseUrl = url,
                accessToken = accessToken,
                appId = cleanAppId,
                name = cleanAppName,
            )
            createdRes.fold(
                onSuccess = { created ->
                    val catalogRes = client.fetchIntegrationCatalogJson(url, null, created.apiKey)
                    val catalogNote = catalogRes.fold(
                        onSuccess = { "کاتالوگ اندپوینت‌ها با موفقیت دریافت شد (پشتیبانی کامل از FACE_AGING، چت و تولید تصویر/محتوا)." },
                        onFailure = { "برنامه ثبت شد؛ دریافت کاتالوگ: ${it.message}" },
                    )
                    externalAppState.value = ExternalAppRegistrationBundle(
                        isRegistering = false,
                        statusFa = "برنامه «${created.name}» (${created.appId}) با موفقیت متصل شد. کلید زیر را فقط یک‌بار کپی و در برنامه مقصد قرار دهید:",
                        issuedKey = created.apiKey,
                        issuedAppId = created.appId,
                        catalogSummaryFa = catalogNote,
                    )
                    notificationRepository.recordAudit(
                        actor = "Founder",
                        action = "ISSUE_EXTERNAL_APP_KEY",
                        target = created.appId,
                        outcome = "API_KEY_ISSUED",
                    )
                },
                onFailure = { err ->
                    externalAppState.value = externalAppState.value.copy(
                        isRegistering = false,
                        statusFa = err.message ?: "خطا در ثبت برنامه در بک‌اند",
                    )
                },
            )
        }
    }

    fun dismissIssuedExternalKey() {
        externalAppState.value = externalAppState.value.copy(issuedKey = null)
    }

    fun refreshDiagnostics() {
        viewModelScope.launch {
            diagnosticsState.value = diagnosticsAdapter?.runFullDiagnostics().orEmpty()
            founderExecutiveAssistant?.initializeAndRefreshGreeting()
        }
    }

    private data class ExternalAppRegistrationBundle(
        val isRegistering: Boolean = false,
        val statusFa: String? = null,
        val issuedKey: String? = null,
        val issuedAppId: String? = null,
        val catalogSummaryFa: String? = null,
    )

    private data class ExtraSettingsBundle(
        val diag: List<ExternalServiceDiagnostic>,
        val fb: String?,
        val logs: List<AuditLogEntry>,
        val backendUrl: String,
        val backendHealth: String?,
        val externalApp: ExternalAppRegistrationBundle,
    )

    private companion object {
        const val CREDENTIAL_ALIAS = "vps_control_plane_token"
    }
}
