// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ferlagod
// Mis Tareas — https://github.com/MisApps-labs/mis_tareas

package com.ferlagod.mistareas

import android.content.Intent
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.ferlagod.mistareas.util.LanguageManager
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Flujos de la pantalla principal lanzados por intents. Solo navegan y abren hojas: no crean,
 * cambian ni borran datos (se ejecutan sobre la app instalada).
 */
@RunWith(AndroidJUnit4::class)
class MainFlowUiTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private fun string(id: Int) = LanguageManager.localizedContext(context).getString(id)

    private fun intent(action: String) = Intent(context, MainActivity::class.java).setAction(action)

    @Test
    fun openTaskWithMalformedListIdDoesNotCrash() {
        ActivityScenario.launch<MainActivity>(Intent(context, MainActivity::class.java)).use { scenario ->
            compose.waitForIdle()
            // La notificación de otra app (o un intent hecho a mano) con una lista inexistente.
            context.startActivity(
                intent(MainActivity.ACTION_OPEN_TASK)
                    .putExtra(MainActivity.EXTRA_LIST_ID, "bad/route?x=%")
                    .putExtra(MainActivity.EXTRA_TASK_ID, "nope")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            )
            compose.waitForIdle()
            assertEquals(androidx.lifecycle.Lifecycle.State.RESUMED, scenario.state)
        }
    }

    @Test
    fun newTaskShortcutOpensTheSheetFromSettings() {
        ActivityScenario.launch<MainActivity>(Intent(context, MainActivity::class.java)).use {
            compose.onNodeWithContentDescription(string(R.string.cd_settings)).performClick()
            compose.waitForIdle()
            // Como el acceso directo del lanzador: llega a la actividad ya abierta (singleTop).
            context.startActivity(intent(MainActivity.ACTION_NEW_TASK).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP))
            compose.waitForIdle()
            compose.onNodeWithText(string(R.string.quick_add_hint)).assertExists()
        }
    }
}
