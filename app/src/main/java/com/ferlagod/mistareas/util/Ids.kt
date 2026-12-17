// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ferlagod
// Mis Tareas — https://github.com/MisApps-labs/mis_tareas

package com.ferlagod.mistareas.util

import java.security.SecureRandom

object Ids {
    private val random = SecureRandom()
    private const val ALPHABET = "abcdefghijklmnopqrstuvwxyz0123456789"

    /** Separador de las marcas de borrado que deja una tarea al moverse a otra lista. */
    const val MOVED_SEPARATOR = "#moved-"

    /**
     * Identificador corto (12 caracteres, ~62 bits): se lee bien en el Markdown (`🆔 k3j9x0a2qe4m`)
     * y sirve como UID de VTODO y nombre del `.ics`.
     */
    fun newId(): String = buildString(12) { repeat(12) { append(ALPHABET[random.nextInt(ALPHABET.length)]) } }

    /**
     * Separador de los alias de un VTODO que está en dos calendarios con el mismo UID. Es distinto
     * del de las marcas de movimiento para no confundir un alias (tarea real) con una marca.
     */
    const val DUPLICATE_SEPARATOR = "#dup-"

    fun movedTombstoneId(taskId: String): String = taskId + MOVED_SEPARATOR + newId()

    fun duplicateAliasId(uid: String): String = uid + DUPLICATE_SEPARATOR + newId()

    /** ¿Es la marca de borrado que deja una tarea al moverse a otra lista? */
    fun isMovedTombstone(id: String): Boolean = MOVED_SEPARATOR in id

    /** Id real de una tarea (sin el sufijo de las marcas de movimiento ni de los alias). */
    fun originalId(id: String): String = id.substringBefore(MOVED_SEPARATOR).substringBefore(DUPLICATE_SEPARATOR)
}
