package moe.tekuza.m9player

internal const val STYLE_START_MARKER: Char = '\uE004'
internal const val STYLE_END_MARKER: Char = '\uE005'
internal const val STYLE_MARKER_TERMINATOR: Char = '\uE006'
internal const val EBOOK_HR_MARKER: Char = '\uE007'
internal const val LINK_START_MARKER: Char = '\uE008'
internal const val LINK_END_MARKER: Char = '\uE009'
internal const val LINK_MARKER_TERMINATOR: Char = '\uE00A'
internal const val ANCHOR_MARKER: Char = '\uE00B'
internal const val ANCHOR_MARKER_TERMINATOR: Char = '\uE00C'
internal const val EPUB_BORDER_TOP: Int = 1
internal const val EPUB_BORDER_BOTTOM: Int = 2
internal const val EPUB_BORDER_LEFT: Int = 4
internal const val EPUB_BORDER_RIGHT: Int = 8
internal const val EPUB_BORDER_ALL: Int =
    EPUB_BORDER_TOP or EPUB_BORDER_BOTTOM or EPUB_BORDER_LEFT or EPUB_BORDER_RIGHT

internal data class EpubCssStyle(
    val bold: Boolean? = null,
    val italic: Boolean? = null,
    val underline: Boolean? = null,
    val strikethrough: Boolean? = null,
    val emphasisMark: String? = null,
    val hidden: Boolean? = null,
    val inlineImage: Boolean? = null,
    val tcy: Boolean? = null,
    val alignEnd: Boolean? = null,
    val fontScale: Float? = null,
    val borderSides: Int? = null,
    val startIndentEm: Float? = null,
    val firstLineIndentEm: Float? = null,
) {
    fun hasVisibleTextStyle(): Boolean =
        bold == true ||
            italic == true ||
            underline == true ||
            strikethrough == true ||
            !emphasisMark.isNullOrEmpty() ||
            tcy == true ||
            alignEnd == true ||
            (borderSides != null && borderSides != 0) ||
            (fontScale != null && fontScale != 1f) ||
            (startIndentEm != null && startIndentEm > 0f) ||
            firstLineIndentEm != null

    fun mergedWith(override: EpubCssStyle): EpubCssStyle = EpubCssStyle(
        bold = override.bold ?: bold,
        italic = override.italic ?: italic,
        underline = override.underline ?: underline,
        strikethrough = override.strikethrough ?: strikethrough,
        emphasisMark = override.emphasisMark ?: emphasisMark,
        hidden = override.hidden ?: hidden,
        inlineImage = override.inlineImage ?: inlineImage,
        tcy = override.tcy ?: tcy,
        alignEnd = override.alignEnd ?: alignEnd,
        fontScale = override.fontScale ?: fontScale,
        borderSides = override.borderSides ?: borderSides,
        startIndentEm = override.startIndentEm ?: startIndentEm,
        firstLineIndentEm = override.firstLineIndentEm ?: firstLineIndentEm,
    )

    companion object {
        val EMPTY = EpubCssStyle()
    }
}

internal data class EbookTextStyleSpan(
    val start: Int,
    val end: Int,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val strikethrough: Boolean = false,
    val emphasisMark: String = "",
    val tcy: Boolean = false,
    val fontScale: Float = 1f,
    val alignEnd: Boolean = false,
    val borderSides: Int = 0,
    val startIndentEm: Float = 0f,
    val firstLineIndentEm: Float? = null,
) {
    fun shiftedBy(offset: Int): EbookTextStyleSpan =
        if (offset == 0) this else copy(start = start + offset, end = end + offset)
}

internal data class ResolvedEpubLink(
    val chapterIndex: Int,
    val charOffset: Int,
)

internal data class EbookLinkTarget(
    val targetPath: String,
    val fragment: String = "",
)

internal data class EbookLinkSpan(
    val start: Int,
    val end: Int,
    val targetPath: String,
    val fragment: String = "",
) {
    fun toTarget(): EbookLinkTarget = EbookLinkTarget(targetPath = targetPath, fragment = fragment)

    fun shiftedBy(offset: Int): EbookLinkSpan =
        if (offset == 0) this else copy(start = start + offset, end = end + offset)
}

