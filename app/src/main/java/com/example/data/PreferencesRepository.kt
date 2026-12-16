package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.deltaPrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "delta_fps_60_prefs"
)

data class UserOptimizerPrefs(
    val completedChecklistIds: Set<String> = emptySet(),
    val customDeviceProfile: String = "",
    val useGoogleSearch: Boolean = true,
    val useHighThinking: Boolean = true
)

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val CHECKLIST_IDS = stringSetPreferencesKey("completed_checklist_ids")
        val CUSTOM_DEVICE = stringPreferencesKey("custom_device_profile")
        val USE_GOOGLE_SEARCH = booleanPreferencesKey("use_google_search")
        val USE_HIGH_THINKING = booleanPreferencesKey("use_high_thinking")
    }

    val preferencesFlow: Flow<UserOptimizerPrefs> = context.deltaPrefsDataStore.data.map { prefs ->
        UserOptimizerPrefs(
            completedChecklistIds = prefs[Keys.CHECKLIST_IDS] ?: emptySet(),
            customDeviceProfile = prefs[Keys.CUSTOM_DEVICE] ?: "",
            useGoogleSearch = prefs[Keys.USE_GOOGLE_SEARCH] ?: true,
            useHighThinking = prefs[Keys.USE_HIGH_THINKING] ?: true
        )
    }

    suspend fun toggleChecklistItem(itemId: String) {
        context.deltaPrefsDataStore.edit { prefs ->
            val current = prefs[Keys.CHECKLIST_IDS]?.toMutableSet() ?: mutableSetOf()
            if (current.contains(itemId)) {
                current.remove(itemId)
            } else {
                current.add(itemId)
            }
            prefs[Keys.CHECKLIST_IDS] = current
        }
    }

    suspend fun resetChecklist() {
        context.deltaPrefsDataStore.edit { prefs ->
            prefs[Keys.CHECKLIST_IDS] = emptySet()
        }
    }

    suspend fun setCustomDeviceProfile(profile: String) {
        context.deltaPrefsDataStore.edit { prefs ->
            prefs[Keys.CUSTOM_DEVICE] = profile.trim()
        }
    }

    suspend fun setUseGoogleSearch(enabled: Boolean) {
        context.deltaPrefsDataStore.edit { prefs ->
            prefs[Keys.USE_GOOGLE_SEARCH] = enabled
        }
    }

    suspend fun setUseHighThinking(enabled: Boolean) {
        context.deltaPrefsDataStore.edit { prefs ->
            prefs[Keys.USE_HIGH_THINKING] = enabled
        }
    }
}
