package de.manhhao.hoshi

class DictionaryStyle(
    val dictName: String,
    val styles: String,
)

class Frequency(
    val value: Int,
    val displayValue: String,
)

class GlossaryEntry(
    val dictName: String,
    val glossary: String,
    val definitionTags: String,
    val termTags: String,
)

class FrequencyEntry(
    val dictName: String,
    val frequencies: Array<Frequency>,
)

/** 单条音调数据，字段与上游 hoshidicts 的 `Pitch` 一一对应。 */
class Pitch(
    val position: Int,
    val pattern: String,
    val nasal: IntArray,
    val devoice: IntArray,
)

class PitchEntry(
    val dictName: String,
    val pitches: Array<Pitch>,
    val transcriptions: Array<String>,
)

class KanjiEntry(
    val dictName: String,
    val onyomi: String,
    val kunyomi: String,
    val definitions: Array<String>,
)

class KanjiResult(
    val character: String,
    val entries: Array<KanjiEntry>,
)

class TermResult(
    val expression: String,
    val reading: String,
    val rules: String,
    val glossaries: Array<GlossaryEntry>,
    val frequencies: Array<FrequencyEntry>,
    val pitches: Array<PitchEntry>,
)

class LookupResult(
    val matched: String,
    val deinflected: String,
    val process: Array<String>,
    val term: TermResult,
    val preprocessorSteps: Int,
)

object HoshiDicts {
    init {
        System.loadLibrary("tset_native")
    }

    val lookupObject: Long = createLookupObject()

    external fun createLookupObject(): Long
    external fun destroyLookupObject(session: Long)
    external fun rebuildQuery(
        session: Long,
        termPaths: Array<String>,
        freqPaths: Array<String>,
        pitchPaths: Array<String>,
        kanjiPaths: Array<String>,
    )

    external fun lookup(session: Long, text: String, maxResults: Int, scanLength: Int): Array<LookupResult>
    external fun queryKanji(session: Long, character: String): KanjiResult
    external fun getStyles(session: Long): Array<DictionaryStyle>
    external fun getMediaFile(session: Long, dictName: String, mediaPath: String): ByteArray?
}
