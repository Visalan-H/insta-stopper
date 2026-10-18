package dev.visalan.instastopper.persistence

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dev.visalan.instastopper.engine.PersistedGuard
import dev.visalan.instastopper.engine.Protection
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.guardDataStore by preferencesDataStore(name = "guard")

class GuardStore(context: Context) {
    private val store = context.applicationContext.guardDataStore
    private val passUntilKey = longPreferencesKey(PersistedGuard.KEY_PASS_UNTIL)
    private val protectionKey = longPreferencesKey(PersistedGuard.KEY_PROTECTION)
    private val pauseUntilKey = longPreferencesKey(PersistedGuard.KEY_PAUSE_UNTIL)

    suspend fun load(): PersistedGuard {
        val prefs = store.data.first()
        val map = buildMap {
            prefs[passUntilKey]?.let { put(PersistedGuard.KEY_PASS_UNTIL, it) }
            prefs[protectionKey]?.let { put(PersistedGuard.KEY_PROTECTION, it) }
            prefs[pauseUntilKey]?.let { put(PersistedGuard.KEY_PAUSE_UNTIL, it) }
        }
        return PersistedGuard.fromMap(map)
    }

    /** Writes the pass only, so a pass save never resets the protection mode. */
    suspend fun save(guard: PersistedGuard) {
        store.edit { prefs ->
            guard.toMap()[PersistedGuard.KEY_PASS_UNTIL]?.let { prefs[passUntilKey] = it }
        }
    }

    val protection: Flow<Protection> = store.data
        .map { prefs ->
            val map = buildMap {
                prefs[protectionKey]?.let { put(PersistedGuard.KEY_PROTECTION, it) }
                prefs[pauseUntilKey]?.let { put(PersistedGuard.KEY_PAUSE_UNTIL, it) }
            }
            PersistedGuard.protectionFromMap(map)
        }
        .distinctUntilChanged()

    suspend fun saveProtection(protection: Protection) {
        val map = PersistedGuard(0L, protection).toMap()
        store.edit { prefs ->
            prefs[protectionKey] = map.getValue(PersistedGuard.KEY_PROTECTION)
            prefs[pauseUntilKey] = map.getValue(PersistedGuard.KEY_PAUSE_UNTIL)
        }
    }
}
