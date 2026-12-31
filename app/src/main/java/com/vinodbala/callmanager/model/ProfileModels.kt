package com.vinodbala.callmanager.model

enum class ProfileType(
    val displayName: String,
    val shortDescription: String,
    val isFallbackDefault: Boolean = false
) {
    WORK(
        displayName = "WORK",
        shortDescription = "Default profile — all calls ring normally, nothing blocked.",
        isFallbackDefault = true
    ),
    HOME(
        displayName = "HOME",
        shortDescription = "Screen selected work/spam groups & unknown callers at home."
    ),
    MEETING(
        displayName = "MEETING",
        shortDescription = "Silence or route blacklisted groups & unknown callers during meetings."
    ),
    VACATION(
        displayName = "VACATION",
        shortDescription = "Play vacation voice note or reject blacklisted groups while away."
    ),
    SLEEP(
        displayName = "SLEEP",
        shortDescription = "Overnight quiet hours — block/voicemail non-essential groups."
    ),
    CUSTOM(
        displayName = "CUSTOM",
        shortDescription = "Flexible custom ruleset for any custom schedule and groups."
    );

    companion object {
        fun fromNameOrDefault(name: String?): ProfileType {
            return entries.firstOrNull { it.name == name } ?: WORK
        }
    }
}

enum class UnknownCallerAction(
    val label: String,
    val description: String
) {
    ALLOW(
        label = "Allow (Ring Normally)",
        description = "Unsaved numbers ring through normally."
    ),
    SILENCE_REJECT(
        label = "Silence / Reject",
        description = "Reject unsaved numbers with busy/decline behavior."
    ),
    SEND_TO_VOICEMAIL(
        label = "Voicemail / Screening",
        description = "Route unsaved numbers to voice note greeting & 2-min voicemail."
    );

    companion object {
        fun fromNameOrDefault(name: String?): UnknownCallerAction {
            return entries.firstOrNull { it.name == name } ?: ALLOW
        }
    }
}

enum class BlacklistTargetType {
    GROUP,
    CONTACT
}
