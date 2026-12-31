package com.vinodbala.callmanager.service

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Build
import android.os.OutcomeReceiver
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.CallEndpoint
import android.telecom.CallEndpointException
import android.telecom.InCallService
import android.telecom.VideoProfile
import androidx.core.app.NotificationCompat
import com.vinodbala.callmanager.CallManagerApp
import com.vinodbala.callmanager.InCallActivity
import com.vinodbala.callmanager.R
import com.vinodbala.callmanager.audio.AudioPlaybackController
import com.vinodbala.callmanager.audio.BusyToneHelper
import com.vinodbala.callmanager.audio.VoicemailCallRecorder
import com.vinodbala.callmanager.data.storage.VoicemailStorageManager
import com.vinodbala.callmanager.engine.PendingCallRegistry
import com.vinodbala.callmanager.model.PendingScreenedCallInfo
import com.vinodbala.callmanager.model.ProfileType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

data class ActiveCallBannerState(
    val hasActiveCall: Boolean = false,
    val callerLabel: String = "",
    val callerNumber: String = "",
    val statusText: String = "",
    val callState: Int = Call.STATE_NEW,
    val connectTimeMillis: Long = 0L,
    val isIncomingRinging: Boolean = false,
    val isOutgoing: Boolean = false,
    val isMuted: Boolean = false,
    val isSpeakerOn: Boolean = false,
    val isBluetoothOn: Boolean = false,
    val isOnHold: Boolean = false,
    val canHold: Boolean = false,
    val isScreeningVoicemail: Boolean = false
)

/**
 * Full InCallService supporting:
 * 1) Normal Dialer call UI (incoming & outgoing calls, Answer, Decline, Mute, Speaker, Hold, DTMF).
 * 2) Screened Voice Note playback + 2-minute capped voicemail recording + automatic Call.disconnect().
 */
