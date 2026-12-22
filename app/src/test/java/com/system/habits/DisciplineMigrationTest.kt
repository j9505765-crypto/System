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
}
