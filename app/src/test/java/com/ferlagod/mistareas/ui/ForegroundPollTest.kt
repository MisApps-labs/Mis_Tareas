// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ferlagod
// Mis Tareas — https://github.com/MisApps-labs/mis_tareas

package com.ferlagod.mistareas.ui

import com.ferlagod.mistareas.data.pref.SyncMode
import org.junit.Assert.assertEquals
import org.junit.Test

class ForegroundPollTest {

    private fun polls(mode: SyncMode?, anyShared: Boolean) =
        (1L..30L).count { MainViewModel.shouldPollNow(it, mode, anyShared) }

    @Test
    fun sharedCalDavListsPollEveryMinute() {
        assertEquals(30, polls(SyncMode.CALDAV, anyShared = true))
    }

    @Test
    fun otherwiseEveryTenMinutes() {
        assertEquals(3, polls(SyncMode.CALDAV, anyShared = false))
        assertEquals(3, polls(SyncMode.WEBDAV, anyShared = true))
        assertEquals(0, polls(null, anyShared = true))
    }
}
