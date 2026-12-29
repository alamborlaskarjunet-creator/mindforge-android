package com.example.data.ai

import android.content.Context
import android.content.Intent
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory

/**
 * Debug-only Firebase App Check installer.
 * Lives exclusively in the debug source set so firebase-appcheck-debug and debug token
 * diagnostics are never compiled into release APKs.
 */
internal object AppCheckProviderInstaller {
    private const val TAG = "AppCheckInit"
    private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
    private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
    private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"

    fun install(app: FirebaseApp, appContext: Context, intent: Intent?): String {
        val prefs = debugPrefs(appContext, app)
        val intentToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)?.trim()
        if (!intentToken.isNullOrEmpty()) {
            // Synchronous commit() avoids races with DebugAppCheckProviderFactory initialization.
            prefs.edit()
                .putString(DEBUG_SECRET_KEY, intentToken)
                .commit()
            Log.i(TAG, "Debug App Check secret applied from launch Intent extra.")
        }

        val appCheck = FirebaseAppCheck.getInstance(app)
        appCheck.installAppCheckProviderFactory(
            DebugAppCheckProviderFactory.getInstance()
        )
        Log.i(
            TAG,
            "DebugAppCheckProviderFactory installed for project '${app.options.projectId}'. " +
                "Check Logcat tags '$TAG' and 'DebugAppCheckProvider' if token registration is needed."
        )

        // Probe token acquisition asynchronously without blocking app startup.
        appCheck.getAppCheckToken(false)
            .addOnSuccessListener { token ->
                val remainingSec = ((token.expireTimeMillis - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L)
                Log.i(TAG, "App Check debug token acquired (expires in ${remainingSec}s).")
                updateAppCheckStatus(AppCheckStatus.Ready(provider = "Debug"))
            }
            .addOnFailureListener { error ->
                val storedSecret = prefs.getString(DEBUG_SECRET_KEY, null)?.takeIf { it.isNotBlank() }
                val hint = if (storedSecret != null) {
                    "Register this device's debug token in Firebase Console → App Check → Apps → Manage debug tokens: $storedSecret"
                } else {
                    "Run `adb logcat -s AppCheckInit DebugAppCheckProvider` and register the printed debug token in Firebase Console → App Check → Apps → Manage debug tokens."
                }
                Log.e(
                    TAG,
                    "App Check debug token exchange failed (${error.message}). $hint",
                    error,
                )
                updateAppCheckStatus(
                    AppCheckStatus.Failed(
                        provider = "Debug",
                        reason = error.message ?: "Debug token exchange failed",
                    )
                )
            }
        return "Debug"
    }

    fun currentDebugToken(context: Context): String? {
        val app = ensureFirebaseApp(context) ?: return null
        val prefs = debugPrefs(context.applicationContext, app)
        val existing = prefs.getString(DEBUG_SECRET_KEY, null)?.trim()?.takeIf { it.isNotEmpty() }
        if (existing != null) return existing

        // Generate and persist synchronously so the user can copy/register a valid secret
        // even before DebugAppCheckProvider completes its first token exchange.
        val generated = java.util.UUID.randomUUID().toString()
        prefs.edit().putString(DEBUG_SECRET_KEY, generated).commit()
        Log.i(TAG, "Generated and stored App Check debug secret for project '${app.options.projectId}'.")
        return generated
    }

    private fun debugPrefs(context: Context, app: FirebaseApp) =
        context.getSharedPreferences("$DEBUG_STORE_PREFIX${app.persistenceKey}", Context.MODE_PRIVATE)
}
