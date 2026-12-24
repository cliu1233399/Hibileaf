package io.github.cliu1233399.hibileaf

import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class StorageTest {
    @Test fun savedJournalPreservesLayoutAndSettings() {
        val date=LocalDate.of(2024,2,29)
        val cutout=Cutout(photo="faa177a3-f9eb-41ab-8de1-7569b23a6ad6.img",x=.32f,y=1.2f,
            size=.45f,degrees=27.5f,frame=1)
        val e=Entry(date, "那天，下了一点雨。\n窗边有光。🌧", "二月的最后一天",1,3,4,2,
            listOf(cutout,Cutout(stamp=6)))
        val data=Journal(date.minusYears(10),false,true).save(e)
            .save(e.copy(date=date.minusDays(1))).remove(date.minusDays(1),9999)
        val restored=decode(data.encode())
        assertTrue(restored.covers.isEmpty())
        assertArrayEquals(data.encode(),restored.encode())
        assertEquals(data.media(),restored.media())
        assertEquals(e.body,restored.entries.getValue(date).body)
        assertEquals(cutout.degrees,restored.trash.single().entry.items.first().degrees)
    }
    @Test fun coversRoundTripWithAllPhotoModes() {
        val a="b8ce5e65-ae78-47dc-bba9-99f22da122ce.img"
        val b="faa177a3-f9eb-41ab-8de1-7569b23a6ad6.img"
        val book=Journal(LocalDate.of(2024,1,1))
            .withCover(CoverPeriod(2024,1),Cover("一月",listOf(b,a)))
            .withCover(CoverPeriod(2024,2),Cover(photos=emptyList()))
            .withCover(CoverPeriod(2024),Cover("四季 🌿"))
        assertEquals(book,decode(book.encode()))
        assertTrue(runCatching {decode(String(book.encode()).replace(a,"bad.img").toByteArray())}.isFailure)
    }
    @Test fun rejectsBrokenIndex(){
        assertTrue(runCatching{ decode("{".toByteArray()) }.isFailure)
        assertTrue(runCatching{ decode("""{"version":2}""".toByteArray()) }.isFailure)
    }
}
