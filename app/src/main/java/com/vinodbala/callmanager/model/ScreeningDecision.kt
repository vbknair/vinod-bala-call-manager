package com.vinodbala.callmanager.model

sealed class ScreeningDecision {
    abstract val profileType: ProfileType
    abstract val reason: String

    data class Allow(
        override val profileType: ProfileType,
        override val reason: String
    ) : ScreeningDecision()

    data class RejectWithBusyTone(
        override val profileType: ProfileType,
        val matchedRuleName: String,
        override val reason: String
    ) : ScreeningDecision()

    data class RejectOrScreenWithVoiceNote(
        override val profileType: ProfileType,
        val matchedRuleName: String,
        val voiceNoteId: Long,
        val voiceNoteTitle: String,
        override val reason: String
    ) : ScreeningDecision()

    data class SilenceRejectUnknown(
        override val profileType: ProfileType,
        override val reason: String
    ) : ScreeningDecision()

    data class SendUnknownToVoicemail(
        override val profileType: ProfileType,
        val voiceNoteId: Long?,
        val voiceNoteTitle: String?,
        override val reason: String
    ) : ScreeningDecision()
}

data class PendingScreenedCallInfo(
    val normalizedNumber: String,
    val rawNumber: String,
    val callerName: String?,
    val profileType: ProfileType,
    val ruleName: String?,
    val voiceNoteId: Long?,
    val voiceNoteFilePath: String?,
    val voiceNoteTitle: String?,
    val recordVoicemail: Boolean,
    val createdAtMs: Long
)
