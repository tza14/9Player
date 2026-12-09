package moe.tekuza.m9player.legado.reader.provider

import moe.tekuza.m9player.EbookChapter
import moe.tekuza.m9player.EbookDocument
import moe.tekuza.m9player.EbookRubySpan
import moe.tekuza.m9player.legado.reader.entities.RubyLayoutEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BookRubyReserveTest {
    private val mixedRubyBook = EbookDocument(
        title = "嫌われる勇気",
        format = "epub",
        chapters = listOf(
            EbookChapter(
                title = "前章",
                text = "哲人 違います。",
                rubySpans = listOf(EbookRubySpan(start = 0, end = 2, text = "てつじん")),
            ),
            EbookChapter(
                title = "自分には価値があると思えるために",
                text = "青年 では、具体的にどうアプローチすればいいのですか？",
                rubySpans = emptyList(),
            ),
        ),
    )

    private val plainBook = EbookDocument(
        title = "Plain",
        format = "epub",
        chapters = listOf(
            EbookChapter(title = "Chapter 1", text = "No ruby here."),
            EbookChapter(title = "Chapter 2", text = "Still no ruby."),
        ),
    )

    @Test
    fun bookWithAnyRubyReservesIdenticalSpaceForChaptersWithoutRuby() {
        val reserveBookRuby = shouldReserveBookRubySpace(mixedRubyBook, showRubyText = true)
        assertTrue(reserveBookRuby)

        val chapterWithRuby = RubyLayoutEngine.resolveRubyReservePx(
            baseTextSize = 50f,
            reserveBookRuby = reserveBookRuby,
            hasChapterRuby = true,
        )
        val chapterWithoutRuby = RubyLayoutEngine.resolveRubyReservePx(
            baseTextSize = 50f,
            reserveBookRuby = reserveBookRuby,
            hasChapterRuby = false,
        )
        assertEquals(50f * RubyLayoutEngine.RESERVE_RATIO, chapterWithRuby, 0.001f)
        assertEquals(chapterWithRuby, chapterWithoutRuby, 0.001f)
    }

    @Test
    fun hidingRubyDisablesBookWideRubyReserve() {
        val reserveBookRuby = shouldReserveBookRubySpace(mixedRubyBook, showRubyText = false)
        assertFalse(reserveBookRuby)
        assertEquals(
            0f,
            RubyLayoutEngine.resolveRubyReservePx(
                baseTextSize = 50f,
                reserveBookRuby = reserveBookRuby,
                hasChapterRuby = false,
            ),
            0.001f,
        )
    }

    @Test
    fun bookWithoutAnyRubyDoesNotReserveRubySpace() {
        val reserveBookRuby = shouldReserveBookRubySpace(plainBook, showRubyText = true)
        assertFalse(reserveBookRuby)
        assertEquals(
            0f,
            RubyLayoutEngine.resolveRubyReservePx(
                baseTextSize = 50f,
                reserveBookRuby = reserveBookRuby,
                hasChapterRuby = false,
            ),
            0.001f,
        )
    }
}
