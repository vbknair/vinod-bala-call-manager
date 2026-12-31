package com.vinodbala.callmanager

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import com.vinodbala.callmanager.data.contacts.ContactsRepository
import com.vinodbala.callmanager.data.db.AppDatabase
import com.vinodbala.callmanager.data.prefs.AppPreferences
import com.vinodbala.callmanager.data.storage.VoiceNoteStorageManager
import com.vinodbala.callmanager.data.storage.VoicemailStorageManager
import com.vinodbala.callmanager.scheduler.ProfileTransitionScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: AppDatabase = AppDatabase.getInstance(appContext)
    val preferences: AppPreferences = AppPreferences(appContext)
    val contactsRepository: ContactsRepository = ContactsRepository(appContext)
    val voiceNoteStorage: VoiceNoteStorageManager = VoiceNoteStorageManager(appContext)
    val voicemailStorage: VoicemailStorageManager = VoicemailStorageManager(
        context = appContext,
        voicemailDao = database.voicemailDao()
    )
    val scheduler: ProfileTransitionScheduler = ProfileTransitionScheduler(
        context = appContext,
        profileConfigDao = database.profileConfigDao(),
        appPreferences = preferences
    )
}

class CallManagerApp : Application() {
    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        createNotificationChannels()
        appScope.launch {
            AppDatabase.ensureSeeded(container.database)
            container.scheduler.evaluateAndScheduleNext()
        }
    }

    private fun createNotificationChannels() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val screeningChannel = NotificationChannel(
            CHANNEL_SCREENING,
            "Call Screening & Voicemail",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Notifications for screened calls, active voicemail recording, and One UI setup hints."
        }

        val inCallChannel = NotificationChannel(
            CHANNEL_INCALL,
            "Active Call Handling",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Foreground service notifications while answering or recording caller voicemails."
        }

        manager.createNotificationChannel(screeningChannel)
        manager.createNotificationChannel(inCallChannel)
    }

    companion object {
        const val CHANNEL_SCREENING = "call_screening_events"
        const val CHANNEL_INCALL = "incall_voicemail_service"
    }
}
