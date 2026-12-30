package dev.rollinkxx.openhands.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "cached_conversations")
data class CachedConversation(
    @PrimaryKey val id: String,
    val title: String?,
    val repository: String?,
    val branch: String?,
    val sandboxStatus: String,
    val executionStatus: String?,
    val updatedAt: String,
    val cachedAt: Long = System.currentTimeMillis(),
)
