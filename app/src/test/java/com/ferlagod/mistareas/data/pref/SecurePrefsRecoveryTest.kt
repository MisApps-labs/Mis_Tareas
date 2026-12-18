// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ferlagod
// Mis Tareas — https://github.com/MisApps-labs/mis_tareas

package com.ferlagod.mistareas.data.pref

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.GeneralSecurityException

class SecurePrefsRecoveryTest {

    @Test
    fun onlyKeyOrDataErrorsWipeTheStore() {
        assertTrue(SyncPreferences.isUnreadableStore(javax.crypto.AEADBadTagException()))
        assertTrue(SyncPreferences.isUnreadableStore(RuntimeException(GeneralSecurityException("key lost"))))
        assertTrue(SyncPreferences.isUnreadableStore(java.io.IOException("corrupt")))
        // Un fallo pasajero (p. ej. ProviderException del Keystore) no borra la cuenta.
        assertFalse(SyncPreferences.isUnreadableStore(java.security.ProviderException("keystore busy")))
        assertFalse(SyncPreferences.isUnreadableStore(IllegalStateException()))
    }

    @Test
    fun inMemoryPreferencesWorkAsFallback() {
        val prefs = InMemoryPreferences()
        prefs.edit().putString("mode", "CALDAV").putLong("last_sync", 5L).apply()
        assertEquals("CALDAV", prefs.getString("mode", null))
        assertEquals(5L, prefs.getLong("last_sync", 0L))
        prefs.edit().remove("mode").apply()
        assertNull(prefs.getString("mode", null))
    }
}
