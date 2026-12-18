// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ferlagod
// Mis Tareas — https://github.com/MisApps-labs/mis_tareas

package com.ferlagod.mistareas.util

import android.util.Log
import com.ferlagod.mistareas.BuildConfig
import com.ferlagod.mistareas.data.remote.DavException

/**
 * Registros de errores sin datos privados: en las compilaciones de release solo se anota el tipo de
 * error y el código HTTP, nunca mensajes ni trazas que puedan llevar el servidor, el usuario o
 * nombres de listas y tareas. En depuración se registra todo.
 */
object SafeLog {

    fun w(tag: String, message: String, error: Throwable) {
        if (BuildConfig.DEBUG) Log.w(tag, message, error) else Log.w(tag, "$message: ${summary(error)}")
    }

    fun i(tag: String, message: String, error: Throwable) {
        if (BuildConfig.DEBUG) Log.i(tag, message, error) else Log.i(tag, "$message: ${summary(error)}")
    }

    /** "DavException (503)", "SocketTimeoutException"… */
    fun summary(error: Throwable): String =
        error::class.java.simpleName + ((error as? DavException)?.code?.let { " ($it)" } ?: "")
}
