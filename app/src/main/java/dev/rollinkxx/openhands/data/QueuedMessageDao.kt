package dev.rollinkxx.openhands.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface QueuedMessageDao {
    @Query("SELECT * FROM queued_messages WHERE conversationId = :conversationId ORDER BY createdAt ASC")
    suspend fun getAll(conversationId: String): List<QueuedMessage>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: QueuedMessage): Long

    @Query("DELETE FROM queued_messages WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM queued_messages WHERE conversationId = :conversationId")
    suspend fun clear(conversationId: String)
}
