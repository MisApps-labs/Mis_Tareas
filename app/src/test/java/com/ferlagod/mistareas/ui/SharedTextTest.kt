// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ferlagod
// Mis Tareas — https://github.com/MisApps-labs/mis_tareas

package com.ferlagod.mistareas.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SharedTextTest {

    @Test
    fun sharedTextIsLimitedInLines() {
        val text = (1..5000).joinToString("\n") { "Producto $it" }
        val lines = MainViewModel.sharedLines(text)
        assertEquals(MainViewModel.MAX_SHARED_LINES, lines.size)
        assertEquals("Producto 1", lines.first())
    }

    @Test
    fun sharedTextIsLimitedInCharacters() {
        val lines = MainViewModel.sharedLines("x".repeat(1_000_000))
        assertEquals(1, lines.size)
        assertTrue(lines.single().length <= MainViewModel.MAX_SHARED_CHARS)
    }
}