internal data class PreprocessedStyledHtml(
    val html: String,
    val styles: Map<Int, EpubCssStyle>,
    val links: Map<Int, EbookLinkTarget> = emptyMap(),
    val anchors: Map<Int, String> = emptyMap(),
)

/**
 * 轻量 EPUB CSS 样式表：只提取阅读器可落地的排版属性（粗体、隐藏、行内外字、纵中横、末端对齐、字号缩放）。
 * 纯 Kotlin 实现，不依赖 Android 框架，便于 JVM 单测直接覆盖。
 */
internal class EpubStyleSheet private constructor(
    private val rules: Map<String, EpubCssStyle>,
) {
    fun resolve(tagName: String, classAttr: String = "", inlineStyle: String = ""): EpubCssStyle {
        val tag = tagName.lowercase()
        var result = rules[tag] ?: EpubCssStyle.EMPTY
        val classes = classAttr.trim().split(WHITESPACE_REGEX).filter { it.isNotEmpty() }
        for (cls in classes) {
            rules[".$cls"]?.let { result = result.mergedWith(it) }
        }
        for (cls in classes) {
            rules["$tag.$cls"]?.let { result = result.mergedWith(it) }
        }
        if (inlineStyle.isNotBlank()) {
            result = result.mergedWith(parseDeclarations(inlineStyle))
        }
        if ((tag == "b" || tag == "strong") && result.bold == null) {
            result = result.copy(bold = true)
        }
        if ((tag == "i" || tag == "em") && result.italic == null) {
            result = result.copy(italic = true)
        }
        if ((tag == "u" || tag == "ins") && result.underline == null) {
            result = result.copy(underline = true)
        }
        if ((tag == "s" || tag == "del" || tag == "strike") && result.strikethrough == null) {
            result = result.copy(strikethrough = true)
        }
        if (tag == "img" && classes.any { it.contains("gaiji", ignoreCase = true) }) {
            result = result.copy(inlineImage = true)
        }
        return result
    }

    companion object {
        val EMPTY = EpubStyleSheet(emptyMap())
        private val COMMENT_REGEX = Regex("/\\*.*?\\*/", RegexOption.DOT_MATCHES_ALL)
        private val WHITESPACE_REGEX = Regex("\\s+")
        private val SIMPLE_SELECTOR_REGEX = Regex("^[a-zA-Z0-9_-]*(\\.[a-zA-Z0-9_-]+)?$")
        private const val MIN_FONT_SCALE = 0.75f
        private const val MAX_FONT_SCALE = 1.4f
        private const val MAX_START_INDENT_EM = 6f
        private const val MIN_FIRST_LINE_INDENT_EM = -4f
        private const val MAX_FIRST_LINE_INDENT_EM = 4f

        fun merge(sheets: List<EpubStyleSheet>): EpubStyleSheet {
            if (sheets.isEmpty()) return EMPTY
            val merged = linkedMapOf<String, EpubCssStyle>()
            for (sheet in sheets) {
                for ((selector, style) in sheet.rules) {
                    merged[selector] = merged[selector]?.mergedWith(style) ?: style
                }
            }
            return if (merged.isEmpty()) EMPTY else EpubStyleSheet(merged)
        }

        fun parse(cssText: String): EpubStyleSheet {
            if (cssText.isBlank()) return EMPTY
            val cleaned = COMMENT_REGEX.replace(cssText, "")
            val rules = linkedMapOf<String, EpubCssStyle>()
            var index = 0
            val length = cleaned.length
            while (index < length) {
                while (index < length && cleaned[index].isWhitespace()) index++
                if (index >= length) break
                if (cleaned[index] == '@') {
                    // 跳过 @page / @media / @font-face / @import 等规则
                    index = skipAtRule(cleaned, index)
                    continue
                }
                val braceOpen = cleaned.indexOf('{', index)
                if (braceOpen < 0) break
                val braceClose = cleaned.indexOf('}', braceOpen + 1)
                if (braceClose < 0) break
                val selectorPart = cleaned.substring(index, braceOpen).trim()
                val declPart = cleaned.substring(braceOpen + 1, braceClose)
                val style = parseDeclarations(declPart)
                if (style != EpubCssStyle.EMPTY) {
                    for (rawSelector in selectorPart.split(',')) {
                        val normalized = normalizeSimpleSelector(rawSelector) ?: continue
                        rules[normalized] = rules[normalized]?.mergedWith(style) ?: style
                    }
                }
                index = braceClose + 1
            }
            return if (rules.isEmpty()) EMPTY else EpubStyleSheet(rules)
        }

        private fun skipAtRule(css: String, start: Int): Int {
            var index = start + 1
            val length = css.length
            while (index < length && css[index] != '{' && css[index] != ';') index++
            if (index >= length) return length
            if (css[index] == ';') return index + 1
            var depth = 0
            while (index < length) {
                when (css[index]) {
                    '{' -> depth++
                    '}' -> {
                        depth--
                        if (depth <= 0) return index + 1
                    }
                }
                index++
            }
            return length
        }

        private fun normalizeSimpleSelector(raw: String): String? {
            val trimmed = raw.trim()
            if (trimmed.isEmpty() || !SIMPLE_SELECTOR_REGEX.matches(trimmed)) return null
            val dot = trimmed.indexOf('.')
            return if (dot < 0) {
                trimmed.lowercase()
            } else {
                trimmed.substring(0, dot).lowercase() + trimmed.substring(dot)
            }
        }

        internal fun parseDeclarations(declarations: String): EpubCssStyle {
            var bold: Boolean? = null
            var italic: Boolean? = null
            var underline: Boolean? = null
            var strikethrough: Boolean? = null
            var emphasisMark: String? = null
            var hidden: Boolean? = null
            var isInlineDisplay = false
            var hasSmallEmDimension = false
            var tcy: Boolean? = null
            var alignEnd: Boolean? = null
            var fontScale: Float? = null
            var borderSides: Int? = null
            var marginStartEm = 0f
            var paddingStartEm = 0f
            var hasStartIndent = false
            var firstLineIndentEm: Float? = null

            for (entry in declarations.split(';')) {
                val colon = entry.indexOf(':')
                if (colon <= 0) continue
                val prop = entry.substring(0, colon).trim().lowercase()
                val rawValue = entry.substring(colon + 1).trim()
                    .replace(Regex("(?i)\\s*!important\\s*$"), "")
                    .trim()
                val value = rawValue.lowercase()
                when (prop) {
                    "font-weight" -> {
                        val numeric = value.toIntOrNull()
                        bold = when {
                            value == "bold" || value == "bolder" -> true
                            numeric != null -> numeric >= 600
                            value == "normal" || value == "lighter" -> false
                            else -> bold
                        }
                    }
                    "font-style" -> {
                        italic = when (value) {
                            "italic", "oblique" -> true
                            "normal" -> false
                            else -> italic
                        }
                    }
                    "text-decoration", "text-decoration-line" -> {
                        val tokens = value.split(WHITESPACE_REGEX)
                        if ("none" in tokens) {
                            underline = false
                            strikethrough = false
                        }
                        if ("underline" in tokens) underline = true
                        if ("line-through" in tokens) strikethrough = true
                    }
                    "text-emphasis", "text-emphasis-style",
                    "-webkit-text-emphasis", "-webkit-text-emphasis-style",
                    "-epub-text-emphasis", "-epub-text-emphasis-style" -> {
                        parseEmphasisMark(rawValue)?.let { emphasisMark = it }
                    }
                    "display" -> {
                        when (value) {
                            "none" -> hidden = true
                            "inline", "inline-block" -> {
                                hidden = false
                                isInlineDisplay = true
                            }
                            else -> if (value.isNotEmpty()) hidden = false
                        }
                    }
                    "width", "height" -> {
                        val em = parseEmValue(value)
                        if (em != null && em in 0.4f..1.6f) {
                            hasSmallEmDimension = true
                        }
                    }
                    "text-combine", "-webkit-text-combine", "-epub-text-combine",
                    "text-combine-upright", "-webkit-text-combine-upright", "-epub-text-combine-upright" -> {
                        tcy = when {
                            value.startsWith("horizontal") || value == "all" || value.startsWith("digits") -> true
                            value == "none" -> false
                            else -> tcy
                        }
                    }
                    "text-align" -> {
                        alignEnd = when (value) {
                            "end", "right" -> true
                            "start", "left", "center", "justify" -> false
                            else -> alignEnd
                        }
                    }
                    "font-size" -> {
                        parseFontScale(value)?.let { fontScale = it }
                    }
                    "border", "border-top", "border-bottom", "border-left", "border-right" -> {
                        val sideBit = when (prop) {
                            "border-top" -> EPUB_BORDER_TOP
                            "border-bottom" -> EPUB_BORDER_BOTTOM
                            "border-left" -> EPUB_BORDER_LEFT
                            "border-right" -> EPUB_BORDER_RIGHT
                            else -> EPUB_BORDER_ALL
                        }
                        if (hasVisibleBorder(value)) {
                            borderSides = (borderSides ?: 0) or sideBit
                        } else if (value == "none" || value.contains(" none")) {
                            borderSides = (borderSides ?: 0) and sideBit.inv()
                        }
                    }
                    "margin" -> {
                        val topEm = parseShorthandTopEm(value)
                        if (topEm != null && topEm > 0f) {
                            marginStartEm = topEm
                            hasStartIndent = true
                        }
                    }
                    "margin-top", "margin-inline-start" -> {
                        val em = parseEmValue(value)
                        if (em != null && em > 0f) {
                            marginStartEm = em
                            hasStartIndent = true
                        }
                    }
                    "padding" -> {
                        val topEm = parseShorthandTopEm(value)
                        if (topEm != null && topEm > 0f) {
                            paddingStartEm = topEm
                            hasStartIndent = true
                        }
                    }
                    "padding-top", "padding-inline-start" -> {
                        val em = parseEmValue(value)
                        if (em != null && em > 0f) {
                            paddingStartEm = em
                            hasStartIndent = true
                        }
                    }
                    "text-indent" -> {
                        val em = parseEmValue(value)
                        if (em != null) {
                            firstLineIndentEm = em.coerceIn(MIN_FIRST_LINE_INDENT_EM, MAX_FIRST_LINE_INDENT_EM)
                        }
                    }
                }
            }
            val inlineImage = if (isInlineDisplay && hasSmallEmDimension) true else null
            val startIndentEm = if (hasStartIndent) {
                (marginStartEm + paddingStartEm).coerceIn(0f, MAX_START_INDENT_EM)
            } else {
                null
            }
            return EpubCssStyle(
                bold = bold,
                italic = italic,
                underline = underline,
                strikethrough = strikethrough,
                emphasisMark = emphasisMark,
                hidden = hidden,
                inlineImage = inlineImage,
                tcy = tcy,
                alignEnd = alignEnd,
                fontScale = fontScale,
                borderSides = borderSides,
                startIndentEm = startIndentEm,
                firstLineIndentEm = firstLineIndentEm,
            )
        }

        private fun parseEmphasisMark(rawValue: String): String? {
            val trimmed = rawValue.trim()
            if (trimmed.isEmpty()) return null
            val quoted = Regex("['\"]([^'\"]+)['\"]").find(trimmed)?.groupValues?.getOrNull(1)
            if (!quoted.isNullOrEmpty()) {
                val cp = quoted.codePointAt(0)
                return String(Character.toChars(cp))
            }
            val tokens = trimmed.lowercase().split(WHITESPACE_REGEX)
            if ("none" in tokens) return ""
            val isOpen = "open" in tokens
            return when {
                "sesame" in tokens -> if (isOpen) "\uFE46" else "\uFE45"
                "dot" in tokens -> if (isOpen) "\u25E6" else "\u2022"
                "double-circle" in tokens -> if (isOpen) "\u25CE" else "\u25C9"
                "circle" in tokens -> if (isOpen) "\u25CB" else "\u25CF"
                "triangle" in tokens -> if (isOpen) "\u25B3" else "\u25B2"
                "filled" in tokens || isOpen -> if (isOpen) "\uFE46" else "\uFE45"
                else -> null
            }
        }

        private fun hasVisibleBorder(value: String): Boolean {
            val tokens = value.split(WHITESPACE_REGEX)
            val hasStyle = tokens.any { it == "solid" || it == "dashed" || it == "double" || it == "dotted" }
            if (!hasStyle) return false
            val explicitlyZero = tokens.any { it == "0" || it == "0px" || it == "0pt" || it == "0em" }
            return !explicitlyZero
        }

        private fun parseShorthandTopEm(value: String): Float? {
            val first = value.split(WHITESPACE_REGEX).firstOrNull() ?: return null
            return parseEmValue(first)
        }

        private fun parseEmValue(value: String): Float? {
            if (value == "0") return 0f
            if (value.endsWith("rem")) return value.removeSuffix("rem").trim().toFloatOrNull()
            if (value.endsWith("em")) return value.removeSuffix("em").trim().toFloatOrNull()
            return null
        }

        private fun parseFontScale(value: String): Float? {
            val raw = when {
                value.endsWith("rem") -> value.removeSuffix("rem").trim().toFloatOrNull()
                value.endsWith("em") -> value.removeSuffix("em").trim().toFloatOrNull()
                value.endsWith("%") -> value.removeSuffix("%").trim().toFloatOrNull()?.div(100f)
                value == "xx-small" || value == "x-small" || value == "small" || value == "smaller" -> 0.85f
                value == "large" || value == "larger" -> 1.25f
                value == "x-large" || value == "xx-large" -> 1.35f
                value == "medium" -> 1.0f
                else -> null
            } ?: return null
            val clamped = raw.coerceIn(MIN_FONT_SCALE, MAX_FONT_SCALE)
            return if (clamped in 0.97f..1.03f) 1f else clamped
        }
    }
}

