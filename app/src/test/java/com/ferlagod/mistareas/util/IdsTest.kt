// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ferlagod
// Mis Tareas — https://github.com/MisApps-labs/mis_tareas

package com.ferlagod.mistareas.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IdsTest {

    @Test
    fun duplicateAliasesAreNotMoveTombstones() {
        val alias = Ids.duplicateAliasId("abc")
        val tombstone = Ids.movedTombstoneId("abc")
        assertEquals("abc", Ids.originalId(alias))
        assertEquals("abc", Ids.originalId(tombstone))
        assertFalse(Ids.isMovedTombstone(alias))
        assertTrue(Ids.isMovedTombstone(tombstone))
        assertFalse(Ids.isMovedTombstone("abc"))
    }
}
