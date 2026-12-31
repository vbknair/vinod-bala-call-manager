package com.vinodbala.callmanager.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.media.ToneGenerator
import android.os.Build
import com.vinodbala.callmanager.data.storage.VoicemailStorageManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

data class RecordingUiState(
    val isRecording: Boolean = false,
    val activeSlotId: Long? = null,
    val elapsedMs: Long = 0L,
    val normalizedAmplitude: Float = 0f,
    val errorMessage: String? = null
)

data class PlaybackUiState(
    val playingPath: String? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L
)

class VoiceNoteRecorder(
    private val context: Context,
    private val scope: CoroutineScope
) {
    private var recorder: MediaRecorder? = null
    private var currentFile: File? = null
    private var startTimeMs: Long = 0L
    private var meterJob: Job? = null

    private val _state = MutableStateFlow(RecordingUiState())
    val state: StateFlow<RecordingUiState> = _state.asStateFlow()

    fun startRecording(slotId: Long, outputFile: File): Boolean {
        stopRecording()
        return try {
            outputFile.parentFile?.mkdirs()
            val mr = createMediaRecorder(context).apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioSamplingRate(44100)
                setAudioEncodingBitRate(128000)
                setMaxDuration(VoicemailStorageManager.MAX_VOICEMAIL_DURATION_MS.toInt())
                setOutputFile(outputFile.absolutePath)
                prepare()
                start()
            }
            recorder = mr
            currentFile = outputFile
            startTimeMs = System.currentTimeMillis()
            _state.value = RecordingUiState(
                isRecording = true,
                activeSlotId = slotId,
                elapsedMs = 0L,
                normalizedAmplitude = 0f
            )
            meterJob = scope.launch(Dispatchers.Main) {
                while (isActive && recorder != null) {
                    val amp = runCatching { (recorder?.maxAmplitude ?: 0) / 32767f }
                        .getOrDefault(0f)
                        .coerceIn(0f, 1f)
                    val elapsed = System.currentTimeMillis() - startTimeMs
                    _state.value = _state.value.copy(
                        elapsedMs = elapsed,
                        normalizedAmplitude = amp
                    )
                    delay(100L)
                }
            }
            true
        } catch (e: Exception) {
            releaseRecorder()
            _state.value = RecordingUiState(errorMessage = "Recording failed: ${e.message}")
            false
        }
    }

    fun stopRecording(): RecordedAudioResult? {
        meterJob?.cancel()
        meterJob = null
        val file = currentFile
        val elapsed = if (startTimeMs > 0L) System.currentTimeMillis() - startTimeMs else 0L
        val wasRecording = recorder != null

        runCatching { recorder?.stop() }
        releaseRecorder()
        currentFile = null
        startTimeMs = 0L
        _state.value = RecordingUiState()

        return if (wasRecording && file != null && file.exists() && file.length() > 0L) {
            RecordedAudioResult(file = file, durationMs = elapsed.coerceAtLeast(500L))
        } else {
            null
        }
    }

    private fun releaseRecorder() {
        runCatching { recorder?.reset() }
        runCatching { recorder?.release() }
        recorder = null
    }

    fun release() {
        stopRecording()
    }
}

data class RecordedAudioResult(
    val file: File,
    val durationMs: Long
)

class AudioPlaybackController(private val scope: CoroutineScope) {
    private var player: MediaPlayer? = null
    private var progressJob: Job? = null

    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    fun togglePlay(filePath: String) {
        val current = _state.value
        if (current.playingPath == filePath && current.isPlaying) {
            stop()
            return
        }
        play(filePath)
    }

    fun play(
        filePath: String,
        useCommunicationStream: Boolean = false,
        onCompleted: (() -> Unit)? = null
    ) {
        stop()
        val file = File(filePath)
        if (!file.exists()) {
            onCompleted?.invoke()
            return
        }
        try {
            val mp = MediaPlayer().apply {
                val usage = if (useCommunicationStream) {
                    AudioAttributes.USAGE_VOICE_COMMUNICATION
                } else {
                    AudioAttributes.USAGE_MEDIA
                }
                val contentType = if (useCommunicationStream) {
                    AudioAttributes.CONTENT_TYPE_SPEECH
                } else {
                    AudioAttributes.CONTENT_TYPE_MUSIC
                }
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(usage)
                        .setContentType(contentType)
                        .build()
                )
                setDataSource(filePath)
                setOnCompletionListener {
                    stop()
                    onCompleted?.invoke()
                }
                prepare()
                start()
            }
            player = mp
            _state.value = PlaybackUiState(
                playingPath = filePath,
                isPlaying = true,
                positionMs = 0L,
                durationMs = mp.duration.toLong().coerceAtLeast(0L)
            )
            progressJob = scope.launch(Dispatchers.Main) {
                while (isActive && player != null) {
                    val p = player ?: break
                    val isPlaying = runCatching { p.isPlaying }.getOrDefault(false)
                    if (!isPlaying) break
                    _state.value = _state.value.copy(
                        positionMs = runCatching { p.currentPosition.toLong() }.getOrDefault(0L),
                        durationMs = runCatching { p.duration.toLong() }.getOrDefault(0L)
                    )
                    delay(120L)
                }
            }
        } catch (_: Exception) {
            stop()
            onCompleted?.invoke()
        }
    }

    fun stop() {
        progressJob?.cancel()
        progressJob = null
        runCatching { player?.stop() }
        runCatching { player?.release() }
        player = null
        _state.value = PlaybackUiState()
    }
}

