package com.unravel.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.unravel.core.database.converter.DatabaseConverters
import com.unravel.core.database.dao.CustomPresetDao
import com.unravel.core.database.dao.SkillNodeDao
import com.unravel.core.database.entity.CustomPresetEntity
import com.unravel.core.database.entity.SkillNodeEntity
import com.unravel.core.database.seed.CurriculumSeed

@Database(
    entities = [
        SkillNodeEntity::class,
        CustomPresetEntity::class
    ],
    version = 2,
    exportSchema = false
)
@TypeConverters(DatabaseConverters::class)
abstract class UnravelDatabase : RoomDatabase() {

    abstract fun skillNodeDao(): SkillNodeDao
    abstract fun customPresetDao(): CustomPresetDao

    companion object {
        const val DATABASE_NAME = "unravel.db"

        /**
         * Non-destructive Room v1 -> v2 migration (WP-68 / JC-48 / Guardrail 6).
         * Preserves all existing `skill_nodes` mastery progress and `custom_presets` rows.
         */
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE skill_nodes ADD COLUMN hasSeenConceptBlueprint INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    "ALTER TABLE skill_nodes ADD COLUMN hasCompletedGuidedLearn INTEGER NOT NULL DEFAULT 0"
                )
            }
        }

        /**
         * Room callback that synchronously seeds the 14 curriculum skill nodes on database creation.
         */
        val SeedCallback: Callback = object : Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                super.onCreate(db)
                seedCurriculumNodes(db)
            }
        }

        fun buildDatabase(context: Context): UnravelDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                UnravelDatabase::class.java,
                DATABASE_NAME
            ).addMigrations(MIGRATION_1_2)
                .addCallback(SeedCallback)
                .build()
        }

        fun buildInMemoryDatabase(context: Context): UnravelDatabase {
            return Room.inMemoryDatabaseBuilder(
                context.applicationContext,
                UnravelDatabase::class.java
            ).addMigrations(MIGRATION_1_2)
                .addCallback(SeedCallback)
                .allowMainThreadQueries()
                .build()
        }

        fun seedCurriculumNodes(db: SupportSQLiteDatabase) {
            val converters = DatabaseConverters()
            db.beginTransaction()
            try {
                for (node in CurriculumSeed.INITIAL_SKILL_NODES) {
                    val prereqJson = converters.fromStringList(node.prerequisiteIds)
                    val isUnlockedInt = if (node.isUnlocked) 1 else 0
                    val seenBlueprintInt = if (node.hasSeenConceptBlueprint) 1 else 0
                    val completedLearnInt = if (node.hasCompletedGuidedLearn) 1 else 0
                    db.execSQL(
                        "INSERT OR REPLACE INTO skill_nodes " +
                            "(id, title, category, clusterIndex, prerequisiteIds, masteryState, isUnlocked, hasSeenConceptBlueprint, hasCompletedGuidedLearn) " +
                            "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                        arrayOf<Any>(
                            node.id,
                            node.title,
                            node.category,
                            node.clusterIndex,
                            prereqJson,
                            node.masteryState,
                            isUnlockedInt,
                            seenBlueprintInt,
                            completedLearnInt
                        )
                    )
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }
    }
}