private val HTML_TAG_REGEX = Regex("(?s)<(/?)([a-zA-Z][a-zA-Z0-9:-]*)([^>]*)>")
private val VOID_HTML_TAGS = setOf(
    "area", "base", "br", "col", "embed", "hr", "img", "image", "input",
    "link", "meta", "param", "source", "track", "wbr"
)

/**
 * 在送入 `Html.fromHtml` 之前做一次栈式轻预处理：
 * 1. 剥离 `display: none` 子树（如 `h1.none` 隐藏标题），避免漏进正文；
 * 2. 对携带粗体 / 纵中横 / 末端对齐 / 字号缩放的元素插入私用区起止标记，
 *    经 `Html.fromHtml` 后由 `parseRubyAndStyleMarkers` 还原为精确字符区间 [EbookTextStyleSpan]。
 */
internal fun preprocessStyledHtml(
    html: String,
    styleSheet: EpubStyleSheet,
    htmlBasePath: String = "",
): PreprocessedStyledHtml {
    if (html.isEmpty()) return PreprocessedStyledHtml(html, emptyMap(), emptyMap(), emptyMap())
    val styles = linkedMapOf<Int, EpubCssStyle>()
    val links = linkedMapOf<Int, EbookLinkTarget>()
    val anchors = linkedMapOf<Int, String>()
    var nextId = 0
    var nextLinkId = 0
    var nextAnchorId = 0
    data class OpenElement(val tag: String, val hidden: Boolean, val markerId: Int?, val linkId: Int?)
    val stack = ArrayList<OpenElement>()
    var hiddenDepth = 0
    val out = StringBuilder(html.length + 64)
    var lastIndex = 0

    for (match in HTML_TAG_REGEX.findAll(html)) {
        if (hiddenDepth == 0 && match.range.first > lastIndex) {
            out.append(html, lastIndex, match.range.first)
        }
        val isClosing = match.groupValues[1] == "/"
        val tagName = match.groupValues[2].lowercase()
        val attrs = match.groupValues[3]
        val isSelfClosing = !isClosing && (attrs.trimEnd().endsWith("/") || tagName in VOID_HTML_TAGS)

        if (!isClosing) {
            val anchorName = extractTagAttribute(attrs, "id")
                .ifBlank { if (tagName == "a") extractTagAttribute(attrs, "name") else "" }
            if (isSelfClosing) {
                if (hiddenDepth == 0) {
                    val resolved = styleSheet.resolve(
                        tagName = tagName,
                        classAttr = extractTagAttribute(attrs, "class"),
                        inlineStyle = extractTagAttribute(attrs, "style"),
                    )
                    if (resolved.hidden != true) {
                        if (anchorName.isNotBlank()) {
                            val aid = nextAnchorId++
                            anchors[aid] = anchorName
                            out.append(ANCHOR_MARKER).append(aid).append(ANCHOR_MARKER_TERMINATOR)
                        }
                        out.append(match.value)
                    }
                }
            } else {
                val resolved = styleSheet.resolve(
                    tagName = tagName,
                    classAttr = extractTagAttribute(attrs, "class"),
                    inlineStyle = extractTagAttribute(attrs, "style"),
                )
                val hidesSubtree = resolved.hidden == true
                if (hidesSubtree) hiddenDepth++
                if (hiddenDepth == 0) {
                    out.append(match.value)
                    if (anchorName.isNotBlank()) {
                        val aid = nextAnchorId++
                        anchors[aid] = anchorName
                        out.append(ANCHOR_MARKER).append(aid).append(ANCHOR_MARKER_TERMINATOR)
                    }
                    val markerId = if (resolved.hasVisibleTextStyle()) {
                        val id = nextId++
                        styles[id] = resolved
                        out.append(STYLE_START_MARKER).append(id).append(STYLE_MARKER_TERMINATOR)
                        id
                    } else {
                        null
                    }
                    val linkId = if (tagName == "a") {
                        parseInternalEpubLinkTarget(htmlBasePath, extractTagAttribute(attrs, "href"))?.let { target ->
                            val id = nextLinkId++
                            links[id] = target
                            out.append(LINK_START_MARKER).append(id).append(LINK_MARKER_TERMINATOR)
                            id
                        }
                    } else {
                        null
                    }
                    stack.add(OpenElement(tag = tagName, hidden = false, markerId = markerId, linkId = linkId))
                } else {
                    stack.add(OpenElement(tag = tagName, hidden = hidesSubtree, markerId = null, linkId = null))
                }
            }
        } else {
            val openIdx = stack.indexOfLast { it.tag == tagName }
            if (openIdx >= 0) {
                // 容错处理未闭合的内层标签，逐层弹出至匹配的开标签
                for (i in stack.lastIndex downTo openIdx) {
                    val elem = stack.removeAt(i)
                    if (hiddenDepth == 0 && elem.linkId != null) {
                        out.append(LINK_END_MARKER).append(elem.linkId).append(LINK_MARKER_TERMINATOR)
                    }
                    if (hiddenDepth == 0 && elem.markerId != null) {
                        out.append(STYLE_END_MARKER).append(elem.markerId).append(STYLE_MARKER_TERMINATOR)
                    }
                    if (elem.hidden) hiddenDepth = (hiddenDepth - 1).coerceAtLeast(0)
                }
                if (hiddenDepth == 0) {
                    out.append(match.value)
                }
            } else if (hiddenDepth == 0) {
                out.append(match.value)
            }
        }
        lastIndex = match.range.last + 1
    }
    if (hiddenDepth == 0 && lastIndex < html.length) {
        out.append(html, lastIndex, html.length)
    }
    while (stack.isNotEmpty()) {
        val elem = stack.removeAt(stack.lastIndex)
        if (hiddenDepth == 0 && elem.linkId != null) {
            out.append(LINK_END_MARKER).append(elem.linkId).append(LINK_MARKER_TERMINATOR)
        }
        if (hiddenDepth == 0 && elem.markerId != null) {
            out.append(STYLE_END_MARKER).append(elem.markerId).append(STYLE_MARKER_TERMINATOR)
        }
        if (elem.hidden) hiddenDepth = (hiddenDepth - 1).coerceAtLeast(0)
    }
    return PreprocessedStyledHtml(out.toString(), styles, links, anchors)
}

