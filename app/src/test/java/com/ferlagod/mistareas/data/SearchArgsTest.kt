// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ferlagod
// Mis Tareas — https://github.com/MisApps-labs/mis_tareas

package com.ferlagod.mistareas.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SearchArgsTest {

    @Test
    fun hashAloneDoesNotMatchEveryTag() {
        assertNull(TaskRepository.searchArgs("#").second)
        assertNull(TaskRepository.searchArgs("###").second)
    }

    @Test
    fun tagSearchDropsTheHash() {
        assertEquals("#casa" to "casa", TaskRepository.searchArgs("#casa"))
        assertEquals("leche" to "leche", TaskRepository.searchArgs("leche"))
    }

    @Test
    fun wildcardsAreEscaped() {
        assertEquals("50\\%" to "50\\%", TaskRepository.searchArgs("50%"))
        assertEquals("#a\\_b" to "a\\_b", TaskRepository.searchArgs("#a_b"))
    }
}
