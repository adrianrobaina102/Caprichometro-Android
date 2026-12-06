package com.example.caprichometro.infrastructure.notification

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.caprichometro.infrastructure.factory.ViewModelFactory
import com.google.firebase.auth.FirebaseAuth
import java.util.concurrent.TimeUnit

/**
 * Worker periódico en segundo plano (WorkManager) para comprobar nuevos caprichos o
 * decisiones de amigos cuando la app está suspendida o cerrada.
 */
class BackgroundNotificationWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val currentUserId = FirebaseAuth.getInstance().currentUser?.uid.orEmpty()
        if (currentUserId.isBlank()) return Result.success()

        return try {
            val factory = ViewModelFactory.getInstance(applicationContext)
            val notifyUseCase = factory.createNotifyFriendCapriceUseCase()
            notifyUseCase.checkAndNotifyUnnotifiedFriendCaprices(currentUserId) { author, caprice ->
                PollNotificationHelper.showFriendCapriceNotification(
                    context = applicationContext,
                    recipientUserId = currentUserId,
                    authorUsername = author.username,
                    caprice = caprice
                )
            }
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }
}

object BackgroundNotificationScheduler {
    private const val UNIQUE_WORK_NAME = "caprichometro_background_notifications"

    fun schedulePeriodicSync(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = PeriodicWorkRequestBuilder<BackgroundNotificationWorker>(15, TimeUnit.MINUTES)
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
            UNIQUE_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    fun cancelPeriodicSync(context: Context) {
        WorkManager.getInstance(context.applicationContext).cancelUniqueWork(UNIQUE_WORK_NAME)
    }
}
