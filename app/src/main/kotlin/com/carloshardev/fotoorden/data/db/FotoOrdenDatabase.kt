package com.carloshardev.fotoorden.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
  entities = [
    PhotoEntity::class,
    PersonClusterEntity::class,
    FaceInstanceEntity::class,
    DismissedMergePairEntity::class,
  ],
  version = 2,
  exportSchema = false,
)
abstract class FotoOrdenDatabase : RoomDatabase() {
  abstract fun fotoOrdenDao(): FotoOrdenDao

  companion object {
    @Volatile
    private var INSTANCE: FotoOrdenDatabase? = null

    private val MIGRATION_1_2 = object : Migration(1, 2) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `dismissed_merge_pairs` (
            `personAId` INTEGER NOT NULL,
            `personBId` INTEGER NOT NULL,
            `dismissedAtMillis` INTEGER NOT NULL,
            PRIMARY KEY(`personAId`, `personBId`)
          )
          """.trimIndent(),
        )
      }
    }

    fun getInstance(context: Context): FotoOrdenDatabase {
      return INSTANCE ?: synchronized(this) {
        INSTANCE ?: Room.databaseBuilder(
          context.applicationContext,
          FotoOrdenDatabase::class.java,
          "fotoorden.db",
        )
          .addMigrations(MIGRATION_1_2)
          .fallbackToDestructiveMigration(dropAllTables = true)
          .build()
          .also { INSTANCE = it }
      }
    }
  }
}
