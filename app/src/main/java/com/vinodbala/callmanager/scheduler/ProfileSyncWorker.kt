package com.vinodbala.callmanager.scheduler

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.vinodbala.callmanager.CallManagerApp

class ProfileSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? CallManagerApp ?: return Result.failure()
        app.container.scheduler.evaluateAndScheduleNext()
        return Result.success()
    }
}
