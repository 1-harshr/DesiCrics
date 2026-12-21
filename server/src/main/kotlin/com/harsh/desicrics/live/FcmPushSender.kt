package com.harsh.desicrics.live

import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.MessagingErrorCode
import com.google.firebase.messaging.MulticastMessage
import com.google.firebase.messaging.Notification
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Firebase Cloud Messaging, through the Admin [app]. */
class FcmPushSender(app: FirebaseApp) : PushSender {

    private val messaging: FirebaseMessaging = FirebaseMessaging.getInstance(app)

    override suspend fun send(tokens: List<String>, title: String, body: String, data: Map<String, String>): List<String> =
        multicast(tokens) { it.setNotification(Notification.builder().setTitle(title).setBody(body).build()).putAllData(data) }

    override suspend fun sendData(tokens: List<String>, data: Map<String, String>): List<String> =
        multicast(tokens) { it.putAllData(data) }

    private suspend fun multicast(tokens: List<String>, build: (MulticastMessage.Builder) -> MulticastMessage.Builder): List<String> =
        withContext(Dispatchers.IO) {
            // FCM takes up to 500 tokens per call.
            tokens.chunked(500).flatMap { batch ->
                val message = build(MulticastMessage.builder().addAllTokens(batch)).build()
                val response = messaging.sendEachForMulticast(message)
                response.responses.mapIndexedNotNull { i, sent ->
                    batch[i].takeIf { !sent.isSuccessful && sent.exception?.messagingErrorCode == MessagingErrorCode.UNREGISTERED }
                }
            }
        }
}
