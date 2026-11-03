package com.autofit.domain.repository

import com.autofit.domain.model.GeneratedRoutine
import kotlinx.coroutines.flow.Flow

interface RoutineRepository {
    /** Emits the saved routine (null if none yet), and re-emits whenever it is replaced. */
    fun observeActiveRoutine(): Flow<GeneratedRoutine?>

    /** Persists an already-validated routine as the active one. Call ONLY after guardrail validation. */
    suspend fun saveAsActive(routine: GeneratedRoutine)
}
