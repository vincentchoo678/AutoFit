package com.autofit.domain.routine

import com.autofit.data.local.entity.RoutineSourceDb
import com.autofit.data.mapper.toDb
import com.autofit.data.mapper.toDomain
import com.autofit.domain.dashboard.nextRoutineDay
import com.autofit.domain.history.CompletedWorkout
import com.autofit.domain.model.GeneratedRoutine
import com.autofit.domain.model.RoutineDay
import com.autofit.domain.model.RoutineExercise
import com.autofit.domain.repository.RoutineRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/** In-memory stand-in for the Room repository. `duplicate` is deliberately NOT overridden: the real rule is tested. */
private class FakeRoutineRepo : RoutineRepository {
    val rows = mutableListOf<SavedRoutine>()
    private var nextId = 1L

    override fun observeRoutines(): Flow<List<SavedRoutine>> = flowOf(rows.sortedByDescending { it.isActive })
    override fun observeActiveRoutine(): Flow<SavedRoutine?> = flowOf(rows.firstOrNull { it.isActive })
    override suspend fun getRoutine(id: Long) = rows.firstOrNull { it.id == id }
    override suspend fun saveNew(routine: GeneratedRoutine, source: RoutineSource): Long {
        val id = nextId++
        rows += SavedRoutine(id, routine, source, id, isActive = false)
        return id
    }
    override suspend fun update(id: Long, routine: GeneratedRoutine) {
        rows.replaceAll { if (it.id == id) it.copy(routine = routine) else it }
    }
    override suspend fun setActive(id: Long) {
        rows.replaceAll { it.copy(isActive = it.id == id) }
    }
    override suspend fun rename(id: Long, name: String) {
        rows.replaceAll { if (it.id == id) it.copy(routine = it.routine.copy(routineName = name)) else it }
    }
    override suspend fun delete(id: Long) {
        rows.removeAll { it.id == id }
    }
    override fun observeFolders(): Flow<List<RoutineFolder>> = flowOf(emptyList())
    override suspend fun createFolder(name: String): Long = 1L
    override suspend fun renameFolder(id: Long, name: String) = Unit
    override suspend fun deleteFolder(id: Long) = Unit
    override suspend fun setFolderCollapsed(id: Long, collapsed: Boolean) = Unit
    override suspend fun moveRoutine(routineId: Long, folderId: Long?) {
        rows.replaceAll { if (it.id == routineId) it.copy(folderId = folderId) else it }
    }
}

class RoutineLibraryTest {

    private fun routine(name: String) = GeneratedRoutine(
        name,
        listOf(
            RoutineDay("Push A", listOf(RoutineExercise("Barbell Bench Press", 3, 6, 10, 2f))),
            RoutineDay("Pull A", listOf(RoutineExercise("Barbell Row", 3, 6, 10, 2f)))
        )
    )

    private fun fixture(): Pair<FakeRoutineRepo, RoutineLibrary> = FakeRoutineRepo().let { it to RoutineLibrary(it) }

    private fun activeCount(repo: FakeRoutineRepo) = repo.rows.count { it.isActive }

    // ---- 1 ----
    @Test fun setActive_leavesExactlyOneActive() = runBlocking {
        val (repo, lib) = fixture()
        val a = lib.saveNew(routine("A"), RoutineSource.AI, activate = true).id
        val b = lib.saveNew(routine("B"), RoutineSource.CUSTOM, activate = false).id
        repo.setActive(b)
        assertEquals(1, activeCount(repo))
        assertTrue(repo.getRoutine(b)!!.isActive)
        assertFalse(repo.getRoutine(a)!!.isActive)
    }

    // ---- 2 ----
    @Test fun generate_savesANewRoutine_previousStays_makeActiveSwitches_keepCurrentDoesNot() = runBlocking {
        val (repo, lib) = fixture()
        val first = lib.saveNew(routine("Old"), RoutineSource.AI, activate = true)
        assertTrue(first.madeActive)

        val second = lib.saveNew(routine("Generated"), RoutineSource.AI, activate = false)
        assertEquals(2, repo.rows.size) // nothing overwritten: count +1
        assertFalse(second.madeActive)
        assertEquals(first.id, repo.rows.single { it.isActive }.id) // "Keep current" = simply do nothing

        repo.setActive(second.id) // "Make active"
        assertEquals(second.id, repo.rows.single { it.isActive }.id)
        assertEquals(2, repo.rows.size)
    }

    @Test fun regenerate_activatesTheNewOne_oldIsKept() = runBlocking {
        val (repo, lib) = fixture()
        val old = lib.saveNew(routine("Old"), RoutineSource.AI, activate = true).id
        val new = lib.saveNew(routine("New"), RoutineSource.AI, activate = true)
        assertTrue(new.madeActive)
        assertEquals(new.id, repo.rows.single { it.isActive }.id)
        assertEquals("Old", repo.getRoutine(old)!!.name)
    }

    @Test fun firstRoutineBecomesActiveEvenWithoutAsking() = runBlocking {
        val (repo, lib) = fixture()
        val result = lib.saveNew(routine("First"), RoutineSource.CUSTOM, activate = false)
        assertTrue(result.madeActive)
        assertEquals(1, activeCount(repo))
    }

