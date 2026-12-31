package com.vinodbala.callmanager.scheduler

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.vinodbala.callmanager.data.db.ProfileConfigDao
import com.vinodbala.callmanager.data.prefs.AppPreferences
import com.vinodbala.callmanager.engine.ProfileScheduleResolver
import com.vinodbala.callmanager.engine.ResolvedProfileState
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

class ProfileTransitionScheduler(
    private val context: Context,
    private val profileConfigDao: ProfileConfigDao,
    private val appPreferences: AppPreferences
) {
    private val appContext = context.applicationContext

    suspend fun evaluateAndScheduleNext(now: ZonedDateTime = ZonedDateTime.now()): ResolvedProfileState {
        val profiles = profileConfigDao.getAll()
        val prefs = appPreferences.getCurrentState()
        val resolved = ProfileScheduleResolver.resolve(prefs, profiles, now)

        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pendingIntent = buildTransitionPendingIntent()

        alarmManager.cancel(pendingIntent)

        val next = resolved.nextTransition
        if (prefs.masterEnabled && prefs.autoScheduleEnabled && next != null) {
            val triggerAtMillis = next.transitionTime.toInstant().toEpochMilli()
            val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                alarmManager.canScheduleExactAlarms()
            } else {
                true
            }
            if (canExact) {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
            } else {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
            }
        }

        ensurePeriodicSyncScheduled()
        return resolved
    }

    fun ensurePeriodicSyncScheduled() {
        val workRequest = PeriodicWorkRequestBuilder<ProfileSyncWorker>(15, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(appContext).enqueueUniquePeriodicWork(
            UNIQUE_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            workRequest
        )
    }

    private fun buildTransitionPendingIntent(): PendingIntent {
        val intent = Intent(appContext, ProfileTransitionReceiver::class.java).apply {
            action = ACTION_PROFILE_TRANSITION
        }
        return PendingIntent.getBroadcast(
            appContext,
            REQUEST_CODE_TRANSITION,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        const val ACTION_PROFILE_TRANSITION = "com.vinodbala.callmanager.ACTION_PROFILE_TRANSITION"
        private const val REQUEST_CODE_TRANSITION = 4401
        private const val UNIQUE_WORK_NAME = "vinodbala_profile_schedule_sync"
    }
}
