package dev.visalan.instastopper.reader

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.readerDataStore by preferencesDataStore(name = "reader")

/** Reader settings. Night pages are on until the user turns them off. */
class ReaderPrefs(context: Context) {
    private val store = context.applicationContext.readerDataStore

    val invertPages: Flow<Boolean> = store.data.map { it[INVERT] ?: true }

    suspend fun setInvertPages(value: Boolean) {
        store.edit { it[INVERT] = value }
    }

    private companion object {
        val INVERT = booleanPreferencesKey("invert_pages")
    }
}
