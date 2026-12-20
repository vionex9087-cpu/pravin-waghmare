package com.example.data

import android.content.Context
import android.util.Log
import com.example.R
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings

/**
 * Centralized Firestore provider that always connects to the named database
 * `R.string.firestore_database_id` and configures explicit 100 MB offline
 * persistent cache settings before first use.
 */
object FirestoreProvider {
    private const val TAG = "FirestoreProvider"
    private const val CACHE_SIZE_BYTES = 100L * 1024L * 1024L

    @Volatile
    private var configuredInstance: FirebaseFirestore? = null
    private val lock = Any()

    fun get(context: Context): FirebaseFirestore {
        configuredInstance?.let { return it }
        synchronized(lock) {
            configuredInstance?.let { return it }
            val appCtx = context.applicationContext
            if (FirebaseApp.getApps(appCtx).isEmpty()) {
                runCatching { FirebaseApp.initializeApp(appCtx) }
            }
            val databaseId = appCtx.getString(R.string.firestore_database_id)
            val firestore = FirebaseFirestore.getInstance(databaseId)
            runCatching {
                val persistentCache = PersistentCacheSettings.newBuilder()
                    .setSizeBytes(CACHE_SIZE_BYTES)
                    .build()
                val settings = FirebaseFirestoreSettings.Builder()
                    .setLocalCacheSettings(persistentCache)
                    .build()
                firestore.firestoreSettings = settings
            }.onFailure { err ->
                // May happen if Firestore instance was already accessed elsewhere before settings applied
                Log.w(TAG, "Firestore settings already initialized or unavailable: ${err.message}")
            }
            configuredInstance = firestore
            return firestore
        }
    }
}
