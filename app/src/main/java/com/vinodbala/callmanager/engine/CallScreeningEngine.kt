package com.vinodbala.callmanager.engine

import com.vinodbala.callmanager.data.contacts.PhoneNumberNormalizer
import com.vinodbala.callmanager.data.db.BlacklistRuleEntity
import com.vinodbala.callmanager.data.db.GroupMemberEntity
import com.vinodbala.callmanager.data.db.ProfileConfigEntity
import com.vinodbala.callmanager.data.db.VoiceNoteEntity
import com.vinodbala.callmanager.model.BlacklistTargetType
import com.vinodbala.callmanager.model.ProfileType
import com.vinodbala.callmanager.model.ScreeningDecision
import com.vinodbala.callmanager.model.UnknownCallerAction
import java.time.ZonedDateTime

object CallScreeningEngine {

    fun evaluate(
        masterEnabled: Boolean,
        activeProfile: ProfileType,
        profileConfig: ProfileConfigEntity?,
        enabledRules: List<BlacklistRuleEntity>,
        membersByRuleId: Map<Long, List<GroupMemberEntity>>,
        voiceNotesById: Map<Long, VoiceNoteEntity>,
        incomingNumber: String,
        isSavedContact: Boolean,
        now: ZonedDateTime = ZonedDateTime.now()
    ): ScreeningDecision {
        if (!masterEnabled) {
            return ScreeningDecision.Allow(
                profileType = activeProfile,
                reason = "Master Toggle is OFF — all calls ring normally."
            )
        }

        if (activeProfile == ProfileType.WORK) {
            return ScreeningDecision.Allow(
                profileType = ProfileType.WORK,
                reason = "WORK profile is active — all calls ring normally and nothing is blocked."
            )
        }

        // Check active blacklist rules (groups and fallback individual contacts)
        val matchedRules = enabledRules.filter { rule ->
            rule.isEnabled &&
                rule.profile == activeProfile &&
                isRuleActiveAt(rule, now) &&
                ruleMatchesNumber(rule, membersByRuleId[rule.id].orEmpty(), incomingNumber)
        }

        if (matchedRules.isNotEmpty()) {
            // Prefer a matched rule that has a voice note assigned if multiple match
            val prioritizedRule = matchedRules.firstOrNull { rule ->
                rule.voiceNoteId != null && voiceNotesById[rule.voiceNoteId] != null
            } ?: matchedRules.first()

            val assignedVoiceNote = prioritizedRule.voiceNoteId?.let { voiceNotesById[it] }
            return if (assignedVoiceNote != null) {
                ScreeningDecision.RejectOrScreenWithVoiceNote(
                    profileType = activeProfile,
                    matchedRuleName = prioritizedRule.displayName,
                    voiceNoteId = assignedVoiceNote.id,
                    voiceNoteTitle = assignedVoiceNote.title,
                    reason = "Matched blacklisted ${prioritizedRule.targetKind.name.lowercase()} '${prioritizedRule.displayName}' -> play '${assignedVoiceNote.title}'."
                )
            } else {
                ScreeningDecision.RejectWithBusyTone(
                    profileType = activeProfile,
                    matchedRuleName = prioritizedRule.displayName,
                    reason = "Matched blacklisted ${prioritizedRule.targetKind.name.lowercase()} '${prioritizedRule.displayName}' with no voice note -> busy tone / reject."
                )
            }
        }

        // Allowlist behavior: any saved contact NOT in the blacklist rings through normally
        if (isSavedContact) {
            return ScreeningDecision.Allow(
                profileType = activeProfile,
                reason = "Saved contact is not blacklisted in ${activeProfile.displayName} (allowlist)."
            )
        }

        // Unknown / Unsaved number policy
        val unknownAction = profileConfig?.unknownAction ?: UnknownCallerAction.ALLOW
        return when (unknownAction) {
            UnknownCallerAction.ALLOW -> ScreeningDecision.Allow(
                profileType = activeProfile,
                reason = "Unknown/unsaved number allowed by ${activeProfile.displayName} policy."
            )
            UnknownCallerAction.SILENCE_REJECT -> ScreeningDecision.SilenceRejectUnknown(
                profileType = activeProfile,
                reason = "Unknown/unsaved number silenced & rejected by ${activeProfile.displayName} policy."
            )
            UnknownCallerAction.SEND_TO_VOICEMAIL -> {
                val unknownNote = profileConfig?.unknownVoiceNoteId?.let { voiceNotesById[it] }
                ScreeningDecision.SendUnknownToVoicemail(
                    profileType = activeProfile,
                    voiceNoteId = unknownNote?.id,
                    voiceNoteTitle = unknownNote?.title,
                    reason = "Unknown/unsaved number sent to Voicemail/Screening in ${activeProfile.displayName}."
                )
            }
        }
    }

    fun isRuleActiveAt(rule: BlacklistRuleEntity, now: ZonedDateTime): Boolean {
        if (!rule.customScheduleEnabled) return true
        return ProfileScheduleResolver.isWindowActiveAt(
            activeDaysMask = rule.activeDaysMask,
            startMinutes = rule.startMinutes,
            endMinutes = rule.endMinutes,
            dateTime = now
        )
    }

    private fun ruleMatchesNumber(
        rule: BlacklistRuleEntity,
        members: List<GroupMemberEntity>,
        incomingNumber: String
    ): Boolean {
        if (incomingNumber.isBlank()) return false
        if (rule.targetKind == BlacklistTargetType.CONTACT &&
            PhoneNumberNormalizer.numbersMatch(rule.targetKey, incomingNumber)
        ) {
            return true
        }
        return members.any { member ->
            PhoneNumberNormalizer.numbersMatch(member.normalizedNumber, incomingNumber) ||
                PhoneNumberNormalizer.numbersMatch(member.phoneNumber, incomingNumber)
        }
    }
}
