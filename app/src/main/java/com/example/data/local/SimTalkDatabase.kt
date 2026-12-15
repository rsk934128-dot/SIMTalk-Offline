package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        PeerContactEntity::class,
        SimMessageEntity::class,
        SimCallLogEntity::class
    ],
    version = 3,
    exportSchema = false
)
@TypeConverters(SimTalkConverters::class)
abstract class SimTalkDatabase : RoomDatabase() {
    abstract fun simTalkDao(): SimTalkDao

    companion object {
        @Volatile
        private var INSTANCE: SimTalkDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE peer_contacts ADD COLUMN deviceAlias TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE peer_contacts ADD COLUMN groupTag TEXT NOT NULL DEFAULT 'Nearby Peer'")
                db.execSQL("ALTER TABLE peer_contacts ADD COLUMN isPinned INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE peer_contacts ADD COLUMN isE2eeEnabled INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE peer_contacts ADD COLUMN sharedSecretBase64 TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE peer_contacts ADD COLUMN keyFingerprint TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE sim_messages ADD COLUMN isEncrypted INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE sim_messages ADD COLUMN wireCiphertext TEXT NOT NULL DEFAULT ''")
            }
        }

        fun getInstance(context: Context): SimTalkDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SimTalkDatabase::class.java,
                    "simtalk_offline.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
