package com.vinodbala.callmanager.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.vinodbala.callmanager.model.DayMask
import com.vinodbala.callmanager.model.ProfileType
import com.vinodbala.callmanager.model.UnknownCallerAction

@Database(
    entities = [
        ProfileConfigEntity::class,
        VoiceNoteEntity::class,
        BlacklistRuleEntity::class,
        GroupMemberEntity::class,
        VoicemailEntity::class,
        ScreeningLogEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun profileConfigDao(): ProfileConfigDao
    abstract fun voiceNoteDao(): VoiceNoteDao
    abstract fun blacklistRuleDao(): BlacklistRuleDao
    abstract fun voicemailDao(): VoicemailDao
    abstract fun screeningLogDao(): ScreeningLogDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "vinodbala_call_manager.db"
                ).build().also { INSTANCE = it }
            }
        }

        suspend fun ensureSeeded(db: AppDatabase) {
            val profileDao = db.profileConfigDao()
            if (profileDao.count() == 0) {
                profileDao.insertAllIgnore(defaultProfiles())
            } else {
                // Ensure any missing enum profiles are always present
                profileDao.insertAllIgnore(defaultProfiles())
            }

            val voiceNoteDao = db.voiceNoteDao()
            if (voiceNoteDao.count() == 0) {
                voiceNoteDao.insertAllIgnore(defaultVoiceNoteSlots())
            }
        }

        fun defaultProfiles(): List<ProfileConfigEntity> = listOf(
            ProfileConfigEntity(
                profileType = ProfileType.WORK.name,
                scheduleEnabled = true,
                activeDaysMask = DayMask.WEEKDAYS,
                startMinutes = 9 * 60,
                endMinutes = 18 * 60,
                unknownCallerAction = UnknownCallerAction.ALLOW.name,
                unknownVoiceNoteId = null,
                priority = 0
            ),
            ProfileConfigEntity(
                profileType = ProfileType.HOME.name,
                scheduleEnabled = false,
                activeDaysMask = DayMask.ALL_DAYS,
                startMinutes = 18 * 60,
                endMinutes = 22 * 60,
                unknownCallerAction = UnknownCallerAction.ALLOW.name,
                unknownVoiceNoteId = null,
                priority = 1
            ),
            ProfileConfigEntity(
                profileType = ProfileType.MEETING.name,
                scheduleEnabled = false,
                activeDaysMask = DayMask.WEEKDAYS,
                startMinutes = 10 * 60,
                endMinutes = 11 * 60,
                unknownCallerAction = UnknownCallerAction.SILENCE_REJECT.name,
                unknownVoiceNoteId = null,
                priority = 2
            ),
            ProfileConfigEntity(
                profileType = ProfileType.VACATION.name,
                scheduleEnabled = false,
                activeDaysMask = DayMask.ALL_DAYS,
                startMinutes = 0,
                endMinutes = 23 * 60 + 59,
                unknownCallerAction = UnknownCallerAction.SEND_TO_VOICEMAIL.name,
                unknownVoiceNoteId = null,
                priority = 3
            ),
            ProfileConfigEntity(
                profileType = ProfileType.SLEEP.name,
                scheduleEnabled = false,
                activeDaysMask = DayMask.ALL_DAYS,
                startMinutes = 22 * 60 + 30,
                endMinutes = 6 * 60 + 30,
                unknownCallerAction = UnknownCallerAction.SILENCE_REJECT.name,
                unknownVoiceNoteId = null,
                priority = 4
            ),
            ProfileConfigEntity(
                profileType = ProfileType.CUSTOM.name,
                scheduleEnabled = false,
                activeDaysMask = DayMask.WEEKENDS,
                startMinutes = 9 * 60,
                endMinutes = 17 * 60,
                unknownCallerAction = UnknownCallerAction.ALLOW.name,
                unknownVoiceNoteId = null,
                priority = 5
            )
        )

        fun defaultVoiceNoteSlots(): List<VoiceNoteEntity> = listOf(
            VoiceNoteEntity(
                slotNumber = 1,
                title = "Slot 1 — Busy at Home",
                isBuiltInSlot = true
            ),
            VoiceNoteEntity(
                slotNumber = 2,
                title = "Slot 2 — In a Meeting",
                isBuiltInSlot = true
            ),
            VoiceNoteEntity(
                slotNumber = 3,
                title = "Slot 3 — On Vacation",
                isBuiltInSlot = true
            ),
            VoiceNoteEntity(
                slotNumber = 4,
                title = "Slot 4 — Sleeping (Quiet Hours)",
                isBuiltInSlot = true
            ),
            VoiceNoteEntity(
                slotNumber = 5,
                title = "Slot 5 — Custom Screening Greeting",
                isBuiltInSlot = true
            )
        )
    }
}
