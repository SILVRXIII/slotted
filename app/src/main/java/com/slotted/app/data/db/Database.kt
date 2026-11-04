package com.slotted.app.data.db

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "games", indices = [Index(value = ["path"], unique = true), Index("platformId")])
data class Game(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val platformId: String,
    val path: String,
    val fileName: String,
    val title: String,
    val sizeBytes: Long = 0,
    val crc32: String? = null,

    // metadata
    val description: String? = null,
    val developer: String? = null,
    val publisher: String? = null,
    val genre: String? = null,
    val releaseYear: Int? = null,
    val players: String? = null,
    val rating: Float? = null, // 0..1

    // media (local file paths)
    val boxArt: String? = null,
    val labelArt: String? = null, // art used on the 3D cartridge / disc label
    val screenshot: String? = null,
    val logo: String? = null,
    val hero: String? = null,
    val icon: String? = null, // square game icon shown in the console carousel

    val scraped: Boolean = false,
    val scrapeSource: String? = null,

    // user
    val favorite: Boolean = false,
    val hidden: Boolean = false,
    val playCount: Int = 0,
    val lastPlayed: Long = 0,
    val emulatorOverride: String? = null,
    val shellTint: Long? = null, // ARGB tint for the cartridge plastic
    val addedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "platform_config")
data class PlatformConfig(
    @PrimaryKey val platformId: String,
    val emulatorId: String? = null,
    val retroarchCore: String? = null,
    val shellTint: Long? = null,
)

data class PlatformCount(val platformId: String, val count: Int)

@Dao
interface GameDao {
    @Query("SELECT * FROM games WHERE platformId = :platformId AND hidden = 0 ORDER BY title COLLATE NOCASE")
    fun gamesFor(platformId: String): Flow<List<Game>>

    @Query("SELECT * FROM games WHERE favorite = 1 AND hidden = 0 ORDER BY title COLLATE NOCASE")
    fun favorites(): Flow<List<Game>>

    @Query("SELECT * FROM games WHERE lastPlayed > 0 AND hidden = 0 ORDER BY lastPlayed DESC LIMIT :limit")
    fun recent(limit: Int = 20): Flow<List<Game>>

    @Query("SELECT * FROM games WHERE hidden = 0 AND title LIKE '%' || :q || '%' ORDER BY title COLLATE NOCASE LIMIT 200")
    fun search(q: String): Flow<List<Game>>

    @Query("SELECT platformId, COUNT(*) AS count FROM games WHERE hidden = 0 GROUP BY platformId")
    fun platformCounts(): Flow<List<PlatformCount>>

    @Query("SELECT * FROM games WHERE id = :id")
    fun observe(id: Long): Flow<Game?>

    @Query("SELECT * FROM games WHERE id = :id")
    suspend fun get(id: Long): Game?

    @Query("SELECT * FROM games WHERE platformId = :platformId AND boxArt IS NOT NULL AND hidden = 0 ORDER BY lastPlayed DESC, title LIMIT 3")
    suspend fun coverSample(platformId: String): List<Game>

    @Query("SELECT * FROM games")
    suspend fun allGames(): List<Game>

    @Query("SELECT * FROM games WHERE scraped = 0 OR :force = 1")
    suspend fun toScrape(force: Boolean): List<Game>

    @Query("SELECT * FROM games WHERE platformId = :platformId AND (scraped = 0 OR :force = 1)")
    suspend fun toScrapeFor(platformId: String, force: Boolean): List<Game>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(games: List<Game>)

    @Update
    suspend fun update(game: Game)

    @Query("DELETE FROM games WHERE id IN (:ids)")
    suspend fun deleteIds(ids: List<Long>)

    @Query("UPDATE games SET favorite = NOT favorite WHERE id = :id")
    suspend fun toggleFavorite(id: Long)

    @Query("UPDATE games SET playCount = playCount + 1, lastPlayed = :time WHERE id = :id")
    suspend fun markPlayed(id: Long, time: Long = System.currentTimeMillis())
}

@Dao
interface PlatformConfigDao {
    @Query("SELECT * FROM platform_config")
    fun all(): Flow<List<PlatformConfig>>

    @Query("SELECT * FROM platform_config WHERE platformId = :id")
    suspend fun get(id: String): PlatformConfig?

    @Upsert
    suspend fun upsert(config: PlatformConfig)
}

@Database(entities = [Game::class, PlatformConfig::class], version = 2, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun games(): GameDao
    abstract fun platformConfig(): PlatformConfigDao

    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE games ADD COLUMN icon TEXT")
            }
        }

        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "slotted.db")
                .addMigrations(MIGRATION_1_2)
                .fallbackToDestructiveMigration()
                .build()
    }
}
