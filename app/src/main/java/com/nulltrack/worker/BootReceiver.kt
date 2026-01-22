package com.nulltrack.worker

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.nulltrack.data.database.NullTrackDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

class BootReceiver : BroadcastReceiver() {
    
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            rescheduleAllMedications(context)
        }
    }
    
    private fun rescheduleAllMedications(context: Context) {
        CoroutineScope(Dispatchers.IO).launch {
            val database = NullTrackDatabase.getDatabase(context)
            val medications = database.medicationDao().getActiveMedications().first()
            
            val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())
            val calendar = Calendar.getInstance()
            
            medications.forEach { medication ->
                val times = medication.reminderTimes.split(",").filter { it.isNotBlank() }
                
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
                            context,
                            medication.id,
                            medication.name,
                            medication.dosage,
                            calendar.timeInMillis
                        )
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }
            }
        }
    }
}
