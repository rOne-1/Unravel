package com.unravel.core.database

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import com.unravel.core.database.entity.CustomPresetEntity
import com.unravel.core.database.seed.CurriculumSeed
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class UnravelDatabaseTest {

    private lateinit var db: UnravelDatabase

    @Before
    fun setUp() {
        val context: Context = RuntimeEnvironment.getApplication()
        db = Room.inMemoryDatabaseBuilder(context, UnravelDatabase::class.java)
            .addCallback(UnravelDatabase.SeedCallback)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun databaseInitialSeedContainsExactly14CurriculumNodes() = runTest {
        val count = db.skillNodeDao().getSkillNodeCount()
        assertEquals(14, count)

        val allNodes = db.skillNodeDao().getAllSkillNodes().first()
        assertEquals(14, allNodes.size)

        // Verify entry point TWO_POINTERS is unlocked
        val twoPointers = db.skillNodeDao().getSkillNodeById("two_pointers")
        assertNotNull(twoPointers)
        assertTrue(twoPointers!!.isUnlocked)
        assertEquals("UNEXPLORED", twoPointers.masteryState)
        assertTrue(twoPointers.prerequisiteIds.isEmpty())

        // Verify all 14 node IDs match the expected curriculum IDs
        val expectedIds = CurriculumSeed.INITIAL_SKILL_NODES.map { it.id }.toSet()
        val actualIds = allNodes.map { it.id }.toSet()
        assertEquals(expectedIds, actualIds)
    }

    @Test
    fun skillNodeDaoUpdateOperationsCorrectlyUpdateMasteryAndUnlockStatus() = runTest {
        val nodeId = "sliding_window"
        val initial = db.skillNodeDao().getSkillNodeById(nodeId)
        assertNotNull(initial)
        assertEquals(false, initial!!.isUnlocked)
        assertEquals("UNEXPLORED", initial.masteryState)

        // Unlock node
        db.skillNodeDao().updateUnlockedState(nodeId, true)
        val afterUnlock = db.skillNodeDao().getSkillNodeById(nodeId)
        assertTrue(afterUnlock!!.isUnlocked)

        // Update mastery
        db.skillNodeDao().updateMasteryState(nodeId, "MASTERED")
        val afterMastery = db.skillNodeDao().getSkillNodeById(nodeId)
        assertEquals("MASTERED", afterMastery!!.masteryState)
    }

    @Test
    fun customPresetDaoSupportsInsertionQueryAndDeletion() = runTest {
        val preset = CustomPresetEntity(
            id = "preset_1",
            algorithmId = "two_pointers",
            name = "Test Two Pointers Preset",
            datasetPayload = "{\"values\":[1,2,3,4,5]}",
            createdAtEpochMs = 1700000000000L
        )

        db.customPresetDao().insertCustomPreset(preset)

        val retrieved = db.customPresetDao().getCustomPresetById("preset_1")
        assertNotNull(retrieved)
        assertEquals("Test Two Pointers Preset", retrieved!!.name)
        assertEquals("{\"values\":[1,2,3,4,5]}", retrieved.datasetPayload)

        val presetsForAlgo = db.customPresetDao().getCustomPresetsByAlgorithm("two_pointers").first()
        assertEquals(1, presetsForAlgo.size)
        assertEquals("preset_1", presetsForAlgo[0].id)

        // Delete preset
        db.customPresetDao().deleteCustomPresetById("preset_1")
        val afterDelete = db.customPresetDao().getCustomPresetById("preset_1")
        assertNull(afterDelete)
        assertEquals(0, db.customPresetDao().getPresetCountByAlgorithm("two_pointers"))
    }

    @Test
    fun markConceptBlueprintSeenAndGuidedLearnProgressionNeverDowngradesMastered() = runTest {
        val dao = db.skillNodeDao()
        val nodeId = "two_pointers"

        val initial = dao.getSkillNodeById(nodeId)!!
        assertFalse(initial.hasSeenConceptBlueprint)
        assertFalse(initial.hasCompletedGuidedLearn)
        assertEquals("UNEXPLORED", initial.masteryState)

        dao.markConceptBlueprintSeen(nodeId)
        val afterBlueprint = dao.getSkillNodeById(nodeId)!!
        assertTrue(afterBlueprint.hasSeenConceptBlueprint)

        // Completing guided LEARN elevates UNEXPLORED -> TINKERED
        dao.markGuidedLearnCompleted(nodeId)
        val afterLearn = dao.getSkillNodeById(nodeId)!!
        assertTrue(afterLearn.hasCompletedGuidedLearn)
        assertEquals("TINKERED", afterLearn.masteryState)

        // Promote to MASTERED and re-run guided LEARN -> MUST NOT downgrade MASTERED
        dao.updateMasteryState(nodeId, "MASTERED")
        dao.markGuidedLearnCompleted(nodeId)
        val afterMasteredLearn = dao.getSkillNodeById(nodeId)!!
        assertTrue(afterMasteredLearn.hasCompletedGuidedLearn)
        assertEquals("MASTERED", afterMasteredLearn.masteryState)
    }

    @Test
    fun migration1To2PreservesExistingSkillNodesAndCustomPresetsWithoutDataLoss() = runTest {
        val context: Context = RuntimeEnvironment.getApplication()
        val dbName = "unravel_migration_1_2_test.db"
        context.deleteDatabase(dbName)
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()

        // Create authentic v1 schema and seed user progress + custom preset
        val v1Db = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        v1Db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `skill_nodes` (
                `id` TEXT NOT NULL,
                `title` TEXT NOT NULL,
                `category` TEXT NOT NULL,
                `clusterIndex` INTEGER NOT NULL,
                `prerequisiteIds` TEXT NOT NULL,
                `masteryState` TEXT NOT NULL,
                `isUnlocked` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        v1Db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `custom_presets` (
                `id` TEXT NOT NULL,
                `algorithmId` TEXT NOT NULL,
                `name` TEXT NOT NULL,
                `datasetPayload` TEXT NOT NULL,
                `createdAtEpochMs` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        v1Db.execSQL(
            "INSERT INTO skill_nodes (id, title, category, clusterIndex, prerequisiteIds, masteryState, isUnlocked) " +
                "VALUES ('two_pointers', 'Two Pointers', 'ARRAY_POINTER', 1, '[]', 'MASTERED', 1)"
        )
        v1Db.execSQL(
            "INSERT INTO custom_presets (id, algorithmId, name, datasetPayload, createdAtEpochMs) " +
                "VALUES ('user_preset_v1', 'quick_sort', 'Worst Case', '[9,8,7,6]', 1700000001000)"
        )
        v1Db.version = 1
        v1Db.close()

        // Open with Room v2 + explicit MIGRATION_1_2 (no destructive fallback!)
        val migratedDb = Room.databaseBuilder(context, UnravelDatabase::class.java, dbName)
            .addMigrations(UnravelDatabase.MIGRATION_1_2)
            .allowMainThreadQueries()
            .build()

        try {
            val migratedNode = migratedDb.skillNodeDao().getSkillNodeById("two_pointers")
            assertNotNull(migratedNode)
            assertEquals("MASTERED", migratedNode!!.masteryState)
            assertTrue(migratedNode.isUnlocked)
            assertFalse(migratedNode.hasSeenConceptBlueprint)
            assertFalse(migratedNode.hasCompletedGuidedLearn)

            val migratedPreset = migratedDb.customPresetDao().getCustomPresetById("user_preset_v1")
            assertNotNull(migratedPreset)
            assertEquals("Worst Case", migratedPreset!!.name)
            assertEquals("[9,8,7,6]", migratedPreset.datasetPayload)
        } finally {
            migratedDb.close()
            context.deleteDatabase(dbName)
        }
    }
}
