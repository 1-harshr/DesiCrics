package com.harsh.desicrics

import com.google.android.gms.tasks.Task
import com.google.firebase.messaging.FirebaseMessaging
import com.harsh.desicrics.data.PushTokens
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** This phone's Firebase Cloud Messaging token. */
object FcmPushTokens : PushTokens {
    override suspend fun current(): String? = FirebaseMessaging.getInstance().token.await()

    override suspend fun forget() {
        FirebaseMessaging.getInstance().deleteToken().await()
    }
}

private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { done ->
    addOnSuccessListener { done.resume(it) }
    addOnFailureListener { done.resumeWithException(it) }
    addOnCanceledListener { done.cancel() }
}
