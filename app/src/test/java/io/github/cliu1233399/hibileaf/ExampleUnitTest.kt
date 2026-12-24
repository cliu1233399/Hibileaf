package io.github.cliu1233399.hibileaf

import org.junit.Assert.*
import org.junit.Test
import java.io.*
import java.time.LocalDate
import java.time.YearMonth
import kotlin.random.Random

class JournalTest {
    private val samples = List(42) { "Sample $it" }
    @Test fun movingSeamsAlwaysMeet() {
        for (card in listOf(288f,390f,498f)) {
            val gap=card*.105f
            val motion=DrawerMotion(card,gap)
            var lastTop=-1f
            for (i in 0..1000) {
                val t=i/1000f
                val upper=t-1
                val seam=motion.top(t)
                assertEquals(motion.bottom(upper),seam,.001f)
                assertEquals(card+gap,motion.bottom(t)-motion.top(upper),.001f)
                assertEquals(1f,motion.opening(upper)+motion.opening(t),.00001f)
                assertTrue(seam>=lastTop)
                lastTop=seam
            }
        }
    }
    @Test fun restingAndHalfWayHeights() {
        val motion=DrawerMotion(412f,44f)
        fun height(d:Float)=motion.bottom(d)-motion.top(d)
        assertEquals(412f,height(0f),.001f)
        for(sign in listOf(-1f,1f)) {
            assertEquals(44f,height(sign),.001f)
            assertEquals(228f,height(sign*.5f),.001f)
            assertEquals(0f,motion.opening(sign),.001f)
        }
    }
    @Test fun contentFitsThroughoutTheDrag() {
        for(i in 30..650) {
            val page=PaperLayout(i.toFloat())
            assertTrue(page.titleMid+page.title*.273f<=page.rule1)
            assertTrue(page.titleMid-page.title*.273f>=page.rim)
            assertEquals(i.toFloat(),page.rule2+page.footer,.001f)
            if(page.sentenceAlpha>0f) assertTrue(page.sentence>=24)
            if(page.detailsAlpha>0f) {
                assertTrue(page.footer>=29)
                assertTrue(page.stampSize*1.016f<=page.footer)
            }
        }
    }
    @Test fun motionSlowsAtBothEndsWithoutJumping() {
        val m=DrawerMotion(400f,44f)
        for (edge in listOf(0f,1f)) {
            val step=.0005f
            val before=m.top(edge)-m.top(edge-step)
            val after=m.top(edge+step)-m.top(edge)
            assertEquals(before,after,.001f)
        }
    }
    val today:LocalDate=LocalDate.of(2026,12,14)
    val first:LocalDate=LocalDate.of(1995,7,18)
    @Test fun archiveOrderAndTrialIsolation() {
        val real=Entry(today.minusDays(2),body="自己的日记")
        val source=Journal(start=today).save(real)
        val preview=source.previewWeek(today,samples)
        assertEquals(7,preview.entries.size)
        assertEquals(real,preview.entries[real.date])
        assertEquals(mapOf(real.date to real),source.entries)
        val line=Timeline(preview.first(today),today,0)
        val index=line.index(today.minusDays(4))
        assertEquals(today.minusDays(5),line.date(index+1))
        assertEquals(today.minusDays(3),line.date(index-1))
        assertEquals(today,line.date(0))
    }
    @Test fun sampleMonthsAreSearchableAndSeparateFromRealEntries() {
        val demo=Journal().previewMonths(today,samples)
        assertEquals(LocalDate.of(2026,7,1),demo.first(today))
        assertEquals(5,Timeline(demo.first(today),today,1).last)
        assertEquals(39,demo.entries.size)
        assertTrue(demo.entries.values.any { it.sky==5 && it.mood==5 })
        val original=Journal(start=today.minusYears(1))
            .save(Entry(today.minusDays(4),"真实日记"))
            .save(Entry(LocalDate.of(2026,7,1),"删除过")).remove(LocalDate.of(2026,7,1),1)
        val overlay=original.previewMonths(today,samples)
        assertEquals(original.start,overlay.start)
        assertEquals("真实日记",overlay.entries[today.minusDays(4)]?.body)
        assertFalse(overlay.entries.containsKey(LocalDate.of(2026,7,1)))
        assertEquals(1,original.entries.size)
        assertEquals(1,original.trash.size)
    }
    @Test fun previewCrossesYearAndLeapDayWithoutFillingToday() {
        for (date in listOf(LocalDate.of(2024,3,1),LocalDate.of(2026,1,2),today)) {
            val book=Journal().previewMonths(date,samples)
            assertEquals(date.withDayOfMonth(1).minusMonths(5),book.first(date))
            assertTrue(book.entries.keys.all { it >= book.first(date) && it < date })
            assertTrue((1L..7L).all { book.entries.containsKey(date.minusDays(it)) })
            assertTrue((1L..5L).all { i ->
                book.entries.keys.any { YearMonth.from(it)==YearMonth.from(date.minusMonths(i)) }
            })
        }
    }
    @Test fun calendarRowsAreMondayFirstAndComplete() {
        for (i in 0L..119L) {
            val m=YearMonth.of(2020,1).plusMonths(i)
            val cells=m.calendarDays()
            assertEquals(0,cells.size % 7)
            assertEquals(m.atDay(1).dayOfWeek.value-1,cells.indexOf(m.atDay(1)))
            assertEquals((1..m.lengthOfMonth()).map(m::atDay),cells.filterNotNull())
        }
    }
    @Test fun calendarRangeIncludesOnlyAllowedMonthsAndDays() {
        val allowed=DateRange(LocalDate.of(2024,1,9),LocalDate.of(2024,3,12))
        val jan=YearMonth.of(2024,1)
        assertFalse(allowed.includes(jan.minusMonths(1)))
        assertFalse(allowed.includes(jan.plusMonths(3)))
        assertEquals(allowed.first,allowed.pick(jan,2))
        assertEquals(LocalDate.of(2024,2,29),allowed.pick(jan.plusMonths(1),31))
        assertEquals(allowed.last,allowed.pick(jan.plusMonths(2),31))
        assertEquals(today,DateRange(today,today).pick(YearMonth.from(today),1))
    }
    @Test fun noFuture() {
        for(level in 0..2){
            val line=Timeline(first,today,level)
            assertEquals(today,line.date(-1))
            assertEquals(0,line.index(today.plusYears(10)))
            assertTrue(line.date(line.last+10)>=first)
            for(i in 0..line.last) {
                assertEquals(i,line.index(line.date(i)))
            }
        }
    }
    @Test fun leapDayAndShortMonths(){
        val leap=LocalDate.of(2024,2,29)
        val year=Timeline(first,today,2)
        assertEquals(leap,year.date(year.index(leap),leap))
        assertEquals(LocalDate.of(2025,2,28),year.date(1,leap))
        val month=Timeline(first,today,1)
        assertEquals(leap,month.date(month.index(leap),leap.plusDays(31)))
    }
    @Test fun singleDay(){
        for(level in 0..2){
            val line=Timeline(today,today,level)
            assertEquals(0,line.last)
            assertEquals(today,line.date(4,first))
        }
    }
    @Test fun caption(){
        val page=Entry(today,"一场雨。后来放晴了。")
        assertEquals("一场雨。",page.preview)
        assertEquals("傍晚",page.copy(caption="傍晚").preview)
        assertEquals("第一行",page.copy(body="第一行\n第二行").preview)
    }
    @Test fun trashRetainsImagesForThirtyDays(){
        val e=Entry(today,items=listOf(Cutout(photo="cat")))
        val book=Journal().save(e).remove(today,0)
        assertTrue(book.entries.isEmpty())
        assertEquals(setOf("cat"),book.expire(30L*86400000-1).media())
        assertTrue(book.expire(30L*86400000).media().isEmpty())
    }
    @Test fun emptyDatesAndSummary(){
        assertTrue(Journal().save(Entry(first)).entries.isEmpty())
        val es=listOf(Entry(first,mood=1),Entry(first.plusDays(1),mood=1),Entry(first.plusDays(2),"晨光",mood=3))
        assertEquals(Summary(3,"晨光",1,3,emptyList()),summarize(es,1))
    }
    @Test fun backupRoundTrips(){
        val f=File.createTempFile("riji", ".zip")
        try {
            val input=Random(42).nextBytes(700000).apply { this[0]=80;this[1]=75 }
            for(pw in listOf("","我的密码")){
                f.writeBytes(input)
                val out=ByteArrayOutputStream()
                Vault.write(f,out,pw)
                val data=out.toByteArray()
                Vault.read(data.inputStream(),f,pw)
                assertArrayEquals(input,f.readBytes())
                if(pw!=""){
                    assertTrue(runCatching{Vault.read(data.inputStream(),f,"wrong")}.isFailure)
                    assertTrue(runCatching{Vault.read(data.dropLast(20).toByteArray().inputStream(),f,pw)}.isFailure)
                    data[56]=(data[56]+1).toByte()
                    assertTrue(runCatching{Vault.read(data.inputStream(),f,pw)}.isFailure)
                }
            }
        } finally { f.delete() }
    }
}
