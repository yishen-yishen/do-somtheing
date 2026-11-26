package com.mdashen.niyaogansha.data

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import com.mdashen.niyaogansha.session.*

private val Context.store by preferencesDataStore("state")
data class Options(val debug: Boolean = false, val quickMinutes: List<Int> = DurationPresets.defaults, val hideFromRecents:Boolean = false,
    val quickPurposes: List<String> = emptyList(),
    val recentPurposeIndices: List<Int> = emptyList()
) {
    val orderedPurposeIndices: List<Int>
        get() = (recentPurposeIndices + quickPurposes.indices).distinct().filter { it in quickPurposes.indices }
    val autoLock: Boolean get() = false
    val vibrate: Boolean get() = true
    val overlay: Boolean get() = true
}
internal const val MAX_QUICK_PURPOSES = 6
internal const val MAX_QUICK_PURPOSE_LENGTH = 8

internal fun validQuickPurposes(purposes: List<String>): Boolean =
    purposes.size <= MAX_QUICK_PURPOSES && purposes.all {
        it.isNotBlank() && it.codePointCount(0, it.length) <= MAX_QUICK_PURPOSE_LENGTH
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
            hideFromRecents = p[booleanPreferencesKey("hide_recents")] ?: false,
            quickPurposes = runCatching {
                val array = JSONArray(p[stringPreferencesKey("quick_purposes")] ?: "[]")
                List(array.length()) { array.getString(it) }.takeIf(::validQuickPurposes).orEmpty()
            }.getOrDefault(emptyList()),
            recentPurposeIndices = p[stringPreferencesKey("recent_purpose_indices")].orEmpty()
                .split(',').mapNotNull(String::toIntOrNull)
        )
    }
    suspend fun saveOptions(o: Options) { context.store.edit {
        it[booleanPreferencesKey("hide_recents")] = o.hideFromRecents
        it[booleanPreferencesKey("debug")] = o.debug
        it[stringPreferencesKey("quick_purposes")] = JSONArray(o.quickPurposes).toString()
        it[stringPreferencesKey("recent_purpose_indices")] = o.recentPurposeIndices.joinToString(",")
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
