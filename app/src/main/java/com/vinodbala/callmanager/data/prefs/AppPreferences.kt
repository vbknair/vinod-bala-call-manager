package com.vinodbala.callmanager.data.prefs

import android.content.Context
import android.content.SharedPreferences
import com.vinodbala.callmanager.model.ProfileType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AppPrefsState(
    val masterEnabled: Boolean = true,
    val autoScheduleEnabled: Boolean = true,
    val manualOverrideProfile: ProfileType? = null,
    val speakerAssistForVoiceNotes: Boolean = true
)

class AppPreferences(context: Context) {
    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    private val _state = MutableStateFlow(readState())
    val state: StateFlow<AppPrefsState> = _state.asStateFlow()

    private fun readState(): AppPrefsState {
        val master = prefs.getBoolean(KEY_MASTER_ENABLED, true)
        val autoSchedule = prefs.getBoolean(KEY_AUTO_SCHEDULE, true)
        val speakerAssist = prefs.getBoolean(KEY_SPEAKER_ASSIST_VOICE_NOTE, true)
        val manualStr = prefs.getString(KEY_MANUAL_PROFILE, null)
        val manualProfile = manualStr?.let { name ->
            ProfileType.entries.firstOrNull { it.name == name }
        }
        return AppPrefsState(
            masterEnabled = master,
            autoScheduleEnabled = autoSchedule,
            manualOverrideProfile = manualProfile,
            speakerAssistForVoiceNotes = speakerAssist
        )
    }

    fun getCurrentState(): AppPrefsState = _state.value

    fun setMasterEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_MASTER_ENABLED, enabled).apply()
        _state.value = readState()
    }

    fun setAutoScheduleEnabled(enabled: Boolean) {
        prefs.edit().apply {
            putBoolean(KEY_AUTO_SCHEDULE, enabled)
            if (enabled) {
                remove(KEY_MANUAL_PROFILE)
            }
        }.apply()
        _state.value = readState()
    }

    fun setManualProfile(profileType: ProfileType?) {
        prefs.edit().apply {
            if (profileType == null) {
                remove(KEY_MANUAL_PROFILE)
                putBoolean(KEY_AUTO_SCHEDULE, true)
            } else {
                putString(KEY_MANUAL_PROFILE, profileType.name)
                putBoolean(KEY_AUTO_SCHEDULE, false)
            }
        }.apply()
        _state.value = readState()
    }

    fun setSpeakerAssistForVoiceNotes(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SPEAKER_ASSIST_VOICE_NOTE, enabled).apply()
        _state.value = readState()
    }

    companion object {
        private const val PREFS_NAME = "vinodbala_call_manager_prefs"
        private const val KEY_MASTER_ENABLED = "master_enabled"
        private const val KEY_AUTO_SCHEDULE = "auto_schedule_enabled"
        private const val KEY_MANUAL_PROFILE = "manual_profile"
        private const val KEY_SPEAKER_ASSIST_VOICE_NOTE = "speaker_assist_voice_note"
    }
}
