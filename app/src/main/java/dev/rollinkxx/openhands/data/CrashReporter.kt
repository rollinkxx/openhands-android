package dev.rollinkxx.openhands.data

import android.content.Context
import com.google.firebase.crashlytics.FirebaseCrashlytics

object CrashReporter {
    fun init(context: Context) {
        try {
            FirebaseCrashlytics.getInstance().setCrashlyticsCollectionEnabled(true)
        } catch (_: Throwable) {
            // Firebase not configured; ignore.
        }
    }

    fun record(throwable: Throwable) {
        try {
            FirebaseCrashlytics.getInstance().recordException(throwable)
        } catch (_: Throwable) {
            // Ignore when Firebase is unavailable.
        }
    }
}
