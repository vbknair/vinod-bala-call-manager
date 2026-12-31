package com.vinodbala.callmanager.service

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.telecom.Call
import android.telecom.InCallService
import android.telecom.VideoProfile
import androidx.core.app.NotificationCompat
import com.vinodbala.callmanager.CallManagerApp
import com.vinodbala.callmanager.R
import com.vinodbala.callmanager.audio.AudioPlaybackController
import com.vinodbala.callmanager.audio.BusyToneHelper
import com.vinodbala.callmanager.audio.VoicemailCallRecorder
import com.vinodbala.callmanager.data.storage.VoicemailStorageManager
import com.vinodbala.callmanager.engine.PendingCallRegistry
import com.vinodbala.callmanager.model.PendingScreenedCallInfo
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
    val statusText: String = "",
    val isScreeningVoicemail: Boolean = false
)

/**
 * Handles active calls ONLY when Vinod Bala's Call Manager is granted ROLE_DIALER (Default Phone App).
 *
 * Capabilities & Samsung Galaxy S24 Ultra / One UI Reality:
 * - Can answer screened calls automatically, route audio, play outgoing voice notes (or TTS fallback),
 *   record up to 2 minutes (120,000 ms) of voicemail, and programmatically call Call.disconnect().
 * - Standard Android/One UI prevents third-party apps from injecting audio directly into raw cellular
 *   uplink hardware without system-privileged permissions; AudioPlaybackController uses
 *   USAGE_VOICE_COMMUNICATION / speaker-mic routing as the documented standard Android path.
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

    override fun onCreate() {
        super.onCreate()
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
        if (calls.isEmpty()) {
            _activeCallState.value = ActiveCallBannerState()
            runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        }
    }

    private fun handleScreenedIncomingCall(call: Call, info: PendingScreenedCallInfo) {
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
            statusText = "Playing '${info.voiceNoteTitle ?: "Greeting"}' (${info.profileType.displayName})",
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
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audioManager.mode = AudioManager.MODE_IN_COMMUNICATION

        val voiceNotePath = info.voiceNoteFilePath
        if (!voiceNotePath.isNullOrBlank() && File(voiceNotePath).exists()) {
            playbackController.play(
                filePath = voiceNotePath,
                useCommunicationStream = true
            ) {
                beginTwoMinuteVoicemailCapture(call, info, callerDisplay)
            }
        } else {
            // Fallback to spoken TTS prompt if the assigned Voice Note slot has no recording yet
            val spokenGreeting = "Hello, the person you are calling is currently in ${info.profileType.displayName} mode. Please leave a message after the tone, up to two minutes."
            speakGreetingWithTts(spokenGreeting) {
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
            call.disconnect()
            return
        }

        val app = applicationContext as? CallManagerApp ?: return
        val targetFile = app.container.voicemailStorage.createNewVoicemailFile()
        currentVoicemailFile = targetFile

        BusyToneHelper.playVoicemailBeep()
        updateNotification("Recording Voicemail (max 2:00)", "Caller: $callerDisplay")
        _activeCallState.value = ActiveCallBannerState(
            hasActiveCall = true,
            callerLabel = callerDisplay,
            statusText = "Recording voicemail (auto-disconnects at 02:00)",
            isScreeningVoicemail = true
        )

        val started = voicemailRecorder.start(
            targetFile = targetFile,
            preferVoiceCallSource = true
        ) { capResult ->
            // Called strictly at 2 minutes (120,000 ms) if caller did not hang up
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
            // Could not open recorder on this device/OS state; disconnect cleanly after greeting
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
        val display = call.details?.contactDisplayName
            ?: call.details?.callerDisplayName
            ?: rawNumber.ifBlank { "Active Call" }

        activeCallRef = call
        _activeCallState.value = ActiveCallBannerState(
            hasActiveCall = true,
            callerLabel = display,
            statusText = if (isIncomingRinging(call)) "Incoming call (not blocked)" else "Call in progress",
            isScreeningVoicemail = false
        )

        val callback = object : Call.Callback() {
            override fun onStateChanged(call: Call, state: Int) {
                val status = when (state) {
                    Call.STATE_RINGING -> "Incoming call — ringing normally"
                    Call.STATE_ACTIVE -> "Call active"
                    Call.STATE_DISCONNECTED -> "Disconnected"
                    else -> "Call state: $state"
                }
                _activeCallState.value = _activeCallState.value.copy(statusText = status)
            }
        }
        activeCallbacks[call] = callback
        call.registerCallback(callback)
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
    }

    companion object {
        private const val NOTIFICATION_ID_ACTIVE = 7001
        private const val NOTIFICATION_ID_SAVED = 7002

        private val _activeCallState = MutableStateFlow(ActiveCallBannerState())
        val activeCallState: StateFlow<ActiveCallBannerState> = _activeCallState.asStateFlow()

        @Volatile
        private var activeCallRef: Call? = null

        fun answerActiveCallIfRinging() {
            runCatching { activeCallRef?.answer(VideoProfile.STATE_AUDIO_ONLY) }
        }

        fun disconnectActiveCall() {
            runCatching { activeCallRef?.disconnect() }
        }
    }
}
