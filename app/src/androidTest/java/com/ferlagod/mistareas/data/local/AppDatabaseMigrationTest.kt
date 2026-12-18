// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ferlagod
// Mis Tareas — https://github.com/MisApps-labs/mis_tareas

package com.ferlagod.mistareas.data.local

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Las migraciones de Room con datos: quien actualice desde cualquier versión conserva sus
 * listas y tareas. La base de datos antigua se crea con el esquema exportado de esa versión
 * (app/schemas) y se abre con Room, que migra y valida el esquema resultante. Usa su propio
 * fichero (no toca el de la app).
 */
@RunWith(AndroidJUnit4::class)
class AppDatabaseMigrationTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context = instrumentation.targetContext
    private val name = "migration-test.db"

    @After
    fun cleanUp() {
        context.deleteDatabase(name)
    }

    /** Crea la base de datos tal y como la dejaba la versión [version] de la app. */
    private fun createAt(version: Int, fill: SQLiteDatabase.() -> Unit = {}) {
        context.deleteDatabase(name)
        val json = instrumentation.context.assets
            .open("com.ferlagod.mistareas.data.local.AppDatabase/$version.json")
            .bufferedReader().use { it.readText() }
        val database = JSONObject(json).getJSONObject("database")
        val db = context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null)
        val entities = database.getJSONArray("entities")
        for (i in 0 until entities.length()) {
            val entity = entities.getJSONObject(i)
            val table = entity.getString("tableName")
            db.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", table))
            val indices = entity.optJSONArray("indices") ?: continue
            for (j in 0 until indices.length()) {
                db.execSQL(indices.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", table))
            }
        }
        val setup = database.getJSONArray("setupQueries")
        for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
        db.version = version
        db.fill()
        db.close()
    }

    private fun openLatest(): AppDatabase = Room.databaseBuilder(context, AppDatabase::class.java, name).build()

    @Test
    fun migrate1ToLatestPreservesListsAndTasks() = runBlocking {
        createAt(1) {
            execSQL(
                "INSERT INTO lists (id, name, color, position, sort_mode, created_at, updated_at, remote_href, dirty, deleted) " +
                    "VALUES ('l1', 'Compra', 'ORANGE', 0, 'CATEGORY', 1, 2, '/cal/compra/', 0, 0)"
            )
            execSQL(
                "INSERT INTO tasks (id, list_id, title, notes, done, due_day, priority, position, created_at, updated_at, remote_etag, synced, dirty, deleted) " +
                    "VALUES ('t1', 'l1', 'Leche', 'entera', 0, 20000, 1, 0, 1, 2, '\"e1\"', 1, 0, 0)"
            )
        }
        val db = openLatest()
        try {
            val list = db.listDao().get("l1")!!
            assertEquals("Compra", list.name)
            assertEquals(SortMode.CATEGORY, list.sort)
            assertEquals("/cal/compra/", list.remoteHref)
            assertFalse(list.readOnly)
            assertNull(list.sharedBy)
            assertNull(list.syncToken)

            val task = db.taskDao().get("t1")!!
            assertEquals("Leche", task.title)
            assertEquals("entera", task.notes)
            assertEquals(20000L, task.dueDay)
            assertEquals(1, task.priority)
            assertEquals("\"e1\"", task.remoteEtag)
            assertEquals(true, task.synced)
            assertNull(task.reminderAt)
            assertNull(task.rrule)
            assertNull(task.parentId)
            assertNull(task.tags)
        } finally {
            db.close()
        }
    }

    @Test
    fun everyOldVersionMigratesToLatest() = runBlocking {
        for (version in 1 until LATEST) {
            createAt(version) {
                execSQL(
                    "INSERT INTO lists (id, name, color, position, sort_mode, created_at, updated_at, dirty, deleted) " +
                        "VALUES ('l', 'Casa', 'TEAL', 0, 'MANUAL', 1, 1, 1, 0)"
                )
            }
            val db = openLatest()
            try {
                assertEquals("v$version", "Casa", db.listDao().get("l")?.name)
                assertEquals(LATEST, db.openHelper.readableDatabase.version)
            } finally {
                db.close()
            }
        }
    }

    private companion object {
        const val LATEST = 6
    }
}
