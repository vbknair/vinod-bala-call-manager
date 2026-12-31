package com.vinodbala.callmanager.engine

import com.vinodbala.callmanager.data.db.BlacklistRuleEntity
import com.vinodbala.callmanager.data.db.GroupMemberEntity
import com.vinodbala.callmanager.data.db.ProfileConfigEntity
import com.vinodbala.callmanager.data.db.VoiceNoteEntity
import com.vinodbala.callmanager.model.BlacklistTargetType
import com.vinodbala.callmanager.model.DayMask
import com.vinodbala.callmanager.model.ProfileType
import com.vinodbala.callmanager.model.ScreeningDecision
import com.vinodbala.callmanager.model.UnknownCallerAction
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class CallScreeningEngineTest {

    private val zone = ZoneId.of("Asia/Kolkata")
    private val thursday20h = ZonedDateTime.of(2026, 12, 31, 20, 0, 0, 0, zone)

    private val voiceNote = VoiceNoteEntity(
        id = 10L,
        slotNumber = 1,
        title = "Busy at Home",
        filePath = "/tmp/slot1.m4a",
        durationMs = 5000L
    )

    private val homeRuleWithNote = BlacklistRuleEntity(
        id = 1L,
        profileType = ProfileType.HOME.name,
        targetType = BlacklistTargetType.GROUP.name,
        targetKey = "grp_work_team",
        displayName = "Work Colleagues",
        voiceNoteId = 10L,
        customScheduleEnabled = false
    )

    private val homeRuleBusyTone = BlacklistRuleEntity(
        id = 2L,
        profileType = ProfileType.HOME.name,
        targetType = BlacklistTargetType.GROUP.name,
        targetKey = "grp_sales",
        displayName = "Sales Contacts",
        voiceNoteId = null,
        customScheduleEnabled = false
    )

    private val members = mapOf(
        1L to listOf(
            GroupMemberEntity(
                ruleId = 1L,
                contactId = "c1",
                displayName = "Boss",
                phoneNumber = "+91 98765 43210",
                normalizedNumber = "+919876543210"
            )
        ),
        2L to listOf(
            GroupMemberEntity(
                ruleId = 2L,
                contactId = "c2",
                displayName = "Agent",
                phoneNumber = "09988776655",
                normalizedNumber = "09988776655"
            )
        )
    )

    @Test
    fun `WORK profile allows every caller even when rules exist`() {
        val decision = CallScreeningEngine.evaluate(
            masterEnabled = true,
            activeProfile = ProfileType.WORK,
            profileConfig = null,
            enabledRules = listOf(homeRuleWithNote),
            membersByRuleId = members,
            voiceNotesById = mapOf(10L to voiceNote),
            incomingNumber = "9876543210",
            isSavedContact = true,
            now = thursday20h
        )
        assertTrue(decision is ScreeningDecision.Allow)
    }

    @Test
    fun `blacklisted group with assigned voice note routes to voice note screening`() {
        val decision = CallScreeningEngine.evaluate(
            masterEnabled = true,
            activeProfile = ProfileType.HOME,
            profileConfig = null,
            enabledRules = listOf(homeRuleWithNote, homeRuleBusyTone),
            membersByRuleId = members,
            voiceNotesById = mapOf(10L to voiceNote),
            incomingNumber = "09876543210", // local format matching +919876543210
            isSavedContact = true,
            now = thursday20h
        )
        assertTrue(decision is ScreeningDecision.RejectOrScreenWithVoiceNote)
    }

    @Test
    fun `blacklisted group without voice note rejects with busy tone`() {
        val decision = CallScreeningEngine.evaluate(
            masterEnabled = true,
            activeProfile = ProfileType.HOME,
            profileConfig = null,
            enabledRules = listOf(homeRuleWithNote, homeRuleBusyTone),
            membersByRuleId = members,
            voiceNotesById = mapOf(10L to voiceNote),
            incomingNumber = "+919988776655",
            isSavedContact = true,
            now = thursday20h
        )
        assertTrue(decision is ScreeningDecision.RejectWithBusyTone)
    }

    @Test
    fun `per-group custom schedule allows caller outside group active window`() {
        val morningOnlyRule = homeRuleWithNote.copy(
            customScheduleEnabled = true,
            activeDaysMask = DayMask.ALL_DAYS,
            startMinutes = 8 * 60,
            endMinutes = 12 * 60
        )
        val decision = CallScreeningEngine.evaluate(
            masterEnabled = true,
            activeProfile = ProfileType.HOME,
            profileConfig = null,
            enabledRules = listOf(morningOnlyRule),
            membersByRuleId = members,
            voiceNotesById = mapOf(10L to voiceNote),
            incomingNumber = "+919876543210",
            isSavedContact = true,
            now = thursday20h // 20:00 is outside 08:00-12:00
        )
        assertTrue(decision is ScreeningDecision.Allow)
    }

    @Test
    fun `non-blacklisted saved contact rings normally via allowlist`() {
        val decision = CallScreeningEngine.evaluate(
            masterEnabled = true,
            activeProfile = ProfileType.MEETING,
            profileConfig = ProfileConfigEntity(
                profileType = ProfileType.MEETING.name,
                scheduleEnabled = true,
                activeDaysMask = DayMask.ALL_DAYS,
                startMinutes = 0,
                endMinutes = 1439,
                unknownCallerAction = UnknownCallerAction.SILENCE_REJECT.name,
                unknownVoiceNoteId = null,
                priority = 2
            ),
            enabledRules = emptyList(),
            membersByRuleId = emptyMap(),
            voiceNotesById = emptyMap(),
            incomingNumber = "+919111122222",
            isSavedContact = true,
            now = thursday20h
        )
        assertTrue(decision is ScreeningDecision.Allow)
    }

    @Test
    fun `unknown caller respects profile unknown policy`() {
        val meetingCfg = ProfileConfigEntity(
            profileType = ProfileType.MEETING.name,
            scheduleEnabled = true,
            activeDaysMask = DayMask.ALL_DAYS,
            startMinutes = 0,
            endMinutes = 1439,
            unknownCallerAction = UnknownCallerAction.SEND_TO_VOICEMAIL.name,
            unknownVoiceNoteId = 10L,
            priority = 2
        )
        val decision = CallScreeningEngine.evaluate(
            masterEnabled = true,
            activeProfile = ProfileType.MEETING,
            profileConfig = meetingCfg,
            enabledRules = emptyList(),
            membersByRuleId = emptyMap(),
            voiceNotesById = mapOf(10L to voiceNote),
            incomingNumber = "+919000011111",
            isSavedContact = false,
            now = thursday20h
        )
        assertTrue(decision is ScreeningDecision.SendUnknownToVoicemail)
    }
}
