package moe.tekuza.m9player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MainHoshiLookupContentTest {
    @Test
    fun buildsMatchedRangeFromSentenceOffset() {
        val range = matchedRangeFromSentenceOffset(
            sentence = "短い人生でしたが",
            sentenceOffset = 0,
            matchedText = "短い"
        )

        assertEquals(0 until 2, range)
    }

    @Test
    fun returnsNullForInvalidMatchedRangeInputs() {
        assertNull(
            matchedRangeFromSentenceOffset(
                sentence = "短い人生でしたが",
                sentenceOffset = null,
                matchedText = "短い"
            )
        )
        assertNull(
            matchedRangeFromSentenceOffset(
                sentence = "短い人生でしたが",
                sentenceOffset = 99,
                matchedText = "短い"
            )
        )
    }
}