class CallManagerInCallService : InCallService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var playbackController: AudioPlaybackController
    private lateinit var voicemailRecorder: VoicemailCallRecorder

    private val activeCallbacks = mutableMapOf<Call, Call.Callback>()
    private var currentTts: TextToSpeech? = null
    private var currentScreenedCall: Call? = null
    private var currentVoicemailFile: File? = null
    private var currentScreeningInfo: PendingScreenedCallInfo? = null
    private var availableEndpoints: List<CallEndpoint> = emptyList()

    override fun onCreate() {
        super.onCreate()
        serviceInstance = this
        playbackController = AudioPlaybackController(serviceScope)
        voicemailRecorder = VoicemailCallRecorder(this, serviceScope)
    }

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        val rawNumber = call.details?.handle?.schemeSpecificPart.orEmpty()
        val pendingInfo = PendingCallRegistry.consumeForNumber(rawNumber)

        if (pendingInfo != null && isIncomingRinging(call)) {
            handleScreenedIncomingCall(call, pendingInfo)
        } else {
            attachStandardCallObserver(call, rawNumber)
            launchInCallUi()
        }
    }

    override fun onCallRemoved(call: Call) {
        super.onCallRemoved(call)
        activeCallbacks.remove(call)?.let { callback ->
            runCatching { call.unregisterCallback(callback) }
        }
        if (call == currentScreenedCall) {
            finalizeVoicemailRecording(endedByMaxCap = false)
            cleanupCallAudio()
            currentScreenedCall = null
        }
        if (call == activeCallRef) {
            activeCallRef = calls.firstOrNull { it != call }
        }
        if (calls.isEmpty()) {
            _activeCallState.value = ActiveCallBannerState()
            runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        } else {
            activeCallRef?.let { updateStandardState(it) }
        }
    }

    @Suppress("DEPRECATION")
    @Deprecated("Deprecated in Java")
    override fun onCallAudioStateChanged(audioState: CallAudioState?) {
        super.onCallAudioStateChanged(audioState)
        if (audioState == null) return
        _activeCallState.value = _activeCallState.value.copy(
            isMuted = audioState.isMuted,
            isSpeakerOn = audioState.route == CallAudioState.ROUTE_SPEAKER,
            isBluetoothOn = audioState.route == CallAudioState.ROUTE_BLUETOOTH
        )
    }

    override fun onCallEndpointChanged(callEndpoint: CallEndpoint) {
        super.onCallEndpointChanged(callEndpoint)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            _activeCallState.value = _activeCallState.value.copy(
                isSpeakerOn = callEndpoint.endpointType == CallEndpoint.TYPE_SPEAKER,
                isBluetoothOn = callEndpoint.endpointType == CallEndpoint.TYPE_BLUETOOTH
            )
        }
    }

    override fun onAvailableCallEndpointsChanged(availableEndpoints: MutableList<CallEndpoint>) {
        super.onAvailableCallEndpointsChanged(availableEndpoints)
        this.availableEndpoints = availableEndpoints.toList()
    }

    override fun onMuteStateChanged(isMuted: Boolean) {
        super.onMuteStateChanged(isMuted)
        _activeCallState.value = _activeCallState.value.copy(isMuted = isMuted)
    }

    private fun handleScreenedIncomingCall(call: Call, info: PendingScreenedCallInfo) {
        activeCallRef = call
        currentScreenedCall = call
        currentScreeningInfo = info
        val display = info.callerName ?: info.rawNumber.ifBlank { "Unknown Caller" }

        runCatching {
            startForeground(
                NOTIFICATION_ID_ACTIVE,
                buildNotification("Screening call from $display", "Playing outgoing greeting...")
            )
        }
        _activeCallState.value = ActiveCallBannerState(
            hasActiveCall = true,
            callerLabel = display,
            callerNumber = info.rawNumber,
            statusText = "Playing '${info.voiceNoteTitle ?: "Greeting"}' (${info.profileType.displayName})",
            callState = currentStateOf(call),
            isIncomingRinging = false,
            isScreeningVoicemail = true
        )

        val callback = object : Call.Callback() {
            private var greetingStarted = false

            override fun onStateChanged(call: Call, state: Int) {
                when (state) {
                    Call.STATE_ACTIVE -> {
                        if (!greetingStarted) {
                            greetingStarted = true
                            playGreetingThenRecordVoicemail(call, info, display)
                        }
                    }

                    Call.STATE_DISCONNECTED -> {
                        finalizeVoicemailRecording(endedByMaxCap = false)
                        cleanupCallAudio()
                    }
                }
            }
        }
        activeCallbacks[call] = callback
        call.registerCallback(callback)
        call.answer(VideoProfile.STATE_AUDIO_ONLY)
    }

    private fun playGreetingThenRecordVoicemail(
        call: Call,
        info: PendingScreenedCallInfo,
        callerDisplay: String
    ) {
        val app = applicationContext as? CallManagerApp
        val speakerAssist = app?.container?.preferences?.getCurrentState()?.speakerAssistForVoiceNotes ?: true

        val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
        if (speakerAssist) {
            setSpeakerRoute(true)
        }

        val voiceNotePath = info.voiceNoteFilePath
        if (!voiceNotePath.isNullOrBlank() && File(voiceNotePath).exists()) {
            playbackController.play(
                filePath = voiceNotePath,
                useCommunicationStream = true
            ) {
                if (speakerAssist) setSpeakerRoute(false)
                beginTwoMinuteVoicemailCapture(call, info, callerDisplay)
            }
        } else {
            val spokenGreeting =
                "Hello, the person you are calling is currently in ${info.profileType.displayName} mode. Please leave a message after the tone, up to two minutes."
            speakGreetingWithTts(spokenGreeting) {
                if (speakerAssist) setSpeakerRoute(false)
                beginTwoMinuteVoicemailCapture(call, info, callerDisplay)
            }
        }
    }

    private fun beginTwoMinuteVoicemailCapture(
        call: Call,
        info: PendingScreenedCallInfo,
        callerDisplay: String
    ) {
        if (currentStateOf(call) == Call.STATE_DISCONNECTED || !info.recordVoicemail) {
            runCatching { call.disconnect() }
            return
        }

        val app = applicationContext as? CallManagerApp ?: return
        val targetFile = app.container.voicemailStorage.createNewVoicemailFile()
        currentVoicemailFile = targetFile

        BusyToneHelper.playVoicemailBeep()
        updateNotification("Recording Voicemail (max 2:00)", "Caller: $callerDisplay")
        _activeCallState.value = _activeCallState.value.copy(
            hasActiveCall = true,
            callerLabel = callerDisplay,
            statusText = "Recording voicemail (auto-disconnects at 02:00)",
            callState = Call.STATE_ACTIVE,
            connectTimeMillis = System.currentTimeMillis(),
            isScreeningVoicemail = true
        )

        val started = voicemailRecorder.start(
            targetFile = targetFile,
            preferVoiceCallSource = true
        ) { capResult ->
            serviceScope.launch {
                saveVoicemailIfRecorded(
                    app = app,
                    info = info,
                    file = capResult?.file ?: currentVoicemailFile,
                    durationMs = capResult?.durationMs ?: VoicemailStorageManager.MAX_VOICEMAIL_DURATION_MS,
                    endedByMaxCap = true
                )
                currentVoicemailFile = null
                currentScreeningInfo = null
                cleanupCallAudio()
                runCatching { call.disconnect() }
            }
        }

        if (!started) {
            runCatching { call.disconnect() }
        }
    }

    private fun finalizeVoicemailRecording(endedByMaxCap: Boolean) {
        val info = currentScreeningInfo ?: return
        val result = voicemailRecorder.stopEarly()
        val file = result?.file ?: currentVoicemailFile
        currentScreeningInfo = null
        currentVoicemailFile = null

        val app = applicationContext as? CallManagerApp ?: return
        if (file != null && file.exists() && file.length() > 0L) {
            serviceScope.launch {
                saveVoicemailIfRecorded(
                    app = app,
                    info = info,
                    file = file,
                    durationMs = result?.durationMs ?: 1000L,
                    endedByMaxCap = endedByMaxCap
                )
            }
        }
    }

    private suspend fun saveVoicemailIfRecorded(
        app: CallManagerApp,
        info: PendingScreenedCallInfo,
        file: File?,
        durationMs: Long,
        endedByMaxCap: Boolean
    ) {
        if (file == null || !file.exists() || file.length() <= 0L) return
        val saveResult = app.container.voicemailStorage.saveVoicemailWithFifoLimit(
            callerNumber = info.rawNumber.ifBlank { "Unknown" },
            callerName = info.callerName,
            profileType = info.profileType,
            ruleName = info.ruleName,
            file = file,
            durationMs = durationMs,
            endedByMaxDurationCap = endedByMaxCap
        )
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val note = NotificationCompat.Builder(this, CallManagerApp.CHANNEL_SCREENING)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("New Voicemail Saved (${saveResult.totalRetained}/10)")
            .setContentText(
                buildString {
                    append(info.callerName ?: info.rawNumber.ifBlank { "Unknown" })
                    if (endedByMaxCap) append(" • Auto-disconnected at 2:00 limit")
                    if (saveResult.evictedOldestCount > 0) append(" • Oldest message rotated out")
                }
            )
            .setAutoCancel(true)
            .build()
        nm.notify(NOTIFICATION_ID_SAVED, note)
    }

    private fun attachStandardCallObserver(call: Call, rawNumber: String) {
        activeCallRef = call
        updateStandardState(call)

        // Lookup contact name asynchronously if Telecom didn't populate contactDisplayName
        val app = applicationContext as? CallManagerApp
        if (app != null && rawNumber.isNotBlank() && call.details?.contactDisplayName.isNullOrBlank()) {
            serviceScope.launch {
                val lookup = app.container.contactsRepository.lookupCallerInContacts(rawNumber)
                if (!lookup.displayName.isNullOrBlank() && call == activeCallRef) {
                    _activeCallState.value = _activeCallState.value.copy(
                        callerLabel = lookup.displayName
                    )
                }
            }
        }

        val callback = object : Call.Callback() {
            override fun onStateChanged(call: Call, state: Int) {
                if (call == activeCallRef) {
                    updateStandardState(call)
                }
            }

            override fun onDetailsChanged(call: Call, details: Call.Details?) {
                if (call == activeCallRef) {
                    updateStandardState(call)
                }
            }
        }
        activeCallbacks[call] = callback
        call.registerCallback(callback)
    }

    private fun updateStandardState(call: Call) {
        val details = call.details
        val rawNumber = details?.handle?.schemeSpecificPart.orEmpty()
        val display = details?.contactDisplayName?.takeIf { it.isNotBlank() }
            ?: details?.callerDisplayName?.takeIf { it.isNotBlank() }
            ?: _activeCallState.value.callerLabel.takeIf { it.isNotBlank() && _activeCallState.value.callerNumber == rawNumber }
            ?: rawNumber.ifBlank { "Unknown Number" }

        val state = currentStateOf(call)
        val status = when (state) {
            Call.STATE_RINGING -> "Incoming call"
            Call.STATE_DIALING -> "Dialing..."
            Call.STATE_CONNECTING -> "Connecting..."
            Call.STATE_ACTIVE -> "Call active"
            Call.STATE_HOLDING -> "On hold"
            Call.STATE_DISCONNECTING -> "Ending call..."
            Call.STATE_DISCONNECTED -> "Disconnected"
            else -> "Call in progress"
        }

        val isOutgoing = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            details?.callDirection == Call.Details.DIRECTION_OUTGOING
        } else {
            state == Call.STATE_DIALING || state == Call.STATE_CONNECTING
        }

        val canHold = details?.can(Call.Details.CAPABILITY_HOLD) == true ||
            details?.can(Call.Details.CAPABILITY_SUPPORT_HOLD) == true

        _activeCallState.value = _activeCallState.value.copy(
            hasActiveCall = state != Call.STATE_DISCONNECTED,
            callerLabel = display,
            callerNumber = rawNumber,
            statusText = status,
            callState = state,
            connectTimeMillis = details?.connectTimeMillis ?: 0L,
            isIncomingRinging = state == Call.STATE_RINGING,
            isOutgoing = isOutgoing,
            isOnHold = state == Call.STATE_HOLDING,
            canHold = canHold,
            isScreeningVoicemail = false
        )

        val openCallIntent = PendingIntent.getActivity(
            this,
            9001,
            Intent(this, InCallActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        runCatching {
            val notif = NotificationCompat.Builder(this, CallManagerApp.CHANNEL_INCALL)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(display)
                .setContentText(status)
                .setContentIntent(openCallIntent)
                .setOngoing(true)
                .build()
            startForeground(NOTIFICATION_ID_ACTIVE, notif)
        }
    }

    private fun launchInCallUi() {
        val intent = Intent(this, InCallActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        runCatching { startActivity(intent) }
    }

    private fun setSpeakerRoute(enableSpeaker: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val targetType = if (enableSpeaker) CallEndpoint.TYPE_SPEAKER else CallEndpoint.TYPE_EARPIECE
            val endpoint = availableEndpoints.firstOrNull { it.endpointType == targetType }
            if (endpoint != null) {
                requestCallEndpointChange(
                    endpoint,
                    mainExecutor,
                    object : OutcomeReceiver<Void, CallEndpointException> {
                        override fun onResult(result: Void?) {}
                        override fun onError(error: CallEndpointException) {}
                    }
                )
                return
            }
        }
        @Suppress("DEPRECATION")
        setAudioRoute(
            if (enableSpeaker) CallAudioState.ROUTE_SPEAKER else CallAudioState.ROUTE_WIRED_OR_EARPIECE
        )
    }

    private fun speakGreetingWithTts(text: String, onDone: () -> Unit) {
        var ttsRef: TextToSpeech? = null
        ttsRef = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                ttsRef?.language = Locale.getDefault()
                ttsRef?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {}
                    override fun onDone(utteranceId: String?) {
                        serviceScope.launch { onDone() }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        serviceScope.launch { onDone() }
                    }
                })
                ttsRef?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "screening_greeting")
            } else {
                serviceScope.launch { onDone() }
            }
        }
        currentTts = ttsRef
    }

    private fun cleanupCallAudio() {
        playbackController.stop()
        runCatching { currentTts?.stop(); currentTts?.shutdown() }
        currentTts = null
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        runCatching { audioManager?.mode = AudioManager.MODE_NORMAL }
    }

    private fun isIncomingRinging(call: Call): Boolean {
        return currentStateOf(call) == Call.STATE_RINGING
    }

    @Suppress("DEPRECATION")
    private fun currentStateOf(call: Call): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            call.details?.state ?: Call.STATE_NEW
        } else {
            call.state
        }
    }

    private fun buildNotification(title: String, body: String): Notification {
        return NotificationCompat.Builder(this, CallManagerApp.CHANNEL_INCALL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setOngoing(true)
            .build()
    }

    private fun updateNotification(title: String, body: String) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID_ACTIVE, buildNotification(title, body))
    }

    override fun onDestroy() {
        super.onDestroy()
        cleanupCallAudio()
        serviceScope.cancel()
        activeCallRef = null
        serviceInstance = null
    }

    companion object {
        private const val NOTIFICATION_ID_ACTIVE = 7001
        private const val NOTIFICATION_ID_SAVED = 7002

        private val _activeCallState = MutableStateFlow(ActiveCallBannerState())
        val activeCallState: StateFlow<ActiveCallBannerState> = _activeCallState.asStateFlow()

        @Volatile
        private var activeCallRef: Call? = null

        @Volatile
        private var serviceInstance: CallManagerInCallService? = null

        fun answerActiveCallIfRinging() {
            runCatching { activeCallRef?.answer(VideoProfile.STATE_AUDIO_ONLY) }
        }

        fun declineOrDisconnectActiveCall() {
            val call = activeCallRef ?: return
            val state = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                call.details?.state
            } else {
                @Suppress("DEPRECATION")
                call.state
            }
            if (state == Call.STATE_RINGING) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    runCatching { call.reject(Call.REJECT_REASON_DECLINED) }
                } else {
                    @Suppress("DEPRECATION")
                    runCatching { call.reject(false, null) }
                }
            } else {
                runCatching { call.disconnect() }
            }
        }

        fun disconnectActiveCall() = declineOrDisconnectActiveCall()

        fun toggleMute() {
            val svc = serviceInstance ?: return
            val next = !_activeCallState.value.isMuted
            runCatching {
                svc.setMuted(next)
                _activeCallState.value = _activeCallState.value.copy(isMuted = next)
            }
        }

        fun toggleSpeaker() {
            val svc = serviceInstance ?: return
            val next = !_activeCallState.value.isSpeakerOn
            runCatching {
                svc.setSpeakerRoute(next)
                _activeCallState.value = _activeCallState.value.copy(isSpeakerOn = next)
            }
        }

        fun toggleHold() {
            val call = activeCallRef ?: return
            if (_activeCallState.value.isOnHold) {
                runCatching { call.unhold() }
            } else {
                runCatching { call.hold() }
            }
        }

        fun playDtmf(digit: Char) {
            val call = activeCallRef ?: return
            runCatching {
                call.playDtmfTone(digit)
                call.stopDtmfTone()
            }
        }

        fun sendRingingCallToVoicemailScreening(
            profileType: ProfileType,
            voiceNoteId: Long?,
            voiceNoteTitle: String?,
            voiceNoteFilePath: String?
        ) {
            val svc = serviceInstance ?: return
            val call = activeCallRef ?: return
            val rawNumber = call.details?.handle?.schemeSpecificPart.orEmpty()
            val info = PendingScreenedCallInfo(
                normalizedNumber = rawNumber,
                rawNumber = rawNumber,
                callerName = _activeCallState.value.callerLabel.takeIf { it.isNotBlank() },
                profileType = profileType,
                ruleName = "Manual Voicemail Screen",
                voiceNoteId = voiceNoteId,
                voiceNoteFilePath = voiceNoteFilePath,
                voiceNoteTitle = voiceNoteTitle,
                recordVoicemail = true,
                createdAtMs = System.currentTimeMillis()
            )
            svc.handleScreenedIncomingCall(call, info)
        }
    }
}
