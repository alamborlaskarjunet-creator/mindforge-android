package com.example.data.ai

import android.content.Context
import android.content.Intent
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory

/**
 * Production-only Firebase App Check installer using Google Play Integrity.
 * Lives exclusively in the release source set with zero debug provider dependencies.
 */
internal object AppCheckProviderInstaller {
    private const val TAG = "AppCheckInit"

    fun install(app: FirebaseApp, appContext: Context, intent: Intent?): String {
        val appCheck = FirebaseAppCheck.getInstance(app)
        appCheck.installAppCheckProviderFactory(
            PlayIntegrityAppCheckProviderFactory.getInstance()
        )
        Log.i(TAG, "PlayIntegrityAppCheckProviderFactory installed for project '${app.options.projectId}'.")

        appCheck.getAppCheckToken(false)
            .addOnSuccessListener { token ->
                val remainingSec = ((token.expireTimeMillis - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L)
                Log.i(TAG, "App Check Play Integrity token acquired (expires in ${remainingSec}s).")
                updateAppCheckStatus(AppCheckStatus.Ready(provider = "PlayIntegrity"))
            }
            .addOnFailureListener { error ->
                Log.e(TAG, "App Check Play Integrity token exchange failed (${error.message}).", error)
                updateAppCheckStatus(
                    AppCheckStatus.Failed(
                        provider = "PlayIntegrity",
                        reason = error.message ?: "Play Integrity attestation failed",
                    )
                )
            }
        return "PlayIntegrity"
    }

    fun currentDebugToken(context: Context): String? = null
}
