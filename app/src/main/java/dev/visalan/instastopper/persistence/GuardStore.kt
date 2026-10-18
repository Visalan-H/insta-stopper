package dev.visalan.instastopper.persistence

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dev.visalan.instastopper.engine.PersistedGuard
import kotlinx.coroutines.flow.first

private val Context.guardDataStore by preferencesDataStore(name = "guard")

class GuardStore(context: Context) {
    private val store = context.applicationContext.guardDataStore
    private val passUntilKey = longPreferencesKey(PersistedGuard.KEY_PASS_UNTIL)

    suspend fun load(): PersistedGuard {
        val prefs = store.data.first()
        return PersistedGuard.fromMap(prefs[passUntilKey]?.let { mapOf(PersistedGuard.KEY_PASS_UNTIL to it) } ?: emptyMap())
    }

    suspend fun save(guard: PersistedGuard) {
        store.edit { prefs ->
            guard.toMap()[PersistedGuard.KEY_PASS_UNTIL]?.let { prefs[passUntilKey] = it }
        }
    }
}
