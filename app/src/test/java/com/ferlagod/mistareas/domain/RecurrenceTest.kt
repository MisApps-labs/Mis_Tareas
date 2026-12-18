// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ferlagod
// Mis Tareas — https://github.com/MisApps-labs/mis_tareas

package com.ferlagod.mistareas.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class RecurrenceTest {

    private val today = LocalDate.of(2026, 11, 15) // domingo

    private fun next(rule: String, due: LocalDate, now: LocalDate = due) = Recurrence.next(rule, due, now)

    @Test
    fun simpleFrequencies() {
        val due = LocalDate.of(2026, 11, 16)
        assertEquals(LocalDate.of(2026, 11, 17), next("FREQ=DAILY", due)!!.due)
        assertEquals(LocalDate.of(2026, 11, 23), next("FREQ=WEEKLY", due)!!.due)
        assertEquals(LocalDate.of(2026, 12, 16), next("FREQ=MONTHLY", due)!!.due)
        assertEquals(LocalDate.of(2027, 11, 16), next("FREQ=YEARLY", due)!!.due)
        assertEquals(LocalDate.of(2026, 11, 19), next("FREQ=DAILY;INTERVAL=3", due)!!.due)
    }

    @Test
    fun weeklyByDay() {
        // Lunes y jueves: del lunes 16 pasa al jueves 19, y de ahí al lunes 23.
        assertEquals(LocalDate.of(2026, 11, 19), next("FREQ=WEEKLY;BYDAY=MO,TH", LocalDate.of(2026, 11, 16))!!.due)
        assertEquals(LocalDate.of(2026, 11, 23), next("FREQ=WEEKLY;BYDAY=MO,TH", LocalDate.of(2026, 11, 19))!!.due)
        // Cada dos semanas los lunes.
        assertEquals(LocalDate.of(2026, 11, 30), next("FREQ=WEEKLY;INTERVAL=2;BYDAY=MO", LocalDate.of(2026, 11, 16))!!.due)
    }

    @Test
    fun monthlyRules() {
        // Último viernes de cada mes.
        assertEquals(LocalDate.of(2026, 12, 25), next("FREQ=MONTHLY;BYDAY=-1FR", LocalDate.of(2026, 11, 27))!!.due)
        // Primer lunes.
        assertEquals(LocalDate.of(2026, 12, 7), next("FREQ=MONTHLY;BYDAY=1MO", LocalDate.of(2026, 11, 2))!!.due)
        // Día 31: en meses cortos, el último día.
        assertEquals(LocalDate.of(2027, 2, 28), next("FREQ=MONTHLY;BYMONTHDAY=31", LocalDate.of(2027, 1, 31))!!.due)
    }

    @Test
    fun overdueSkipsPastOccurrences() {
        // Diaria vencida hace tres días: vuelve para hoy.
        assertEquals(today, next("FREQ=DAILY", today.minusDays(3), today)!!.due)
        // Semanal vencida: la siguiente que no haya pasado.
        assertEquals(LocalDate.of(2026, 11, 16), next("FREQ=WEEKLY", LocalDate.of(2026, 11, 2), today)!!.due)
    }

    @Test
    fun countAndUntilEndTheSeries() {
        val r = next("FREQ=DAILY;COUNT=3", today)!!
        assertEquals("FREQ=DAILY;COUNT=2", r.rrule)
        assertNull(next("FREQ=DAILY;COUNT=1", today))
        assertNull(next("FREQ=WEEKLY;UNTIL=20261120T000000Z", today))
        assertEquals(LocalDate.of(2026, 11, 22), next("FREQ=WEEKLY;UNTIL=20261130", today)!!.due)
    }

    @Test
    fun unknownRulesAreNotApplied() {
        assertNull(next("FREQ=HOURLY", today))
        assertNull(next("garbage", today))
        assertEquals(Recurrence.Freq.WEEKLY, Recurrence.simpleFreq("FREQ=WEEKLY"))
        assertNull(Recurrence.simpleFreq("FREQ=WEEKLY;BYDAY=MO"))
    }

    @Test
    fun absurdIntervalsAreIgnoredWithoutCrashing() {
        // Antes: desbordamiento de Int (IllegalArgumentException) o un bucle de millones de días.
        assertNull(Recurrence.next("FREQ=WEEKLY;INTERVAL=400000000;BYDAY=MO", LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 2)))
        assertNull(Recurrence.next("FREQ=MONTHLY;INTERVAL=2147483647", LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 2)))
        assertNull(Recurrence.parse("FREQ=DAILY;INTERVAL=1001"))
        assertEquals(1000, Recurrence.parse("FREQ=DAILY;INTERVAL=1000")!!.interval)
    }

    @Test
    fun absurdOrdinalsAreDropped() {
        val rule = Recurrence.parse("FREQ=MONTHLY;BYDAY=-999999999FR,-2147483648MO,2TU")!!
        assertEquals(listOf(2 to java.time.DayOfWeek.TUESDAY), rule.byDay)
        val next = Recurrence.next("FREQ=MONTHLY;BYDAY=-999999999FR", LocalDate.of(2026, 1, 30), LocalDate.of(2026, 1, 30))!!
        assertEquals(LocalDate.of(2026, 2, 28), next.due) // Sin ordinal válido: mensual simple.
    }

    @Test
    fun longOverdueTasksLandOnOrAfterToday() {
        val now = LocalDate.of(2026, 12, 17)
        assertEquals(now, Recurrence.next("FREQ=DAILY", LocalDate.of(2016, 3, 1), now)!!.due)
        val every3 = Recurrence.next("FREQ=DAILY;INTERVAL=3", LocalDate.of(2016, 3, 1), now)!!.due
        assertTrue(!every3.isBefore(now) && every3.isBefore(now.plusDays(3)))
        assertEquals(0L, java.time.temporal.ChronoUnit.DAYS.between(LocalDate.of(2016, 3, 1), every3) % 3)
        val weekly = Recurrence.next("FREQ=WEEKLY;INTERVAL=2;BYDAY=MO", LocalDate.of(2016, 2, 29), now)!!.due
        assertTrue(!weekly.isBefore(now))
        assertEquals(java.time.DayOfWeek.MONDAY, weekly.dayOfWeek)
        assertEquals(0L, java.time.temporal.ChronoUnit.WEEKS.between(LocalDate.of(2016, 2, 29), weekly) % 2)
        val monthly = Recurrence.next("FREQ=MONTHLY;BYDAY=-1FR", LocalDate.of(2010, 1, 29), now)!!.due
        assertEquals(LocalDate.of(2026, 12, 25), monthly) // Último viernes de diciembre.
        assertTrue(!Recurrence.next("FREQ=YEARLY", LocalDate.of(1990, 5, 1), now)!!.due.isBefore(now))
    }

    @Test
    fun weekStartSundayIsRespected() {
        // Cada 2 semanas en domingo y lunes, con semanas que empiezan en domingo (Apple, Tasks.org).
        // Domingo 15/11: su semana (dom 15 - sáb 21) aún tiene el lunes 16.
        assertEquals(LocalDate.of(2026, 11, 16), next("FREQ=WEEKLY;INTERVAL=2;BYDAY=SU,MO;WKST=SU", LocalDate.of(2026, 11, 15))!!.due)
        // Del lunes 16 se salta a la semana que empieza el domingo 29.
        assertEquals(LocalDate.of(2026, 11, 29), next("FREQ=WEEKLY;INTERVAL=2;BYDAY=SU,MO;WKST=SU", LocalDate.of(2026, 11, 16))!!.due)
        // Con WKST=MO (por defecto) el domingo 15 cierra su semana: el siguiente es el lunes 23... de dentro de 2 semanas.
        assertEquals(LocalDate.of(2026, 11, 23), next("FREQ=WEEKLY;INTERVAL=2;BYDAY=SU,MO", LocalDate.of(2026, 11, 15))!!.due)
    }
}