internal fun parseInternalEpubLinkTarget(htmlBasePath: String, rawHref: String): EbookLinkTarget? {
    val href = rawHref.trim()
    if (href.isEmpty() || href == "#") return null
    val lower = href.lowercase()
    if (lower.startsWith("http://") || lower.startsWith("https://") ||
        lower.startsWith("mailto:") || lower.startsWith("tel:") ||
        lower.startsWith("javascript:")
    ) {
        return null
    }
    val hashIndex = href.indexOf('#')
    val rawPath = if (hashIndex >= 0) href.substring(0, hashIndex) else href
    val fragment = if (hashIndex >= 0) href.substring(hashIndex + 1).trim() else ""
    val decodedPath = runCatching { java.net.URLDecoder.decode(rawPath, "UTF-8") }.getOrDefault(rawPath)
    val combined = when {
        decodedPath.isEmpty() -> htmlBasePath
        htmlBasePath.isBlank() -> decodedPath
        else -> "$htmlBasePath/$decodedPath"
    }
    val normalized = normalizeRelativeEpubPath(combined)
    if (normalized.isEmpty() && fragment.isEmpty()) return null
    return EbookLinkTarget(targetPath = normalized, fragment = fragment)
}

private fun normalizeRelativeEpubPath(path: String): String {
    val out = ArrayDeque<String>()
    path.replace('\\', '/').split('/').forEach { part ->
        when (part) {
            "", "." -> Unit
            ".." -> if (out.isNotEmpty()) out.removeLast()
            else -> out.addLast(part)
        }
    }
    return out.joinToString("/")
}

