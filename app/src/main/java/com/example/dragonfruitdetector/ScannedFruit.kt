package com.example.dragonfruitdetector

import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Database
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "scanned_fruits")
data class ScannedFruit(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val label: String,
    val confidence: Int,
    val timestamp: Long = System.currentTimeMillis()
)

@Dao
interface ScannedFruitDao {
    @Insert
    suspend fun insert(fruit: ScannedFruit)

    @Query("SELECT * FROM scanned_fruits ORDER BY timestamp DESC")
    fun getAllScannedFruits(): Flow<List<ScannedFruit>>

    @Query("DELETE FROM scanned_fruits")
    suspend fun deleteAll()
}

@Database(entities = [ScannedFruit::class], version = 1)
abstract class AppDatabase : RoomDatabase() {
    abstract fun fruitDao(): ScannedFruitDao
}
