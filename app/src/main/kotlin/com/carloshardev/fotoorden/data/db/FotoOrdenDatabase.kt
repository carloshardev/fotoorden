package com.carloshardev.fotoorden.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
  entities = [
    PhotoEntity::class,
    PersonClusterEntity::class,
    FaceInstanceEntity::class,
  ],
  version = 1,
  exportSchema = false,
)
abstract class FotoOrdenDatabase : RoomDatabase() {
  abstract fun fotoOrdenDao(): FotoOrdenDao

  companion object {
    @Volatile
    private var INSTANCE: FotoOrdenDatabase? = null

    fun getInstance(context: Context): FotoOrdenDatabase {
      return INSTANCE ?: synchronized(this) {
        INSTANCE ?: Room.databaseBuilder(
          context.applicationContext,
          FotoOrdenDatabase::class.java,
          "fotoorden.db",
        )
          .fallbackToDestructiveMigration(dropAllTables = true)
          .build()
          .also { INSTANCE = it }
      }
    }
  }
}
