package moe.tekuza.m9player

import android.net.Uri

internal data class LoadedDictionary(
    val cacheKey: String = "",
    val name: String,
    val format: String,
    val dictionaryType: String = "Term",
    /** 这本词典实际写入了哪些类型目录（混合包会有多个）；[dictionaryType] 只是其中第一个。 */
    val types: List<String> = emptyList(),
    val stylesCss: String? = null,
    val entryCount: Int = 0
)

internal data class DictionaryEntry(
    val term: String,
    val reading: String?,
    val definitions: List<String>,
    val pitch: String?,
    val frequency: String?,
    val dictionary: String
)

internal data class MinedCard(
    val word: String,
    val popupSelectionText: String? = null,
    val sentence: String,
    val bookTitle: String? = null,
    val reading: String?,
    val definitions: List<String>,
    val dictionaryName: String?,
    val dictionaryCss: String?,
    val dictionaryMedia: List<MinedDictionaryMedia> = emptyList(),
    val glossaryFirstHtml: String? = null,
    val pitch: String?,
    val frequency: String?,
    val cueStartMs: Long,
    val cueEndMs: Long,
    val audioUri: Uri?,
    val lookupAudioUri: Uri? = null,
    val audioTagOnly: Boolean = false,
    val requireCueAudioClip: Boolean = false
)

internal data class MinedDictionaryMedia(
    val dictionary: String,
    val path: String,
    val filename: String,
)
