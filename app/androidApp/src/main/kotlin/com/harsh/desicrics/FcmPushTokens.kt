package com.harsh.desicrics

import android.content.Context
import androidx.core.app.NotificationManagerCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.google.android.gms.tasks.Task
import com.google.firebase.messaging.FirebaseMessaging
import com.harsh.desicrics.data.PushTokens
import com.harsh.desicrics.data.SignedIn
import kotlinx.coroutines.suspendCancellableCoroutine
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** This phone's Firebase Cloud Messaging token, and the notifications the app has shown. */
class FcmPushTokens(private val context: Context) : PushTokens {
    override suspend fun current(): String? = FirebaseMessaging.getInstance().token.await()

    override suspend fun forget() {
        FirebaseMessaging.getInstance().deleteToken().await()
    }

    override fun forgetLater() {
        val retry = OneTimeWorkRequestBuilder<ForgetPushTokenWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        runCatching { WorkManager.getInstance(context).enqueueUniqueWork(ForgetPushTokenWorker.NAME, ExistingWorkPolicy.REPLACE, retry) }
    }

    override fun clearShown() {
        runCatching { NotificationManagerCompat.from(context).cancelAll() }
    }
}

/**
 * Throws away the push token after a sign-out that couldn't, once the phone is online (#258). Until then the
 * server may still send the old account's notifications to it. If someone has signed in since, the token is theirs
 * now (registering it moved it to their account), so it stays.
 */
class ForgetPushTokenWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params), KoinComponent {
    private val signedIn: SignedIn by inject()

    override suspend fun doWork(): Result {
        if (signedIn()) return Result.success()
        return runCatching { FirebaseMessaging.getInstance().deleteToken().await() }
            .fold(onSuccess = { Result.success() }, onFailure = { Result.retry() })
    }

    companion object {
        const val NAME = "forget-push-token"
    }
}

private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { done ->
    addOnSuccessListener { done.resume(it) }
    addOnFailureListener { done.resumeWithException(it) }
    // A cancelled task is a failed step, not a cancelled caller: signing out must still go on.
    addOnCanceledListener { done.resumeWithException(IllegalStateException("Push token task was cancelled")) }
}
