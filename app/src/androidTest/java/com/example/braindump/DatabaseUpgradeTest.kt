package com.example.braindump

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DatabaseUpgradeTest {
    @Test fun versionTwoThoughtSurvivesMigrationAndReopen() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "test-${UUID.randomUUID()}.db"
        try {
            context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null).use { db ->
                db.execSQL("CREATE TABLE Dump (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, text TEXT NOT NULL)")
                db.execSQL("INSERT INTO Dump (id, text) VALUES (42, 'Synthetic thought')")
                db.version = 2
            }
            val thought = Dump(42, "Synthetic thought")
            val reminder = Reminder(0, 42, "Review", "Review notes", 123456L)
            val migrated = DatabaseProvider.openDatabase(context, name)
            val id = try {
                assertEquals(listOf(thought), migrated.dumpDao().getAllDumps())
                assertTrue(migrated.reminderDao().getAllReminders().isEmpty())
                migrated.reminderDao().insertReminder(reminder).toInt()
            } finally {
                migrated.close()
            }
            val reopened = DatabaseProvider.openDatabase(context, name)
            try {
                assertEquals(listOf(thought), reopened.dumpDao().getAllDumps())
                assertEquals(listOf(reminder.copy(id = id)), reopened.reminderDao().forThought(42))
                reopened.reminderDao().completeReminder(id)
                assertTrue(reopened.reminderDao().getPendingReminders().isEmpty())
                assertEquals(true, reopened.reminderDao().getReminder(id)?.completed)
            } finally {
                reopened.close()
            }
        } finally {
            context.deleteDatabase(name)
        }
    }
}
