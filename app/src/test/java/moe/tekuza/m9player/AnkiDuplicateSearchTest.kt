package moe.tekuza.m9player

import org.junit.Assert.assertEquals
import org.junit.Test

class AnkiDuplicateSearchTest {
    @Test
    fun duplicateNoteIdsBecomeAnkiBrowserSearchQuery() {
        assertEquals(
            "nid:123 or nid:456 or nid:789",
            buildAnkiDuplicateNoteSearchQuery(listOf(123L, 456L, 456L, -1L, 0L, 789L))
        )
    }

    @Test
    fun normalizeAnkiDuplicateKeyUsesNfcWithoutAlteringFullWidth() {
        // NFC 保留全角字符（与 AnkiDroid 一致），同时合并 NFD 浊点
        assertEquals("１", normalizeAnkiDuplicateKey("１"))
        assertEquals("が", normalizeAnkiDuplicateKey("か\u3099"))
    }

    @Test
    fun ankiFirstFieldChecksumMatchesAnkiNfcAndStripsHtml() {
        assertEquals(
            ankiFirstFieldChecksum("猫"),
            ankiFirstFieldChecksum("<b>猫</b>")
        )
        assertEquals(
            ankiFirstFieldChecksum("が"),
            ankiFirstFieldChecksum("か\u3099")
        )
    }

    @Test
    fun ankiDuplicateNoteSelectionRespectsAllModelsFlag() {
        assertEquals(
            "mid=42 and csum in (12345)",
            ankiDuplicateNoteSelection(modelId = 42L, checksum = 12345L, checkAllModels = false)
        )
        assertEquals(
            "csum in (12345)",
            ankiDuplicateNoteSelection(modelId = 42L, checksum = 12345L, checkAllModels = true)
        )
    }

    @Test
    fun ankiPreferredMediaNameStripsDirectoryAndExtension() {
        assertEquals("tset-123", ankiPreferredMediaName("tset-123.m4a"))
        assertEquals("hoshi_dict_abc", ankiPreferredMediaName("images/hoshi_dict_abc.png"))
        assertEquals("m9_media", ankiPreferredMediaName("   "))
    }
}
