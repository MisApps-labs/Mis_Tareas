// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ferlagod
// Mis Tareas — https://github.com/MisApps-labs/mis_tareas

package com.ferlagod.mistareas.data.sync

import androidx.work.ExistingWorkPolicy
import androidx.work.WorkInfo
import org.junit.Assert.assertEquals
import org.junit.Test

class SyncWorkerPolicyTest {

    @Test
    fun pendingRunIsReused() {
        assertEquals(ExistingWorkPolicy.KEEP, SyncWorker.onlinePolicy(listOf(WorkInfo.State.ENQUEUED)))
        assertEquals(ExistingWorkPolicy.KEEP, SyncWorker.onlinePolicy(listOf(WorkInfo.State.RUNNING, WorkInfo.State.BLOCKED)))
    }

    @Test
    fun runningOrFinishedRunGetsAnotherOne() {
        assertEquals(ExistingWorkPolicy.APPEND_OR_REPLACE, SyncWorker.onlinePolicy(listOf(WorkInfo.State.RUNNING)))
        assertEquals(ExistingWorkPolicy.APPEND_OR_REPLACE, SyncWorker.onlinePolicy(listOf(WorkInfo.State.FAILED)))
        assertEquals(ExistingWorkPolicy.APPEND_OR_REPLACE, SyncWorker.onlinePolicy(emptyList()))
    }
}
