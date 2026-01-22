package com.nulltrack.service

import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.MediaRecorder
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.nulltrack.MainActivity
import com.nulltrack.R
import com.nulltrack.data.database.NullTrackDatabase
import com.nulltrack.data.repository.NullTrackRepository
import kotlinx.coroutines.*
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

class SleepRecorderService : Service() {

    private var mediaRecorder: MediaRecorder? = null
    private var isRecording = false
    private var currentSessionId: Long = -1
    private var wakeLock: PowerManager.WakeLock? = null
    
    private val serviceScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private lateinit var repository: NullTrackRepository
    
    private var monitoringJob: Job? = null
    private var currentRecordingFile: File? = null
    private var recordingStartTime: Long = 0

    companion object {
        const val CHANNEL_ID = "sleep_recorder_channel"
        const val NOTIFICATION_ID = 1001
        const val ACTION_START = "com.nulltrack.action.START_RECORDING"
        const val ACTION_STOP = "com.nulltrack.action.STOP_RECORDING"
        const val EXTRA_SESSION_ID = "session_id"
        
        // Sound detection thresholds
        private const val SILENCE_THRESHOLD = 1500 // Amplitude threshold for "silence"
        private const val MIN_SOUND_DURATION_MS = 500L // Minimum duration to consider as talking
        private const val CHECK_INTERVAL_MS = 100L // How often to check amplitude
        private const val RECORDING_BUFFER_MS = 2000L // Record this much before/after detected sound
    }

    override fun onCreate() {
        super.onCreate()
        
        val database = NullTrackDatabase.getDatabase(applicationContext)
        repository = NullTrackRepository(
            database.moodDao(),
            database.sleepDao(),
            database.medicationDao()
        )
        
        createNotificationChannel()
        acquireWakeLock()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                currentSessionId = intent.getLongExtra(EXTRA_SESSION_ID, -1)
                if (currentSessionId != -1L) {
                    startForegroundService()
                    startSoundMonitoring()
                }
            }
            ACTION_STOP -> {
                stopSoundMonitoring()
                stopSelf()
            }
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        stopSoundMonitoring()
        releaseWakeLock()
        serviceScope.cancel()
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Sleep Recording",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Shows when sleep recording is active"
            setShowBadge(false)
        }
        
        val notificationManager = getSystemService(NotificationManager::class.java)
        notificationManager.createNotificationChannel(channel)
    }

    private fun startForegroundService() {
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, SleepRecorderService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Sleep Recording Active")
            .setContentText("Monitoring for sleep talking...")
            .setSmallIcon(R.drawable.ic_nightlight)
            .setOngoing(true)
            .setContentIntent(pendingIntent)
            .addAction(R.drawable.ic_stop, "Stop", stopPendingIntent)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun acquireWakeLock() {
        val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = powerManager.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "NullTrack::SleepRecorderWakeLock"
        ).apply {
            acquire(8 * 60 * 60 * 1000L) // 8 hours max
        }
    }

    private fun releaseWakeLock() {
        wakeLock?.let {
            if (it.isHeld) {
                it.release()
            }
        }
        wakeLock = null
    }

    private fun startSoundMonitoring() {
        monitoringJob = serviceScope.launch {
            // Use MediaRecorder for amplitude monitoring
            while (isActive) {
                try {
                    // Start a short recording to check amplitude
                    val amplitude = checkAudioAmplitude()
                    
                    if (amplitude > SILENCE_THRESHOLD) {
                        // Sound detected - start actual recording
                        startRecordingClip()
                        
                        // Continue recording while sound persists
                        var silenceCounter = 0
                        while (silenceCounter < (RECORDING_BUFFER_MS / CHECK_INTERVAL_MS)) {
                            delay(CHECK_INTERVAL_MS)
                            val currentAmplitude = mediaRecorder?.maxAmplitude ?: 0
                            if (currentAmplitude < SILENCE_THRESHOLD) {
                                silenceCounter++
                            } else {
                                silenceCounter = 0
                            }
                        }
                        
                        // Stop and save the recording
                        stopRecordingClip()
                    }
                    
                    delay(CHECK_INTERVAL_MS)
                } catch (e: Exception) {
                    e.printStackTrace()
                    delay(1000) // Wait before retrying after error
                }
            }
        }
    }

    private fun checkAudioAmplitude(): Int {
        // Quick amplitude check using MediaRecorder
        // In production, you'd want a more sophisticated approach
        // possibly using AudioRecord for continuous monitoring
        return try {
            mediaRecorder?.maxAmplitude ?: 0
        } catch (e: Exception) {
            0
        }
    }

    private fun startRecordingClip() {
        if (isRecording) return
        
        try {
            val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault())
                .format(Date())
            val fileName = "sleep_${currentSessionId}_$timestamp.m4a"
            currentRecordingFile = File(getExternalFilesDir(null), "recordings/$fileName").apply {
                parentFile?.mkdirs()
            }
            
            mediaRecorder = MediaRecorder().apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioSamplingRate(44100)
                setAudioEncodingBitRate(128000)
                setOutputFile(currentRecordingFile?.absolutePath)
                prepare()
                start()
            }
            
            recordingStartTime = System.currentTimeMillis()
            isRecording = true
            
        } catch (e: Exception) {
            e.printStackTrace()
            releaseMediaRecorder()
        }
    }

    private fun stopRecordingClip() {
        if (!isRecording) return
        
        try {
            mediaRecorder?.apply {
                stop()
                release()
            }
            mediaRecorder = null
            isRecording = false
            
            val durationMs = System.currentTimeMillis() - recordingStartTime
            
            // Only save if recording is long enough (actual talking, not just a noise spike)
            if (durationMs >= MIN_SOUND_DURATION_MS && currentRecordingFile?.exists() == true) {
                serviceScope.launch {
                    repository.addSleepRecording(
                        sessionId = currentSessionId,
                        durationMs = durationMs,
                        filePath = currentRecordingFile?.absolutePath ?: ""
                    )
                    
                    // Update notification with new count
                    updateNotification()
                }
            } else {
                // Delete short/invalid recording
                currentRecordingFile?.delete()
            }
            
        } catch (e: Exception) {
            e.printStackTrace()
        } finally {
            releaseMediaRecorder()
        }
    }

    private fun releaseMediaRecorder() {
        try {
            mediaRecorder?.release()
        } catch (e: Exception) {
            // Ignore
        }
        mediaRecorder = null
        isRecording = false
    }

    private fun stopSoundMonitoring() {
        monitoringJob?.cancel()
        monitoringJob = null
        
        if (isRecording) {
            stopRecordingClip()
        }
        
        releaseMediaRecorder()
        
        // End the session
        if (currentSessionId != -1L) {
            serviceScope.launch {
                repository.stopSleepSession(currentSessionId)
            }
        }
    }

    private fun updateNotification() {
        serviceScope.launch {
            // Get current talk count
            // This is a simplified version - you'd want to observe the actual count
            val notification = NotificationCompat.Builder(this@SleepRecorderService, CHANNEL_ID)
                .setContentTitle("Sleep Recording Active")
                .setContentText("Talk event detected!")
                .setSmallIcon(R.drawable.ic_nightlight)
                .setOngoing(true)
                .build()
            
            val notificationManager = getSystemService(NotificationManager::class.java)
            notificationManager.notify(NOTIFICATION_ID, notification)
        }
    }
}
