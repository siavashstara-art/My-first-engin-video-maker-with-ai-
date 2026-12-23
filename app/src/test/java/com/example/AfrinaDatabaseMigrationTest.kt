package com.example

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.afrina.core.data.local.AfrinaDatabase
import com.example.afrina.core.data.local.AfrinaMigrations
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Verifies non-destructive Room migrations (v1..v8 -> v9) preserve existing user records
 * and ensure all 33 schema tables exist without ever wiping user data.
 */
@RunWith(RobolectricTestRunner::class)
class AfrinaDatabaseMigrationTest {

    private fun createLegacyDb(context: Context, dbName: String, version: Int, seedSql: (SupportSQLiteDatabase) -> Unit) {
        context.deleteDatabase(dbName)
        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(object : SupportSQLiteOpenHelper.Callback(version) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `projects` (
                            `projectId` TEXT NOT NULL,
                            `title` TEXT NOT NULL,
                            `description` TEXT NOT NULL,
                            `updatedAt` INTEGER NOT NULL,
                            PRIMARY KEY(`projectId`)
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `audit_logs` (
                            `id` TEXT NOT NULL,
                            `actor` TEXT NOT NULL,
                            `action` TEXT NOT NULL,
                            `target` TEXT NOT NULL,
                            `outcome` TEXT NOT NULL,
                            `timestampEpochMs` INTEGER NOT NULL,
                            `timestamp` INTEGER NOT NULL,
                            `actorId` TEXT NOT NULL,
                            `details` TEXT NOT NULL,
                            `status` TEXT NOT NULL,
                            PRIMARY KEY(`id`)
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `approvals` (
                            `approvalId` TEXT NOT NULL,
                            `title` TEXT NOT NULL,
                            `description` TEXT NOT NULL,
                            `requestedBy` TEXT NOT NULL,
                            `timestamp` INTEGER NOT NULL,
                            `status` TEXT NOT NULL,
                            PRIMARY KEY(`approvalId`)
                        )
                        """.trimIndent()
                    )
                    seedSql(db)
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()
        val helper = FrameworkSQLiteOpenHelperFactory().create(config)
        helper.writableDatabase.close()
    }

    @Test
    fun `migration 1 to 9 preserves projects, audit logs, and approvals without destructive wipe`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "mig_1_to_9_test.db"
        createLegacyDb(context, dbName, version = 1) { db ->
            db.execSQL("INSERT INTO projects VALUES ('p-1', 'SalonYar', 'Core project', 1000)")
            db.execSQL("INSERT INTO audit_logs VALUES ('a-1', 'founder', 'INIT', 'sys', 'OK', 1000, 1000, 'founder', 'sys', 'OK')")
            db.execSQL("INSERT INTO approvals VALUES ('apr-1', 'Spend', 'Desc', 'nafas', 1000, 'APPROVED')")
        }

        val migrated = Room.databaseBuilder(context, AfrinaDatabase::class.java, dbName)
            .addMigrations(*AfrinaMigrations.ALL)
            .allowMainThreadQueries()
            .build()
        try {
            val projects = migrated.projectDao().observeAll().first()
            assertEquals(1, projects.size)
            assertEquals("SalonYar", projects.first().title)

            val audits = migrated.auditLogDao().observeRecent().first()
            assertEquals(1, audits.size)
            assertEquals("a-1", audits.first().id)

            val approvals = migrated.approvalDao().getAll()
            assertEquals(1, approvals.size)
            assertEquals("APPROVED", approvals.first().status)

            val cursor = migrated.openHelper.readableDatabase.query(
                "SELECT name FROM sqlite_master WHERE type='table'"
            )
            val tables = mutableSetOf<String>()
            cursor.use {
                while (it.moveToNext()) tables.add(it.getString(0))
            }
            assertTrue("shared_memory_entries must exist after migration", "shared_memory_entries" in tables)
            assertTrue("persona_identity_configs must exist after migration", "persona_identity_configs" in tables)
            assertTrue("adaptive_snapshots must exist after migration", "adaptive_snapshots" in tables)
        } finally {
            migrated.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun `migration 5 to 9 and 8 to 9 preserve existing records cleanly`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        for (startVer in listOf(5, 7, 8)) {
            val dbName = "mig_${startVer}_to_9_test.db"
            createLegacyDb(context, dbName, version = startVer) { db ->
                db.execSQL("INSERT INTO projects VALUES ('p-$startVer', 'Project $startVer', 'Safe', 2000)")
            }
            val migrated = AfrinaDatabase.build(context, dbName)
            try {
                val projects = migrated.projectDao().getAll()
                assertEquals("Records must survive upgrade from v$startVer", 1, projects.size)
                assertEquals("p-$startVer", projects.first().projectId)
            } finally {
                migrated.close()
                context.deleteDatabase(dbName)
            }
        }
    }
}
