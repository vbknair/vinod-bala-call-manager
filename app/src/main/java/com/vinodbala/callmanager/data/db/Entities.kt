package com.vinodbala.callmanager.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.vinodbala.callmanager.model.BlacklistTargetType
import com.vinodbala.callmanager.model.DayMask
import com.vinodbala.callmanager.model.ProfileType
import com.vinodbala.callmanager.model.UnknownCallerAction

@Entity(tableName = "profile_configs")
data class ProfileConfigEntity(
    @PrimaryKey
    val profileType: String,
    val scheduleEnabled: Boolean,
    val activeDaysMask: Int,
    val startMinutes: Int,
    val endMinutes: Int,
    val unknownCallerAction: String,
    val unknownVoiceNoteId: Long?,
    val priority: Int
) {
    val type: ProfileType
        get() = ProfileType.fromNameOrDefault(profileType)

    val unknownAction: UnknownCallerAction
        get() = UnknownCallerAction.fromNameOrDefault(unknownCallerAction)
}

@Entity(
    tableName = "voice_notes",
    indices = [Index(value = ["slotNumber"], unique = false)]
)
data class VoiceNoteEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val slotNumber: Int,
    val title: String,
    val filePath: String? = null,
    val durationMs: Long = 0L,
    val updatedAt: Long = System.currentTimeMillis(),
    val isBuiltInSlot: Boolean = true
) {
    val hasRecordedAudio: Boolean
        get() = !filePath.isNullOrBlank() && durationMs > 0L
}

@Entity(
    tableName = "blacklist_rules",
    foreignKeys = [
        ForeignKey(
            entity = VoiceNoteEntity::class,
            parentColumns = ["id"],
            childColumns = ["voiceNoteId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["profileType"]),
        Index(value = ["voiceNoteId"]),
        Index(value = ["profileType", "targetType", "targetKey"], unique = true)
    ]
)
data class BlacklistRuleEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val profileType: String,
    val targetType: String,
    val targetKey: String,
    val displayName: String,
    val accountLabel: String? = null,
    val voiceNoteId: Long? = null,
    val customScheduleEnabled: Boolean = false,
    val activeDaysMask: Int = DayMask.ALL_DAYS,
    val startMinutes: Int = 0,
    val endMinutes: Int = 23 * 60 + 59,
    val isEnabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
) {
    val profile: ProfileType
        get() = ProfileType.fromNameOrDefault(profileType)

    val targetKind: BlacklistTargetType
        get() = if (targetType == BlacklistTargetType.CONTACT.name) {
            BlacklistTargetType.CONTACT
        } else {
            BlacklistTargetType.GROUP
        }
}

@Entity(
    tableName = "group_members",
    foreignKeys = [
        ForeignKey(
            entity = BlacklistRuleEntity::class,
            parentColumns = ["id"],
            childColumns = ["ruleId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["ruleId"]),
        Index(value = ["normalizedNumber"])
    ]
)
data class GroupMemberEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val ruleId: Long,
    val contactId: String?,
    val displayName: String,
    val phoneNumber: String,
    val normalizedNumber: String
)

@Entity(
    tableName = "voicemails",
    indices = [Index(value = ["createdAt"])]
)
data class VoicemailEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val callerNumber: String,
    val callerName: String?,
    val profileType: String,
    val ruleName: String?,
    val filePath: String,
    val durationMs: Long,
    val createdAt: Long,
    val isRead: Boolean = false,
    val endedByMaxDurationCap: Boolean = false
)

@Entity(
    tableName = "screening_logs",
    indices = [Index(value = ["timestamp"])]
)
data class ScreeningLogEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val timestamp: Long,
    val callerNumber: String,
    val callerName: String?,
    val profileType: String,
    val decision: String,
    val reason: String,
    val voiceNoteTitle: String? = null
)

data class BlacklistRuleWithDetails(
    val rule: BlacklistRuleEntity,
    val memberCount: Int,
    val voiceNoteTitle: String?
)
