// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ferlagod
// Mis Tareas — https://github.com/MisApps-labs/mis_tareas

package com.ferlagod.mistareas.data.pref

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncAccountTest {

    private val account = SyncAccount(SyncMode.CALDAV, "https://cloud.example", "ana", "s3cr3t-app-pass", "MisTareas", "https://cloud.example/dav/")

    @Test
    fun toStringNeverShowsThePassword() {
        val text = account.toString()
        assertFalse(text, text.contains("s3cr3t-app-pass"))
        assertTrue(text.contains("password=***"))
    }

    @Test
    fun summaryHasNoCredentials() {
        assertEquals(SyncAccountSummary(SyncMode.CALDAV, "https://cloud.example", "ana", "MisTareas"), account.summary())
        assertFalse(SyncAccountSummary::class.java.declaredFields.any { it.name.contains("password", ignoreCase = true) })
    }
}
