// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ferlagod
// Mis Tareas — https://github.com/MisApps-labs/mis_tareas

package com.ferlagod.mistareas.data

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.ferlagod.mistareas.data.local.AppDatabase
import com.ferlagod.mistareas.data.local.TaskEntity
import com.ferlagod.mistareas.data.local.TaskListEntity
import com.ferlagod.mistareas.data.model.ListColor
import com.ferlagod.mistareas.data.sync.SyncTrigger
import com.ferlagod.mistareas.util.Ids
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

/** Lógica de [TaskRepository] sobre una base de datos en memoria (no toca los datos de la app). */
@RunWith(AndroidJUnit4::class)
class TaskRepositoryTest {

    private lateinit var db: AppDatabase
    private lateinit var repo: TaskRepository
    private val syncRequests = mutableListOf<Long>()

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        repo = TaskRepository(db, object : SyncTrigger {
            override fun requestSync(delayMs: Long) {
                syncRequests += delayMs
            }
        })
        runBlocking {
            db.listDao().upsert(TaskListEntity(id = "a", name = "Casa"))
            db.listDao().upsert(TaskListEntity(id = "b", name = "Trabajo"))
            db.listDao().upsert(TaskListEntity(id = "ro", name = "De Ana", sharedBy = "Ana", readOnly = true))
        }
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun readOnlyListRejectsChanges() = runBlocking {
        val existing = TaskEntity(id = "t", listId = "ro", title = "Pan", synced = true, dirty = false)
        db.taskDao().upsert(existing)

        assertNull(repo.addTask("ro", "Leche"))
        repo.addTasks("ro", listOf("Huevos", "Agua"))
        repo.updateTask(existing.copy(title = "Pan integral"))
        repo.setDone("t", true)
        repo.setImportant("t", true)
        repo.moveTask("t", "a")
        repo.deleteTasks(listOf("t"))
        repo.updateList("ro", "Mía", ListColor.RED)

        assertEquals(listOf(existing), db.taskDao().getAllForList("ro"))
        assertEquals("De Ana", db.listDao().get("ro")!!.name)
        assertTrue(db.taskDao().getAllForList("a").isEmpty())
    }

    @Test
    fun pastedLinesAreOneWriteAndOneSync() = runBlocking {
        syncRequests.clear()
        repo.addNewTasks("a", (1..50).map { TaskRepository.NewTask("Tarea $it", due = LocalDate.of(2026, 12, 24)) })
        val tasks = db.taskDao().getAllForList("a").sortedBy { it.position }
        assertEquals(50, tasks.size)
        assertEquals((0L..49L).toList(), tasks.map { it.position })
        assertEquals(1, syncRequests.size)
    }

    @Test
    fun repeatingTaskAdvancesInsteadOfCompleting() = runBlocking {
        val due = LocalDate.now().plusDays(3)
        val id = repo.addTask("a", "Regar", due = due, rrule = "FREQ=WEEKLY")!!
        val advanced = repo.setDone(id, true)
        assertNotNull(advanced)
        val task = db.taskDao().get(id)!!
        assertFalse(task.done)
        assertEquals(due.plusWeeks(1), task.dueDate)
    }

    @Test
    fun moveCarriesSubtasksAndMovingBackReusesTheServerCopy() = runBlocking {
        db.taskDao().upsert(TaskEntity(id = "p", listId = "a", title = "Maleta", synced = true, dirty = false, remoteHref = "/a/p.ics", remoteEtag = "\"1\""))
        db.taskDao().upsert(TaskEntity(id = "c", listId = "a", title = "Cargador", parentId = "p", synced = true, dirty = false, remoteHref = "/a/c.ics", remoteEtag = "\"2\""))

        repo.moveTask("p", "b")
        assertEquals(setOf("p", "c"), db.taskDao().getAllForList("b").map { it.id }.toSet())
        val marks = db.taskDao().getAllForList("a")
        assertEquals(setOf("p", "c"), marks.map { Ids.originalId(it.id) }.toSet())
        assertTrue(marks.all { it.deleted && Ids.isMovedTombstone(it.id) })

        // Vuelve antes de sincronizar: recupera su .ics en vez de que la marca lo borre del servidor.
        repo.moveTask("p", "a")
        val back = db.taskDao().getAllForList("a").filter { !it.deleted }
        assertEquals(setOf("p", "c"), back.map { it.id }.toSet())
        assertEquals("/a/p.ics", back.first { it.id == "p" }.remoteHref)
        assertTrue(back.all { it.synced })
        assertTrue(db.taskDao().getAllForList("a").none { it.deleted && Ids.originalId(it.id) == "p" })
    }

    @Test
    fun deletingSoftDeletesSyncedAndRemovesLocalOnly() = runBlocking {
        db.taskDao().upsert(TaskEntity(id = "s", listId = "a", title = "Subida", synced = true, dirty = false))
        db.taskDao().upsert(TaskEntity(id = "l", listId = "a", title = "Local", synced = false))
        repo.deleteTasks(listOf("s", "l"))
        val left = db.taskDao().getAllForList("a")
        assertEquals(listOf("s"), left.map { it.id })
        assertTrue(left.single().deleted && left.single().dirty)
    }
}
