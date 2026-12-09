package moe.tekuza.m9player

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject

/**
 * 导出开始的调试日志行：**只记长度，绝不记查询词本身**。
 *
 * 参数是 Int（长度），编译器保证调用方传不进词本身——原先靠"源码里不许出现
 * `term=${entry.term}`"这种字符串断言守，换个拼法就失效；现在由类型来堵。
 */
internal fun ankiExportStartLogLine(termLength: Int, dictionaryLength: Int): String {
    return "sharedExport start termLength=$termLength dictionaryLength=$dictionaryLength"
}

/** 导出单条卡片的调试日志行：同上，只记长度与条目数，不记词、不记释义正文。 */
internal fun ankiExportCardLogLine(
    wordLength: Int,
    primaryDictionaryLength: Int,
    definitionCount: Int
): String {
    return "sharedExport card wordLength=$wordLength primaryDictionaryLength=$primaryDictionaryLength " +
        "definitionCount=$definitionCount"
}

internal fun addLookupDefinitionToAnkiShared(
    context: Context,
    cueText: String,
    cueStartMs: Long,
    cueEndMs: Long,
    audioUri: Uri?,
    lookupAudioUri: Uri?,
    bookTitle: String?,
    entry: DictionaryEntry,
    definition: String,
    glossaryFirstHtml: String? = null,
    dictionaryCss: String?,
    dictionaryMedia: List<MinedDictionaryMedia> = emptyList(),
    popupSelectionText: String? = null,
    sentenceOverride: String? = null,
    lookupTermOverride: String? = null
): AnkiExportResult {
    logDebug("AnkiExportDebug") {
        ankiExportStartLogLine(
            termLength = entry.term.length,
            dictionaryLength = entry.dictionary.length
        )
    }
    val persistedConfig = withAnkiStep("load-config") {
        loadPersistedAnkiConfig(context)
    }
    val preparedExport = withAnkiStep("prepare-export") {
        prepareAnkiExportResult(
            context = context,
            persistedConfig = persistedConfig,
            audioUri = audioUri,
            lookupAudioUri = lookupAudioUri
        )
    }.getOrElse { error ->
        return classifyAnkiExportFailure(context, error)
    }

    val exportWord = resolveLookupExportWord(
        popupSelectionText = popupSelectionText,
        lookupTermOverride = lookupTermOverride,
        entryTerm = entry.term
    )
    val card = MinedCard(
        word = exportWord,
        popupSelectionText = popupSelectionText,
        sentence = sentenceOverride ?: cueText,
        bookTitle = bookTitle,
        reading = entry.reading,
        definitions = listOf(definition),
        dictionaryName = entry.dictionary,
        dictionaryCss = dictionaryCss,
        dictionaryMedia = dictionaryMedia,
        glossaryFirstHtml = glossaryFirstHtml,
        pitch = entry.pitch,
        frequency = entry.frequency,
        cueStartMs = cueStartMs,
        cueEndMs = cueEndMs,
        audioUri = audioUri,
        lookupAudioUri = lookupAudioUri,
        audioTagOnly = true,
        requireCueAudioClip = audioUri != null && cueEndMs > cueStartMs
    )
    logDebug("AnkiExportDebug") {
        ankiExportCardLogLine(
            wordLength = card.word.length,
            primaryDictionaryLength = card.dictionaryName?.length ?: 0,
            definitionCount = card.definitions.size
        )
    }

    return withAnkiStep("export-note") {
        exportToAnkiDroidApiResult(context, card, preparedExport.config)
    }
}

internal data class ParsedHoshiMinePayload(
    val expression: String,
    val reading: String?,
    val glossary: String,
    val glossaryFirstHtml: String?,
    val frequency: String,
    val pitch: String,
    val selectedDictionary: String,
    val dictionaryMedia: List<MinedDictionaryMedia>,
    val popupSelectionText: String?,
) {
    fun toDictionaryEntry(): DictionaryEntry = DictionaryEntry(
        term = expression,
        reading = reading,
        definitions = listOf(glossary),
        pitch = pitch.ifBlank { null },
        frequency = frequency.ifBlank { null },
        dictionary = selectedDictionary.ifBlank { expression }
    )
}

internal fun parseHoshiMinePayload(content: String): ParsedHoshiMinePayload? {
    val payload = runCatching { JSONObject(content) }.getOrNull() ?: return null
    val expression = payload.optString("expression").trim().ifBlank {
        payload.optString("matched").trim()
    }
    if (expression.isBlank()) return null
    val glossaryFirstHtml = payload.optString("glossaryFirst").trim().takeIf { it.isNotBlank() }
    val glossary = payload.optString("glossary").trim().ifBlank {
        glossaryFirstHtml ?: expression
    }
    return ParsedHoshiMinePayload(
        expression = expression,
        reading = payload.optString("reading").trim().takeIf { it.isNotBlank() },
        glossary = glossary,
        glossaryFirstHtml = glossaryFirstHtml,
        frequency = payload.optString("frequenciesHtml").trim().ifBlank {
            payload.optString("freqHarmonicRank").trim()
        },
        pitch = payload.optString("pitchCategories").trim().ifBlank {
            payload.optString("pitchPositions").trim()
        },
        selectedDictionary = payload.optString("selectedDictionary").trim(),
        dictionaryMedia = parseLookupDictionaryMedia(payload),
        popupSelectionText = payload.optString("popupSelectionText").trim().takeIf { it.isNotBlank() }
    )
}

internal fun parseLookupDictionaryMedia(payload: JSONObject): List<MinedDictionaryMedia> {
    val raw = payload.optString("dictionaryMedia").trim()
    if (raw.isBlank()) return emptyList()
    val array = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
    return buildList {
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val dictionary = item.optString("dictionary").trim()
            val path = item.optString("path").trim()
            val filename = item.optString("filename").trim()
            if (dictionary.isNotBlank() && path.isNotBlank() && filename.isNotBlank()) {
                add(MinedDictionaryMedia(dictionary, path, filename))
            }
        }
    }
}

internal fun resolveLookupExportWord(
    popupSelectionText: String?,
    lookupTermOverride: String?,
    entryTerm: String
): String {
    return lookupTermOverride?.trim()?.takeIf { it.isNotBlank() }
        ?: popupSelectionText?.trim()?.takeIf { it.isNotBlank() }
        ?: entryTerm
}
