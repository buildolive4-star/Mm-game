package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore by preferencesDataStore(name = "mindverse_settings")

@Entity(tableName = "player_progress")
data class PlayerProgressEntity(
    @PrimaryKey val id: Int = 1,
    val xp: Int = 0,
    val health: Int = 100,
    val maxHealth: Int = 100,
    val exploredSquare: Boolean = false,
    val locatedAshram: Boolean = false,
    val spokeRishiVedant: Boolean = false,
    val collectedScroll01: Boolean = false,
    val rangTempleBell: Boolean = false,
    val missionBonusAwarded: Boolean = false,
    val savedX: Float = 0f,
    val savedZ: Float = 50f
)

@Dao
interface PlayerProgressDao {
    @Query("SELECT * FROM player_progress WHERE id = 1")
    fun observeProgress(): Flow<PlayerProgressEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProgress(entity: PlayerProgressEntity)

    @Query("DELETE FROM player_progress")
    suspend fun clearProgress()
}

@Database(entities = [PlayerProgressEntity::class], version = 1, exportSchema = false)
abstract class MindVerseDatabase : RoomDatabase() {
    abstract fun progressDao(): PlayerProgressDao

    companion object {
        @Volatile
        private var INSTANCE: MindVerseDatabase? = null

        fun getInstance(context: Context): MindVerseDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    MindVerseDatabase::class.java,
                    "mindverse_local.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}

class GameRepository(private val context: Context) {
    private val dao = MindVerseDatabase.getInstance(context).progressDao()
    private val qualityKey = stringPreferencesKey("graphics_quality")

    val progressFlow: Flow<PlayerProgressState> = dao.observeProgress().map { entity ->
        if (entity == null) {
            PlayerProgressState()
        } else {
            PlayerProgressState(
                xp = entity.xp,
                health = entity.health,
                maxHealth = entity.maxHealth,
                exploredSquare = entity.exploredSquare,
                locatedAshram = entity.locatedAshram,
                spokeRishiVedant = entity.spokeRishiVedant,
                collectedScroll01 = entity.collectedScroll01,
                rangTempleBell = entity.rangTempleBell,
                missionBonusAwarded = entity.missionBonusAwarded,
                savedX = entity.savedX,
                savedZ = entity.savedZ
            )
        }
    }

    val graphicsQualityFlow: Flow<GraphicsQuality> = context.settingsDataStore.data.map { prefs ->
        val raw = prefs[qualityKey]
        GraphicsQuality.entries.firstOrNull { it.name == raw } ?: GraphicsQuality.MEDIUM
    }

    suspend fun saveProgress(state: PlayerProgressState) {
        dao.upsertProgress(
            PlayerProgressEntity(
                id = 1,
                xp = state.xp,
                health = state.health,
                maxHealth = state.maxHealth,
                exploredSquare = state.exploredSquare,
                locatedAshram = state.locatedAshram,
                spokeRishiVedant = state.spokeRishiVedant,
                collectedScroll01 = state.collectedScroll01,
                rangTempleBell = state.rangTempleBell,
                missionBonusAwarded = state.missionBonusAwarded,
                savedX = state.savedX,
                savedZ = state.savedZ
            )
        )
    }

    suspend fun resetProgress() {
        dao.clearProgress()
    }

    suspend fun setGraphicsQuality(quality: GraphicsQuality) {
        context.settingsDataStore.edit { prefs ->
            prefs[qualityKey] = quality.name
        }
    }
}
