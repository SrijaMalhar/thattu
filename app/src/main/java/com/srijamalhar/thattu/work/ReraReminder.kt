package com.srijamalhar.thattu.work

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.srijamalhar.thattu.MainActivity
import com.srijamalhar.thattu.R
import com.srijamalhar.thattu.ui.locale.AppLocales
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

/** Fires once on the builder's deadline and reminds the user to re-scan. The app's only background job. */
class ReraReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val due = inputData.getString(KEY_DUE) ?: return Result.success()
        val allowed = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (!allowed) return Result.success()

        val open = PendingIntent.getActivity(
            applicationContext,
            0,
            Intent(applicationContext, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )
        // Older phones keep the in-app language in our own preference, so apply it here too.
        val words = AppLocales.wrap(applicationContext)
        val notification = NotificationCompat.Builder(applicationContext, ReraReminders.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(words.getString(R.string.rera_notify_title))
            .setContentText(words.getString(R.string.rera_notify_text, due))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(applicationContext).notify(inputData.getLong(KEY_CLAIM, 0).toInt(), notification)
        return Result.success()
    }

    companion object {
        const val KEY_DUE = "due"
        const val KEY_CLAIM = "claim"
    }
}

object ReraReminders {
    const val CHANNEL_ID = "rera_deadlines"

    fun createChannel(context: Context) {
        val channel = NotificationChannel(
            CHANNEL_ID,
            AppLocales.wrap(context).getString(R.string.reminder_channel),
            NotificationManager.IMPORTANCE_DEFAULT,
        )
        context.getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
    }

    /** Schedules the reminder for 9 am local time on the due date, replacing any earlier one for this claim. */
    fun schedule(context: Context, claimId: Long, dueOn: LocalDate) {
        val at = ZonedDateTime.of(dueOn, LocalTime.of(9, 0), ZoneId.systemDefault())
        val delay = Duration.between(ZonedDateTime.now(), at).toMillis().coerceAtLeast(0)
        val request = OneTimeWorkRequestBuilder<ReraReminderWorker>()
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .setInputData(workDataOf(ReraReminderWorker.KEY_DUE to dueOn.toString(), ReraReminderWorker.KEY_CLAIM to claimId))
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork("rera-claim-$claimId", ExistingWorkPolicy.REPLACE, request)
    }
}
