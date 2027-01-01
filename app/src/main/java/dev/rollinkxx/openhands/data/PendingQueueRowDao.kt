package dev.rollinkxx.openhands.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query

@Dao
interface PendingQueueRowDao {
    @Query("SELECT * FROM pending_messages WHERE conversationId = :conversationId ORDER BY createdAt ASC, id ASC")
    suspend fun getAll(conversationId: String): List<PendingQueueRow>

    @Insert
    suspend fun insert(item: PendingQueueRow): Long

    @Query("DELETE FROM pending_messages WHERE id IN (:ids)")
    suspend fun deleteAll(ids: List<Long>)

    @Query("DELETE FROM pending_messages WHERE conversationId = :conversationId")
    suspend fun clear(conversationId: String)
}
