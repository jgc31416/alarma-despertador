package com.despertador.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.despertador.data.local.dao.AlarmDao
import com.despertador.data.local.entity.AlarmEntity

@Database(entities = [AlarmEntity::class], version = 2, exportSchema = false)
abstract class DespertadorDatabase : RoomDatabase() {
    abstract fun alarmDao(): AlarmDao

    companion object {
        private val ADD_VIBRATE = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE alarms ADD COLUMN vibrate INTEGER NOT NULL DEFAULT 0")
            }
        }

        /**
         * The only way to open the database: whichever component runs first after an update,
         * including the receiver of a firing alarm, has to apply the migrations.
         */
        fun open(context: Context): DespertadorDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                DespertadorDatabase::class.java,
                "despertador.db"
            ).addMigrations(ADD_VIBRATE).build()
    }
}
