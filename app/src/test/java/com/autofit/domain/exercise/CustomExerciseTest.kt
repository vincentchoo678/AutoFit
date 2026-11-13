package com.autofit.domain.exercise

import com.autofit.data.local.entity.MasterExerciseEntity
import com.autofit.data.mapper.toDomain
import com.autofit.data.mapper.toEntity
import com.autofit.domain.model.Equipment
import com.autofit.domain.model.GeneratedRoutine
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.model.RoutineDay
import com.autofit.domain.model.RoutineExercise
import com.autofit.domain.repository.MasterExerciseRepository
import com.autofit.domain.repository.RoutineRepository
import com.autofit.domain.routine.RoutineSource
import com.autofit.domain.routine.SavedRoutine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class InMemoryLibrary(initial: List<MasterExercise>) : MasterExerciseRepository {
    val rows = initial.toMutableList()
    val setsByExercise = mutableMapOf<Long, Int>()
    val workoutsByExercise = mutableMapOf<Long, Int>()
    private var nextId = 100L

    override suspend fun getAll() = rows.toList()
    override suspend fun getById(id: Long) = rows.firstOrNull { it.id == id }
    override suspend fun existsByName(name: String) = rows.any { it.name.equals(name, true) }
    override suspend fun findByName(name: String) = rows.firstOrNull { it.name.equals(name, true) }
    override suspend fun getByMuscleGroup(muscleGroup: String) = rows.filter { it.primaryMuscleGroup == muscleGroup }
    override fun observeAll(): Flow<List<MasterExercise>> = flowOf(rows.toList())
    override suspend fun insertCustom(exercise: MasterExercise): Long {
        val id = nextId++
        rows += exercise.copy(id = id, isCustom = true)
        return id
    }
    override suspend fun updateCustom(id: Long, muscleGroup: String, equipmentType: String, required: Set<Equipment>, isCompound: Boolean) {
        rows.replaceAll { if (it.id == id && it.isCustom) it.copy(primaryMuscleGroup = muscleGroup, equipmentType = equipmentType, requiredEquipment = required, isCompound = isCompound) else it }
    }
    override suspend fun deleteCustom(id: Long) {
        rows.removeAll { it.id == id && it.isCustom }
    }
    override suspend fun countLoggedSets(exerciseId: Long) = setsByExercise[exerciseId] ?: 0
    override suspend fun countLoggedWorkouts(exerciseId: Long) = workoutsByExercise[exerciseId] ?: 0
}

private class FakeRoutines(private val routines: List<SavedRoutine>) : RoutineRepository {
    override fun observeRoutines(): Flow<List<SavedRoutine>> = flowOf(routines)
    override fun observeActiveRoutine(): Flow<SavedRoutine?> = flowOf(routines.firstOrNull { it.isActive })
    override suspend fun getRoutine(id: Long) = routines.firstOrNull { it.id == id }
    override suspend fun saveNew(routine: GeneratedRoutine, source: RoutineSource): Long = throw NotImplementedError()
    override suspend fun update(id: Long, routine: GeneratedRoutine) = Unit
    override suspend fun setActive(id: Long) = Unit
    override suspend fun rename(id: Long, name: String) = Unit
    override suspend fun delete(id: Long) = Unit
    override fun observeFolders(): Flow<List<com.autofit.domain.routine.RoutineFolder>> = flowOf(emptyList())
    override suspend fun createFolder(name: String): Long = 1L
    override suspend fun renameFolder(id: Long, name: String) = Unit
    override suspend fun deleteFolder(id: Long) = Unit
    override suspend fun setFolderCollapsed(id: Long, collapsed: Boolean) = Unit
    override suspend fun moveRoutine(routineId: Long, folderId: Long?) = Unit
}

class CustomExerciseTest {

    // ---- name validation ----

    private val existing = listOf("Barbell Bench Press", "Push-Up")

    @Test fun name_emptyOneCharAnd41Chars_areRejected() {
        assertTrue(validateCustomName("", existing) is CustomNameResult.Invalid)
        assertTrue(validateCustomName("   ", existing) is CustomNameResult.Invalid)
        assertTrue(validateCustomName("A", existing) is CustomNameResult.Invalid)
        assertTrue(validateCustomName("x".repeat(41), existing) is CustomNameResult.Invalid)
        assertTrue(validateCustomName("xy", existing) is CustomNameResult.Valid) // 2 is the minimum
        assertTrue(validateCustomName("x".repeat(40), existing) is CustomNameResult.Valid)
    }

    @Test fun name_equalToALibraryNameInAnotherCase_isRejected() {
        assertTrue(validateCustomName("push-up", existing) is CustomNameResult.Invalid)
        assertTrue(validateCustomName("BARBELL BENCH PRESS", existing) is CustomNameResult.Invalid)
    }

    @Test fun name_isTrimmed() {
        assertEquals(CustomNameResult.Valid("Ring Row"), validateCustomName("  Ring Row  ", existing))
        // padding does not count towards the 40-character limit once trimmed
        assertEquals(CustomNameResult.Valid("AB"), validateCustomName(" ".repeat(50) + "AB", existing))
    }

    @Test fun equipmentType_usesOnlyKnownLibraryValues() {
        val known = setOf("Barbell", "Dumbbell", "Bodyweight", "Cable", "Machine", "Band", "Kettlebell")
        Equipment.entries.forEach { assertTrue(equipmentTypeFor(setOf(it)) in known) }
        assertEquals("Bodyweight", equipmentTypeFor(emptySet()))
        assertEquals("Bodyweight", equipmentTypeFor(setOf(Equipment.PULL_UP_BAR)))
        assertEquals("Barbell", equipmentTypeFor(setOf(Equipment.BENCH, Equipment.BARBELL)))
    }

