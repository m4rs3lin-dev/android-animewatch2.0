package ru.animemars.data

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "users", indices = [Index(value = ["login"], unique = true)])
data class User(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val login: String,
    val salt: String,
    val hash: String,
)

@Entity(tableName = "favorites", primaryKeys = ["userId", "titleKey"])
data class Favorite(
    val userId: Long,
    val titleKey: String,
    val title: String,
    val poster: String?,
    val refs: String,
    val addedAt: Long,
)

@Entity(tableName = "progress", primaryKeys = ["userId", "titleKey", "episode"])
data class Progress(
    val userId: Long,
    val titleKey: String,
    val episode: Double,
    val voiceId: String,
    val voiceName: String,
    val title: String,
    val poster: String?,
    val refs: String,
    val positionMs: Long,
    val durationMs: Long,
    val updatedAt: Long,
)

@Dao
interface UserDao {
    @Insert
    suspend fun insert(user: User): Long

    @Query("SELECT * FROM users WHERE login = :login")
    suspend fun byLogin(login: String): User?

    @Query("SELECT * FROM users WHERE id = :id")
    suspend fun byId(id: Long): User?
}

@Dao
interface LibraryDao {
    @Query("SELECT * FROM favorites WHERE userId = :user ORDER BY addedAt DESC")
    fun favorites(user: Long): Flow<List<Favorite>>

    @Upsert
    suspend fun addFavorite(favorite: Favorite)

    @Query("DELETE FROM favorites WHERE userId = :user AND titleKey = :key")
    suspend fun removeFavorite(user: Long, key: String)

    /** Последняя просмотренная серия каждого тайтла. */
    @Query(
        "SELECT * FROM progress p WHERE userId = :user AND updatedAt = " +
            "(SELECT MAX(updatedAt) FROM progress WHERE userId = :user AND titleKey = p.titleKey) " +
            "ORDER BY updatedAt DESC"
    )
    fun history(user: Long): Flow<List<Progress>>

    @Query("SELECT * FROM progress WHERE userId = :user AND titleKey = :key ORDER BY updatedAt DESC")
    fun titleProgress(user: Long, key: String): Flow<List<Progress>>

    @Query("SELECT * FROM progress WHERE userId = :user AND titleKey = :key AND episode = :episode")
    suspend fun progress(user: Long, key: String, episode: Double): Progress?

    @Upsert
    suspend fun save(progress: Progress)

    @Query("DELETE FROM progress WHERE userId = :user")
    suspend fun clearHistory(user: Long)
}

@Database(entities = [User::class, Favorite::class, Progress::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun users(): UserDao
    abstract fun library(): LibraryDao

    companion object {
        fun create(context: Context) =
            Room.databaseBuilder(context, AppDatabase::class.java, "animemars.db").build()
    }
}
