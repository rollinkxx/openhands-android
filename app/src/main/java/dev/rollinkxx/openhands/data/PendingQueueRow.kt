package dev.rollinkxx.openhands.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * A message that the server has already accepted into its queue ("Antre N/10") but has not delivered
 * as an event yet, because the agent is still working.
 *
 * Kept apart from [QueuedMessage] on purpose: that one means "never reached the server, the app must
 * retry it". Reusing the same table would make the retry worker send a message the server already
 * holds, which is a duplicate.
 *
 * [baselineUserCount] is how many user messages with this exact text had already been delivered when
 * the row was written. The row is delivered once that count grows, which is what lets the chat hide
 * the queue row without comparing timestamps (and without breaking when the same text is sent twice).
 */
@Entity(
    tableName = "pending_messages",
    indices = [Index(value = ["conversationId", "createdAt"])],
)
data class PendingQueueRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val conversationId: String,
    val text: String,
    val baselineUserCount: Int,
    val createdAt: Long = System.currentTimeMillis(),
)