internal fun resolveInternalLinkDestination(
    chapters: List<EbookChapter>,
    target: EbookLinkTarget,
    currentChapterIndex: Int = -1,
): ResolvedEpubLink? {
    val fragment = target.fragment.trim()
    val targetPath = target.targetPath.trim()
    if (fragment.isNotEmpty()) {
        // 1. 优先在路径匹配的章节里找精确锚点偏移
        if (targetPath.isNotEmpty()) {
            chapters.forEachIndexed { index, chapter ->
                val matchesPath = chapter.sourcePath?.equals(targetPath, ignoreCase = true) == true ||
                    chapter.sourcePath?.substringAfterLast('/')
                        ?.equals(targetPath.substringAfterLast('/'), ignoreCase = true) == true
                if (matchesPath) {
                    chapter.anchorOffsets[fragment]?.let { offset ->
                        return ResolvedEpubLink(index, offset)
                    }
                }
            }
        } else if (currentChapterIndex in chapters.indices) {
            // 同文件内锚点（例如 href="#fn1"）
            chapters[currentChapterIndex].anchorOffsets[fragment]?.let { offset ->
                return ResolvedEpubLink(currentChapterIndex, offset)
            }
        }
        // 2. 兜底：若目标文件已被合并到相邻章，跨全书按锚点 id 查
        chapters.forEachIndexed { index, chapter ->
            chapter.anchorOffsets[fragment]?.let { offset ->
                return ResolvedEpubLink(index, offset)
            }
        }
    }
    val chapterIdx = resolveInternalLinkChapterIndex(chapters, target) ?: return null
    return ResolvedEpubLink(chapterIdx, 0)
}

