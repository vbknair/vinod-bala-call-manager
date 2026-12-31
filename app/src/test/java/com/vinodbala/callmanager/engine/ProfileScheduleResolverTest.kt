package com.vinodbala.callmanager.engine

import com.vinodbala.callmanager.data.db.AppDatabase
import com.vinodbala.callmanager.data.db.ProfileConfigEntity
import com.vinodbala.callmanager.data.prefs.AppPrefsState
import com.vinodbala.callmanager.model.DayMask
import com.vinodbala.callmanager.model.ProfileType
import com.vinodbala.callmanager.model.UnknownCallerAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class ProfileScheduleResolverTest {

    private val zone = ZoneId.of("Asia/Kolkata")

    @Test
    fun `default seeded profiles resolve to WORK when master is ON`() {
        val profiles = AppDatabase.defaultProfiles()
        val now = ZonedDateTime.of(2026, 12, 31, 14, 0, 0, 0, zone) // Thursday 2 PM
        val resolved = ProfileScheduleResolver.resolve(
            prefsState = AppPrefsState(masterEnabled = true, autoScheduleEnabled = true),
            profiles = profiles,
            now = now
        )

        assertEquals(ProfileType.WORK, resolved.activeProfile)
        assertNull(resolved.nextTransition)
    }

    @Test
    fun `falls back to WORK outside scheduled non-WORK windows`() {
        val profiles = AppDatabase.defaultProfiles().map {
            if (it.type == ProfileType.HOME) {
                it.copy(
                    scheduleEnabled = true,
                    activeDaysMask = DayMask.ALL_DAYS,
                    startMinutes = 18 * 60,
                    endMinutes = 22 * 60
                )
            } else {
                it
            }
        }

        // At Thursday 15:00 -> outside HOME (18:00-22:00), within WORK (09:00-18:00)
        val afternoon = ZonedDateTime.of(2026, 12, 31, 15, 0, 0, 0, zone)
        val resolvedAfternoon = ProfileScheduleResolver.resolve(
            prefsState = AppPrefsState(masterEnabled = true, autoScheduleEnabled = true),
            profiles = profiles,
            now = afternoon
        )
        assertEquals(ProfileType.WORK, resolvedAfternoon.activeProfile)
        assertEquals(ProfileSource.SCHEDULED, resolvedAfternoon.source)
        assertNotNull(resolvedAfternoon.nextTransition)
        assertEquals(ProfileType.HOME, resolvedAfternoon.nextTransition?.targetProfile)
        assertEquals(18, resolvedAfternoon.nextTransition?.transitionTime?.hour)

        // At 19:30 -> inside HOME -> next transition reverts to WORK at 22:00
        val evening = ZonedDateTime.of(2026, 12, 31, 19, 30, 0, 0, zone)
        val resolvedEvening = ProfileScheduleResolver.resolve(
            prefsState = AppPrefsState(masterEnabled = true, autoScheduleEnabled = true),
            profiles = profiles,
            now = evening
        )
        assertEquals(ProfileType.HOME, resolvedEvening.activeProfile)
        assertEquals(ProfileSource.SCHEDULED, resolvedEvening.source)
        assertEquals(ProfileType.WORK, resolvedEvening.nextTransition?.targetProfile)
        assertEquals(22, resolvedEvening.nextTransition?.transitionTime?.hour)

        // At 22:15 -> outside both WORK (09:00-18:00) and HOME (18:00-22:00) -> AUTO_FALLBACK_WORK
        val lateNight = ZonedDateTime.of(2026, 12, 31, 22, 15, 0, 0, zone)
        val resolvedLate = ProfileScheduleResolver.resolve(
            prefsState = AppPrefsState(masterEnabled = true, autoScheduleEnabled = true),
            profiles = profiles,
            now = lateNight
        )
        assertEquals(ProfileType.WORK, resolvedLate.activeProfile)
        assertEquals(ProfileSource.AUTO_FALLBACK_WORK, resolvedLate.source)
    }

    @Test
    fun `overnight SLEEP schedule wraps across midnight and reverts to WORK in morning`() {
        val profiles = AppDatabase.defaultProfiles().map {
            if (it.type == ProfileType.SLEEP) {
                it.copy(
                    scheduleEnabled = true,
                    activeDaysMask = DayMask.FRIDAY,
                    startMinutes = 22 * 60 + 30, // Friday 22:30
                    endMinutes = 6 * 60 + 30 // Saturday 06:30
                )
            } else {
                it
            }
        }

        // Saturday 02:15 AM (spillover from Friday night SLEEP)
        val satEarly = ZonedDateTime.of(2027, 1, 2, 2, 15, 0, 0, zone)
        val resolvedEarly = ProfileScheduleResolver.resolve(
            prefsState = AppPrefsState(masterEnabled = true, autoScheduleEnabled = true),
            profiles = profiles,
            now = satEarly
        )
        assertEquals(ProfileType.SLEEP, resolvedEarly.activeProfile)
        assertEquals(ProfileType.WORK, resolvedEarly.nextTransition?.targetProfile)

        // Saturday 06:30 AM -> exact end boundary -> auto-fallback to WORK
        val satMorning = ZonedDateTime.of(2027, 1, 2, 6, 30, 0, 0, zone)
        val resolvedMorning = ProfileScheduleResolver.resolve(
            prefsState = AppPrefsState(masterEnabled = true, autoScheduleEnabled = true),
            profiles = profiles,
            now = satMorning
        )
        assertEquals(ProfileType.WORK, resolvedMorning.activeProfile)
    }

    @Test
    fun `master OFF forces WORK and disables transitions`() {
        val profiles = AppDatabase.defaultProfiles().map {
            if (it.type == ProfileType.VACATION) {
                it.copy(scheduleEnabled = true, activeDaysMask = DayMask.ALL_DAYS)
            } else {
                it
            }
        }
        val now = ZonedDateTime.of(2026, 12, 31, 12, 0, 0, 0, zone)
        val resolved = ProfileScheduleResolver.resolve(
            prefsState = AppPrefsState(masterEnabled = false, autoScheduleEnabled = true),
            profiles = profiles,
            now = now
        )
        assertEquals(ProfileType.WORK, resolved.activeProfile)
        assertEquals(ProfileSource.MASTER_OFF, resolved.source)
        assertNull(resolved.nextTransition)
    }
}