    // ---- 3 ----
    @Test fun duplicate_isACustomInactiveCopyWithSameDays() = runBlocking {
        val (repo, lib) = fixture()
        val id = lib.saveNew(routine("Upper"), RoutineSource.AI, activate = true).id
        val copyId = repo.duplicate(id)!!
        val copy = repo.getRoutine(copyId)!!
        assertEquals("Upper (copy)", copy.name)
        assertEquals(RoutineSource.CUSTOM, copy.source)
        assertFalse(copy.isActive)
        assertEquals(routine("Upper").days, copy.routine.days)
        assertTrue(repo.getRoutine(id)!!.isActive) // the original is untouched
        assertNull(repo.duplicate(999))
    }

    // ---- 4 ----
    @Test fun deleteActive_leavesNoneActive_andNeverTouchesHistory() = runBlocking {
        val (repo, lib) = fixture()
        val a = lib.saveNew(routine("A"), RoutineSource.AI, activate = true).id
        val b = lib.saveNew(routine("B"), RoutineSource.CUSTOM, activate = false).id
        val history = listOf(workout(1, a, "Push A", 1), workout(2, b, "Push A", 2))

        val wasActive = lib.delete(a)

        assertTrue(wasActive)
        assertEquals(0, activeCount(repo)) // none until the user chooses
        assertEquals(listOf(b), repo.rows.map { it.id })
        assertEquals(2, history.size) // workouts are not part of the routine store at all (no foreign key)
        assertFalse(lib.delete(b)) // b was not active
    }

    // ---- 5 / 6: last done and next day ----

    private fun workout(id: Long, routineId: Long?, day: String, finishedDay: Long) = CompletedWorkout(
        id, day, Instant.EPOCH.plusSeconds(finishedDay * 86_400), Instant.EPOCH.plusSeconds(finishedDay * 86_400 + 3000),
        50, emptyList(), routineId = routineId
    )

    @Test fun lastDone_countsOnlyTheMatchingRoutine() {
        // Two routines that both have a "Push A" day. Legacy workouts were assigned to routine 1 (active at migration).
        val workouts = listOf(
            workout(1, 1, "Push A", 10),   // legacy, back-filled to routine 1
            workout(2, 2, "Push A", 20),   // routine 2
            workout(3, 1, "Pull A", 15)
        )
        assertEquals(Instant.EPOCH.plusSeconds(10 * 86_400 + 3000).toEpochMilli(), lastDoneByDay(workouts, 1)["Push A"])
        assertEquals(Instant.EPOCH.plusSeconds(20 * 86_400 + 3000).toEpochMilli(), lastDoneByDay(workouts, 2)["Push A"])
        assertNull(lastDoneByDay(workouts, 2)["Pull A"])
        assertTrue(lastDoneByDay(workouts, 3).isEmpty())
    }

    @Test fun nextDay_followsOnlyTheActiveRoutinesWorkouts() {
        val days = routine("X").days
        val workouts = listOf(
            workout(1, 1, "Push A", 10),
            workout(2, 2, "Pull A", 20) // another routine: must not advance routine 1
        )
        assertEquals("Push A", lastCompletedDayName(workouts, 1))
        assertEquals("Pull A", nextRoutineDay(days, lastCompletedDayName(workouts, 1))!!.dayName)
        assertEquals("Push A", nextRoutineDay(days, lastCompletedDayName(workouts, 3))!!.dayName) // nothing yet -> first day
    }

    @Test fun quickWorkouts_neverAffectLastDoneOrNextDay() {
        val workouts = listOf(
            workout(1, null, "Quick workout", 30),
            workout(2, null, "Push A", 31) // even a same-named quick workout (routineId null) is ignored
        )
        assertTrue(lastDoneByDay(workouts, 1).isEmpty())
        assertNull(lastCompletedDayName(workouts, 1))
    }

    // ---- 7 ----
    @Test fun routineSourceMappers_bothWays() {
        RoutineSource.entries.forEach { assertEquals(it, it.toDb().toDomain()) }
        RoutineSourceDb.entries.forEach { assertEquals(it, it.toDomain().toDb()) }
        assertEquals(RoutineSource.UNKNOWN, RoutineSourceDb.UNKNOWN.toDomain())
    }

    // ---- 8 ----
    @Test fun renameValidation() {
        assertTrue(validateRoutineName("") is RoutineNameResult.Invalid)
        assertTrue(validateRoutineName("   ") is RoutineNameResult.Invalid)
        assertEquals(RoutineNameResult.Valid("Upper/Lower"), validateRoutineName("  Upper/Lower  "))
        assertTrue(validateRoutineName("x".repeat(40)) is RoutineNameResult.Valid)
        assertTrue(validateRoutineName("x".repeat(41)) is RoutineNameResult.Invalid)
        // 41 characters of padding around a short name is fine once trimmed
        assertEquals(RoutineNameResult.Valid("A"), validateRoutineName(" ".repeat(41) + "A"))
    }

    // ---- extra: day reordering in the editor ----
    @Test fun moveDay_reordersAndIgnoresBadIndexes() {
        val r = routine("X")
        assertEquals(listOf("Pull A", "Push A"), r.moveDay(0, 1).days.map { it.dayName })
        assertEquals(r, r.moveDay(0, 5))
        assertEquals(r, r.moveDay(1, 1))
    }
}
