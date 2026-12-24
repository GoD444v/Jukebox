package jukebox.music.data.db.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
import jukebox.music.data.db.entities.PlayHistoryEntity

@Dao
interface PlayHistoryDao {

    @Insert
    suspend fun insert(entry: PlayHistoryEntity)

    @Delete
    suspend fun delete(entry: PlayHistoryEntity)

    @Query("DELETE FROM play_history")
    suspend fun clear()

    /** Every play of one song (Laya's per-song "Remove from history"). */
    @Query("DELETE FROM play_history WHERE videoId = :videoId")
    suspend fun deleteForVideo(videoId: String)

    @Query("SELECT * FROM play_history ORDER BY playedAt DESC, id DESC")
    fun observeAll(): Flow<List<PlayHistoryEntity>>

    /**
     * How many times one video has been played. Drives "auto-download
     * frequently played songs", which uses the same rows the History screen
     * shows rather than a second counter that could drift from them.
     */
    @Query("SELECT COUNT(*) FROM play_history WHERE videoId = :videoId")
    suspend fun countFor(videoId: String): Int
}