    // ---- create / edit / delete rules ----

    private val bench = MasterExercise(1, "Barbell Bench Press", "Chest", "Barbell", true, setOf(Equipment.BARBELL, Equipment.BENCH))

    private fun routineWith(vararg names: String) = SavedRoutine(
        1,
        GeneratedRoutine("Mine", listOf(RoutineDay("Day 1", names.map { RoutineExercise(it, 3, 6, 10, 2f) }))),
        RoutineSource.CUSTOM, 0L, isActive = true
    )

    private fun manager(library: InMemoryLibrary, routines: List<SavedRoutine> = emptyList()) =
        CustomExerciseManager(library, FakeRoutines(routines))

    @Test fun create_savesACustomExercise_andRejectsDuplicates() = runBlocking {
        val library = InMemoryLibrary(listOf(bench))
        val m = manager(library)

        val saved = m.create("  Ring Row ", "Back", emptySet(), isCompound = true) as CustomExerciseResult.Saved
        assertTrue(saved.exercise.isCustom)
        assertEquals("Ring Row", saved.exercise.name)
        assertEquals("Bodyweight", saved.exercise.equipmentType)
        assertEquals(2, library.rows.size)

        assertTrue(m.create("ring row", "Back", emptySet(), true) is CustomExerciseResult.Invalid) // same name, other case
        assertTrue(m.create("Ab Wheel", "Neck", emptySet(), false) is CustomExerciseResult.Invalid) // unknown muscle group
    }

    @Test fun delete_blockedWithHistory() = runBlocking {
        val ring = MasterExercise(100, "Ring Row", "Back", "Bodyweight", true, emptySet(), isCustom = true)
        val library = InMemoryLibrary(listOf(bench, ring)).also {
            it.setsByExercise[100] = 6
            it.workoutsByExercise[100] = 2
        }
        val result = manager(library).delete(ring)
        assertTrue(result is CustomExerciseResult.Blocked)
        assertEquals("Used in 2 workouts, can't be deleted", (result as CustomExerciseResult.Blocked).reason)
        assertTrue(library.rows.any { it.id == 100L }) // nothing was removed
    }

    @Test fun delete_blockedWhenInARoutine() = runBlocking {
        val ring = MasterExercise(100, "Ring Row", "Back", "Bodyweight", true, emptySet(), isCustom = true)
        val library = InMemoryLibrary(listOf(bench, ring))
        val result = manager(library, listOf(routineWith("Barbell Bench Press", "ring row"))).delete(ring)
        assertTrue(result is CustomExerciseResult.Blocked)
        assertTrue((result as CustomExerciseResult.Blocked).reason.contains("Mine"))
        assertTrue(library.rows.any { it.id == 100L })
    }

    @Test fun delete_allowedWhenUnused_andNeverForLibraryExercises() = runBlocking {
        val ring = MasterExercise(100, "Ring Row", "Back", "Bodyweight", true, emptySet(), isCustom = true)
        val library = InMemoryLibrary(listOf(bench, ring))
        val m = manager(library, listOf(routineWith("Barbell Bench Press")))

        assertTrue(m.delete(bench) is CustomExerciseResult.Invalid) // a library exercise is never deleted
        assertTrue(library.rows.any { it.id == 1L })

        assertEquals(CustomExerciseResult.Deleted, m.delete(ring))
        assertNull(library.rows.firstOrNull { it.id == 100L })
    }

    @Test fun edit_changesGroupEquipmentAndKind_butNeverTheName() = runBlocking {
        val ring = MasterExercise(100, "Ring Row", "Back", "Bodyweight", true, emptySet(), isCustom = true)
        val library = InMemoryLibrary(listOf(ring))
        val result = manager(library).update(ring, "Arms", setOf(Equipment.DUMBBELLS), isCompound = false) as CustomExerciseResult.Saved
        assertEquals("Ring Row", result.exercise.name) // routines reference exercises by name
        assertEquals("Arms", library.rows.single().primaryMuscleGroup)
        assertEquals("Dumbbell", library.rows.single().equipmentType)
        assertFalse(library.rows.single().isCompound)
    }

    // ---- mapper ----

    @Test fun isCustomColumn_roundTripsBothWays() {
        val entity = MasterExerciseEntity(id = 5, name = "Ring Row", primaryMuscleGroup = "Back", equipmentType = "Bodyweight", isCompound = true, isCustom = true)
        assertTrue(entity.toDomain().isCustom)
        assertTrue(entity.toDomain().toEntity().isCustom)
        assertFalse(entity.copy(isCustom = false).toDomain().isCustom)
        assertFalse(MasterExercise(1, "x", "Chest", "Barbell", true, emptySet()).toEntity().isCustom) // default = library exercise
    }

    @Test fun usageReportsRoutinesCaseInsensitively() = runBlocking {
        val ring = MasterExercise(100, "Ring Row", "Back", "Bodyweight", true, emptySet(), isCustom = true)
        val usage = manager(InMemoryLibrary(listOf(ring)), listOf(routineWith("RING ROW"))).usage(ring)
        assertEquals(listOf("Mine"), usage.routineNames)
        assertFalse(usage.isUnused)
        assertEquals(1, FakeRoutines(listOf(routineWith("x"))).observeRoutines().first().size)
    }
}
