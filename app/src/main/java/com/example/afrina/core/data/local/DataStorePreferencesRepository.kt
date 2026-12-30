package com.example.afrina.core.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.afrina.core.domain.PreferencesRepository
import com.example.afrina.core.model.AppLanguage
import com.example.afrina.core.model.ThemePreference
import com.example.afrina.core.model.UserPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.afrinaPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "afrina_user_preferences",
)

class DataStorePreferencesRepository(
    private val context: Context,
) : PreferencesRepository {
    private object Keys {
        val LANGUAGE = stringPreferencesKey("app_language")
        val THEME = stringPreferencesKey("app_theme")
        val SELECTED_MODEL = stringPreferencesKey("selected_ai_model")
    }

    override fun observePreferences(): Flow<UserPreferences> =
        context.afrinaPreferencesDataStore.data.map { prefs ->
            UserPreferences(
                language = prefs[Keys.LANGUAGE]?.let { raw ->
                    runCatching { AppLanguage.valueOf(raw) }.getOrNull()
                } ?: AppLanguage.PERSIAN,
                theme = prefs[Keys.THEME]?.let { raw ->
                    runCatching { ThemePreference.valueOf(raw) }.getOrNull()
                } ?: ThemePreference.LIGHT,
                selectedAiModelId = prefs[Keys.SELECTED_MODEL] ?: "provider-agnostic/architect-v1",
            )
        }

    override suspend fun setLanguage(language: AppLanguage) {
        context.afrinaPreferencesDataStore.edit { it[Keys.LANGUAGE] = language.name }
    }

    override suspend fun setTheme(theme: ThemePreference) {
        context.afrinaPreferencesDataStore.edit { it[Keys.THEME] = theme.name }
    }

    override suspend fun setSelectedAiModel(modelId: String) {
        context.afrinaPreferencesDataStore.edit { it[Keys.SELECTED_MODEL] = modelId }
    }
}
