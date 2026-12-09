package moe.tekuza.m9player

internal fun matchedRangeFromSentenceOffset(
    sentence: String,
    sentenceOffset: Int?,
    matchedText: String
): IntRange? {
    val start = sentenceOffset?.coerceAtLeast(0) ?: return null
    if (matchedText.isBlank() || sentence.isEmpty() || start >= sentence.length) return null
    val matchedLength = matchedText.codePointCount(0, matchedText.length).coerceAtLeast(1)
    val endExclusive = (start + matchedLength).coerceAtMost(sentence.length)
    if (endExclusive <= start) return null
    return start until endExclusive
}
