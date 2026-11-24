package com.example.niyaogansha.data

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import com.example.niyaogansha.session.*

private val Context.store by preferencesDataStore("state")
data class Options(val autoLock: Boolean = false, val vibrate: Boolean = true, val overlay: Boolean = true, val debug: Boolean = true, val quickMinutes: List<Int> = DurationPresets.defaults)
class AppPreferences(private val context: Context) {
    suspend fun loadOptions(): Options {
        context.store.edit { it.remove(stringPreferencesKey("lock_method")) }
        val p = context.store.data.first()
        return Options(
            autoLock = p[booleanPreferencesKey("auto")] ?: false,
            vibrate = p[booleanPreferencesKey("vibrate")] ?: true,
            overlay = p[booleanPreferencesKey("overlay")] ?: true,
            debug = p[booleanPreferencesKey("debug")] ?: true,
            quickMinutes = DurationPresets.decode(p[stringPreferencesKey("quick_minutes")])
        )
    }
    suspend fun saveOptions(o: Options) { context.store.edit {
        it[booleanPreferencesKey("auto")] = o.autoLock
        it[booleanPreferencesKey("vibrate")] = o.vibrate; it[booleanPreferencesKey("overlay")] = o.overlay; it[booleanPreferencesKey("debug")] = o.debug
        it[stringPreferencesKey("quick_minutes")] = DurationPresets.encode(o.quickMinutes)
    } }
    suspend fun loadSession(): SessionState {
        val p = context.store.data.first()
        return SessionState(p[stringPreferencesKey("purpose")] ?: "", runCatching { Phase.valueOf(p[stringPreferencesKey("phase")] ?: "IDLE") }.getOrDefault(Phase.IDLE),
            p[longPreferencesKey("remaining")] ?: 0, 0, p[longPreferencesKey("total")] ?: 0, p[intPreferencesKey("extensions")] ?: 0).recovered()
    }
    suspend fun saveSession(s: SessionState) { context.store.edit {
        it[stringPreferencesKey("purpose")] = s.purpose; it[stringPreferencesKey("phase")] = s.phase.name
        it[longPreferencesKey("remaining")] = s.remainingMs; it[longPreferencesKey("total")] = s.totalMs; it[intPreferencesKey("extensions")] = s.extensions
    } }
}
