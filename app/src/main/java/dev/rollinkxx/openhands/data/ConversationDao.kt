package dev.rollinkxx.openhands.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface ConversationDao {
    @Query("SELECT * FROM cached_conversations ORDER BY updatedAt DESC")
    suspend fun getAll(): List<CachedConversation>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<CachedConversation>)

    @Query("DELETE FROM cached_conversations")
    suspend fun clear()
}
