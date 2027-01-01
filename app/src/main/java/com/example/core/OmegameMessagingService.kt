package com.example.core

import android.content.Context
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import com.example.R
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

class OmegameMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        Log.d(TAG, "FCM token refreshed")
        subscribeDefaultTopics()
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val broadcastId = message.data["broadcastId"]?.trim().orEmpty()
        if (broadcastId.matches(SAFE_ID_REGEX)) {
            recordFcmReceipt(broadcastId)
        }
        val title = message.notification?.title
            ?: message.data["title"]
            ?: "omegame"
        val body = message.notification?.body
            ?: message.data["message"]
            ?: message.data["body"]
            ?: return
        val link = message.data["link"]?.takeIf { it.startsWith("https://", ignoreCase = true) }
        val notifId = (System.currentTimeMillis() and 0x7FFFFFFF).toInt()
        NotificationHelper.notifyDealOrFreeGame(
            context = applicationContext,
            notificationId = notifId,
            title = title,
            body = body,
            isDropChannel = true,
            actionUrl = link,
        )
    }

    private fun recordFcmReceipt(broadcastId: String) {
        runCatching {
            val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
            val dbId = applicationContext.getString(R.string.firestore_database_id)
            val db = FirebaseFirestore.getInstance(dbId)
            val receipt = hashMapOf<String, Any>(
                "userId" to uid,
                "source" to "fcm",
                "deliveredAt" to FieldValue.serverTimestamp(),
            )
            db.collection("broadcasts")
                .document(broadcastId)
                .collection("receipts")
                .document(uid)
                .set(receipt)
                .addOnFailureListener { err ->
                    Log.d(TAG, "FCM receipt skipped: ${err.message}")
                }
        }.onFailure { err ->
            Log.w(TAG, "Could not record FCM receipt: ${err.message}")
        }
    }

    companion object {
        private const val TAG = "OmegameFCM"
        private val SAFE_ID_REGEX = Regex("^[a-zA-Z0-9_-]{1,128}$")
        const val TOPIC_ALL = "omegame_all"
        const val TOPIC_UPDATES = "omegame_updates"

        fun subscribeDefaultTopics(context: Context? = null) {
            runCatching {
                val messaging = FirebaseMessaging.getInstance()
                val allTask = messaging.subscribeToTopic(TOPIC_ALL)
                messaging.subscribeToTopic(TOPIC_UPDATES)
                if (context != null) {
                    val appCtx = context.applicationContext
                    allTask.addOnCompleteListener { task ->
                        syncDeviceRegistration(appCtx, fcmTopicAll = task.isSuccessful)
                    }
                }
            }.onFailure { err ->
                Log.w(TAG, "FCM topic subscription skipped: ${err.message}")
            }
        }

        /**
         * Stores minimal non-PII notification readiness for the signed-in user
         * so Admin/Creator can verify multi-user delivery reach (never stores raw tokens or email).
         */
        fun syncDeviceRegistration(context: Context, fcmTopicAll: Boolean = true) {
            runCatching {
                val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
                val dbId = context.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(dbId)
                val enabled = runCatching {
                    NotificationManagerCompat.from(context).areNotificationsEnabled()
                }.getOrDefault(false)
                val payload = hashMapOf<String, Any>(
                    "userId" to uid,
                    "platform" to "android",
                    "fcmTopicAll" to fcmTopicAll,
                    "notificationsEnabled" to enabled,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                db.collection("notificationDevices")
                    .document(uid)
                    .set(payload)
                    .addOnFailureListener { err ->
                        Log.d(TAG, "Device notification registration skipped: ${err.message}")
                    }
            }.onFailure { err ->
                Log.w(TAG, "Could not sync notification device registration: ${err.message}")
            }
        }
    }
}