internal fun resolveInternalLinkChapterIndex(
    chapters: List<EbookChapter>,
    target: EbookLinkTarget,
): Int? {
    if (target.targetPath.isBlank()) return null
    val exact = chapters.indexOfFirst { chapter ->
        chapter.sourcePath?.equals(target.targetPath, ignoreCase = true) == true
    }
    if (exact >= 0) return exact
    val fileName = target.targetPath.substringAfterLast('/')
    if (fileName.isBlank()) return null
    val byName = chapters.indexOfFirst { chapter ->
        chapter.sourcePath?.substringAfterLast('/')?.equals(fileName, ignoreCase = true) == true
    }
    return byName.takeIf { it >= 0 }
}

private fun extractTagAttribute(attrs: String, name: String): String {
    if (attrs.isBlank()) return ""
    val pattern = Regex("(?i)\\b${Regex.escape(name)}\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s\"'=<>`]+))")
    val match = pattern.find(attrs) ?: return ""
    return match.groupValues.drop(1).firstOrNull { it.isNotEmpty() }.orEmpty()
}

/**
 * 排版阶段的章节样式查询索引：把嵌套的 [EbookTextStyleSpan] 封装成 O(匹配数) 查询，
 * 供横排/竖排布局共用。无样式时直接短路返回默认值。
 */
