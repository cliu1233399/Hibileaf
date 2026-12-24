package io.github.cliu1233399.hibileaf

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import kotlin.math.roundToInt

class ArchiveMotionTest {
    @Test fun pinchWorksInBothDirectionsAndStopsAtTheEnds() {
        assertEquals(0f, pinchProgress(1.4f,0), 0f)
        assertEquals(0f, pinchProgress(.65f,2), 0f)
        for (level in 0..2) {
            assertEquals(0f, pinchProgress(.99f,level), 0f)
            assertEquals(0f, pinchProgress(1.01f,level), 0f)
        }
        for (level in 0..1) {
            assertTrue(pinchProgress(.9f,level) < COMMIT_PINCH)
            assertTrue(pinchProgress(.8f,level) >= COMMIT_PINCH)
            assertTrue(pinchProgress(1.25f,level+1) <= -COMMIT_PINCH)
            for (i in 50..100) {
                val scale = i/100f
                assertEquals(pinchProgress(scale,level), -pinchProgress(1/scale,level+1), .00001f)
            }
        }
    }

    @Test fun onlySwitchWhenTabsAreHiddenAndTheCentreStaysLegible() {
        for (i in 0..1000) {
            val f = LevelFrame(i/1000f)
            assertTrue(f.ink in .5f..1f)
            assertTrue(f.soft in 0f..1f && f.gather in 0f..1f && f.tabs in 0f..1f)
            if (i in 415..465) {
                assertEquals(0f, f.tabs, 0f)
                assertEquals(1f, f.gather, 0f)
                assertEquals(1f, f.soft, 0f)
            }
        }
        assertFalse(LevelFrame(COMMIT_PINCH).incoming)
        assertTrue(LevelFrame(.5f).incoming)
        for (p in listOf(0f,1f)) {
            val f = LevelFrame(p)
            assertEquals(1f, f.tabs, 0f)
            assertEquals(1f, f.ink, 0f)
            assertEquals(0f, f.soft, 0f)
            assertEquals(0f, f.gather, 0f)
        }
    }

    @Test fun returningPreservesVisibleNeighboursAtBothEnds() {
        for (days in listOf(1,4,5,6,10,11,45,169,366,10958,46000)) {
            val trip = ReturnTrip(days.toFloat())
            assertTrue(trip.duration in 365..1060)
            assertEquals(days, trip.index(trip.start.toInt()))
            for (i in 0..3) {
                assertEquals(i, trip.index(i))
                if (days>=i) assertEquals(days-i, trip.index(trip.start.toInt()-i))
            }
            assertTrue(trip.start in 1f..10f)
            assertEquals(0f, trip.position(0f), 0f)
        }
    }

    @Test fun thumbAndInterruptedPageTrackTheSameTrip() {
        for (origin in listOf(.8f, 5.1f, 10.8f, 48.35f, 127.5f, 20000f)) {
            val trip = ReturnTrip(origin)
            var previous = origin
            for (i in 1000 downTo 0) {
                val pos = trip.start * (i/1000f)
                val thumb = trip.position(pos)
                assertTrue(thumb in 0f..previous)
                val resumed = trip.interrupt(pos)
                assertEquals(trip.index(pos.roundToInt()),resumed.roundToInt())
                assertEquals(pos-pos.roundToInt(),resumed-resumed.roundToInt(),.002f)
                previous = thumb
            }
        }
    }

    @Test fun changingLevelsKeepsTheSelectedDayIncludingLeapDay() {
        val today = LocalDate.of(2026,12,15)
        val first = LocalDate.of(2023,9,23)
        for (selected in listOf(first,LocalDate.of(2024,2,29),today.minusDays(1),today)) {
            var date = selected
            for (level in listOf(0,1,2,1,0,2,0)) {
                val line = Timeline(first,today,level)
                date = line.date(line.index(date),date)
                assertEquals(selected,date)
            }
        }
    }
}
