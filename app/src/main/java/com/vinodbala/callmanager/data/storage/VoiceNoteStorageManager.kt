package com.vinodbala.callmanager.data.storage

import android.content.Context
import java.io.File

class VoiceNoteStorageManager(private val voiceNotesDir: File) {
    constructor(context: Context) : this(
        voiceNotesDir = File(context.applicationContext.filesDir, "voice_notes")
    )

    init {
        if (!voiceNotesDir.exists()) {
            voiceNotesDir.mkdirs()
        }
    }

    fun fileForSlot(slotNumber: Int, timestampMs: Long = System.currentTimeMillis()): File {
        if (!voiceNotesDir.exists()) {
            voiceNotesDir.mkdirs()
        }
        return File(voiceNotesDir, "voicenote_slot_${slotNumber}_${timestampMs}.m4a")
    }

    fun deleteFileIfExists(path: String?) {
        if (path.isNullOrBlank()) return
        runCatching {
            val file = File(path)
            if (file.exists()) {
                file.delete()
            }
        }
    }
}
