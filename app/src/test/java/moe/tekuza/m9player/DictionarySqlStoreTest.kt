package moe.tekuza.m9player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class DictionarySqlStoreTest {
    @Test
    fun nativeImportCountsDetectDictionaryTypes() {
        fun result(term: Long = 0, frequency: Long = 0, pitch: Long = 0, kanji: Long = 0) =
            HoshiImportResult(
                success = true,
                title = "test",
                termCount = term,
                metaCount = frequency + pitch,
                frequencyCount = frequency,
                pitchCount = pitch,
                kanjiCount = kanji,
                mediaCount = 0,
                dictPath = "",
                errors = emptyList()
            )

        assertEquals(
            HoshiDictionaryType.Term,
            detectHoshiDictionaryTypes(result(term = 1, frequency = 1)).first()
        )
        assertEquals(
            HoshiDictionaryType.Frequency,
            detectHoshiDictionaryTypes(result(frequency = 1, pitch = 1)).first()
        )
        assertEquals(
            HoshiDictionaryType.Pitch,
            detectHoshiDictionaryTypes(result(pitch = 1)).first()
        )
        assertEquals(
            HoshiDictionaryType.Kanji,
            detectHoshiDictionaryTypes(result(kanji = 1)).first()
        )
        assertEquals(
            listOf(HoshiDictionaryType.Term, HoshiDictionaryType.Kanji),
            detectHoshiDictionaryTypes(result(term = 1, kanji = 1))
        )
    }

    @Test
    fun dictionaryDirectoryReplacementPublishesStagedOutput() {
        val root = Files.createTempDirectory("dictionary-replace-test").toFile()
        try {
            val staged = root.resolve("staged").also(File::mkdirs)
            val target = root.resolve("target").also(File::mkdirs)
            staged.resolve("new.txt").writeText("new")
            target.resolve("old.txt").writeText("old")

            replaceDictionaryDirectory(staged, target)

            assertTrue(target.resolve("new.txt").isFile)
            assertFalse(target.resolve("old.txt").exists())
            assertFalse(staged.exists())
        } finally {
            root.deleteRecursively()
        }
    }

}
