// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ferlagod
// Mis Tareas — https://github.com/MisApps-labs/mis_tareas

package com.ferlagod.mistareas.data.sync

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.ferlagod.mistareas.data.local.AppDatabase
import com.ferlagod.mistareas.data.local.TaskEntity
import com.ferlagod.mistareas.data.local.TaskListEntity
import com.ferlagod.mistareas.data.remote.DavClient
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** [WebDavSyncEngine] contra un servidor WebDAV en memoria y una base de datos en memoria. */
@RunWith(AndroidJUnit4::class)
class WebDavSyncEngineTest {

    private val base = "https://cloud.example"
    private val folder = "/dav/files/u/Tareas/"
    private lateinit var db: AppDatabase
    private lateinit var server: FakeWebDav
    private lateinit var engine: WebDavSyncEngine

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(InstrumentationRegistry.getInstrumentation().targetContext, AppDatabase::class.java).build()
        server = FakeWebDav().apply { mkdir(folder) }
        engine = WebDavSyncEngine(db, DavClient("u", "p", listOf(base), server.client), base + folder)
    }

    @After
    fun tearDown() = db.close()

    private suspend fun localList(name: String, vararg titles: String): String {
        val id = "list-$name"
        db.listDao().upsert(TaskListEntity(id = id, name = name))
        titles.forEachIndexed { i, t -> db.taskDao().upsert(TaskEntity(id = "$id-$i", listId = id, title = t, position = i.toLong(), synced = false, dirty = true)) }
        return id
    }

    private suspend fun titles(listId: String) = db.taskDao().getAllForList(listId).filter { !it.deleted }.sortedBy { it.position }.map { it.title }

    @Test
    fun uploadsALocalListAndPullsEditsFromOtherDevices() = runBlocking {
        val id = localList("Compra", "Leche")
        engine.sync()
        val file = server.read(folder + "Compra.md")
        assertNotNull(file)
        assertTrue(file!!.contains("Leche"))

        server.write(folder + "Compra.md", file.trimEnd() + "\n- [ ] Pan\n")
        engine.sync()
        assertEquals(listOf("Leche", "Pan"), titles(id))
    }

    @Test
    fun deletingAListKeepsTheFileIfAnotherDeviceChangedIt() = runBlocking {
        val id = localList("Casa", "Barrer")
        engine.sync()
        val list = db.listDao().get(id)!!
        db.listDao().upsert(list.copy(deleted = true, dirty = true))
        server.write(folder + "Casa.md", server.read(folder + "Casa.md")!!.trimEnd() + "\n- [ ] Fregar\n")

        engine.sync()

        assertTrue(server.exists(folder + "Casa.md"))
        val back = db.listDao().getAll().single { !it.deleted }
        assertEquals("Casa", back.name)
        assertEquals(listOf("Barrer", "Fregar"), titles(back.id))
    }

    @Test
    fun deletingAnUnchangedListDeletesTheFile() = runBlocking {
        val id = localList("Viaje", "Maleta")
        engine.sync()
        db.listDao().upsert(db.listDao().get(id)!!.copy(deleted = true, dirty = true))
        engine.sync()
        assertTrue(!server.exists(folder + "Viaje.md"))
        assertTrue(db.listDao().getAll().isEmpty())
    }

    @Test
    fun offlineDeleteDoesNotDiscardARemoteEdit() = runBlocking {
        val id = localList("Compra", "Leche", "Pan")
        engine.sync()
        val leche = db.taskDao().getAllForList(id).single { it.title == "Leche" }
        db.taskDao().upsert(leche.copy(deleted = true, dirty = true))
        val pan = db.taskDao().getAllForList(id).single { it.title == "Pan" }
        db.taskDao().upsert(pan.copy(deleted = true, dirty = true))
        // En otro dispositivo se edita "Leche"; "Pan" no se toca.
        server.write(folder + "Compra.md", server.read(folder + "Compra.md")!!.replace("Leche", "Leche entera"))

        engine.sync()

        assertEquals(listOf("Leche entera"), titles(id))
        val file = server.read(folder + "Compra.md")!!
        assertTrue(file.contains("Leche entera"))
        assertTrue(!file.contains("Pan"))
    }

    @Test
    fun importsFilesWithByteOrderMark() = runBlocking {
        server.write(folder + "Notas.md", "﻿- [ ] Llamar al dentista\n- [x] Pagar la luz\n")
        engine.sync()
        val list = db.listDao().getAll().single()
        assertEquals("Notas", list.name)
        val tasks = db.taskDao().getAllForList(list.id)
        assertEquals(setOf("Llamar al dentista", "Pagar la luz"), tasks.map { it.title }.toSet())
        assertTrue(tasks.single { it.title == "Pagar la luz" }.done)
    }
}
