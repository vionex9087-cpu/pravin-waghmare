package com.example.util

import androidx.annotation.Keep
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.Tasks
import com.google.firebase.components.Component
import com.google.firebase.components.ComponentRegistrar
import com.google.firebase.iid.internal.FirebaseInstanceIdInternal

/**
 * Lightweight no-op provider for [FirebaseInstanceIdInternal] required by `firebase-functions`
 * context headers. This app does not use legacy FCM Instance ID / topic registration, so
 * replacing `firebase-iid` avoids redundant Google Play Services `TOO_MANY_REGISTRATIONS` sync errors
 * while keeping Cloud Functions (`HttpsCallableReference`) fully operational.
 */
@Keep
class NoOpInstanceIdRegistrar : ComponentRegistrar {
    override fun getComponents(): List<Component<*>> = listOf(
        Component.builder(FirebaseInstanceIdInternal::class.java)
            .factory { NoOpFirebaseInstanceIdInternal() }
            .build()
    )
}

@Keep
internal class NoOpFirebaseInstanceIdInternal : FirebaseInstanceIdInternal {
    override fun getId(): String = ""

    override fun getToken(): String? = null

    override fun getTokenTask(): Task<String> = Tasks.forResult(null)

    override fun deleteToken(senderId: String, scope: String) = Unit

    override fun addNewTokenListener(listener: FirebaseInstanceIdInternal.NewTokenListener?) = Unit
}
