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
        appCheck.setTokenAutoRefreshEnabled(true)
        Log.i(
            TAG,
            "PlayIntegrityAppCheckProviderFactory installed for project '${app.options.projectId}' " +
                "(app='${app.name}', appIdFp='${maskSecretFingerprint(app.options.applicationId)}', " +
                "package='${appContext.packageName}', autoRefresh=true)."
        )

        probeToken(app = app, appContext = appContext, forceRefresh = false)
        return "PlayIntegrity"
    }

    fun probeToken(app: FirebaseApp, appContext: Context, forceRefresh: Boolean) {
        val appCheck = FirebaseAppCheck.getInstance(app)
        appCheck.getAppCheckToken(forceRefresh)
            .addOnSuccessListener { token ->
                val remainingSec = ((token.expireTimeMillis - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L)
                Log.i(
                    TAG,
                    "App Check Play Integrity token acquired (project='${app.options.projectId}', " +
                        "appIdFp='${maskSecretFingerprint(app.options.applicationId)}', " +
                        "forceRefresh=$forceRefresh, tokenLength=${token.token.length}, expiresIn=${remainingSec}s)."
                )
                updateAppCheckStatus(
                    AppCheckStatus.Ready(
                        provider = "PlayIntegrity",
                        expiresInSeconds = remainingSec,
                    )
                )
            }
            .addOnFailureListener { error ->
                val sanitized = sanitizeSecretText(error.message, null)
                    .take(200)
                    .ifEmpty { error.javaClass.simpleName }
                Log.e(
                    TAG,
                    "App Check Play Integrity token exchange failed (project='${app.options.projectId}', " +
                        "appIdFp='${maskSecretFingerprint(app.options.applicationId)}', " +
                        "forceRefresh=$forceRefresh, type=${error.javaClass.simpleName}): $sanitized. " +
                        "Confirm Play Integrity API is enabled and the release SHA-256 fingerprint is registered in Firebase Console."
                )
                updateAppCheckStatus(
                    AppCheckStatus.Failed(
                        provider = "PlayIntegrity",
                        reason = sanitized,
                    )
                )
            }
    }

    fun debugFingerprintOnly(context: Context): String? = null

    fun currentDebugToken(context: Context): String? = null
}
