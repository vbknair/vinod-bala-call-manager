package com.vinodbala.callmanager.engine

import com.vinodbala.callmanager.data.db.ProfileConfigEntity
import com.vinodbala.callmanager.data.prefs.AppPrefsState
import com.vinodbala.callmanager.model.DayMask
import com.vinodbala.callmanager.model.ProfileType
import java.time.ZonedDateTime

enum class ProfileSource {
    MASTER_OFF,
    MANUAL_OVERRIDE,
    SCHEDULED,
    AUTO_FALLBACK_WORK
}

data class NextProfileTransition(
    val transitionTime: ZonedDateTime,
    val targetProfile: ProfileType
)

data class ResolvedProfileState(
    val masterEnabled: Boolean,
    val activeProfile: ProfileType,
    val source: ProfileSource,
    val nextTransition: NextProfileTransition?
)

object ProfileScheduleResolver {

    /**
     * Precedence among scheduled non-WORK profiles when windows overlap:
     * MEETING -> SLEEP -> VACATION -> HOME -> CUSTOM -> WORK (default fallback).
     */
    private val nonWorkPriorityOrder = listOf(
        ProfileType.MEETING,
        ProfileType.SLEEP,
        ProfileType.VACATION,
        ProfileType.HOME,
        ProfileType.CUSTOM
    )

    fun isWindowActiveAt(
        activeDaysMask: Int,
        startMinutes: Int,
        endMinutes: Int,
        dateTime: ZonedDateTime
    ): Boolean {
        if (activeDaysMask == 0) return false
        val currentMinutes = dateTime.hour * 60 + dateTime.minute
        val today = dateTime.dayOfWeek
        val yesterday = today.minus(1)

        // Treat 00:00 -> 23:59 or start == end as full-day active
        if (startMinutes == endMinutes || (startMinutes == 0 && endMinutes >= 23 * 60 + 59)) {
            return DayMask.contains(activeDaysMask, today)
        }

        return if (startMinutes < endMinutes) {
            DayMask.contains(activeDaysMask, today) &&
                currentMinutes in startMinutes until endMinutes
        } else {
            // Overnight window (e.g., SLEEP 22:30 -> 06:30)
            (DayMask.contains(activeDaysMask, today) && currentMinutes >= startMinutes) ||
                (DayMask.contains(activeDaysMask, yesterday) && currentMinutes < endMinutes)
        }
    }

    fun resolveScheduledProfileAt(
        profiles: List<ProfileConfigEntity>,
        dateTime: ZonedDateTime
    ): Pair<ProfileType, ProfileSource> {
        val byType = profiles.associateBy { it.type }

        for (type in nonWorkPriorityOrder) {
            val cfg = byType[type] ?: continue
            if (cfg.scheduleEnabled && isWindowActiveAt(
                    activeDaysMask = cfg.activeDaysMask,
                    startMinutes = cfg.startMinutes,
                    endMinutes = cfg.endMinutes,
                    dateTime = dateTime
                )
            ) {
                return type to ProfileSource.SCHEDULED
            }
        }

        // Auto-fallback to WORK whenever outside scheduled non-WORK profiles or no other profile is active
        val workCfg = byType[ProfileType.WORK]
        val workScheduledNow = workCfg?.scheduleEnabled == true && isWindowActiveAt(
            activeDaysMask = workCfg.activeDaysMask,
            startMinutes = workCfg.startMinutes,
            endMinutes = workCfg.endMinutes,
            dateTime = dateTime
        )
        return if (workScheduledNow) {
            ProfileType.WORK to ProfileSource.SCHEDULED
        } else {
            ProfileType.WORK to ProfileSource.AUTO_FALLBACK_WORK
        }
    }

    fun resolve(
        prefsState: AppPrefsState,
        profiles: List<ProfileConfigEntity>,
        now: ZonedDateTime = ZonedDateTime.now()
    ): ResolvedProfileState {
        if (!prefsState.masterEnabled) {
            return ResolvedProfileState(
                masterEnabled = false,
                activeProfile = ProfileType.WORK,
                source = ProfileSource.MASTER_OFF,
                nextTransition = null
            )
        }

        if (!prefsState.autoScheduleEnabled && prefsState.manualOverrideProfile != null) {
            return ResolvedProfileState(
                masterEnabled = true,
                activeProfile = prefsState.manualOverrideProfile,
                source = ProfileSource.MANUAL_OVERRIDE,
                nextTransition = null
            )
        }

        val (active, source) = resolveScheduledProfileAt(profiles, now)
        val nextTransition = findNextTransition(profiles, active, now)

        return ResolvedProfileState(
            masterEnabled = true,
            activeProfile = active,
            source = source,
            nextTransition = nextTransition
        )
    }

    fun findNextTransition(
        profiles: List<ProfileConfigEntity>,
        currentActiveProfile: ProfileType,
        now: ZonedDateTime
    ): NextProfileTransition? {
        val enabledNonWork = profiles.filter {
            it.type != ProfileType.WORK && it.scheduleEnabled && it.activeDaysMask != 0
        }
        if (enabledNonWork.isEmpty()) return null

        val candidateTimes = sortedSetOf<ZonedDateTime>()
        val baseDate = now.toLocalDate()

        for (dayOffset in 0L..7L) {
            val date = baseDate.plusDays(dayOffset)
            for (cfg in enabledNonWork) {
                val startHour = (cfg.startMinutes / 60).coerceIn(0, 23)
                val startMin = (cfg.startMinutes % 60).coerceIn(0, 59)
                val startDt = date.atTime(startHour, startMin).atZone(now.zone)
                if (startDt.isAfter(now)) {
                    candidateTimes.add(startDt)
                }

                // If end is 23:59, midnight of next day is the actual boundary
                val endDt = if (cfg.endMinutes >= 23 * 60 + 59) {
                    date.plusDays(1).atTime(0, 0).atZone(now.zone)
                } else {
                    val endHour = (cfg.endMinutes / 60).coerceIn(0, 23)
                    val endMin = (cfg.endMinutes % 60).coerceIn(0, 59)
                    date.atTime(endHour, endMin).atZone(now.zone)
                }
                if (endDt.isAfter(now)) {
                    candidateTimes.add(endDt)
                }
            }
        }

        for (candidate in candidateTimes) {
            val (profileAtCandidate, _) = resolveScheduledProfileAt(profiles, candidate)
            if (profileAtCandidate != currentActiveProfile) {
                return NextProfileTransition(
                    transitionTime = candidate,
                    targetProfile = profileAtCandidate
                )
            }
        }
        return null
    }
}
