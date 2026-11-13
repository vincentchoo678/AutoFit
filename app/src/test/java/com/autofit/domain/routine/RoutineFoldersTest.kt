package com.autofit.domain.routine

import com.autofit.domain.history.CompletedWorkout
import com.autofit.domain.model.GeneratedRoutine
import com.autofit.domain.model.RoutineDay
import com.autofit.domain.model.RoutineExercise
import com.autofit.testing.StatefulRoutines
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

class RoutineFoldersTest {

    // ---- validateFolderName ----

    @Test fun name_empty_andSpacesOnly_areRejected() {
        assertEquals(FolderNameCheck.Empty, validateFolderName("", emptyList()))
        assertEquals(FolderNameCheck.Empty, validateFolderName("   ", emptyList()))
    }

    @Test fun name_isTrimmed() = assertEquals(FolderNameCheck.Valid("Upper Lower"), validateFolderName("  Upper Lower ", emptyList()))

    @Test fun name_40Chars_isFine_41_isTooLong() {
        assertEquals(FolderNameCheck.Valid("a".repeat(40)), validateFolderName("a".repeat(40), emptyList()))
        assertEquals(FolderNameCheck.TooLong, validateFolderName("a".repeat(41), emptyList()))
    }

    @Test fun name_duplicateInAnotherCase_isRejected() {
        assertEquals(FolderNameCheck.Duplicate, validateFolderName("upper lower", listOf("Upper Lower")))
        assertEquals(FolderNameCheck.Duplicate, validateFolderName(" UPPER LOWER ", listOf("Upper Lower")))
    }

    @Test fun name_messages_existOnlyForInvalidResults() {
        assertNull(FolderNameCheck.Valid("x").message())
        assertTrue(FolderNameCheck.Empty.message()!!.isNotBlank())
        assertTrue(FolderNameCheck.TooLong.message()!!.contains("40"))
        assertTrue(FolderNameCheck.Duplicate.message()!!.isNotBlank())
    }

    // ---- relativeDateText ----

    private val utc = ZoneId.of("UTC")
    private val now = ZonedDateTime.of(2026, 11, 13, 15, 0, 0, 0, utc).toInstant().toEpochMilli()
    private fun daysAgo(n: Long, hour: Int = 9) =
        ZonedDateTime.of(2026, 11, 13, hour, 0, 0, 0, utc).minusDays(n).toInstant().toEpochMilli()

    private fun text(last: Long?) = relativeDateText(last, now, utc, Locale.ENGLISH)

    @Test fun relative_neverDone() = assertEquals("Not done yet", text(null))
    @Test fun relative_today_evenLaterInTheDayThanNow() {
        assertEquals("Today", text(daysAgo(0, hour = 1)))
        assertEquals("Today", text(daysAgo(0, hour = 23)))
    }
    @Test fun relative_yesterday() = assertEquals("Yesterday", text(daysAgo(1)))
    @Test fun relative_nDaysAgo_upTo13() {
        assertEquals("2 days ago", text(daysAgo(2)))
        assertEquals("13 days ago", text(daysAgo(13)))
    }
    @Test fun relative_14DaysOrMore_isTheDate() {
        assertEquals("30 Oct", text(daysAgo(14))) // 13 Nov - 14 days
        assertEquals("1 Jan", text(ZonedDateTime.of(2026, 1, 1, 9, 0, 0, 0, utc).toInstant().toEpochMilli()))
    }
    @Test fun relative_aFutureTime_isToday() = assertEquals("Today", text(now + 3 * 24 * 3600 * 1000L))

    // ---- dropAction (drag a card onto a target) ----

    @Test fun drop_onAnotherFolder_moves() = assertEquals(DropAction.Move(2L), dropAction(routineFolderId = 1L, targetFolderId = 2L))
    @Test fun drop_fromAFolderOntoMyRoutines_unfiles() = assertEquals(DropAction.Move(null), dropAction(1L, null))
    @Test fun drop_fromMyRoutinesOntoAFolder_files() = assertEquals(DropAction.Move(3L), dropAction(null, 3L))
    @Test fun drop_onItsOwnFolder_isANoOp() = assertEquals(DropAction.NoOp, dropAction(5L, 5L))
    @Test fun drop_noFolderOntoNoFolder_isANoOp() = assertEquals(DropAction.NoOp, dropAction(null, null))

