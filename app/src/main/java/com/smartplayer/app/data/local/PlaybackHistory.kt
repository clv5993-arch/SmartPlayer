package com.smartplayer.app.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import com.smartplayer.app.data.model.AppThemeMode
import com.smartplayer.app.data.model.DecoderMode
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "playback_history")
data class PlaybackHistoryEntity(
    @PrimaryKey val videoUri: String,
    val title: String,
    val lastPositionMs: Long,
    val durationMs: Long,
    val lastPlayedAt: Long,
    val folderPath: String,
    val sizeBytes: Long,
    val playCount: Int = 1
)

@Entity(tableName = "hidden_folders")
data class HiddenFolderEntity(
    @PrimaryKey val folderPath: String,
    val folderName: String,
    val hiddenAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "user_preferences")
data class UserPreferencesEntity(
    @PrimaryKey val id: Int = 1,
    val themeMode: String = AppThemeMode.DARK.name,
    val defaultPlaybackSpeed: Float = 1.0f,
    val autoRotate: Boolean = true,
    val resumePlayback: Boolean = true,
    val gestureControlsEnabled: Boolean = true,
    val subtitleFontSizeSp: Float = 18f,
    val subtitleTextColorHex: Long = 0xFFFFFFFFL,
    val subtitleBgOpacity: Float = 0.55f,
    val defaultSubtitleDelayMs: Long = 0L,
    val defaultDecoderMode: String = DecoderMode.AUTO.name,
    val hardwareAccelerationEnabled: Boolean = true,
    val backgroundAudioEnabled: Boolean = false,
    val defaultAudioDelayMs: Long = 0L,
    val audioBoostEnabled: Boolean = false,
    val appLanguageCode: String = "en"
)

@Dao
interface SmartPlayerDao {
    // Playback history
    @Query("SELECT * FROM playback_history ORDER BY lastPlayedAt DESC LIMIT :limit")
    fun observeRecentHistory(limit: Int = 20): Flow<List<PlaybackHistoryEntity>>

    @Query("SELECT * FROM playback_history")
    fun observeAllHistory(): Flow<List<PlaybackHistoryEntity>>

    @Query("SELECT * FROM playback_history WHERE videoUri = :uri LIMIT 1")
    suspend fun getHistoryForVideo(uri: String): PlaybackHistoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHistory(entry: PlaybackHistoryEntity)

    @Query("DELETE FROM playback_history WHERE videoUri = :uri")
    suspend fun deleteHistoryItem(uri: String)

    @Query("DELETE FROM playback_history")
    suspend fun clearAllHistory()

    // Hidden private folders
    @Query("SELECT * FROM hidden_folders ORDER BY folderName ASC")
    fun observeHiddenFolders(): Flow<List<HiddenFolderEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun hideFolder(folder: HiddenFolderEntity)

    @Query("DELETE FROM hidden_folders WHERE folderPath = :folderPath")
    suspend fun unhideFolder(folderPath: String)

    // Preferences
    @Query("SELECT * FROM user_preferences WHERE id = 1 LIMIT 1")
    fun observePreferences(): Flow<UserPreferencesEntity?>

    @Query("SELECT * FROM user_preferences WHERE id = 1 LIMIT 1")
    suspend fun getPreferencesOnce(): UserPreferencesEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun savePreferences(prefs: UserPreferencesEntity)
}

@Database(
    entities = [
        PlaybackHistoryEntity::class,
        HiddenFolderEntity::class,
        UserPreferencesEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class SmartPlayerDatabase : RoomDatabase() {
    abstract fun smartPlayerDao(): SmartPlayerDao

    companion object {
        @Volatile
        private var INSTANCE: SmartPlayerDatabase? = null

        fun getInstance(context: Context): SmartPlayerDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SmartPlayerDatabase::class.java,
                    "smart_player.db"
                ).fallbackToDestructiveMigration().build().also { INSTANCE = it }
            }
        }
    }
}

class PlaybackHistory(private val dao: SmartPlayerDao) {
    fun observeRecent(limit: Int = 20): Flow<List<PlaybackHistoryEntity>> =
        dao.observeRecentHistory(limit)

    fun observeAll(): Flow<List<PlaybackHistoryEntity>> =
        dao.observeAllHistory()

    suspend fun getLastPosition(videoUri: String): Long {
        val entry = dao.getHistoryForVideo(videoUri) ?: return 0L
        // If user watched past 97% of the video, restart from beginning
        return if (entry.durationMs > 0 && entry.lastPositionMs >= (entry.durationMs * 0.97).toLong()) {
            0L
        } else {
            entry.lastPositionMs.coerceAtLeast(0L)
        }
    }

    suspend fun recordProgress(
        videoUri: String,
        title: String,
        positionMs: Long,
        durationMs: Long,
        folderPath: String,
        sizeBytes: Long
    ) {
        val existing = dao.getHistoryForVideo(videoUri)
        val count = if (existing == null) 1 else existing.playCount
        dao.upsertHistory(
            PlaybackHistoryEntity(
                videoUri = videoUri,
                title = title,
                lastPositionMs = positionMs.coerceAtLeast(0L),
                durationMs = durationMs.coerceAtLeast(0L),
                lastPlayedAt = System.currentTimeMillis(),
                folderPath = folderPath,
                sizeBytes = sizeBytes,
                playCount = count
            )
        )
    }

    suspend fun remove(videoUri: String) = dao.deleteHistoryItem(videoUri)

    suspend fun clearAll() = dao.clearAllHistory()

    fun observeHiddenFolders(): Flow<List<HiddenFolderEntity>> = dao.observeHiddenFolders()

    suspend fun hideFolder(path: String, name: String) {
        dao.hideFolder(HiddenFolderEntity(folderPath = path, folderName = name))
    }

    suspend fun unhideFolder(path: String) {
        dao.unhideFolder(path)
    }

    fun observePreferences(): Flow<UserPreferencesEntity?> = dao.observePreferences()

    suspend fun getPreferencesOrDefault(): UserPreferencesEntity =
        dao.getPreferencesOnce() ?: UserPreferencesEntity()

    suspend fun savePreferences(prefs: UserPreferencesEntity) {
        dao.savePreferences(prefs)
    }
}
