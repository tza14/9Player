package moe.tekuza.m9player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EbookCueMatchingTest {
    @Test
    fun findEbookCueIndexAtTime_treatsCueEndAsExclusive() {
        val cues = listOf(
            EbookSrtCue(startMs = 0L, endMs = 1000L, text = "a"),
            EbookSrtCue(startMs = 1000L, endMs = 2000L, text = "b")
        )

        assertEquals(0, findEbookCueIndexAtTime(cues, 999L))
        assertEquals(1, findEbookCueIndexAtTime(cues, 1000L))
    }

    @Test
    fun matchEbookCuesData_skipsShortStageCue() {
        val document = EbookDocument(
            title = "book",
            format = "TXT",
            chapters = listOf(
                EbookChapter(
                    title = "chapter",
                    text = "これは本文です。次に本当に読む長い文章があります。"
                )
            )
        )
        val cues = listOf(
            EbookSrtCue(startMs = 0L, endMs = 1000L, text = "＊あ"),
            EbookSrtCue(startMs = 1000L, endMs = 2000L, text = "本当に読む長い文章")
        )

        val data = matchEbookCuesData(document, cues)

        assertEquals(1, data.matches.size)
        assertEquals(1, data.matches.single().cueIndex)
        assertEquals(1, data.unmatched)
        assertTrue(shouldSkipEbookCueForMatching(cues.first()))
    }

    @Test
    fun matchEbookCuesData_selectsCoherentStartPastTocFalseOccurrence() {
        val document = EbookDocument(
            title = "book",
            format = "EPUB",
            chapters = listOf(
                EbookChapter(
                    title = "目次",
                    text = "目次 第一章 静かな朝の始まり " + "第二章以降の目次項目が長く続きます。".repeat(12)
                ),
                EbookChapter(
                    title = "第一章",
                    text = "静かな朝の始まり。窓の外では鳥が鳴いていた。青年はゆっくりと椅子から立ち上がった。扉の向こうに光が差していた。"
                )
            )
        )
        val cues = listOf(
            EbookSrtCue(0L, 1000L, "静かな朝の始まり"),
            EbookSrtCue(1000L, 2000L, "窓の外では鳥が鳴いていた"),
            EbookSrtCue(2000L, 3000L, "青年はゆっくりと椅子から立ち上がった"),
            EbookSrtCue(3000L, 4000L, "扉の向こうに光が差していた")
        )

        val data = matchEbookCuesData(document, cues)

        assertEquals(4, data.matches.size)
        assertEquals(0, data.unmatched)
        assertTrue("All cues should align in chapter 1 instead of TOC chapter 0", data.matches.all { it.chapterIndex == 1 })
    }

    @Test
    fun matchEbookCuesData_recoversAutomaticallyAfterLargeSkippedGap() {
        val skippedGap = "これは朗読で省略された長い注釈です。".repeat(30) // > 500 chars, beyond 128 local window
        val document = EbookDocument(
            title = "book",
            format = "EPUB",
            chapters = listOf(
                EbookChapter(
                    title = "第一章",
                    text = "最初の文がここにあります。二番目の文も続きます。$skippedGap" +
                        "省略の後に現れる最初の文です。続けて二番目の文が流れます。さらに三番目の文で確実に復帰します。四番目の文もそのまま一致します。"
                )
            )
        )
        val cues = listOf(
            EbookSrtCue(0L, 1000L, "最初の文がここにあります"),
            EbookSrtCue(1000L, 2000L, "二番目の文も続きます"),
            EbookSrtCue(2000L, 3000L, "省略の後に現れる最初の文です"),
            EbookSrtCue(3000L, 4000L, "続けて二番目の文が流れます"),
            EbookSrtCue(4000L, 5000L, "さらに三番目の文で確実に復帰します"),
            EbookSrtCue(5000L, 6000L, "四番目の文もそのまま一致します")
        )

        val data = matchEbookCuesData(document, cues)

        assertEquals(6, data.matches.size)
        assertEquals(0, data.unmatched)
        assertEquals(listOf(0, 1, 2, 3, 4, 5), data.matches.map { it.cueIndex })
    }
}
