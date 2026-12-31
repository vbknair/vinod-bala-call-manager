package com.vinodbala.callmanager.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.telecom.TelecomManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.vinodbala.callmanager.CallManagerApp
import com.vinodbala.callmanager.audio.AudioPlaybackController
import com.vinodbala.callmanager.audio.BusyToneHelper
import com.vinodbala.callmanager.audio.PlaybackUiState
import com.vinodbala.callmanager.audio.RecordingUiState
import com.vinodbala.callmanager.audio.VoiceNoteRecorder
import com.vinodbala.callmanager.data.db.AppDatabase
import com.vinodbala.callmanager.data.db.BlacklistRuleEntity
import com.vinodbala.callmanager.data.db.GroupMemberEntity
import com.vinodbala.callmanager.data.db.ProfileConfigEntity
import com.vinodbala.callmanager.data.db.ScreeningLogEntity
import com.vinodbala.callmanager.data.db.VoiceNoteEntity
import com.vinodbala.callmanager.data.db.VoicemailEntity
import com.vinodbala.callmanager.data.prefs.AppPrefsState
import com.vinodbala.callmanager.engine.CallScreeningEngine
import com.vinodbala.callmanager.engine.ProfileScheduleResolver
import com.vinodbala.callmanager.engine.ProfileSource
import com.vinodbala.callmanager.engine.ResolvedProfileState
import com.vinodbala.callmanager.model.BlacklistTargetType
import com.vinodbala.callmanager.model.ContactsLoadStatus
import com.vinodbala.callmanager.model.ContactsSnapshot
import com.vinodbala.callmanager.model.DayMask
import com.vinodbala.callmanager.model.DeviceContact
import com.vinodbala.callmanager.model.DeviceContactGroup
import com.vinodbala.callmanager.model.ProfileType
import com.vinodbala.callmanager.model.RecentCallEntry
import com.vinodbala.callmanager.model.ScreeningDecision
import com.vinodbala.callmanager.service.ActiveCallBannerState
import com.vinodbala.callmanager.service.CallManagerInCallService
import com.vinodbala.callmanager.util.CapabilityStatus
import com.vinodbala.callmanager.util.PermissionAndRoleHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.time.ZonedDateTime

data class MainUiState(
    val prefs: AppPrefsState = AppPrefsState(),
    val resolvedProfile: ResolvedProfileState = ResolvedProfileState(
        masterEnabled = true,
        activeProfile = ProfileType.WORK,
        source = ProfileSource.AUTO_FALLBACK_WORK,
        nextTransition = null
    ),
    val profiles: List<ProfileConfigEntity> = emptyList(),
    val rules: List<BlacklistRuleEntity> = emptyList(),
    val membersByRuleId: Map<Long, List<GroupMemberEntity>> = emptyMap(),
    val voiceNotes: List<VoiceNoteEntity> = emptyList(),
    val voicemails: List<VoicemailEntity> = emptyList(),
    val recentLogs: List<ScreeningLogEntity> = emptyList(),
    val recentCalls: List<RecentCallEntry> = emptyList(),
    val dialerNumber: String = "",
    val contactsSnapshot: ContactsSnapshot = ContactsSnapshot(
        status = ContactsLoadStatus.PERMISSION_MISSING,
        groups = emptyList(),
        contacts = emptyList(),
        diagnosticMessage = "Tap Refresh to load Android Contacts & Groups."
    ),
    val capabilities: CapabilityStatus = CapabilityStatus(
        hasCallScreeningRole = false,
        hasDefaultDialerRole = false,
        hasReadContacts = false,
        hasCallPhone = false,
        hasReadCallLog = false,
        hasRecordAudio = false,
        hasReadPhoneState = false,
        hasAnswerPhoneCalls = false,
        hasPostNotifications = false,
        canScheduleExactAlarms = false,
        isIgnoringBatteryOptimizations = false
    ),
    val recordingState: RecordingUiState = RecordingUiState(),
    val playbackState: PlaybackUiState = PlaybackUiState(),
    val activeCallBanner: ActiveCallBannerState = ActiveCallBannerState(),
    val lastSimulationSummary: String? = null,
    val statusBannerMessage: String? = null
)

class CallManagerViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as CallManagerApp
    private val container = app.container
    private val db = container.database
    private val profileDao = db.profileConfigDao()
    private val ruleDao = db.blacklistRuleDao()
    private val voiceNoteDao = db.voiceNoteDao()
    private val voicemailDao = db.voicemailDao()
    private val logDao = db.screeningLogDao()

    private val voiceNoteRecorder = VoiceNoteRecorder(application, viewModelScope)
    private val playbackController = AudioPlaybackController(viewModelScope)

    private val contactsFlow = MutableStateFlow(
        ContactsSnapshot(
            status = ContactsLoadStatus.PERMISSION_MISSING,
            groups = emptyList(),
            contacts = emptyList(),
            diagnosticMessage = "Loading contacts..."
        )
    )
    private val recentCallsFlow = MutableStateFlow<List<RecentCallEntry>>(emptyList())
    private val dialerNumberFlow = MutableStateFlow("")
    private val capabilitiesFlow = MutableStateFlow(PermissionAndRoleHelper.inspect(application))
    private val timeTickFlow = MutableStateFlow(ZonedDateTime.now())
    private val simulationSummaryFlow = MutableStateFlow<String?>(null)
    private val statusMessageFlow = MutableStateFlow<String?>(null)

    private data class CoreDbBundle(
        val prefs: AppPrefsState,
        val profiles: List<ProfileConfigEntity>,
        val rules: List<BlacklistRuleEntity>,
        val members: List<GroupMemberEntity>,
        val voiceNotes: List<VoiceNoteEntity>
    )

    private data class AuxiliaryBundle(
        val voicemails: List<VoicemailEntity>,
        val logs: List<ScreeningLogEntity>,
        val contacts: ContactsSnapshot,
        val capabilities: CapabilityStatus,
        val now: ZonedDateTime
    )

    private data class AudioAndUiBundle(
        val recording: RecordingUiState,
        val playback: PlaybackUiState,
        val activeCall: ActiveCallBannerState,
        val simSummary: String?,
        val statusMsg: String?
    )

    private data class DialerBundle(
        val recentCalls: List<RecentCallEntry>,
        val dialerNumber: String
    )

    private val coreDbFlow = combine(
        container.preferences.state,
        profileDao.observeAll(),
        ruleDao.observeAllRules(),
        ruleDao.observeAllMembers(),
        voiceNoteDao.observeAll()
    ) { prefs, profiles, rules, members, voiceNotes ->
        CoreDbBundle(prefs, profiles, rules, members, voiceNotes)
    }

    private val auxiliaryFlow = combine(
        voicemailDao.observeAllNewestFirst(),
        logDao.observeRecent(40),
        contactsFlow,
        capabilitiesFlow,
        timeTickFlow
    ) { voicemails, logs, contacts, capabilities, now ->
        AuxiliaryBundle(voicemails, logs, contacts, capabilities, now)
    }

    private val audioUiFlow = combine(
        voiceNoteRecorder.state,
        playbackController.state,
        CallManagerInCallService.activeCallState,
        simulationSummaryFlow,
        statusMessageFlow
    ) { recording, playback, activeCall, simSummary, statusMsg ->
        AudioAndUiBundle(recording, playback, activeCall, simSummary, statusMsg)
    }

    private val dialerFlow = combine(
        recentCallsFlow,
        dialerNumberFlow
    ) { recents, number ->
        DialerBundle(recents, number)
    }

    val uiState: StateFlow<MainUiState> = combine(
        coreDbFlow,
        auxiliaryFlow,
        audioUiFlow,
        dialerFlow
    ) { core, aux, audio, dialer ->
        val resolved = ProfileScheduleResolver.resolve(core.prefs, core.profiles, aux.now)
        MainUiState(
            prefs = core.prefs,
            resolvedProfile = resolved,
            profiles = core.profiles,
            rules = core.rules,
            membersByRuleId = core.members.groupBy { it.ruleId },
            voiceNotes = core.voiceNotes,
            voicemails = aux.voicemails,
            recentLogs = aux.logs,
            recentCalls = dialer.recentCalls,
            dialerNumber = dialer.dialerNumber,
            contactsSnapshot = aux.contacts,
            capabilities = aux.capabilities,
            recordingState = audio.recording,
            playbackState = audio.playback,
            activeCallBanner = audio.activeCall,
            lastSimulationSummary = audio.simSummary,
            statusBannerMessage = audio.statusMsg
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = MainUiState()
    )

    init {
        viewModelScope.launch {
            AppDatabase.ensureSeeded(db)
            refreshCapabilitiesAndContacts()
        }
        viewModelScope.launch {
            while (true) {
                delay(30_000L)
                timeTickFlow.value = ZonedDateTime.now()
            }
        }
    }

    fun refreshCapabilitiesAndContacts() {
        capabilitiesFlow.value = PermissionAndRoleHelper.inspect(app)
        viewModelScope.launch {
            contactsFlow.value = container.contactsRepository.loadContactsSnapshot()
            recentCallsFlow.value = container.contactsRepository.loadRecentCallLog()
        }
    }

    fun setDialerNumber(number: String) {
        dialerNumberFlow.value = number
    }

    fun appendDialerChar(ch: Char) {
        dialerNumberFlow.value = dialerNumberFlow.value + ch
    }

    fun backspaceDialerChar() {
        val current = dialerNumberFlow.value
        if (current.isNotEmpty()) {
            dialerNumberFlow.value = current.dropLast(1)
        }
    }

    fun placeOutgoingCall(rawNumber: String) {
        val trimmed = rawNumber.trim()
        if (trimmed.isEmpty()) {
            statusMessageFlow.value = "Enter a phone number to call."
            return
        }
        val cap = PermissionAndRoleHelper.inspect(app)
        if (!cap.hasCallPhone) {
            statusMessageFlow.value = "Grant Phone / Call permission on Dashboard to place outgoing calls."
            return
        }
        val uri = Uri.fromParts("tel", trimmed, null)
        try {
            val telecomManager = app.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
            if (telecomManager != null && cap.hasCallPhone) {
                telecomManager.placeCall(uri, Bundle())
            } else {
                val intent = Intent(Intent.ACTION_CALL, uri).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                app.startActivity(intent)
            }
        } catch (e: SecurityException) {
            statusMessageFlow.value = "Call permission denied: ${e.message}"
        } catch (e: Exception) {
            statusMessageFlow.value = "Could not place call: ${e.message}"
        }
    }

    fun setSpeakerAssistForVoiceNotes(enabled: Boolean) {
        container.preferences.setSpeakerAssistForVoiceNotes(enabled)
    }

    fun clearStatusBanner() {
        statusMessageFlow.value = null
    }

    fun setMasterEnabled(enabled: Boolean) {
        container.preferences.setMasterEnabled(enabled)
        viewModelScope.launch {
            container.scheduler.evaluateAndScheduleNext()
            timeTickFlow.value = ZonedDateTime.now()
        }
    }

    fun enableAutoSchedule() {
        container.preferences.setAutoScheduleEnabled(true)
        viewModelScope.launch {
            container.scheduler.evaluateAndScheduleNext()
            timeTickFlow.value = ZonedDateTime.now()
        }
    }

    fun selectProfileManually(profileType: ProfileType) {
        container.preferences.setManualProfile(profileType)
        viewModelScope.launch {
            container.scheduler.evaluateAndScheduleNext()
            timeTickFlow.value = ZonedDateTime.now()
        }
    }

    fun updateProfileConfig(config: ProfileConfigEntity) {
        viewModelScope.launch {
            profileDao.upsert(config)
            container.scheduler.evaluateAndScheduleNext()
            timeTickFlow.value = ZonedDateTime.now()
            statusMessageFlow.value = "${config.type.displayName} schedule & settings saved."
        }
    }

    fun addSystemGroupToBlacklist(profileType: ProfileType, group: DeviceContactGroup) {
        if (profileType == ProfileType.WORK) return
        viewModelScope.launch {
            val rule = BlacklistRuleEntity(
                profileType = profileType.name,
                targetType = BlacklistTargetType.GROUP.name,
                targetKey = group.groupId,
                displayName = group.title,
                accountLabel = listOfNotNull(group.accountName, group.accountType)
                    .joinToString(" • ")
                    .ifBlank { null },
                voiceNoteId = null,
                customScheduleEnabled = false,
                activeDaysMask = DayMask.ALL_DAYS,
                startMinutes = 0,
                endMinutes = 23 * 60 + 59,
                isEnabled = true
            )
            val ruleId = ruleDao.upsert(rule)
            val members = container.contactsRepository.loadMembersForSystemGroup(group.groupId, ruleId)
            ruleDao.replaceMembersForRule(ruleId, members)
            statusMessageFlow.value =
                "Added group '${group.title}' (${members.size} synced numbers) to ${profileType.displayName}."
        }
    }

    fun addIndividualContactToBlacklist(profileType: ProfileType, contact: DeviceContact) {
        if (profileType == ProfileType.WORK) return
        viewModelScope.launch {
            val rule = BlacklistRuleEntity(
                profileType = profileType.name,
                targetType = BlacklistTargetType.CONTACT.name,
                targetKey = contact.normalizedNumber,
                displayName = contact.displayName,
                accountLabel = "Individual Contact (${contact.phoneNumber})",
                voiceNoteId = null,
                customScheduleEnabled = false,
                activeDaysMask = DayMask.ALL_DAYS,
                startMinutes = 0,
                endMinutes = 23 * 60 + 59,
                isEnabled = true
            )
            val ruleId = ruleDao.upsert(rule)
            val member = GroupMemberEntity(
                ruleId = ruleId,
                contactId = contact.contactId,
                displayName = contact.displayName,
                phoneNumber = contact.phoneNumber,
                normalizedNumber = contact.normalizedNumber
            )
            ruleDao.replaceMembersForRule(ruleId, listOf(member))
            statusMessageFlow.value = "Added '${contact.displayName}' to ${profileType.displayName} blacklist."
        }
    }

    fun createCustomFallbackGroup(
        profileType: ProfileType,
        groupTitle: String,
        selectedContacts: List<DeviceContact>
    ) {
        if (profileType == ProfileType.WORK || groupTitle.isBlank()) return
        viewModelScope.launch {
            val key = "local_${System.currentTimeMillis()}"
            val rule = BlacklistRuleEntity(
                profileType = profileType.name,
                targetType = BlacklistTargetType.GROUP.name,
                targetKey = key,
                displayName = groupTitle.trim(),
                accountLabel = "Custom App Group (One UI Fallback)",
                voiceNoteId = null,
                customScheduleEnabled = false,
                activeDaysMask = DayMask.ALL_DAYS,
                startMinutes = 0,
                endMinutes = 23 * 60 + 59,
                isEnabled = true
            )
            val ruleId = ruleDao.upsert(rule)
            val members = selectedContacts.map { contact ->
                GroupMemberEntity(
                    ruleId = ruleId,
                    contactId = contact.contactId,
                    displayName = contact.displayName,
                    phoneNumber = contact.phoneNumber,
                    normalizedNumber = contact.normalizedNumber
                )
            }
            ruleDao.replaceMembersForRule(ruleId, members)
            statusMessageFlow.value =
                "Created custom group '${groupTitle.trim()}' with ${members.size} contact(s)."
        }
    }

    fun resyncSystemGroupMembers(rule: BlacklistRuleEntity) {
        if (rule.targetKind != BlacklistTargetType.GROUP || rule.targetKey.startsWith("local_")) return
        viewModelScope.launch {
            val members = container.contactsRepository.loadMembersForSystemGroup(rule.targetKey, rule.id)
            ruleDao.replaceMembersForRule(rule.id, members)
            statusMessageFlow.value = "Re-synced '${rule.displayName}': ${members.size} member(s)."
        }
    }

    fun updateRuleVoiceNote(rule: BlacklistRuleEntity, voiceNoteId: Long?) {
        viewModelScope.launch {
            ruleDao.update(rule.copy(voiceNoteId = voiceNoteId))
        }
    }

    fun updateRuleSchedule(
        rule: BlacklistRuleEntity,
        customScheduleEnabled: Boolean,
        activeDaysMask: Int,
        startMinutes: Int,
        endMinutes: Int
    ) {
        viewModelScope.launch {
            ruleDao.update(
                rule.copy(
                    customScheduleEnabled = customScheduleEnabled,
                    activeDaysMask = activeDaysMask,
                    startMinutes = startMinutes,
                    endMinutes = endMinutes
                )
            )
            statusMessageFlow.value = "Updated schedule for '${rule.displayName}'."
        }
    }

    fun toggleRuleEnabled(rule: BlacklistRuleEntity, enabled: Boolean) {
        viewModelScope.launch {
            ruleDao.update(rule.copy(isEnabled = enabled))
        }
    }

    fun deleteRule(ruleId: Long) {
        viewModelScope.launch {
            ruleDao.deleteById(ruleId)
        }
    }

    fun startRecordingVoiceNote(note: VoiceNoteEntity) {
        playbackController.stop()
        val file = container.voiceNoteStorage.fileForSlot(note.slotNumber)
        voiceNoteRecorder.startRecording(note.id, file)
    }

    fun stopRecordingVoiceNote(note: VoiceNoteEntity) {
        val result = voiceNoteRecorder.stopRecording() ?: return
        viewModelScope.launch {
            val oldPath = note.filePath
            voiceNoteDao.update(
                note.copy(
                    filePath = result.file.absolutePath,
                    durationMs = result.durationMs,
                    updatedAt = System.currentTimeMillis()
                )
            )
            if (oldPath != result.file.absolutePath) {
                container.voiceNoteStorage.deleteFileIfExists(oldPath)
            }
            statusMessageFlow.value = "Saved recording for '${note.title}'."
        }
    }

    fun renameVoiceNote(note: VoiceNoteEntity, newTitle: String) {
        if (newTitle.isBlank()) return
        viewModelScope.launch {
            voiceNoteDao.update(note.copy(title = newTitle.trim(), updatedAt = System.currentTimeMillis()))
        }
    }

    fun clearVoiceNoteAudio(note: VoiceNoteEntity) {
        viewModelScope.launch {
            container.voiceNoteStorage.deleteFileIfExists(note.filePath)
            voiceNoteDao.update(note.copy(filePath = null, durationMs = 0L, updatedAt = System.currentTimeMillis()))
        }
    }

    fun addNewVoiceNoteSlot() {
        viewModelScope.launch {
            val nextSlot = voiceNoteDao.maxSlotNumber() + 1
            voiceNoteDao.insert(
                VoiceNoteEntity(
                    slotNumber = nextSlot,
                    title = "Slot $nextSlot — Custom Greeting",
                    isBuiltInSlot = false
                )
            )
        }
    }

    fun togglePlayAudio(filePath: String) {
        playbackController.togglePlay(filePath)
    }

    fun stopAudioPlayback() {
        playbackController.stop()
    }

    fun deleteVoicemail(voicemail: VoicemailEntity) {
        if (playbackController.state.value.playingPath == voicemail.filePath) {
            playbackController.stop()
        }
        viewModelScope.launch {
            container.voicemailStorage.deleteVoicemail(voicemail)
        }
    }

    fun markVoicemailRead(voicemail: VoicemailEntity) {
        if (voicemail.isRead) return
        viewModelScope.launch {
            container.voicemailStorage.markAsRead(voicemail.id)
        }
    }

    fun createSampleVoicemailForFifoTest(callerNumber: String, durationSeconds: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val file = container.voicemailStorage.createNewVoicemailFile(now)
            val existingRecorded = uiState.value.voiceNotes.firstOrNull { !it.filePath.isNullOrBlank() }?.filePath
            if (existingRecorded != null && File(existingRecorded).exists()) {
                File(existingRecorded).copyTo(file, overwrite = true)
            } else {
                file.writeText("Simulated voicemail audio sample at $now")
            }
            val durationMs = (durationSeconds.coerceIn(5, 120)) * 1000L
            val result = container.voicemailStorage.saveVoicemailWithFifoLimit(
                callerNumber = callerNumber.ifBlank { "+1 555-0199" },
                callerName = "Test Caller",
                profileType = uiState.value.resolvedProfile.activeProfile,
                ruleName = "FIFO 10-Message Test",
                file = file,
                durationMs = durationMs,
                createdAt = now,
                endedByMaxDurationCap = durationSeconds >= 120
            )
            statusMessageFlow.value = buildString {
                append("Saved test voicemail (${result.totalRetained}/10 in storage).")
                if (result.evictedOldestCount > 0) {
                    append(" FIFO evicted ${result.evictedOldestCount} oldest message(s).")
                }
            }
        }
    }

    fun simulateIncomingCall(rawNumber: String) {
        viewModelScope.launch {
            val state = uiState.value
            val now = ZonedDateTime.now()
            val activeProfile = state.resolvedProfile.activeProfile
            val profileCfg = state.profiles.firstOrNull { it.type == activeProfile }
            val lookup = container.contactsRepository.lookupCallerInContacts(rawNumber)
            val voiceNotesMap = state.voiceNotes.associateBy { it.id }

            val decision = CallScreeningEngine.evaluate(
                masterEnabled = state.prefs.masterEnabled,
                activeProfile = activeProfile,
                profileConfig = profileCfg,
                enabledRules = state.rules.filter { it.profile == activeProfile && it.isEnabled },
                membersByRuleId = state.membersByRuleId,
                voiceNotesById = voiceNotesMap,
                incomingNumber = rawNumber,
                isSavedContact = lookup.isSavedContact,
                now = now
            )

            val voiceTitle = when (decision) {
                is ScreeningDecision.RejectOrScreenWithVoiceNote -> decision.voiceNoteTitle
                is ScreeningDecision.SendUnknownToVoicemail -> decision.voiceNoteTitle
                else -> null
            }

            logDao.insert(
                ScreeningLogEntity(
                    timestamp = System.currentTimeMillis(),
                    callerNumber = rawNumber.ifBlank { "Private/Unknown" },
                    callerName = lookup.displayName,
                    profileType = activeProfile.name,
                    decision = "[TEST] ${decision::class.simpleName}",
                    reason = decision.reason,
                    voiceNoteTitle = voiceTitle
                )
            )

            when (decision) {
                is ScreeningDecision.RejectWithBusyTone -> BusyToneHelper.playBusyTonePreview()
                is ScreeningDecision.RejectOrScreenWithVoiceNote -> {
                    val path = voiceNotesMap[decision.voiceNoteId]?.filePath
                    if (!path.isNullOrBlank()) playbackController.play(path)
                }
                is ScreeningDecision.SendUnknownToVoicemail -> {
                    val path = decision.voiceNoteId?.let { voiceNotesMap[it]?.filePath }
                    if (!path.isNullOrBlank()) playbackController.play(path)
                }
                else -> Unit
            }

            simulationSummaryFlow.value = "${decision::class.simpleName}: ${decision.reason}"
        }
    }

    fun clearLogs() {
        viewModelScope.launch { logDao.clearAll() }
    }

    override fun onCleared() {
        super.onCleared()
        voiceNoteRecorder.release()
        playbackController.stop()
    }
}
