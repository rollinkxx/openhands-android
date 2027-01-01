package dev.rollinkxx.openhands.data

import androidx.room.Entity

/** Cached conversation list row. Scoped to one account so switching never shows another account's list. */
@Entity(tableName = "cached_conversations", primaryKeys = ["id", "accountId"])
data class CachedConversation(
    val id: String,
    val accountId: String,
    val title: String?,
    val repository: String?,
    val branch: String?,
    val sandboxStatus: String,
    val executionStatus: String?,
    val updatedAt: String,
    val cachedAt: Long = System.currentTimeMillis(),
)
