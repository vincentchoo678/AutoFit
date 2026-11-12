package com.autofit.data.settings

import android.content.SharedPreferences
import com.autofit.data.mapper.SavedExerciseJson
import com.autofit.data.mapper.toDomain
import com.autofit.data.mapper.toSavedJson
import com.autofit.domain.model.GeneratedRoutine
import com.autofit.domain.model.RoutineDay
import com.autofit.domain.workout.SessionEntry
import com.autofit.domain.workout.SessionFlexState
import com.autofit.domain.workout.SessionFlexStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Keeps the in-progress session's exercise list (and the routine day snapshot) on SharedPreferences, so a removal, add
 * or swap survives process death and Resume without a new table. One slot: only the latest workout is kept.
 */
class SharedPreferencesSessionFlexStore(private val prefs: SharedPreferences) : SessionFlexStore {

    private val json = Json { ignoreUnknownKeys = true }

    @Serializable
    private data class EntryJson(val exerciseId: Long, val name: String, val templateName: String? = null)

    @Serializable
    private data class StateJson(
        val workoutId: Long,
        val routineId: Long? = null,
        val dayName: String,
        val snapshot: List<SavedExerciseJson>,
        val entries: List<EntryJson>
    )

    override suspend fun load(workoutId: Long): SessionFlexState? = withContext(Dispatchers.IO) {
        val raw = prefs.getString(KEY, null) ?: return@withContext null
        // A damaged or old value is treated as "nothing stored": the session then falls back to plan + logged sets.
        val parsed = try {
            json.decodeFromString(StateJson.serializer(), raw)
        } catch (e: IllegalArgumentException) {
            return@withContext null
        }
        if (parsed.workoutId != workoutId) return@withContext null
        SessionFlexState(
            workoutId = parsed.workoutId,
            routineId = parsed.routineId,
            dayName = parsed.dayName,
            snapshot = parsed.snapshot.map { it.toDomain() },
            entries = parsed.entries.map { SessionEntry(it.exerciseId, it.name, it.templateName) }
        )
    }

    override suspend fun save(state: SessionFlexState) {
        withContext(Dispatchers.IO) {
            val snapshotJson = GeneratedRoutine("", listOf(RoutineDay("", state.snapshot))).toSavedJson().days.single().exercises
            val text = json.encodeToString(
                StateJson.serializer(),
                StateJson(
                    state.workoutId, state.routineId, state.dayName, snapshotJson,
                    state.entries.map { EntryJson(it.exerciseId, it.name, it.templateName) }
                )
            )
            prefs.edit().putString(KEY, text).commit() // commit: it must be on disk if the process dies right after
        }
    }

    override suspend fun clear(workoutId: Long) {
        withContext(Dispatchers.IO) {
            val current = prefs.getString(KEY, null) ?: return@withContext
            val id = try { json.decodeFromString(StateJson.serializer(), current).workoutId } catch (e: IllegalArgumentException) { null }
            if (id == null || id == workoutId) prefs.edit().remove(KEY).commit()
        }
    }

    companion object {
        const val FILE_NAME = "autofit_session_flex"
        private const val KEY = "state"
    }
}
