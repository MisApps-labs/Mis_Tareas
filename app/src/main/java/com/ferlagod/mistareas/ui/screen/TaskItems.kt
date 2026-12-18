// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ferlagod
// Mis Tareas — https://github.com/MisApps-labs/mis_tareas

package com.ferlagod.mistareas.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxDefaults
import androidx.compose.material3.SwipeToDismissBoxState
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.ferlagod.mistareas.R
import com.ferlagod.mistareas.data.local.TaskEntity
import com.ferlagod.mistareas.ui.components.RowDivider
import com.ferlagod.mistareas.ui.theme.AccentRed

/**
 * Fila dentro de un grupo, con su forma (esquinas solo en los extremos), separador
 * y "deslizar a la izquierda para borrar".
 */
@Composable
fun GroupedSwipeRow(
    shape: Shape,
    showDivider: Boolean,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit
) {
    val currentOnDelete = rememberUpdatedState(onDelete)
    // Estado no guardable a propósito: con rememberSaveable, la lista conserva el estado
    // «descartada» de la fila borrada y, al deshacer, la tarea restaurada volvería deslizada
    // y SwipeToDismissBox la borraría otra vez al instante.
    val positionalThreshold = SwipeToDismissBoxDefaults.positionalThreshold
    val state = remember { SwipeToDismissBoxState(SwipeToDismissBoxValue.Settled, positionalThreshold) }
    SwipeToDismissBox(
        state = state,
        enableDismissFromStartToEnd = false,
        enableDismissFromEndToStart = enabled,
        onDismiss = { value -> if (value == SwipeToDismissBoxValue.EndToStart) currentOnDelete.value() },
        modifier = modifier.clip(shape),
        backgroundContent = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    // Solo al deslizar: si no, el rojo asoma por las esquinas redondeadas.
                    .background(if (state.dismissDirection == SwipeToDismissBoxValue.EndToStart) AccentRed else Color.Transparent),
                contentAlignment = Alignment.CenterEnd
            ) {
                Icon(
                    Icons.Rounded.DeleteOutline,
                    contentDescription = stringResource(R.string.delete),
                    tint = Color.White,
                    modifier = Modifier.padding(end = 22.dp)
                )
            }
        }
    ) {
        Surface(shape = shape, color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
            Column {
                content()
                if (showDivider) RowDivider(start = 48.dp)
            }
        }
    }
}

internal class TaskActionLabels(
    val moveUp: String,
    val moveDown: String,
    val markImportant: String,
    val unmarkImportant: String,
    val delete: String
)

/** Acciones de accesibilidad de una fila de tarea (menú de acciones de TalkBack). */
internal fun Modifier.taskActions(
    task: TaskEntity,
    labels: TaskActionLabels,
    enabled: Boolean,
    onMoveUp: (() -> Unit)? = null,
    onMoveDown: (() -> Unit)? = null,
    onToggleImportant: () -> Unit,
    onDelete: () -> Unit
): Modifier = if (!enabled) this else semantics {
    customActions = buildList {
        onMoveUp?.let { add(CustomAccessibilityAction(labels.moveUp) { it(); true }) }
        onMoveDown?.let { add(CustomAccessibilityAction(labels.moveDown) { it(); true }) }
        add(CustomAccessibilityAction(if (task.important) labels.unmarkImportant else labels.markImportant) { onToggleImportant(); true })
        add(CustomAccessibilityAction(labels.delete) { onDelete(); true })
    }
}

@Composable
internal fun taskActionLabels() = TaskActionLabels(
    moveUp = stringResource(R.string.move_up),
    moveDown = stringResource(R.string.move_down),
    markImportant = stringResource(R.string.cd_mark_important),
    unmarkImportant = stringResource(R.string.cd_unmark_important),
    delete = stringResource(R.string.delete_task)
)
