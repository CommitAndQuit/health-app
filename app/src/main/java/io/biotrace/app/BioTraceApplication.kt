package io.biotrace.app

import android.app.Application
import dagger.hilt.android.HiltAndroidApp

/**
 * Main application class for VitalSync.
 *
 * Local-first Health Connect companion that syncs and displays
 * health data from Android Health Connect.
 */
@HiltAndroidApp
class BioTraceApplication : Application() {

    companion object {
        private const val TAG = "VitalSync"
    }

    override fun onCreate() {
        super.onCreate()
        // Hilt automatically handles dependency injection initialization
        // via the @HiltAndroidApp annotation
    }
}
