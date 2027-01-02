package dev.rollinkxx.openhands.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

/** One agent-network mission: a goal split into workers in the source conversation's sandbox. */
@Entity(tableName = "missions", primaryKeys = ["id", "accountId"])
data class Mission(
    val id: String,
    val accountId: String,
    val sourceConversationId: String,
    val sourceTitle: String?,
    val sandboxId: String?,
    val goal: String,
    val status: String,
    val mergeConversationId: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
    val verifyConversationId: String? = null,
    val verifyVerdict: String? = null,
)

/** One worker conversation of a mission, in plan order. */
@Entity(tableName = "mission_workers", primaryKeys = ["id", "accountId"])
data class MissionWorker(
    val id: String,
    val accountId: String,
    val missionId: String,
    val position: Int,
    val role: String,
    val title: String,
    val prompt: String,
    val workspace: String = "new",
    val conversationId: String? = null,
    val stage: String,
    val detail: String? = null,
    val updatedAt: Long,
)

@Dao
interface MissionDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMission(mission: Mission)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWorkers(workers: List<MissionWorker>)

    @Query("SELECT * FROM missions WHERE id = :id AND accountId = :accountId LIMIT 1")
    suspend fun mission(id: String, accountId: String): Mission?

    @Query(
        "SELECT * FROM missions WHERE sourceConversationId = :sourceConversationId AND accountId = :accountId " +
            "ORDER BY createdAt DESC LIMIT 1",
    )
    suspend fun latestForSource(sourceConversationId: String, accountId: String): Mission?

    @Query("SELECT * FROM mission_workers WHERE missionId = :missionId AND accountId = :accountId ORDER BY position ASC")
    suspend fun workers(missionId: String, accountId: String): List<MissionWorker>

    @Query("SELECT * FROM mission_workers WHERE id = :id AND accountId = :accountId LIMIT 1")
    suspend fun worker(id: String, accountId: String): MissionWorker?

    @Query("DELETE FROM mission_workers WHERE missionId = :missionId AND accountId = :accountId")
    suspend fun deleteWorkers(missionId: String, accountId: String)
}