internal class ChapterStyleLookup(spans: List<EbookTextStyleSpan>) {
    private val boldSpans = spans.filter { it.bold }
    private val italicSpans = spans.filter { it.italic }
    private val underlineSpans = spans.filter { it.underline }
    private val strikethroughSpans = spans.filter { it.strikethrough }
    private val emphasisSpans = spans.filter { it.emphasisMark.isNotEmpty() }
    private val scaleSpans = spans.filter { it.fontScale != 1f }
    private val alignEndSpans = spans.filter { it.alignEnd }
    private val borderSpans = spans.filter { it.borderSides != 0 }
    private val startIndentSpans = spans.filter { it.startIndentEm > 0f }
    private val firstLineIndentSpans = spans.filter { it.firstLineIndentEm != null }
    private val tcyByStart: Map<Int, Int> = spans
        .filter { it.tcy && it.end > it.start }
        .associate { it.start to it.end }

    fun isBoldAt(position: Int): Boolean =
        boldSpans.isNotEmpty() && boldSpans.any { position in it.start until it.end }

    fun isItalicAt(position: Int): Boolean =
        italicSpans.isNotEmpty() && italicSpans.any { position in it.start until it.end }

    fun isUnderlineAt(position: Int): Boolean =
        underlineSpans.isNotEmpty() && underlineSpans.any { position in it.start until it.end }

