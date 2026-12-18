// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ferlagod
// Mis Tareas — https://github.com/MisApps-labs/mis_tareas

package com.ferlagod.mistareas.data.sync

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.BackoffPolicy
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/** Sincronización en segundo plano (cada ~30 min con red, y al recuperar la conexión). */
class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val error = SyncRepository.getInstance(applicationContext).synchronize().exceptionOrNull()?.toSyncError()
        return when (error) {
            null -> Result.success()
            SyncError.NETWORK, SyncError.SERVER -> Result.retry()
            else -> Result.failure() // Credenciales o dirección: reintentar no lo arregla.
        }
    }

    companion object {
        private const val PERIODIC = "mistareas-periodic-sync"
        private const val ONLINE = "mistareas-sync-when-online"

        private val online = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

        fun schedulePeriodic(context: Context) {
            val request = PeriodicWorkRequestBuilder<SyncWorker>(30, TimeUnit.MINUTES).setConstraints(online).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        /**
         * Sincroniza en cuanto haya red, reintentando con espera creciente si el servidor falla.
         * Llamar fuera del hilo principal: consulta el estado de WorkManager.
         */
        fun enqueueWhenOnline(context: Context) {
            val manager = WorkManager.getInstance(context)
            val states = runCatching { manager.getWorkInfosForUniqueWork(ONLINE).get().map { it.state } }.getOrDefault(emptyList())
            val request = OneTimeWorkRequestBuilder<SyncWorker>()
                .setConstraints(online)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
                .build()
            manager.enqueueUniqueWork(ONLINE, onlinePolicy(states), request)
        }

        /**
         * Si ya hay una pasada esperando, basta con ella; si la que hay está en marcha, puede que
         * no vea el último cambio, así que se encadena otra detrás.
         */
        internal fun onlinePolicy(states: List<WorkInfo.State>): ExistingWorkPolicy =
            if (states.any { it == WorkInfo.State.ENQUEUED || it == WorkInfo.State.BLOCKED }) ExistingWorkPolicy.KEEP
            else ExistingWorkPolicy.APPEND_OR_REPLACE

        fun cancelAll(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(PERIODIC)
            WorkManager.getInstance(context).cancelUniqueWork(ONLINE)
        }
    }
}
