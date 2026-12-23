package com.system.habits

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.system.habits.data.AppDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DisciplineMigrationTest {
    @Test
    fun migration34CreatesLocalProtocolTablesAndDefaultConfig() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(null)
                .callback(object : SupportSQLiteOpenHelper.Callback(3) {
                    override fun onCreate(db: SupportSQLiteDatabase) = Unit
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        try {
            val db = helper.writableDatabase
            AppDatabase.MIGRATION_3_4.migrate(db)
            val tables = mutableSetOf<String>()
            db.query("SELECT name FROM sqlite_master WHERE type='table'").use { cursor ->
                while (cursor.moveToNext()) tables += cursor.getString(0)
            }
            assertTrue(tables.containsAll(setOf("discipline_cycles", "discipline_failures", "discipline_level_events", "recovery_tasks", "discipline_config")))
            db.query("SELECT thresholdsCsv, deductionsCsv FROM discipline_config WHERE id=1").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("2,4,6,9,12", cursor.getString(0))
                assertEquals("10,25,50,75,100", cursor.getString(1))
            }
            db.execSQL("INSERT INTO recovery_tasks (taskId, cycleId, taskType, durationMinutes, assignedAt, completedAt) VALUES ('one','cycle','STUDY',30,1,0)")
            var duplicateRejected = false
            try {
                db.execSQL("INSERT INTO recovery_tasks (taskId, cycleId, taskType, durationMinutes, assignedAt, completedAt) VALUES ('two','cycle','STUDY',30,1,0)")
            } catch (_: Exception) { duplicateRejected = true }
            assertTrue("Recovery task type is unique per cycle", duplicateRejected)
        } finally {
            helper.close()
        }
    }
    @Test
    fun migration45PreservesLegacyRowsAndLeavesDurationUnknown() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(null)
                .callback(object : SupportSQLiteOpenHelper.Callback(4) {
                    override fun onCreate(db: SupportSQLiteDatabase) = Unit
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        try {
            val db = helper.writableDatabase
            // Representative v4 legacy columns and values: the migration may only add optional analytics columns.
            db.execSQL("CREATE TABLE habits (id INTEGER PRIMARY KEY NOT NULL, name TEXT NOT NULL)")
            db.execSQL("CREATE TABLE completions (id INTEGER PRIMARY KEY NOT NULL, habitId INTEGER NOT NULL, epochDay INTEGER NOT NULL, status TEXT NOT NULL)")
            db.execSQL("CREATE TABLE habit_events (id INTEGER PRIMARY KEY NOT NULL, habitId INTEGER NOT NULL, epochDay INTEGER NOT NULL, occurrenceCount INTEGER NOT NULL)")
            db.execSQL("INSERT INTO habits (id,name) VALUES (7,'Study')")
            db.execSQL("INSERT INTO completions (id,habitId,epochDay,status) VALUES (11,7,20612,'DONE')")
            db.execSQL("INSERT INTO habit_events (id,habitId,epochDay,occurrenceCount) VALUES (13,7,20613,2)")

            AppDatabase.MIGRATION_4_5.migrate(db)

            db.query("SELECT id,name,plannedMinutes FROM habits WHERE id=7").use { c ->
                assertTrue(c.moveToFirst()); assertEquals(7L,c.getLong(0)); assertEquals("Study",c.getString(1)); assertTrue(c.isNull(2))
            }
            db.query("SELECT id,habitId,epochDay,status,actualMinutes FROM completions WHERE id=11").use { c ->
                assertTrue(c.moveToFirst()); assertEquals(11L,c.getLong(0)); assertEquals(7L,c.getLong(1)); assertEquals(20612L,c.getLong(2)); assertEquals("DONE",c.getString(3)); assertTrue(c.isNull(4))
            }
            db.query("SELECT id,habitId,epochDay,occurrenceCount,actualMinutes FROM habit_events WHERE id=13").use { c ->
                assertTrue(c.moveToFirst()); assertEquals(13L,c.getLong(0)); assertEquals(7L,c.getLong(1)); assertEquals(20613L,c.getLong(2)); assertEquals(2L,c.getLong(3)); assertTrue(c.isNull(4))
            }
        } finally {
            helper.close()
        }
    }

}
