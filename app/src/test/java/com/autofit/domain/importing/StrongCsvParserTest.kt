package com.autofit.domain.importing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class StrongCsvParserTest {

    private val header = "Date,Workout Name,Duration,Exercise Name,Set Order,Weight,Reps,Distance,Seconds,RPE\n"

    private fun parse(vararg lines: String, bom: Boolean = false): StrongParseResult.Success =
        parseStrongCsv((if (bom) "\uFEFF" else "") + header + lines.joinToString("\n") + "\n") as StrongParseResult.Success

    @Test fun aBomAtTheStart_isIgnored() {
        val r = parse("2026-01-05 18:30:00,Push,1h,Squat (Barbell),1,100.0,5.0,0,0.0,", bom = true)
        assertEquals(1, r.rows.size)
    }

    @Test fun quotedNames_keepCommasApostrophesEmojiAndTheirSpaces() {
        val r = parse("2026-01-05 18:30:00,\"Push, Heavy\",1h,\"Farmer's Walk, Heavy \uD83D\uDCAA \",1,30.0,20.0,0,0.0,")
        assertEquals("Push, Heavy", r.rows.single().workoutName)
        assertEquals("Farmer's Walk, Heavy \uD83D\uDCAA ", r.rows.single().exerciseName) // raw: trimming happens in the plan
    }

    @Test fun anEscapedQuote_andANewlineInsideQuotes() {
        val r = parseStrongCsv(header + "2026-01-05 18:30:00,\"Say \"\"hi\"\"\nthere\",1h,Squat,1,50.0,5.0,0,0.0,\n") as StrongParseResult.Success
        assertEquals("Say \"hi\"\nthere", r.rows.single().workoutName)
    }

    @Test fun crlfLineEndings_andNoFinalNewline() {
        val r = parseStrongCsv(header.replace("\n", "\r\n") + "2026-01-05 18:30:00,Push,1h,Squat,1,50.0,5.0,0,0.0,") as StrongParseResult.Success
        assertEquals(1, r.rows.size)
    }

    @Test fun durations() {
        assertEquals(7080, parseStrongDuration("1h 58m"))
        assertEquals(3600, parseStrongDuration("1h"))
        assertEquals(2460, parseStrongDuration("41m"))
        assertEquals(48, parseStrongDuration("48s"))
        assertEquals(3720, parseStrongDuration("1h 2m"))
        assertEquals(3661, parseStrongDuration("1h 1m 1s"))
        assertNull(parseStrongDuration(""))
        assertNull(parseStrongDuration("about an hour"))
        assertNull(parseStrongDuration("12"))
    }

    @Test fun decimalReps_andEmptyRpe() {
        val r = parse("2026-01-05 18:30:00,Push,1h,Squat,1,100.0,8.0,0,0.0,").rows.single()
        assertEquals(8.0, r.reps, 0.0)
        assertNull(r.rpe)
        assertEquals(9.0, parse("2026-01-05 18:30:00,Push,1h,Squat,1,100.0,8.0,0,0.0,9").rows.single().rpe!!, 0.0)
    }

    @Test fun setOrder_kinds() {
        val r = parse(
            "2026-01-05 18:30:00,P,1h,X,1,1,1,0,0,", "2026-01-05 18:30:00,P,1h,X,W,1,1,0,0,",
            "2026-01-05 18:30:00,P,1h,X,D,1,1,0,0,", "2026-01-05 18:30:00,P,1h,X,F,1,1,0,0,", "2026-01-05 18:30:00,P,1h,X,Z,1,1,0,0,"
        ).rows
        assertEquals(listOf(SetKind.NORMAL, SetKind.WARMUP, SetKind.DROP, SetKind.FAILURE, SetKind.OTHER), r.map { it.kind })
        assertEquals(1, r.first().setOrder)
    }

    @Test fun theDate_isLocalDateTime() {
        assertEquals(LocalDateTime.of(2026, 1, 5, 18, 30, 0), parse("2026-01-05 18:30:00,P,1h,X,1,1,1,0,0,").rows.single().start)
    }

    @Test fun invalidRows_areCounted_andNeverStopTheOthers() {
        val r = parse(
            "2026-01-05 18:30:00,P,1h,Squat,1,100.0,5.0,0,0.0,",
            "2026-01-05 18:30:00,P,1h,Squat,2,heavy,5.0,0,0.0,",   // unreadable weight
            "yesterday,P,1h,Squat,3,100.0,5.0,0,0.0,",              // unreadable date
            "2026-01-05 18:30:00,P,1h,,4,100.0,5.0,0,0.0,",         // no exercise name
            "2026-01-05 18:30:00,P,1h,Squat,5,100.0,5.0,0,0.0,x"    // unreadable RPE
        )
        assertEquals(1, r.rows.size)
        assertEquals(4, r.invalidRows)
    }

    @Test fun aBlankTrailingLine_isNotARow() {
        val r = parseStrongCsv(header + "2026-01-05 18:30:00,P,1h,Squat,1,1,1,0,0,\n\n\n") as StrongParseResult.Success
        assertEquals(1, r.rows.size)
        assertEquals(0, r.invalidRows)
    }

    @Test fun aFileWithoutTheStrongHeader_isRejected() {
        assertTrue(parseStrongCsv(strongResource("not_strong.csv")) is StrongParseResult.NotStrong)
        assertTrue(parseStrongCsv("") is StrongParseResult.NotStrong)
    }

    @Test fun columnOrderDoesNotMatter() {
        val text = "Exercise Name,Reps,Weight,Set Order,Workout Name,Date\nSquat,5.0,100.0,1,Legs,2026-01-05 18:30:00\n"
        val r = (parseStrongCsv(text) as StrongParseResult.Success).rows.single()
        assertEquals("Squat", r.exerciseName)
        assertEquals(100.0, r.weight, 0.0)
        assertNull(r.durationSec) // no Duration column
    }

    @Test fun theSampleFile_parses() {
        val r = parsedSample()
        assertEquals(16, r.rows.size)
        assertEquals(2, r.invalidRows)
    }
}
