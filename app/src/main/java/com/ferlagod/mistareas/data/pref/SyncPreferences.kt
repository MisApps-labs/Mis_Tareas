// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ferlagod
// Mis Tareas — https://github.com/MisApps-labs/mis_tareas

@file:Suppress("DEPRECATION") // security-crypto está deprecado pero no hay sustituto estable equivalente

package com.ferlagod.mistareas.data.pref

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.core.content.edit
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Dónde se guardan las tareas además de en el dispositivo. */
enum class SyncMode {
    /** Solo en este dispositivo. */
    NONE,

    /** Nextcloud Tasks u otro servidor CalDAV: cada lista es un calendario de tareas. */
    CALDAV,

    /** Una carpeta WebDAV con un fichero Markdown por lista (compatible con Obsidian Tasks). */
    WEBDAV
}

/** Cuenta configurada. [endpoint] es la URL ya resuelta (carpeta WebDAV o raíz de calendarios CalDAV). */
data class SyncAccount(
    val mode: SyncMode,
    val serverUrl: String,
    val username: String,
    val password: String,
    val folder: String,
    val endpoint: String
) {
    /** Sin la contraseña: así no aparece nunca en trazas ni registros. */
    override fun toString(): String =
        "SyncAccount(mode=$mode, serverUrl=$serverUrl, username=$username, password=***, folder=$folder, endpoint=$endpoint)"

    /** Lo que necesita ver la interfaz (sin credenciales). */
    fun summary() = SyncAccountSummary(mode, serverUrl, username, folder)
}

/** Datos de la cuenta que se muestran en pantalla; nunca incluye la contraseña. */
data class SyncAccountSummary(
    val mode: SyncMode,
    val serverUrl: String,
    val username: String,
    val folder: String
)

/**
 * Configuración de sincronización en EncryptedSharedPreferences (clave en el Android Keystore).
 */
class SyncPreferences private constructor(context: Context) {

    private val prefs: SharedPreferences = createPrefs(context.applicationContext)

    private val _account = MutableStateFlow(readAccount())
    val account: StateFlow<SyncAccount?> = _account.asStateFlow()

    private val _lastSync = MutableStateFlow(prefs.getLong(KEY_LAST_SYNC, 0L).takeIf { it > 0 })
    val lastSync: StateFlow<Long?> = _lastSync.asStateFlow()

    private fun readAccount(): SyncAccount? {
        val mode = SyncMode.entries.firstOrNull { it.name == prefs.getString(KEY_MODE, null) } ?: return null
        if (mode == SyncMode.NONE) return null
        return SyncAccount(
            mode = mode,
            serverUrl = prefs.getString(KEY_SERVER, null) ?: return null,
            username = prefs.getString(KEY_USER, null) ?: return null,
            password = prefs.getString(KEY_PASSWORD, null) ?: return null,
            folder = prefs.getString(KEY_FOLDER, DEFAULT_FOLDER) ?: DEFAULT_FOLDER,
            endpoint = prefs.getString(KEY_ENDPOINT, null) ?: return null
        )
    }

    fun saveAccount(account: SyncAccount) {
        prefs.edit {
            putString(KEY_MODE, account.mode.name)
            putString(KEY_SERVER, account.serverUrl)
            putString(KEY_USER, account.username)
            putString(KEY_PASSWORD, account.password)
            putString(KEY_FOLDER, account.folder)
            putString(KEY_ENDPOINT, account.endpoint)
            remove(KEY_LAST_SYNC)
        }
        _account.value = readAccount()
        _lastSync.value = null
    }

    fun clearAccount() {
        prefs.edit {
            remove(KEY_MODE); remove(KEY_SERVER); remove(KEY_USER); remove(KEY_PASSWORD)
            remove(KEY_FOLDER); remove(KEY_ENDPOINT); remove(KEY_LAST_SYNC)
        }
        _account.value = null
        _lastSync.value = null
    }

    fun setLastSync(timestamp: Long) {
        prefs.edit { putLong(KEY_LAST_SYNC, timestamp) }
        _lastSync.value = timestamp
    }

    companion object {
        private const val TAG = "SyncPreferences"
        private const val PREFS_FILENAME = "mistareas_secure_sync"
        private const val KEY_MODE = "mode"
        private const val KEY_SERVER = "server_url"
        private const val KEY_USER = "username"
        private const val KEY_PASSWORD = "app_password"
        private const val KEY_FOLDER = "folder"
        private const val KEY_ENDPOINT = "endpoint"
        private const val KEY_LAST_SYNC = "last_sync"
        const val DEFAULT_FOLDER = "MisTareas"

        @Volatile
        private var INSTANCE: SyncPreferences? = null

        fun getInstance(context: Context): SyncPreferences =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: SyncPreferences(context).also { INSTANCE = it }
            }

        /**
         * Abre el almacén cifrado. Un fallo puntual del Keystore se reintenta; solo si la clave se ha
         * perdido o el fichero está corrupto (p. ej. tras restaurar en otro dispositivo) se borra y se
         * crea de nuevo (habrá que volver a conectar la cuenta). Si aun así no se puede abrir, la app
         * sigue sin cuenta con preferencias en memoria en vez de cerrarse al arrancar.
         */
        private fun createPrefs(context: Context): SharedPreferences {
            fun build(): SharedPreferences {
                val masterKey = MasterKey.Builder(context)
                    .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                    .build()
                return EncryptedSharedPreferences.create(
                    context,
                    PREFS_FILENAME,
                    masterKey,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
                )
            }
            val first = try {
                return build()
            } catch (e: Exception) {
                e
            }
            Log.w(TAG, "No se pudieron abrir las preferencias seguras: ${first::class.simpleName}")
            try {
                Thread.sleep(RETRY_DELAY_MS)
                return build()
            } catch (_: Exception) {
            }
            if (isUnreadableStore(first)) {
                Log.w(TAG, "Preferencias seguras ilegibles; se reinician")
                context.deleteSharedPreferences(PREFS_FILENAME)
                try {
                    return build()
                } catch (_: Exception) {
                }
            }
            Log.w(TAG, "Almacén seguro no disponible; se sigue sin cuenta")
            return InMemoryPreferences()
        }

        private const val RETRY_DELAY_MS = 250L

        /** ¿El error indica clave perdida o datos corruptos (y no un fallo pasajero)? */
        internal fun isUnreadableStore(e: Throwable): Boolean =
            generateSequence(e) { it.cause }.take(8).any { it is java.security.GeneralSecurityException || it is java.io.IOException }
    }
}
