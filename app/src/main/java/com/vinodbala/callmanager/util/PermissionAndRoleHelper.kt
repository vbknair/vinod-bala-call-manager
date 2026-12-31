package com.vinodbala.callmanager.util

import android.Manifest
import android.app.AlarmManager
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat

data class CapabilityStatus(
    val hasCallScreeningRole: Boolean,
    val hasDefaultDialerRole: Boolean,
    val hasReadContacts: Boolean,
    val hasCallPhone: Boolean,
    val hasReadCallLog: Boolean,
    val hasRecordAudio: Boolean,
    val hasReadPhoneState: Boolean,
    val hasAnswerPhoneCalls: Boolean,
    val hasPostNotifications: Boolean,
    val canScheduleExactAlarms: Boolean,
    val isIgnoringBatteryOptimizations: Boolean
) {
    val coreScreeningReady: Boolean
        get() = hasCallScreeningRole && hasReadContacts

    val fullDialerAndVoiceNoteReady: Boolean
        get() = hasCallScreeningRole && hasDefaultDialerRole && hasReadContacts && hasCallPhone && hasRecordAudio
}

object PermissionAndRoleHelper {

    fun inspect(context: Context): CapabilityStatus {
        val roleManager = context.getSystemService(Context.ROLE_SERVICE) as? RoleManager
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager

        val hasScreeningRole = roleManager?.isRoleHeld(RoleManager.ROLE_CALL_SCREENING) == true
        val hasDialerRole = roleManager?.isRoleHeld(RoleManager.ROLE_DIALER) == true

        val hasContacts = hasPerm(context, Manifest.permission.READ_CONTACTS)
        val hasCallPhone = hasPerm(context, Manifest.permission.CALL_PHONE)
        val hasCallLog = hasPerm(context, Manifest.permission.READ_CALL_LOG)
        val hasAudio = hasPerm(context, Manifest.permission.RECORD_AUDIO)
        val hasPhoneState = hasPerm(context, Manifest.permission.READ_PHONE_STATE)
        val hasAnswerCalls = hasPerm(context, Manifest.permission.ANSWER_PHONE_CALLS)

        val hasNotifications = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            hasPerm(context, Manifest.permission.POST_NOTIFICATIONS)
        } else {
            true
        }

        val canExactAlarm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager?.canScheduleExactAlarms() == true
        } else {
            true
        }

        val ignoringBattery = powerManager?.isIgnoringBatteryOptimizations(context.packageName) == true

        return CapabilityStatus(
            hasCallScreeningRole = hasScreeningRole,
            hasDefaultDialerRole = hasDialerRole,
            hasReadContacts = hasContacts,
            hasCallPhone = hasCallPhone,
            hasReadCallLog = hasCallLog,
            hasRecordAudio = hasAudio,
            hasReadPhoneState = hasPhoneState,
            hasAnswerPhoneCalls = hasAnswerCalls,
            hasPostNotifications = hasNotifications,
            canScheduleExactAlarms = canExactAlarm,
            isIgnoringBatteryOptimizations = ignoringBattery
        )
    }

    private fun hasPerm(context: Context, permission: String): Boolean {
        return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    }

    fun createCallScreeningRoleIntent(context: Context): Intent? {
        val roleManager = context.getSystemService(Context.ROLE_SERVICE) as? RoleManager ?: return null
        return if (roleManager.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING)) {
            roleManager.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING)
        } else {
            null
        }
    }

    fun createDefaultDialerRoleIntent(context: Context): Intent? {
        val roleManager = context.getSystemService(Context.ROLE_SERVICE) as? RoleManager ?: return null
        return if (roleManager.isRoleAvailable(RoleManager.ROLE_DIALER)) {
            roleManager.createRequestRoleIntent(RoleManager.ROLE_DIALER)
        } else {
            null
        }
    }

    fun createDefaultAppsSettingsIntent(): Intent {
        return Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)
    }

    fun createExactAlarmSettingsIntent(context: Context): Intent? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                data = Uri.parse("package:${context.packageName}")
            }
        } else {
            null
        }
    }

    fun createBatteryOptimizationIntent(context: Context): Intent {
        return Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
        }
    }

    fun requiredRuntimePermissions(): Array<String> {
        val list = mutableListOf(
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.CALL_PHONE,
            Manifest.permission.READ_CALL_LOG,
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.READ_PHONE_STATE,
            Manifest.permission.ANSWER_PHONE_CALLS
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            list.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        return list.toTypedArray()
    }
}
