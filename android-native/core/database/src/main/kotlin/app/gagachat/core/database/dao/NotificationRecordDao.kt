package app.gagachat.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import app.gagachat.core.database.entity.NotificationRecordEntity
import kotlinx.coroutines.flow.Flow

/**
 * Owner-scoped access to the local Notification Centre history.
 *
 * Every query filters by [ownerId] so switching accounts on a shared device
 * never exposes the previous user's notification history. Inserts use
 * [OnConflictStrategy.IGNORE] on the unique `dedupKey` so a duplicate push is
 * collapsed rather than shown twice.
 */
@Dao
interface NotificationRecordDao {

    /** Returns the inserted row id, or -1 when the dedup key already existed. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(record: NotificationRecordEntity): Long

    @Query(
        "SELECT * FROM notification_records WHERE ownerId = :ownerId " +
            "ORDER BY createdAt DESC LIMIT :limit OFFSET :offset",
    )
    suspend fun page(ownerId: String, limit: Int, offset: Int): List<NotificationRecordEntity>

    @Query(
        "SELECT * FROM notification_records WHERE ownerId = :ownerId " +
            "ORDER BY createdAt DESC LIMIT :limit",
    )
    fun observeRecent(ownerId: String, limit: Int = 200): Flow<List<NotificationRecordEntity>>

    @Query(
        "SELECT * FROM notification_records WHERE ownerId = :ownerId AND groupName = :groupName " +
            "ORDER BY createdAt DESC LIMIT :limit",
    )
    fun observeByGroup(
        ownerId: String,
        groupName: String,
        limit: Int = 200,
    ): Flow<List<NotificationRecordEntity>>

    @Query("SELECT COUNT(*) FROM notification_records WHERE ownerId = :ownerId AND read = 0")
    fun observeUnreadCount(ownerId: String): Flow<Int>

    @Query("SELECT COUNT(*) FROM notification_records WHERE ownerId = :ownerId AND read = 0")
    suspend fun unreadCount(ownerId: String): Int

    @Query("SELECT EXISTS(SELECT 1 FROM notification_records WHERE ownerId = :ownerId AND dedupKey = :dedupKey)")
    suspend fun exists(ownerId: String, dedupKey: String): Boolean

    @Query("UPDATE notification_records SET read = 1 WHERE ownerId = :ownerId AND id = :id")
    suspend fun markRead(ownerId: String, id: String)

    @Query("UPDATE notification_records SET read = 0 WHERE ownerId = :ownerId AND id = :id")
    suspend fun markUnread(ownerId: String, id: String)

    @Query("UPDATE notification_records SET read = 1 WHERE ownerId = :ownerId")
    suspend fun markAllRead(ownerId: String)

    @Query("DELETE FROM notification_records WHERE ownerId = :ownerId AND id = :id")
    suspend fun delete(ownerId: String, id: String)

    @Query("DELETE FROM notification_records WHERE ownerId = :ownerId")
    suspend fun clear(ownerId: String)

    /** Trim history so the local table cannot grow without bound. */
    @Query(
        "DELETE FROM notification_records WHERE ownerId = :ownerId AND id NOT IN " +
            "(SELECT id FROM notification_records WHERE ownerId = :ownerId " +
            "ORDER BY createdAt DESC LIMIT :keep)",
    )
    suspend fun trim(ownerId: String, keep: Int = 500)
}
