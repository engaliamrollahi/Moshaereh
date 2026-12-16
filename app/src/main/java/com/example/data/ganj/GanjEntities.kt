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
    val isFeatured: Boolean = false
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

    @Query("SELECT COUNT(*) FROM poets")
    suspend fun getPoetCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPoets(poets: List<PoetEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBooks(books: List<BookEntity>)

    @Query("DELETE FROM books")
    suspend fun clearBooks()

    @Transaction
    suspend fun replaceCatalog(poets: List<PoetEntity>, books: List<BookEntity>) {
        clearBooks()
        insertPoets(poets)
        insertBooks(books)
    }
}

@Database(
    entities = [PoetEntity::class, BookEntity::class],
    version = 1,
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
                ).build().also { INSTANCE = it }
            }
        }
    }
}
