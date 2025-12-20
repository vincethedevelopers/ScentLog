package com.example.scentlog

import android.content.Context
import androidx.room.*

@Dao
interface PerfumeDao {
    @Query("SELECT * FROM perfume_table ORDER BY id DESC")
    fun getAll(): List<Perfume> // Changed to non-suspend for easier usage in Flow later if needed, but fine for now.

    @Insert
    suspend fun insert(perfume: Perfume)

    @Delete
    suspend fun delete(perfume: Perfume)

    @Update // <--- NEW: Allows editing existing perfumes
    suspend fun update(perfume: Perfume)
}

// Note: Version changed from 1 to 2
@Database(entities = [Perfume::class], version = 2)
abstract class AppDatabase : RoomDatabase() {
    abstract fun perfumeDao(): PerfumeDao

    companion object {
        @Volatile private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "perfume_database"
                )
                    .fallbackToDestructiveMigration() // <--- NEW: Wipes DB if version changes on dev devices
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}