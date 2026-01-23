package com.nulltrack

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.nulltrack.data.database.NullTrackDatabase
import com.nulltrack.data.database.entity.MoodEntry
import com.nulltrack.data.repository.NullTrackRepository
import com.nulltrack.service.SleepRecorderService
import com.nulltrack.ui.screens.*
import com.nulltrack.ui.theme.NullTrackTheme
import com.nulltrack.worker.MedReminderWorker
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : ComponentActivity() {
    
    private lateinit var repository: NullTrackRepository
    
    // State
    private val currentMoodValue = MutableStateFlow<Int?>(null)
    private val isRecording = MutableStateFlow(false)
    private val currentSessionId = MutableStateFlow<Long?>(null)
    private val talkEventCount = MutableStateFlow(0)
    
    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        // Handle permission results
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        // Initialize database and repository
        val database = NullTrackDatabase.getDatabase(applicationContext)
        repository = NullTrackRepository(
            database.moodDao(),
            database.sleepDao(),
            database.medicationDao()
        )
        
        // Create notification channels
        MedReminderWorker.createNotificationChannel(this)
        
        // Check permissions
        checkAndRequestPermissions()
        
        // Load initial state
        loadInitialState()
        
        setContent {
            NullTrackTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    NullTrackApp()
                }
            }
        }
    }
    
    private fun checkAndRequestPermissions() {
        val permissions = mutableListOf<String>()
        
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED) {
            permissions.add(Manifest.permission.RECORD_AUDIO)
        }
        
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
                permissions.add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        
        if (permissions.isNotEmpty()) {
            requestPermissionLauncher.launch(permissions.toTypedArray())
        }
    }
    
    private fun loadInitialState() {
        lifecycleScope.launch {
            // Check if there's already a mood entry for today
            repository.getMoodForToday()?.let {
                currentMoodValue.value = it.value
            }
            
            // Check if there's an active recording session
            repository.getActiveSession()?.let { session ->
                isRecording.value = true
                currentSessionId.value = session.id
                talkEventCount.value = session.talkEventCount
            }
        }
    }
    
    @Composable
    private fun NullTrackApp() {
        val navController = rememberNavController()
        
        val moodValue by currentMoodValue.collectAsStateWithLifecycle()
        val recording by isRecording.collectAsStateWithLifecycle()
        val talkCount by talkEventCount.collectAsStateWithLifecycle()
        val moodEntries by repository.allMoodEntries.collectAsStateWithLifecycle(initialValue = emptyList())
        val sleepSessions by repository.allSleepSessions.collectAsStateWithLifecycle(initialValue = emptyList())
        val medications by repository.allMedications.collectAsStateWithLifecycle(initialValue = emptyList())
        
        var pendingMoodValue by remember { mutableIntStateOf(moodValue ?: 0) }
        
        LaunchedEffect(moodValue) {
            if (moodValue != null) {
                pendingMoodValue = moodValue!!
            }
        }
        
        NavHost(
            navController = navController,
            startDestination = "dashboard"
        ) {
            composable("dashboard") {
                DashboardScreen(
                    currentMoodValue = moodValue,
                    onMoodValueChange = { pendingMoodValue = it },
                    onSaveMood = {
                        lifecycleScope.launch {
                            val existingEntry = repository.getMoodForToday()
                            if (existingEntry != null) {
                                repository.updateMood(existingEntry.copy(value = pendingMoodValue))
                            } else {
                                repository.insertMood(MoodEntry(value = pendingMoodValue))
                            }
                            currentMoodValue.value = pendingMoodValue
                        }
                    },
                    isRecording = recording,
                    talkEventCount = talkCount,
                    onToggleRecording = {
                        if (recording) {
                            stopSleepRecording()
                        } else {
                            startSleepRecording()
                        }
                    },
                    pendingMedications = medications
                        .filter { it.isActive }
                        .map { med ->
                            PendingMedication(
                                id = med.id,
                                name = med.name,
                                dosage = med.dosage,
                                scheduledTime = med.reminderTimes
                            )
                        },
                    onMedTaken = { medId ->
                        lifecycleScope.launch {
                            repository.logMedTaken(medId, System.currentTimeMillis())
                        }
                    },
                    onMedSkipped = { medId ->
                        lifecycleScope.launch {
                            repository.logMedSkipped(medId, System.currentTimeMillis())
                        }
                    },
                    onNavigateToHistory = { navController.navigate("history") },
                    onNavigateToMedications = { navController.navigate("medications") }
                )
            }
            
            composable("history") {
                HistoryScreen(
                    moodEntries = moodEntries,
                    sleepSessions = sleepSessions,
                    onBack = { navController.popBackStack() },
                    onDeleteMood = { entry ->
                        lifecycleScope.launch {
                            repository.deleteMood(entry)
                            if (entry.timestamp == moodEntries.firstOrNull()?.timestamp) {
                                currentMoodValue.value = null
                            }
                        }
                    },
                    onDeleteSleep = { session ->
                        lifecycleScope.launch {
                            // Also delete recordings here if needed
                        }
                    }
                )
            }
            
            composable("medications") {
                MedicationsScreen(
                    medications = medications,
                    onBack = { navController.popBackStack() },
                    onAddMedication = { name, dosage, times ->
                        lifecycleScope.launch {
                            val medId = repository.addMedication(name, dosage, times)
                            scheduleMedicationReminders(medId, name, dosage, times)
                        }
                    },
                    onUpdateMedication = { medication ->
                        lifecycleScope.launch {
                            repository.updateMedication(medication)
                            // Reschedule reminders
                            MedReminderWorker.cancelForMedication(this@MainActivity, medication.id)
                            if (medication.isActive) {
                                val times = medication.reminderTimes.split(",").filter { it.isNotBlank() }
                                scheduleMedicationReminders(
                                    medication.id,
                                    medication.name,
                                    medication.dosage,
                                    times
                                )
                            }
                        }
                    },
                    onDeleteMedication = { medication ->
                        lifecycleScope.launch {
                            MedReminderWorker.cancelForMedication(this@MainActivity, medication.id)
                            repository.deleteMedication(medication)
                        }
                    }
                )
            }
        }
    }
    
    private fun startSleepRecording() {
        lifecycleScope.launch {
            val sessionId = repository.startSleepSession()
            currentSessionId.value = sessionId
            isRecording.value = true
            talkEventCount.value = 0
            
            val intent = Intent(this@MainActivity, SleepRecorderService::class.java).apply {
                action = SleepRecorderService.ACTION_START
                putExtra(SleepRecorderService.EXTRA_SESSION_ID, sessionId)
            }
            
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(intent)
            } else {
                startService(intent)
            }
        }
    }
    
    private fun stopSleepRecording() {
        currentSessionId.value?.let { sessionId ->
            lifecycleScope.launch {
                repository.stopSleepSession(sessionId)
            }
        }
        
        val intent = Intent(this, SleepRecorderService::class.java).apply {
            action = SleepRecorderService.ACTION_STOP
        }
        startService(intent)
        
        isRecording.value = false
        currentSessionId.value = null
    }
    
    private fun scheduleMedicationReminders(
        medicationId: Long,
        name: String,
        dosage: String?,
        times: List<String>
    ) {
        val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())
        val calendar = Calendar.getInstance()
        
        times.forEach { timeStr ->
            try {
                val time = timeFormat.parse(timeStr) ?: return@forEach
                val timeCalendar = Calendar.getInstance().apply {
                    this.time = time
                }
                
                calendar.set(Calendar.HOUR_OF_DAY, timeCalendar.get(Calendar.HOUR_OF_DAY))
                calendar.set(Calendar.MINUTE, timeCalendar.get(Calendar.MINUTE))
                calendar.set(Calendar.SECOND, 0)
                
                // If the time has passed today, schedule for tomorrow
                if (calendar.timeInMillis <= System.currentTimeMillis()) {
                    calendar.add(Calendar.DAY_OF_YEAR, 1)
                }
                
                MedReminderWorker.schedule(
                    this,
                    medicationId,
                    name,
                    dosage,
                    calendar.timeInMillis
                )
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }
}
