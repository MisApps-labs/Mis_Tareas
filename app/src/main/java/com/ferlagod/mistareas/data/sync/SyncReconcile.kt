// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ferlagod
// Mis Tareas — https://github.com/MisApps-labs/mis_tareas

package com.ferlagod.mistareas.data.sync

import com.ferlagod.mistareas.data.local.TaskEntity
import com.ferlagod.mistareas.data.local.TaskListEntity
import com.ferlagod.mistareas.data.remote.DavClient
import com.ferlagod.mistareas.util.Ids

/**
 * Reglas para no perder cambios locales cuando el servidor y el dispositivo no coinciden.
 * Son funciones puras (sin base de datos ni red) para poder probarlas en tests unitarios.
 */
object SyncReconcile {

    /** Lo que queda de una lista cuyo calendario ya no está en el servidor. */
    class Orphaned(val list: TaskListEntity, val tasks: List<TaskEntity>)

    /**
     * El calendario de [list] desapareció del servidor. Si hay cambios sin subir, la lista se
     * desvincula (se volverá a crear como calendario propio) en vez de borrarse:
     * - lista propia: se conservan todas sus tareas;
     * - lista compartida conmigo: solo las tareas que cambié y no llegué a subir.
     * Devuelve null si no hay nada pendiente y la lista se puede borrar sin perder nada.
     */
    fun orphanedList(list: TaskListEntity, tasks: List<TaskEntity>): Orphaned? {
        val pendingTasks = tasks.filter { it.dirty && !it.deleted }
        if (!list.dirty && pendingTasks.isEmpty()) return null
        val kept = if (list.sharedBy == null) tasks.filter { !it.deleted } else pendingTasks
        return Orphaned(
            list = list.copy(
                remoteHref = null, remoteTag = null, syncToken = null,
                sharedBy = null, sharedWith = null, readOnly = false, dirty = true
            ),
            tasks = kept.map { it.copy(remoteHref = null, remoteEtag = null, synced = false, dirty = true) }
        )
    }

    /**
     * Al mover [task] a una lista donde quedó su propia marca de borrado (se movió A→B y vuelve
     * a A antes de sincronizar), la tarea recupera el `.ics` de esa marca en lugar de borrarlo y
     * crearlo de nuevo. Devuelve la marca a reutilizar, o null.
     */
    fun tombstoneToReuse(task: TaskEntity, targetListTasks: List<TaskEntity>): TaskEntity? =
        targetListTasks.firstOrNull {
            it.deleted && it.id != task.id && it.remoteHref != null && Ids.originalId(it.id) == Ids.originalId(task.id)
        }

    /**
     * ¿Hay en la lista una tarea activa que ocupa el mismo VTODO que la marca de borrado
     * [tombstone]? En ese caso borrar el `.ics` en el servidor borraría esa tarea.
     */
    fun isShadowed(tombstone: TaskEntity, listTasks: List<TaskEntity>): Boolean {
        val path = tombstone.remoteHref?.let(DavClient::normalizePath)
        return listTasks.any { other ->
            !other.deleted && other.id != tombstone.id &&
                (Ids.originalId(other.id) == Ids.originalId(tombstone.id) ||
                    (path != null && other.remoteHref?.let(DavClient::normalizePath) == path))
        }
    }

    /**
     * Lista desvinculada del servidor (al desconectar la cuenta o cambiar de servidor): queda como
     * nueva, propia y editable. Lo de compartir pertenecía a la cuenta anterior.
     */
    fun detachedList(list: TaskListEntity): TaskListEntity = list.copy(
        remoteHref = null, remoteTag = null, remoteRaw = null, syncToken = null,
        sharedBy = null, sharedWith = null, readOnly = false, dirty = true
    )

    /** Tarea desvinculada del servidor; conserva [TaskEntity.remoteRaw] para no perder lo que añadieron otras apps. */
    fun detachedTask(task: TaskEntity): TaskEntity =
        task.copy(remoteHref = null, remoteEtag = null, synced = false, dirty = true)

    /** ¿Cambió el recurso en el servidor desde que se vio con la etiqueta [known]? (Sin datos, no se sabe.) */
    fun changedSince(known: String?, current: String?): Boolean = known != null && current != null && known != current
}
