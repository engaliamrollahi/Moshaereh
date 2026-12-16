package com.example.data.ganj

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "poets")
data class PoetEntity(
    @PrimaryKey val id: Int,
    val name: String,
    val fullName: String,
    val centuryOrder: Int,
    val centuryLabel: String,
    val lifespan: String,
    val isFeatured: Boolean = false,
    val imageUrl: String = ""
)

@Entity(
    tableName = "books",
    foreignKeys = [
        ForeignKey(
            entity = PoetEntity::class,
            parentColumns = ["id"],
            childColumns = ["poetId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["poetId"])]
)
data class BookEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val poetId: Int,
    val title: String
)

@Entity(
    tableName = "poem_verses",
    indices = [Index(value = ["startLetter"]), Index(value = ["poetId"])]
)
data class PoemVerseEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val poetId: Int,
    val poetName: String,
    val bookTitle: String,
    val startLetter: String,
    val endLetter: String,
    val verse: String,
    val normalizedVerse: String
)

@Entity(tableName = "local_matches")
data class LocalMatchEntity(
    @PrimaryKey val id: String,
    val startLetter: String,
    val starterRole: String,
    val userScore: Int,
    val aiScore: Int,
    val userVerseCount: Int,
    val aiVerseCount: Int,
    val hintsUsed: Int,
    val surrendered: Boolean,
    val lastVersePreview: String,
    val createdAtMillis: Long
)

data class PoetWithBooks(
    @Embedded val poet: PoetEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "poetId"
    )
    val books: List<BookEntity>
)

@Dao
interface GanjDao {
    @Transaction
    @Query("SELECT * FROM poets ORDER BY centuryOrder ASC, id ASC")
    fun observeAllPoetsWithBooks(): Flow<List<PoetWithBooks>>

    @Query("SELECT * FROM poets")
    suspend fun getAllPoets(): List<PoetEntity>

    @Query("SELECT COUNT(*) FROM poets")
    suspend fun getPoetCount(): Int

    @Query("SELECT COUNT(*) FROM poem_verses")
    suspend fun getVerseCount(): Int

    @Query("SELECT * FROM poem_verses")
    suspend fun getAllVerses(): List<PoemVerseEntity>

    @Query("SELECT * FROM poem_verses WHERE startLetter = :startLetter")
    suspend fun getVersesByStartLetter(startLetter: String): List<PoemVerseEntity>

    @Query("UPDATE poets SET imageUrl = :imageUrl WHERE id = :poetId")
    suspend fun updatePoetImageUrl(poetId: Int, imageUrl: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPoets(poets: List<PoetEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBooks(books: List<BookEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVerses(verses: List<PoemVerseEntity>)

    @Query("DELETE FROM books")
    suspend fun clearBooks()

    @Query("DELETE FROM poem_verses")
    suspend fun clearVerses()

    @Transaction
    suspend fun replaceCatalog(
        poets: List<PoetEntity>,
        books: List<BookEntity>,
        verses: List<PoemVerseEntity>
    ) {
        clearBooks()
        clearVerses()
        insertPoets(poets)
        insertBooks(books)
        insertVerses(verses)
    }

    @Query("SELECT * FROM local_matches ORDER BY createdAtMillis DESC")
    fun observeLocalMatches(): Flow<List<LocalMatchEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLocalMatch(match: LocalMatchEntity)

    @Query("DELETE FROM local_matches WHERE id = :matchId")
    suspend fun deleteLocalMatch(matchId: String)
}

@Database(
    entities = [PoetEntity::class, BookEntity::class, PoemVerseEntity::class, LocalMatchEntity::class],
    version = 2,
    exportSchema = false
)
abstract class GanjDatabase : RoomDatabase() {
    abstract fun ganjDao(): GanjDao

    companion object {
        @Volatile
        private var INSTANCE: GanjDatabase? = null

        fun getInstance(context: Context): GanjDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    GanjDatabase::class.java,
                    "ganj_catalog.db"
                )
                    .fallbackToDestructiveMigration(true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
