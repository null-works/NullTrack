package com.nulltrack.worker

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.*
import com.nulltrack.MainActivity
import com.nulltrack.R
import com.nulltrack.data.database.NullTrackDatabase
import java.util.concurrent.TimeUnit

class MedReminderWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    companion object {
        const val CHANNEL_ID = "med_reminder_channel"
        const val WORK_NAME_PREFIX = "med_reminder_"
        const val KEY_MEDICATION_ID = "medication_id"
        const val KEY_MEDICATION_NAME = "medication_name"
        const val KEY_DOSAGE = "dosage"
        const val KEY_SCHEDULED_TIME = "scheduled_time"
        
        /**
         * Schedule a medication reminder
         */
        fun schedule(
            context: Context,
            medicationId: Long,
            medicationName: String,
            dosage: String?,
            triggerAtMillis: Long
        ) {
            val delayMillis = triggerAtMillis - System.currentTimeMillis()
            if (delayMillis <= 0) return
            
            val data = workDataOf(
                KEY_MEDICATION_ID to medicationId,
                KEY_MEDICATION_NAME to medicationName,
                KEY_DOSAGE to (dosage ?: ""),
                KEY_SCHEDULED_TIME to triggerAtMillis
            )
            
            val request = OneTimeWorkRequestBuilder<MedReminderWorker>()
                .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
                .setInputData(data)
                .addTag("$WORK_NAME_PREFIX$medicationId")
                .build()
            
            WorkManager.getInstance(context)
                .enqueueUniqueWork(
                    "$WORK_NAME_PREFIX${medicationId}_$triggerAtMillis",
                    ExistingWorkPolicy.REPLACE,
                    request
                )
        }

        /**
         * Cancel all reminders for a medication
         */
        fun cancelForMedication(context: Context, medicationId: Long) {
            WorkManager.getInstance(context)
                .cancelAllWorkByTag("$WORK_NAME_PREFIX$medicationId")
        }

        /**
         * Create the notification channel (call this at app startup)
         */
        fun createNotificationChannel(context: Context) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Medication Reminders",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Reminders to take your medications"
                enableVibration(true)
            }
            
            val notificationManager = context.getSystemService(NotificationManager::class.java)
            notificationManager.createNotificationChannel(channel)
        }
    }

    override suspend fun doWork(): Result {
        val medicationId = inputData.getLong(KEY_MEDICATION_ID, -1)
        val medicationName = inputData.getString(KEY_MEDICATION_NAME) ?: "Medication"
        val dosage = inputData.getString(KEY_DOSAGE)?.ifBlank { null }
        val scheduledTime = inputData.getLong(KEY_SCHEDULED_TIME, System.currentTimeMillis())
        
        if (medicationId == -1L) return Result.failure()
        
        // Create pending log entry
        val database = NullTrackDatabase.getDatabase(applicationContext)
        database.medicationDao().insertLog(
            com.nulltrack.data.database.entity.MedLog(
                medicationId = medicationId,
                scheduledTime = scheduledTime
            )
        )
        
        // Show notification
        showNotification(medicationId, medicationName, dosage)
        
        return Result.success()
    }

    private fun showNotification(
        medicationId: Long,
        medicationName: String,
        dosage: String?
    ) {
        val intent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            putExtra("navigate_to", "dashboard")
            putExtra("medication_id", medicationId)
        }
        
        val pendingIntent = PendingIntent.getActivity(
            applicationContext,
            medicationId.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        
        // Action: Mark as taken
        val takenIntent = Intent(applicationContext, MedActionReceiver::class.java).apply {
            action = MedActionReceiver.ACTION_TAKEN
            putExtra(KEY_MEDICATION_ID, medicationId)
        }
        val takenPendingIntent = PendingIntent.getBroadcast(
            applicationContext,
            medicationId.toInt() + 1000,
            takenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        
        // Action: Skip
        val skipIntent = Intent(applicationContext, MedActionReceiver::class.java).apply {
            action = MedActionReceiver.ACTION_SKIP
            putExtra(KEY_MEDICATION_ID, medicationId)
        }
        val skipPendingIntent = PendingIntent.getBroadcast(
            applicationContext,
            medicationId.toInt() + 2000,
            skipIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        
        val contentText = buildString {
            append("Time to take your medication")
            if (dosage != null) {
                append(" ($dosage)")
            }
        }
        
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_medication)
            .setContentTitle(medicationName)
            .setContentText(contentText)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .addAction(R.drawable.ic_check, "Taken", takenPendingIntent)
            .addAction(R.drawable.ic_skip, "Skip", skipPendingIntent)
            .build()
        
        if (ActivityCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            NotificationManagerCompat.from(applicationContext)
                .notify(medicationId.toInt(), notification)
        }
    }
}

// Broadcast receiver for notification actions
import android.content.BroadcastReceiver

class MedActionReceiver : BroadcastReceiver() {
    
    companion object {
        const val ACTION_TAKEN = "com.nulltrack.action.MED_TAKEN"
        const val ACTION_SKIP = "com.nulltrack.action.MED_SKIP"
    }
    
    override fun onReceive(context: Context, intent: Intent) {
        val medicationId = intent.getLongExtra(MedReminderWorker.KEY_MEDICATION_ID, -1)
        if (medicationId == -1L) return
        
        // Dismiss notification
        NotificationManagerCompat.from(context).cancel(medicationId.toInt())
        
        // Update database in background
        val database = NullTrackDatabase.getDatabase(context)
        
        kotlinx.coroutines.GlobalScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            when (intent.action) {
                ACTION_TAKEN -> {
                    // Find pending log and mark as taken
                    database.medicationDao().getPendingLogForToday(
                        medicationId,
                        System.currentTimeMillis()
                    )?.let { log ->
                        database.medicationDao().updateLog(
                            log.copy(takenTime = System.currentTimeMillis())
                        )
                    }
                }
                ACTION_SKIP -> {
                    database.medicationDao().getPendingLogForToday(
                        medicationId,
                        System.currentTimeMillis()
                    )?.let { log ->
                        database.medicationDao().updateLog(
                            log.copy(skipped = true)
                        )
                    }
                }
            }
        }
    }
}
