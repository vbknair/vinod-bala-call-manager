package com.vinodbala.callmanager.scheduler

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.vinodbala.callmanager.CallManagerApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ProfileTransitionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action == ProfileTransitionScheduler.ACTION_PROFILE_TRANSITION ||
            action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_TIME_CHANGED ||
            action == Intent.ACTION_TIMEZONE_CHANGED
        ) {
            val pendingResult = goAsync()
            val app = context.applicationContext as? CallManagerApp
            if (app == null) {
                pendingResult.finish()
                return
            }
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    app.container.scheduler.evaluateAndScheduleNext()
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }
}
