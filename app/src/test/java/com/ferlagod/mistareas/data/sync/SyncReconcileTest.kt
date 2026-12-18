// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ferlagod
// Mis Tareas — https://github.com/MisApps-labs/mis_tareas

package com.ferlagod.mistareas.data.sync

import com.ferlagod.mistareas.data.local.TaskEntity
import com.ferlagod.mistareas.data.local.TaskListEntity
import com.ferlagod.mistareas.util.Ids
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncReconcileTest {

    private val calA = "https://cloud.example/remote.php/dav/calendars/ana/compra/"

    private fun list(sharedBy: String? = null, dirty: Boolean = false) = TaskListEntity(
        id = "A", name = "Compra", remoteHref = calA, remoteTag = "ctag", syncToken = "tok",
        sharedBy = sharedBy, sharedWith = if (sharedBy == null) "Luis" else null, readOnly = false, dirty = dirty
    )

    private fun task(id: String, dirty: Boolean = false, deleted: Boolean = false, href: String? = "${calA}$id.ics") = TaskEntity(
        id = id, listId = "A", title = id, remoteHref = href, remoteEtag = "e-$id", synced = href != null, dirty = dirty, deleted = deleted
    )

    @Test
    fun calendarGoneWithoutPendingChangesDeletesList() {
        assertNull(SyncReconcile.orphanedList(list(), listOf(task("x"), task("y"))))
    }

    @Test
    fun calendarGoneWithDirtyTaskKeepsOwnListUnlinked() {
        val orphaned = SyncReconcile.orphanedList(list(), listOf(task("x"), task("y", dirty = true), task("z", dirty = true, deleted = true)))
        assertNotNull(orphaned!!)
        assertNull(orphaned.list.remoteHref)
        assertNull(orphaned.list.syncToken)
        assertNull(orphaned.list.sharedWith)
        assertTrue(orphaned.list.dirty)
        assertEquals(listOf("x", "y"), orphaned.tasks.map { it.id })
        assertTrue(orphaned.tasks.all { it.remoteHref == null && it.remoteEtag == null && !it.synced && it.dirty })
    }

    @Test
    fun calendarGoneOnSharedListKeepsOnlyMyPendingTasks() {
        val orphaned = SyncReconcile.orphanedList(list(sharedBy = "Luis"), listOf(task("x"), task("y", dirty = true)))!!
        assertEquals(listOf("y"), orphaned.tasks.map { it.id })
        assertNull(orphaned.list.sharedBy)
        assertFalse(orphaned.list.readOnly)
    }

    @Test
    fun moveBackReusesOwnTombstone() {
        val tombstone = task(Ids.movedTombstoneId("x"), dirty = true, deleted = true, href = "${calA}x.ics")
        val returning = task("x", dirty = true, href = null).copy(listId = "B")
        val reused = SyncReconcile.tombstoneToReuse(returning, listOf(tombstone, task("y")))
        assertEquals(tombstone.id, reused?.id)
        assertNull(SyncReconcile.tombstoneToReuse(task("w", href = null), listOf(tombstone)))
    }

    @Test
    fun tombstoneShadowedByActiveTaskIsNotDeletedOnServer() {
        val tombstone = task(Ids.movedTombstoneId("x"), dirty = true, deleted = true, href = "${calA}x.ics")
        // La tarea volvió (sin href todavía, o ya con el mismo .ics tras subirse).
        assertTrue(SyncReconcile.isShadowed(tombstone, listOf(tombstone, task("x", dirty = true, href = null))))
        assertTrue(SyncReconcile.isShadowed(tombstone, listOf(tombstone, task("x", href = "/remote.php/dav/calendars/ana/compra/x.ics"))))
        // Sin tarea activa equivalente, la marca se propaga como siempre.
        assertFalse(SyncReconcile.isShadowed(tombstone, listOf(tombstone, task("y"))))
    }

    @Test
    fun detachingFromServerUnlocksSharedLists() {
        val shared = list(sharedBy = "Luis").copy(readOnly = true, remoteRaw = "raw")
        val detached = SyncReconcile.detachedList(shared)
        assertNull(detached.remoteHref)
        assertNull(detached.remoteTag)
        assertNull(detached.remoteRaw)
        assertNull(detached.syncToken)
        assertNull(detached.sharedBy)
        assertNull(detached.sharedWith)
        assertFalse(detached.readOnly)
        assertTrue(detached.dirty)
        assertNull(SyncReconcile.detachedList(list()).sharedWith)

        val t = SyncReconcile.detachedTask(task("x").copy(remoteRaw = "BEGIN:VCALENDAR"))
        assertNull(t.remoteHref)
        assertNull(t.remoteEtag)
        assertFalse(t.synced)
        assertTrue(t.dirty)
        assertEquals("BEGIN:VCALENDAR", t.remoteRaw)
    }

    @Test
    fun changedSinceNeedsBothTags() {
        assertTrue(SyncReconcile.changedSince("a", "b"))
        assertFalse(SyncReconcile.changedSince("a", "a"))
        assertFalse(SyncReconcile.changedSince(null, "b"))
        assertFalse(SyncReconcile.changedSince("a", null))
    }
}
