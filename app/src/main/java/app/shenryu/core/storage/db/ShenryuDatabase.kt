package app.shenryu.core.storage.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        LibraryEntryEntity::class,
        CustomCategoryEntity::class,
        LibraryEntryCategoryCrossRef::class,
        CategoryOrderEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
abstract class ShenryuDatabase : RoomDatabase() {

    abstract fun libraryDao(): LibraryDao

    companion object {
        const val DATABASE_NAME = "shenryu_library.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE library_entries ADD COLUMN pendingTrackerSync INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE library_entries ADD COLUMN lastNotifiedNumber REAL NOT NULL DEFAULT 0")
            }
        }

        fun create(context: Context): ShenryuDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                ShenryuDatabase::class.java,
                DATABASE_NAME,
            )
                .addMigrations(MIGRATION_1_2)
                .fallbackToDestructiveMigration(dropAllTables = false)
                .build()
    }
}
