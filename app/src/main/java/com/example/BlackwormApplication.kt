package com.example

import android.app.Application
import android.content.Context
import android.util.Log
import com.google.firebase.FirebaseApp

/**
 * Lightweight Application entrypoint that avoids heavy work on cold start and installs
 * a startup crash-loop guard so device-specific OEM issues never leave the user with a
 * silent crash loop before Login/Dashboard opens.
 */
class BlackwormApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        runCatching { com.example.util.PasswordSecurity.init(this) }
        runCatching {
            val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            if (prefs.getInt(KEY_STARTUP_CRASH_COUNT, 0) > 0) {
                cacheDir?.deleteRecursively()
                codeCacheDir?.deleteRecursively()
            }
        }
        runCatching {
            if (FirebaseApp.getApps(this).isEmpty()) {
                FirebaseApp.initializeApp(this)
            }
        }
        installCrashLoopGuard()
    }

    private fun installCrashLoopGuard() {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val launchStartedAt = System.currentTimeMillis()
        prefs.edit().putLong(KEY_LAST_LAUNCH_AT, launchStartedAt).apply()

        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                val now = System.currentTimeMillis()
                val elapsed = now - launchStartedAt
                val isStartupCrash = elapsed in 0..15_000L
                val prevCount = prefs.getInt(KEY_STARTUP_CRASH_COUNT, 0)
                prefs.edit()
                    .putString(KEY_LAST_CRASH_MSG, "${throwable::class.java.simpleName}: ${throwable.message.orEmpty()}".take(300))
                    .putLong(KEY_LAST_CRASH_AT, now)
                    .putInt(KEY_STARTUP_CRASH_COUNT, if (isStartupCrash) prevCount + 1 else 0)
                    .commit()
                if (isStartupCrash) {
                    cacheDir?.deleteRecursively()
                }
                Log.e(TAG, "Uncaught exception on ${thread.name}", throwable)
            }
            previousHandler?.uncaughtException(thread, throwable)
        }
    }

    companion object {
        private const val TAG = "BlackwormApp"
        const val PREFS_NAME = "blackworm_crash_guard"
        const val KEY_LAST_LAUNCH_AT = "last_launch_at"
        const val KEY_LAST_CRASH_MSG = "last_crash_msg"
        const val KEY_LAST_CRASH_AT = "last_crash_at"
        const val KEY_STARTUP_CRASH_COUNT = "startup_crash_count"

        fun markCleanBoot(context: Context) {
            runCatching {
                context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putInt(KEY_STARTUP_CRASH_COUNT, 0)
                    .apply()
            }
        }
    }
}
