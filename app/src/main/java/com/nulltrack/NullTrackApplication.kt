package com.nulltrack

import android.app.Application
import com.nulltrack.worker.MedReminderWorker

class NullTrackApplication : Application() {
    
    override fun onCreate() {
        super.onCreate()
        
        // Create notification channels
        MedReminderWorker.createNotificationChannel(this)
    }
}