    // ---- lastDoneByRoutine ----

    private fun workout(id: Long, routineId: Long?, finishedMillis: Long, imported: Boolean = false) = CompletedWorkout(
        id = id, dayName = "Day", startedAt = Instant.ofEpochMilli(finishedMillis - 1000), finishedAt = Instant.ofEpochMilli(finishedMillis),
        durationMinutes = 1, exercises = emptyList(), routineId = routineId, isImported = imported
    )

    @Test fun lastDone_isTheNewestPerRoutine_andIgnoresWorkoutsWithoutARoutine() {
        val map = lastDoneByRoutine(
            listOf(workout(1, 5, 1000), workout(2, 5, 3000), workout(3, 6, 2000), workout(4, null, 9000), workout(5, null, 9500, imported = true))
        )
        assertEquals(mapOf(5L to 3000L, 6L to 2000L), map)
    }

    // ---- repository rules (fake with real bookkeeping) ----

    private fun routine(name: String) = GeneratedRoutine(name, listOf(RoutineDay("Day 1", listOf(RoutineExercise("Squat", 3, 6, 10, 2f)))))

    @Test fun moveRoutine_files_andUnfiles() = runBlocking {
        val repo = StatefulRoutines()
        val id = repo.seed(routine("A"), active = false)
        val folder = repo.createFolder("Upper Lower")
        repo.moveRoutine(id, folder)
        assertEquals(folder, repo.getRoutine(id)?.folderId)
        repo.moveRoutine(id, null)
        assertNull(repo.getRoutine(id)?.folderId)
    }

    @Test fun deleteFolder_unfilesItsRoutines_andNeverDeletesThem() = runBlocking {
        val repo = StatefulRoutines()
        val a = repo.seed(routine("A"), active = true)
        val b = repo.seed(routine("B"), active = false)
        val c = repo.seed(routine("C"), active = false)
        val folder = repo.createFolder("F")
        val other = repo.createFolder("G")
        repo.moveRoutine(a, folder); repo.moveRoutine(b, folder); repo.moveRoutine(c, other)

        repo.deleteFolder(folder)

        val routines = repo.observeRoutines().first()
        assertEquals(3, routines.size) // nothing deleted
        assertNull(routines.first { it.id == a }.folderId)
        assertNull(routines.first { it.id == b }.folderId)
        assertEquals(other, routines.first { it.id == c }.folderId) // another folder's routine is untouched
        assertTrue(routines.first { it.id == a }.isActive) // and the active flag is unchanged
        assertEquals(listOf("G"), repo.observeFolders().first().map { it.name })
    }

    @Test fun duplicate_keepsTheOriginalsFolder() = runBlocking {
        val repo = StatefulRoutines()
        val original = repo.seed(routine("A"), active = false)
        val folder = repo.createFolder("F")
        repo.moveRoutine(original, folder)
        val copy = repo.duplicate(original)!!
        assertEquals(folder, repo.getRoutine(copy)?.folderId)
        assertEquals("A (copy)", repo.getRoutine(copy)?.name)
    }

    @Test fun duplicate_ofAnUnfiledRoutine_staysUnfiled() = runBlocking {
        val repo = StatefulRoutines()
        val original = repo.seed(routine("A"), active = false)
        assertNull(repo.getRoutine(repo.duplicate(original)!!)?.folderId)
    }

    @Test fun aNewRoutine_startsInNoFolder() = runBlocking {
        val repo = StatefulRoutines()
        val id = repo.saveNew(routine("New"), RoutineSource.CUSTOM)
        assertNull(repo.getRoutine(id)?.folderId)
    }

    @Test fun folders_getIncreasingPositions_andCollapseIsStored() = runBlocking {
        val repo = StatefulRoutines()
        val a = repo.createFolder("A")
        val b = repo.createFolder("B")
        repo.setFolderCollapsed(a, true)
        val folders = repo.observeFolders().first()
        assertEquals(listOf(0, 1), folders.map { it.position })
        assertEquals(listOf(true, false), folders.map { it.collapsed })
        assertEquals(b, folders.last().id)
    }
}
