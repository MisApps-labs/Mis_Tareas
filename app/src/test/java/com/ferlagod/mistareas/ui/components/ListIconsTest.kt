// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ferlagod
// Mis Tareas — https://github.com/MisApps-labs/mis_tareas

package com.ferlagod.mistareas.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.Work
import org.junit.Assert.assertEquals
import org.junit.Test

class ListIconsTest {

    @Test
    fun shoppingListsInFiveLanguages() {
        listOf("Compra", "Shopping", "Courses", "Achats", "Einkauf", "Spesa").forEach {
            assertEquals(it, Icons.Rounded.ShoppingCart, listIconFor(it))
        }
    }

    @Test
    fun otherKeywordsInFrenchGermanItalian() {
        assertEquals(Icons.Rounded.Home, listIconFor("Maison"))
        assertEquals(Icons.Rounded.Work, listIconFor("Arbeit"))
        assertEquals(Icons.Rounded.Work, listIconFor("Lavoro"))
        assertEquals(Icons.Rounded.Pets, listIconFor("Hund"))
        assertEquals(Icons.Rounded.Pets, listIconFor("Gatto"))
    }
}
