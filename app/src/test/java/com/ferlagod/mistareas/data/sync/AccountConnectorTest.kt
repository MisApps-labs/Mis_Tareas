// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ferlagod
// Mis Tareas — https://github.com/MisApps-labs/mis_tareas

package com.ferlagod.mistareas.data.sync

import org.junit.Assert.assertEquals
import org.junit.Test

class AccountConnectorTest {

    @Test
    fun folderSegmentsSplitsNormalPaths() {
        assertEquals(listOf("Notas", "MisTareas"), AccountConnector.folderSegments(" /Notas/ MisTareas/ "))
        assertEquals(emptyList<String>(), AccountConnector.folderSegments(""))
        assertEquals(listOf("a.b", "..c"), AccountConnector.folderSegments("a.b/..c"))
    }

    @Test
    fun folderSegmentsRejectsTraversal() {
        for (bad in listOf("..", "../otro", "Notas/../../calendars", "./x", "a\\b", "a\u0000b")) {
            try {
                AccountConnector.folderSegments(bad)
                throw AssertionError("Se esperaba InvalidFolderException para «$bad»")
            } catch (_: InvalidFolderException) {
            }
        }
    }

    @Test
    fun normalizeServerRequiresHttps() {
        assertEquals("https://mi-nube.local", AccountConnector.normalizeServer("mi-nube.local/"))
        assertEquals("https://cloud.example", AccountConnector.normalizeServer("https://cloud.example/index.php/apps/tasks"))
        for (bad in listOf("http://mi-nube.local", "HTTP://192.168.1.10:5232")) {
            try {
                AccountConnector.normalizeServer(bad)
                throw AssertionError("Se esperaba HttpsRequiredException para «$bad»")
            } catch (_: HttpsRequiredException) {
            }
        }
    }
}
