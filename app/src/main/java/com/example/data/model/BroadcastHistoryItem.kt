package com.example.data.model

data class BroadcastHistoryItem(
    val id: String,
    val type: String,
    val title: String,
    val message: String,
    val link: String? = null,
    val deliveryStatus: String = "db_only",
    val fcmSent: Boolean = false,
    val fcmMessageId: String? = null,
    val fcmError: String? = null,
    val receivedCount: Int = 0,
    val targetUserCount: Int = 0,
    val subscribedCount: Int = 0,
    val createdAtEpoch: Long = 0L,
)
