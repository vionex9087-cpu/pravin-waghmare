package com.example.util

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.MutableContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialCustomException
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

object GoogleAuthHelper {
    private const val TAG = "GoogleAuthHelper"

    private tailrec fun Context.unwrapActivity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.unwrapActivity()
        else -> null
    }

    suspend fun signInWithGoogle(activityContext: Context): Result<FirebaseUser> {
        val uiContext: Context = activityContext.unwrapActivity()?.let { MutableContextWrapper(it) }
            ?: activityContext
        val credentialManager = CredentialManager.create(uiContext)
        val webClientId = activityContext.getString(R.string.default_web_client_id)

        // Primary flow: Sign in with Google button flow (lists all device Gmail accounts directly)
        val primaryResult = runCredentialFlow(
            credentialManager = credentialManager,
            uiContext = uiContext,
            request = GetCredentialRequest.Builder()
                .addCredentialOption(
                    GetSignInWithGoogleOption.Builder(webClientId).build()
                )
                .build()
        )
        if (primaryResult.isSuccess) return primaryResult

        val primaryErr = primaryResult.exceptionOrNull()
        if (primaryErr is GetCredentialCancellationException) {
            Log.w(TAG, "Google Sign-In cancelled by user", primaryErr)
            return Result.failure(IllegalStateException("Sign-In cancelled. Select a Gmail ID to continue."))
        }

        // Fallback: show all Google accounts via GetGoogleIdOption if primary button flow had no credentials/unsupported
        if (primaryErr is NoCredentialException ||
            primaryErr is GetCredentialUnsupportedException ||
            primaryErr is GetCredentialCustomException
        ) {
            val fallbackOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(false)
                .setAutoSelectEnabled(false)
                .setServerClientId(webClientId)
                .build()
            val fallbackResult = runCredentialFlow(
                credentialManager = credentialManager,
                uiContext = uiContext,
                request = GetCredentialRequest.Builder()
                    .addCredentialOption(fallbackOption)
                    .build()
            )
            if (fallbackResult.isSuccess) return fallbackResult

            val fallbackErr = fallbackResult.exceptionOrNull()
            return when (fallbackErr) {
                is GetCredentialCancellationException ->
                    Result.failure(IllegalStateException("Sign-In cancelled. Select a Gmail ID to continue."))
                is NoCredentialException ->
                    Result.failure(IllegalStateException("No Gmail account found on this device. Please add a Google account in device Settings."))
                else ->
                    Result.failure(fallbackErr ?: IllegalStateException("Google Sign-In failed"))
            }
        }

        return Result.failure(primaryErr ?: IllegalStateException("Google Sign-In failed"))
    }

    private suspend fun runCredentialFlow(
        credentialManager: CredentialManager,
        uiContext: Context,
        request: GetCredentialRequest
    ): Result<FirebaseUser> {
        return try {
            val result = credentialManager.getCredential(uiContext, request)
            val credential = result.credential
            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
                val firebaseCred = GoogleAuthProvider.getCredential(googleIdTokenCredential.idToken, null)
                val authResult = Firebase.auth.signInWithCredential(firebaseCred).await()
                val user = authResult.user
                    ?: return Result.failure(IllegalStateException("Google Sign-In completed without user account"))
                Result.success(user)
            } else {
                Result.failure(IllegalStateException("Unsupported credential type"))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Credential flow error: ${e::class.java.simpleName}: ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun trySilentRestore(context: Context): FirebaseUser? {
        runCatching { Firebase.auth.currentUser }.getOrNull()?.let { return it }
        return try {
            val credentialManager = CredentialManager.create(context)
            val webClientId = context.getString(R.string.default_web_client_id)
            val googleIdOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(true)
                .setAutoSelectEnabled(true)
                .setServerClientId(webClientId)
                .build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()
            val result = credentialManager.getCredential(context, request)
            val credential = result.credential
            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val tokenCred = GoogleIdTokenCredential.createFrom(credential.data)
                val firebaseCred = GoogleAuthProvider.getCredential(tokenCred.idToken, null)
                Firebase.auth.signInWithCredential(firebaseCred).await().user
            } else {
                null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    suspend fun signOutCloud(context: Context) {
        withContext(NonCancellable) {
            runCatching {
                Firebase.auth.signOut()
            }
            runCatching {
                kotlinx.coroutines.withTimeoutOrNull(1_500L) {
                    CredentialManager.create(context)
                        .clearCredentialState(ClearCredentialStateRequest())
                }
            }
        }
    }
}
