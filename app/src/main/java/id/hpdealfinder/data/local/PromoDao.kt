package id.hpdealfinder.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface PromoDao {

    @Query(
        """
        SELECT * FROM promos
        WHERE isInFeed = 1 AND eventTimestampMillis >= :feedCutoffMillis
        ORDER BY CASE WHEN statusStok = 'HABIS' THEN 1 ELSE 0 END ASC,
                 likeCount DESC,
                 eventTimestampMillis DESC,
                 updatedAtMillis DESC
        """
    )
    fun observeActiveFeed(feedCutoffMillis: Long): Flow<List<PromoEntity>>

    @Query(
        """
        SELECT * FROM promos
        WHERE isSaved = 1 AND (expiresAtMillis IS NULL OR expiresAtMillis > :nowMillis)
        ORDER BY savedAtMillis DESC
        """
    )
    fun observeSavedPromos(nowMillis: Long): Flow<List<PromoEntity>>

    @Query("SELECT * FROM promos WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): PromoEntity?

    @Query("SELECT * FROM promos WHERE dedupSignature = :signature AND isInFeed = 1 LIMIT 1")
    suspend fun getByDedupSignature(signature: String): PromoEntity?

    @Query("SELECT id FROM promos WHERE isInFeed = 1 AND aiSourceLabel NOT LIKE '%AI Offline%'")
    suspend fun getRemoteAiEnrichedIds(): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<PromoEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: PromoEntity)

    @Query("UPDATE promos SET statusStok = :statusStok, updatedAtMillis = :updatedAtMillis WHERE id = :id")
    suspend fun updateStockStatus(id: String, statusStok: String, updatedAtMillis: Long)

    @Query(
        """
        UPDATE promos
        SET isSaved = :isSaved,
            savedAtMillis = :savedAtMillis,
            expiresAtMillis = :expiresAtMillis,
            updatedAtMillis = :updatedAtMillis
        WHERE id = :id
        """
    )
    suspend fun updateSavedState(
        id: String,
        isSaved: Boolean,
        savedAtMillis: Long?,
        expiresAtMillis: Long?,
        updatedAtMillis: Long
    )

    @Query("DELETE FROM promos WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("UPDATE promos SET isInFeed = 0 WHERE isInFeed = 1 AND eventTimestampMillis < :feedCutoffMillis")
    suspend fun expireOldFeedItems(feedCutoffMillis: Long): Int

    @Query("DELETE FROM promos WHERE isSaved = 1 AND expiresAtMillis IS NOT NULL AND expiresAtMillis <= :nowMillis")
    suspend fun deleteExpiredSavedItems(nowMillis: Long): Int

    @Query("DELETE FROM promos WHERE isInFeed = 0 AND isSaved = 0")
    suspend fun deleteOrphanItems(): Int
}
