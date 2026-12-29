package com.example

import android.app.Application

/**
 * Application entry point for Aevyra.
 *
 * FirebaseApp is automatically initialized before Application.onCreate() by
 * FirebaseInitProvider using resources generated from app/google-services.json.
 * App Check is intentionally configured in MainActivity.onCreate(intent) so
 * launch-intent debug tokens are captured before any Firebase AI request runs.
 */
class AevyraApplication : Application()
