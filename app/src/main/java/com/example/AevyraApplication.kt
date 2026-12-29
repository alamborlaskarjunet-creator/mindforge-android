package com.example

import android.app.Application
import android.util.Log
import com.google.firebase.FirebaseApp

private const val TAG = "AevyraApplication"

/**
 * Ensures FirebaseApp is initialized safely at process startup if Firebase config resources exist.
 * Note: Firebase App Check is intentionally configured in MainActivity.onCreate(intent) so
 * launch-intent debug tokens are available before any AI request executes.
 */
class AevyraApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        try {
            if (FirebaseApp.getApps(this).isEmpty()) {
                val app = FirebaseApp.initializeApp(this)
                if (app != null) {
                    Log.d(TAG, "FirebaseApp initialized for project: ${app.options.projectId}")
                } else {
                    Log.w(TAG, "FirebaseApp.initializeApp returned null — verify app/google-services.json.")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Firebase initialization skipped or failed safely at startup", e)
        }
    }
}
