package com.mdashen.niyaogansha.data

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import com.mdashen.niyaogansha.session.*

private val Context.store by preferencesDataStore("state")
data class Options(val debug: Boolean = false, val quickMinutes: List<Int> = DurationPresets.defaults, val hideFromRecents:Boolean = false) {
    val autoLock: Boolean get() = false
    val vibrate: Boolean get() = true
    val overlay: Boolean get() = true
}
class AppPreferences(private val context: Context) {
    suspend fun loadOptions(): Options {
        context.store.edit {
            it.remove(stringPreferencesKey("lock_method"))
            it.remove(booleanPreferencesKey("auto"))
            it.remove(booleanPreferencesKey("vibrate"))
            it.remove(booleanPreferencesKey("overlay"))
        }
        val p = context.store.data.first()
        return Options(
            debug = p[booleanPreferencesKey("debug")] ?: false,
            quickMinutes = DurationPresets.decode(p[stringPreferencesKey("quick_minutes")]),
            hideFromRecents = p[booleanPreferencesKey("hide_recents")] ?: false
        )
    }
    suspend fun saveOptions(o: Options) { context.store.edit {
        it[booleanPreferencesKey("hide_recents")] = o.hideFromRecents
        it[booleanPreferencesKey("debug")] = o.debug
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
