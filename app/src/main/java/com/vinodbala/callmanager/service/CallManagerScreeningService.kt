package com.vinodbala.callmanager.service

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.telecom.Call
import android.telecom.CallScreeningService
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.vinodbala.callmanager.CallManagerApp
import com.vinodbala.callmanager.R
import com.vinodbala.callmanager.data.contacts.PhoneNumberNormalizer
import com.vinodbala.callmanager.data.db.ScreeningLogEntity
import com.vinodbala.callmanager.engine.CallScreeningEngine
import com.vinodbala.callmanager.engine.PendingCallRegistry
import com.vinodbala.callmanager.engine.ProfileScheduleResolver
import com.vinodbala.callmanager.model.PendingScreenedCallInfo
import com.vinodbala.callmanager.model.ScreeningDecision
import com.vinodbala.callmanager.util.PermissionAndRoleHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.ZonedDateTime

class CallManagerScreeningService : CallScreeningService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onScreenCall(callDetails: Call.Details) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            callDetails.callDirection != Call.Details.DIRECTION_INCOMING
        ) {
            respondAllow(callDetails)
            return
        }

        val app = applicationContext as? CallManagerApp
        if (app == null) {
            respondAllow(callDetails)
            return
        }

        val rawNumber = callDetails.handle?.schemeSpecificPart.orEmpty()
        val normalizedNumber = PhoneNumberNormalizer.normalize(rawNumber)

        serviceScope.launch {
            val response = withTimeoutOrNull(4200L) {
                evaluateCallAndBuildResponse(app, callDetails, rawNumber, normalizedNumber)
            } ?: CallResponse.Builder()
                .setDisallowCall(false)
                .build()

            respondToCall(callDetails, response)
        }
    }

    private suspend fun evaluateCallAndBuildResponse(
        app: CallManagerApp,
        callDetails: Call.Details,
        rawNumber: String,
        normalizedNumber: String
    ): CallResponse {
        val container = app.container
        val prefs = container.preferences.getCurrentState()
        val profiles = container.database.profileConfigDao().getAll()
        val now = ZonedDateTime.now()
        val resolvedProfile = ProfileScheduleResolver.resolve(prefs, profiles, now)
        val activeProfile = resolvedProfile.activeProfile
        val profileConfig = profiles.firstOrNull { it.type == activeProfile }

        val contactLookup = container.contactsRepository.lookupCallerInContacts(rawNumber)
        val enabledRules = container.database.blacklistRuleDao()
            .getEnabledRulesForProfile(activeProfile.name)
        val ruleIds = enabledRules.map { it.id }
        val members = if (ruleIds.isNotEmpty()) {
            container.database.blacklistRuleDao().getMembersForRules(ruleIds)
        } else {
            emptyList()
        }
        val membersByRuleId = members.groupBy { it.ruleId }
        val voiceNotesById = container.database.voiceNoteDao().getAll().associateBy { it.id }

        val decision = CallScreeningEngine.evaluate(
            masterEnabled = prefs.masterEnabled,
            activeProfile = activeProfile,
            profileConfig = profileConfig,
            enabledRules = enabledRules,
            membersByRuleId = membersByRuleId,
            voiceNotesById = voiceNotesById,
            incomingNumber = rawNumber,
            isSavedContact = contactLookup.isSavedContact,
            now = now
        )

        val callerLabel = contactLookup.displayName
            ?: callDetails.callerDisplayName
            ?: rawNumber.ifBlank { "Private/Unknown" }

        val voiceNoteTitle = when (decision) {
            is ScreeningDecision.RejectOrScreenWithVoiceNote -> decision.voiceNoteTitle
            is ScreeningDecision.SendUnknownToVoicemail -> decision.voiceNoteTitle
            else -> null
        }

        container.database.screeningLogDao().insert(
            ScreeningLogEntity(
                timestamp = System.currentTimeMillis(),
                callerNumber = rawNumber.ifBlank { "Unknown" },
                callerName = contactLookup.displayName,
                profileType = activeProfile.name,
                decision = decision::class.simpleName ?: "Unknown",
                reason = decision.reason,
                voiceNoteTitle = voiceNoteTitle
            )
        )

        val capabilities = PermissionAndRoleHelper.inspect(this)

        return when (decision) {
            is ScreeningDecision.Allow -> {
                CallResponse.Builder()
                    .setDisallowCall(false)
                    .build()
            }

            is ScreeningDecision.RejectWithBusyTone -> {
                postScreeningNotification(
                    title = "Rejected (${decision.profileType.displayName}) — Busy Tone",
                    body = "$callerLabel matched '${decision.matchedRuleName}' with no voice note."
                )
                CallResponse.Builder()
                    .setDisallowCall(true)
                    .setRejectCall(true)
                    .setSilenceCall(true)
                    .setSkipCallLog(false)
                    .setSkipNotification(false)
                    .build()
            }

            is ScreeningDecision.SilenceRejectUnknown -> {
                postScreeningNotification(
                    title = "Silenced Unknown Caller (${decision.profileType.displayName})",
                    body = "Rejected unsaved number: $callerLabel"
                )
                CallResponse.Builder()
                    .setDisallowCall(true)
                    .setRejectCall(true)
                    .setSilenceCall(true)
                    .setSkipCallLog(false)
                    .setSkipNotification(false)
                    .build()
            }

            is ScreeningDecision.RejectOrScreenWithVoiceNote -> {
                val note = voiceNotesById[decision.voiceNoteId]
                if (capabilities.hasDefaultDialerRole) {
                    PendingCallRegistry.put(
                        PendingScreenedCallInfo(
                            normalizedNumber = normalizedNumber.ifEmpty { rawNumber },
                            rawNumber = rawNumber,
                            callerName = contactLookup.displayName,
                            profileType = decision.profileType,
                            ruleName = decision.matchedRuleName,
                            voiceNoteId = decision.voiceNoteId,
                            voiceNoteFilePath = note?.filePath,
                            voiceNoteTitle = decision.voiceNoteTitle,
                            recordVoicemail = true,
                            createdAtMs = System.currentTimeMillis()
                        )
                    )
                    // Allow Telecom to deliver the call to CallManagerInCallService silently
                    CallResponse.Builder()
                        .setDisallowCall(false)
                        .setSilenceCall(true)
                        .build()
                } else {
                    postScreeningNotification(
                        title = "Rejected '${decision.matchedRuleName}' (${decision.profileType.displayName})",
                        body = "Set Vinod Bala's Call Manager as Default Phone App to play '${decision.voiceNoteTitle}' & capture 2-min voicemail."
                    )
                    CallResponse.Builder()
                        .setDisallowCall(true)
                        .setRejectCall(true)
                        .setSilenceCall(true)
                        .build()
                }
            }

            is ScreeningDecision.SendUnknownToVoicemail -> {
                val note = decision.voiceNoteId?.let { voiceNotesById[it] }
                if (capabilities.hasDefaultDialerRole) {
                    PendingCallRegistry.put(
                        PendingScreenedCallInfo(
                            normalizedNumber = normalizedNumber.ifEmpty { rawNumber },
                            rawNumber = rawNumber,
                            callerName = null,
                            profileType = decision.profileType,
                            ruleName = "Unknown Caller Policy",
                            voiceNoteId = decision.voiceNoteId,
                            voiceNoteFilePath = note?.filePath,
                            voiceNoteTitle = decision.voiceNoteTitle,
                            recordVoicemail = true,
                            createdAtMs = System.currentTimeMillis()
                        )
                    )
                    CallResponse.Builder()
                        .setDisallowCall(false)
                        .setSilenceCall(true)
                        .build()
                } else {
                    postScreeningNotification(
                        title = "Unknown Caller Screened (${decision.profileType.displayName})",
                        body = "Rejected $callerLabel. Enable Default Phone role for local 2-min voicemail recording."
                    )
                    CallResponse.Builder()
                        .setDisallowCall(true)
                        .setRejectCall(true)
                        .setSilenceCall(true)
                        .build()
                }
            }
        }
    }

    private fun respondAllow(callDetails: Call.Details) {
        respondToCall(
            callDetails,
            CallResponse.Builder().setDisallowCall(false).build()
        )
    }

    private fun postScreeningNotification(title: String, body: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val notification = NotificationCompat.Builder(this, CallManagerApp.CHANNEL_SCREENING)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()
        nm.notify((System.currentTimeMillis() % 100000).toInt(), notification)
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }
}
