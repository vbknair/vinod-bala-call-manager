package com.vinodbala.callmanager.data.storage

import android.content.Context
import com.vinodbala.callmanager.data.db.VoicemailDao
import com.vinodbala.callmanager.data.db.VoicemailEntity
import com.vinodbala.callmanager.model.ProfileType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Enforces strict voicemail rules:
 * 1) Maximum voicemail recording duration = 2 minutes (120,000 ms).
 * 2) Strict FIFO retention limit = maximum 10 saved messages in phone storage.
 *    On the 11th saved message, the oldest saved voicemail (DB row + local audio file)
 *    is automatically deleted.
 */
class VoicemailStorageManager(
    private val voicemailDao: VoicemailDao,
    private val voicemailDirectory: File
) {
    constructor(context: Context, voicemailDao: VoicemailDao) : this(
        voicemailDao = voicemailDao,
        voicemailDirectory = File(context.applicationContext.filesDir, "voicemails")
    )

    private val mutex = Mutex()

    init {
        if (!voicemailDirectory.exists()) {
            voicemailDirectory.mkdirs()
        }
    }

    fun createNewVoicemailFile(timestampMs: Long = System.currentTimeMillis()): File {
        if (!voicemailDirectory.exists()) {
            voicemailDirectory.mkdirs()
        }
        return File(voicemailDirectory, "vm_${timestampMs}.m4a")
    }

    suspend fun saveVoicemailWithFifoLimit(
        callerNumber: String,
        callerName: String?,
        profileType: ProfileType,
        ruleName: String?,
        file: File,
        durationMs: Long,
        createdAt: Long = System.currentTimeMillis(),
        endedByMaxDurationCap: Boolean = false
    ): VoicemailSaveResult = mutex.withLock {
        withContext(Dispatchers.IO) {
            val clampedDurationMs = durationMs.coerceIn(0L, MAX_VOICEMAIL_DURATION_MS)
            val entity = VoicemailEntity(
                callerNumber = callerNumber,
                callerName = callerName,
                profileType = profileType.name,
                ruleName = ruleName,
                filePath = file.absolutePath,
                durationMs = clampedDurationMs,
                createdAt = createdAt,
                isRead = false,
                endedByMaxDurationCap = endedByMaxDurationCap
            )
            val insertedId = voicemailDao.insert(entity)

            val allOldestFirst = voicemailDao.getAllOldestFirst()
            val deletedCount = if (allOldestFirst.size > MAX_VOICEMAIL_MESSAGES) {
                val excess = allOldestFirst.size - MAX_VOICEMAIL_MESSAGES
                val toDelete = allOldestFirst.take(excess)
                toDelete.forEach { old ->
                    runCatching {
                        val oldFile = File(old.filePath)
                        if (oldFile.exists()) {
                            oldFile.delete()
                        }
                    }
                }
                voicemailDao.deleteByIds(toDelete.map { it.id })
                toDelete.size
            } else {
                0
            }

            VoicemailSaveResult(
                savedId = insertedId,
                totalRetained = (allOldestFirst.size - deletedCount).coerceAtMost(MAX_VOICEMAIL_MESSAGES),
                evictedOldestCount = deletedCount
            )
        }
    }

    suspend fun deleteVoicemail(voicemail: VoicemailEntity) = mutex.withLock {
        withContext(Dispatchers.IO) {
            runCatching {
                val file = File(voicemail.filePath)
                if (file.exists()) file.delete()
            }
            voicemailDao.deleteById(voicemail.id)
        }
    }

    suspend fun markAsRead(id: Long) = withContext(Dispatchers.IO) {
        voicemailDao.markAsRead(id)
    }

    companion object {
        const val MAX_VOICEMAIL_MESSAGES = 10
        const val MAX_VOICEMAIL_DURATION_MS = 120_000L // 2 minutes strict cap
    }
}

data class VoicemailSaveResult(
    val savedId: Long,
    val totalRetained: Int,
    val evictedOldestCount: Int
)