    fun isStrikethroughAt(position: Int): Boolean =
        strikethroughSpans.isNotEmpty() && strikethroughSpans.any { position in it.start until it.end }

    fun emphasisMarkAt(position: Int): String {
        if (emphasisSpans.isEmpty()) return ""
        var mark = ""
        for (span in emphasisSpans) {
            if (position in span.start until span.end) mark = span.emphasisMark
        }
        return mark
    }

    fun fontScaleAt(position: Int): Float {
        if (scaleSpans.isEmpty()) return 1f
        // 内层 span 排在后面时以最内层为准
        var scale = 1f
        for (span in scaleSpans) {
            if (position in span.start until span.end) scale = span.fontScale
        }
        return scale
    }

    fun tcyEndAt(position: Int): Int? = tcyByStart[position]

    fun isAlignEndAt(position: Int): Boolean =
        alignEndSpans.isNotEmpty() && alignEndSpans.any { position in it.start until it.end }

    fun borderSidesAt(position: Int): Int {
        if (borderSpans.isEmpty()) return 0
        var mask = 0
        for (span in borderSpans) {
            if (position in span.start until span.end) mask = mask or span.borderSides
        }
        return mask
    }

    fun startIndentEmAt(position: Int): Float {
        if (startIndentSpans.isEmpty()) return 0f
        var total = 0f
        for (span in startIndentSpans) {
            if (position in span.start until span.end) total += span.startIndentEm
        }
        return total.coerceIn(0f, 6f)
    }

    fun firstLineIndentEmAt(position: Int): Float? {
        if (firstLineIndentSpans.isEmpty()) return null
        var value: Float? = null
        for (span in firstLineIndentSpans) {
            if (position in span.start until span.end) value = span.firstLineIndentEm
        }
        return value
    }

    companion object {
        val EMPTY = ChapterStyleLookup(emptyList())
    }
}
