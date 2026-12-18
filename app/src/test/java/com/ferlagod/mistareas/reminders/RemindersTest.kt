// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ferlagod
// Mis Tareas — https://github.com/MisApps-labs/mis_tareas

package com.ferlagod.mistareas.reminders

import com.ferlagod.mistareas.data.local.TaskEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class RemindersTest {

    private val madrid = ZoneId.of("Europe/Madrid")

    private fun localTrigger(date: LocalDate, minutes: Int): LocalDateTime {
        val task = TaskEntity(id = "t", listId = "l", title = "t", dueDay = date.toEpochDay(), dueMinutes = minutes)
        val at = Reminders.triggerAt(task, notifyAtDue = true, zone = madrid)!!
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(at), madrid)
    }

    @Test
    fun springForwardKeepsLocalClockTime() {
        assertEquals(LocalDateTime.of(2026, 3, 29, 9, 0), localTrigger(LocalDate.of(2026, 3, 29), 9 * 60))
    }

    @Test
    fun fallBackKeepsLocalClockTime() {
        assertEquals(LocalDateTime.of(2026, 10, 25, 9, 0), localTrigger(LocalDate.of(2026, 10, 25), 9 * 60))
        assertEquals(LocalDateTime.of(2026, 10, 25, 23, 30), localTrigger(LocalDate.of(2026, 10, 25), 23 * 60 + 30))
    }

    @Test
    fun doneOrDeletedTasksDoNotTrigger() {
        val task = TaskEntity(id = "t", listId = "l", title = "t", dueDay = 1L, dueMinutes = 60)
        assertNull(Reminders.triggerAt(task.copy(done = true), notifyAtDue = true, zone = madrid))
        assertNull(Reminders.triggerAt(task.copy(deleted = true), notifyAtDue = true, zone = madrid))
        assertNull(Reminders.triggerAt(task, notifyAtDue = false, zone = madrid))
    }

    @Test
    fun staleNotificationsAreDetected() {
        val at = 1_800_000_000_000L
        val fired = setOf("a@${at / 60_000}", "b@${at / 60_000}", "c@${at / 60_000}", "d@${at / 60_000}")
        val current = mapOf(
            "a" to at,                       // Sigue igual: se queda.
            "b" to at + 24 * 3_600_000L,     // Repetitiva ya avanzada: fuera.
            "c" to null                      // Sin aviso ahora: fuera.
            // "d" ya no está pendiente (completada o borrada): fuera.
        )
        assertEquals(setOf("b@${at / 60_000}", "c@${at / 60_000}", "d@${at / 60_000}"), Reminders.staleFired(fired, current))
    }
}
