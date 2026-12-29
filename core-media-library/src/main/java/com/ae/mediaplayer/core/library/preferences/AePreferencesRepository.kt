package com.ae.mediaplayer.core.library.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.ae.mediaplayer.core.library.model.AePlayerPreferences
import com.ae.mediaplayer.core.library.model.HomeBackgroundBehavior
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.aeDataStore: DataStore<Preferences> by preferencesDataStore(name = "ae_media_prefs")

@Singleton
class AePreferencesRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private object Keys {
        val HOME_BEHAVIOR = stringPreferencesKey("home_behavior")
        val RESUME_LAST_POS = booleanPreferencesKey("resume_last_position")
        val DEFAULT_SPEED = floatPreferencesKey("default_speed")
        val EQ_ENABLED = booleanPreferencesKey("eq_enabled")
        val EQ_PRESET = intPreferencesKey("eq_preset")
        val EQ_BANDS = stringPreferencesKey("eq_bands_csv")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on_video")
    }

    val preferences: Flow<AePlayerPreferences> = context.aeDataStore.data.map { prefs ->
        val behavior = runCatching {
            HomeBackgroundBehavior.valueOf(prefs[Keys.HOME_BEHAVIOR] ?: HomeBackgroundBehavior.BACKGROUND_AUDIO.name)
        }.getOrDefault(HomeBackgroundBehavior.BACKGROUND_AUDIO)

        val bands = prefs[Keys.EQ_BANDS]
            ?.split(",")
            ?.mapNotNull { it.trim().toIntOrNull() }
            ?: emptyList()

        AePlayerPreferences(
            homeBehavior = behavior,
            resumeLastPosition = prefs[Keys.RESUME_LAST_POS] ?: true,
            defaultPlaybackSpeed = prefs[Keys.DEFAULT_SPEED] ?: 1.0f,
            equalizerEnabled = prefs[Keys.EQ_ENABLED] ?: false,
            equalizerPresetIndex = prefs[Keys.EQ_PRESET] ?: 0,
            equalizerBandLevels = bands,
            keepScreenOnDuringVideo = prefs[Keys.KEEP_SCREEN_ON] ?: true
        )
    }

    suspend fun setHomeBehavior(behavior: HomeBackgroundBehavior) {
        context.aeDataStore.edit { it[Keys.HOME_BEHAVIOR] = behavior.name }
    }

    suspend fun setResumeLastPosition(enabled: Boolean) {
        context.aeDataStore.edit { it[Keys.RESUME_LAST_POS] = enabled }
    }

    suspend fun setDefaultSpeed(speed: Float) {
        context.aeDataStore.edit { it[Keys.DEFAULT_SPEED] = speed.coerceIn(0.25f, 4.0f) }
    }

    suspend fun setEqualizerState(enabled: Boolean, presetIndex: Int, bandLevels: List<Int>) {
        context.aeDataStore.edit {
            it[Keys.EQ_ENABLED] = enabled
            it[Keys.EQ_PRESET] = presetIndex
            it[Keys.EQ_BANDS] = bandLevels.joinToString(",")
        }
    }

    suspend fun setKeepScreenOn(enabled: Boolean) {
        context.aeDataStore.edit { it[Keys.KEEP_SCREEN_ON] = enabled }
    }
}