/**
 * Records incoming caller voicemail with an ironclad 2-minute (120,000 ms) maximum cap.
 * Triggers [onMaxDurationReached] at 2 minutes so InCallService can disconnect the call automatically.
 */
class VoicemailCallRecorder(
    private val context: Context,
    private val scope: CoroutineScope
) {
    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var startTimeMs: Long = 0L
    private var capJob: Job? = null
    private var completedFlag = false

    fun start(
        targetFile: File,
        preferVoiceCallSource: Boolean = true,
        onMaxDurationReached: (RecordedAudioResult?) -> Unit
    ): Boolean {
        stopInternal(endedByCap = false)
        completedFlag = false
        targetFile.parentFile?.mkdirs()

        val sourcesToTry = if (preferVoiceCallSource) {
            listOf(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                MediaRecorder.AudioSource.MIC
            )
        } else {
            listOf(MediaRecorder.AudioSource.MIC)
        }

        for (source in sourcesToTry) {
            val started = tryStartWithSource(
                source = source,
                targetFile = targetFile,
                onMaxDurationReached = onMaxDurationReached
            )
            if (started) {
                capJob = scope.launch(Dispatchers.Main) {
                    delay(VoicemailStorageManager.MAX_VOICEMAIL_DURATION_MS)
                    if (!completedFlag) {
                        completedFlag = true
                        val result = stopInternal(endedByCap = true)
                        onMaxDurationReached(result)
                    }
                }
                return true
            }
        }
        return false
    }

    private fun tryStartWithSource(
        source: Int,
        targetFile: File,
        onMaxDurationReached: (RecordedAudioResult?) -> Unit
    ): Boolean {
        return try {
            val mr = createMediaRecorder(context).apply {
                setAudioSource(source)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioSamplingRate(16000)
                setAudioEncodingBitRate(64000)
                setMaxDuration(VoicemailStorageManager.MAX_VOICEMAIL_DURATION_MS.toInt())
                setOnInfoListener { _, what, _ ->
                    if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED && !completedFlag) {
                        completedFlag = true
                        val result = stopInternal(endedByCap = true)
                        onMaxDurationReached(result)
                    }
                }
                setOutputFile(targetFile.absolutePath)
                prepare()
                start()
            }
            recorder = mr
            outputFile = targetFile
            startTimeMs = System.currentTimeMillis()
            true
        } catch (_: Exception) {
            runCatching { recorder?.reset() }
            runCatching { recorder?.release() }
            recorder = null
            false
        }
    }

    fun stopEarly(): RecordedAudioResult? {
        if (completedFlag) return null
        completedFlag = true
        return stopInternal(endedByCap = false)
    }

    private fun stopInternal(endedByCap: Boolean): RecordedAudioResult? {
        capJob?.cancel()
        capJob = null
        val file = outputFile
        val elapsed = if (startTimeMs > 0L) {
            (System.currentTimeMillis() - startTimeMs)
                .coerceIn(500L, VoicemailStorageManager.MAX_VOICEMAIL_DURATION_MS)
        } else {
            0L
        }
        val wasActive = recorder != null
        runCatching { recorder?.stop() }
        runCatching { recorder?.reset() }
        runCatching { recorder?.release() }
        recorder = null
        outputFile = null
        startTimeMs = 0L

        return if (wasActive && file != null && file.exists() && file.length() > 0L) {
            RecordedAudioResult(
                file = file,
                durationMs = if (endedByCap) VoicemailStorageManager.MAX_VOICEMAIL_DURATION_MS else elapsed
            )
        } else {
            null
        }
    }
}

object BusyToneHelper {
    fun playBusyTonePreview(durationMs: Long = 1600L) {
        try {
            val tg = ToneGenerator(AudioManager.STREAM_MUSIC, 80)
            tg.startTone(ToneGenerator.TONE_SUP_BUSY, durationMs.toInt())
        } catch (_: Exception) {
            // Ignore audio hardware errors on emulators/restricted devices
        }
    }

    fun playVoicemailBeep() {
        try {
            val tg = ToneGenerator(AudioManager.STREAM_VOICE_CALL, 85)
            tg.startTone(ToneGenerator.TONE_PROP_BEEP, 350)
        } catch (_: Exception) {
            // Ignore
        }
    }
}

@Suppress("DEPRECATION")
private fun createMediaRecorder(context: Context): MediaRecorder {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        MediaRecorder(context)
    } else {
        MediaRecorder()
    }
}
