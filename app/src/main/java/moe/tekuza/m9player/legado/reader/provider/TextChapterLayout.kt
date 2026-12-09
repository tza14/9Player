package moe.tekuza.m9player.legado.reader.provider

import android.graphics.Paint
import android.text.TextPaint
import moe.tekuza.m9player.ChapterStyleLookup
import moe.tekuza.m9player.EBOOK_HR_MARKER
import moe.tekuza.m9player.EBOOK_IMAGE_MARKER
import moe.tekuza.m9player.EbookImageRef
import moe.tekuza.m9player.decodeBitmapBounds
import moe.tekuza.m9player.legado.reader.M9LayoutMode
import moe.tekuza.m9player.logDebug
import moe.tekuza.m9player.legado.reader.M9ReadBookConfig
import moe.tekuza.m9player.legado.reader.applyM9TextWeight
import moe.tekuza.m9player.legado.reader.entities.DividerColumn
import moe.tekuza.m9player.legado.reader.entities.ImageColumn
import moe.tekuza.m9player.legado.reader.entities.RubyLayoutEngine
import moe.tekuza.m9player.legado.reader.entities.TextChapter
import moe.tekuza.m9player.legado.reader.entities.TextColumn
import moe.tekuza.m9player.legado.reader.entities.TextLine
import moe.tekuza.m9player.legado.reader.entities.TextPage
import kotlin.math.max

/** 排版诊断日志的 tag（与 LegadoReaderActivity 的 READER_LAYOUT_LOG_TAG 同名，便于一起筛）。 */
private const val LAYOUT_LOG_TAG = "M9Layout"

internal fun findNextBlockImageMarker(
    text: String,
    chapter: TextChapter,
    fromIndex: Int,
    endIndex: Int
): Int {
    var cursor = fromIndex
    while (cursor < endIndex) {
        val idx = text.indexOf(EBOOK_IMAGE_MARKER, cursor)
        if (idx < 0 || idx >= endIndex) return -1
        if (chapter.images[idx]?.isInline != true) return idx
        cursor = idx + 1
    }
    return -1
}

internal class TextChapterLayout(
    private val config: M9ReadBookConfig,
    private val visibleWidth: Int,
    private val visibleHeight: Int,
    private val firstPageReservePx: Float = 0f,
    private val reserveRubySpace: Boolean = false
) {
    private val contentPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = config.textSizePx
        color = config.textColor
        applyM9TextWeight(config.textWeight, config.typeface)
    }
    private val fontMetrics = contentPaint.fontMetrics
    private val baseLineHeight = (fontMetrics.descent - fontMetrics.ascent + config.lineSpacingPx)
        .coerceAtLeast(1f)
    private val paragraphSpacing = config.paragraphSpacingPx.coerceAtLeast(0f)
    private var lineHeight = baseLineHeight
    private var rubyReservePx = 0f
    private var rubyByStart: Map<Int, RubyPlacement> = emptyMap()
    private var styleLookup: ChapterStyleLookup = ChapterStyleLookup.EMPTY

    fun layout(chapter: TextChapter): TextChapter {
        rubyReservePx = RubyLayoutEngine.resolveRubyReservePx(
            baseTextSize = config.textSizePx,
            reserveBookRuby = reserveRubySpace,
            hasChapterRuby = chapter.rubySpans.isNotEmpty()
        )
        lineHeight = baseLineHeight + rubyReservePx
        rubyByStart = buildRubyPlacements(chapter.rubySpans)
        styleLookup = if (chapter.styleSpans.isEmpty()) ChapterStyleLookup.EMPTY else ChapterStyleLookup(chapter.styleSpans)
        val text = chapter.text
        if (text.isBlank()) {
            // 卷页（"第一部分 xxx"等）：标题在正文区内垂直居中显示一次，
            // 与参考实现 legado 的 emptyContent 标题排版一致。
            chapter.addPage(
                if (chapter.isVolume) buildVolumeTitlePage(chapter) else TextPage(
                    index = 0,
                    pageInChapter = 0,
                    chapterPageCount = 1,
                    chapterIndex = chapter.chapterIndex,
                    chapterSize = chapter.chaptersSize,
                    title = chapter.title,
                    text = "",
                    charStart = 0,
                    charEnd = 0
                )
            )
            return chapter
        }

        val pageLineGroups = mutableListOf<MutableList<TextLine>>()
        val pageStarts = mutableListOf<Int>()
        var currentLines = mutableListOf<TextLine>()
        var pageStart = 0
        // 章首标题现在由正文视图**自己绘制在同一块区域里**（不再是一个占高度的独立视图），
        // 所以排版必须把第一页的内容整体下移预留高度 —— 否则首行会压在标题上（真机已复现"上面字重叠"）。
        // 下移之后首页的下边界回到 visibleHeight（见 currentPageHeight），总占位仍是一屏。
        var y = firstPageReservePx
        var paragraphNum = 0

        /**
         * 填充一个不含图片标记的文字段 [segmentStart, segmentEnd)。
         * 缩进只给段首第一行；段末行视为段落结尾（便于朗读/选词分组）。
         */
        fun layoutTextSegment(
            paragraphNum: Int,
            paragraphStart: Int,
            segmentStart: Int,
            segmentEnd: Int
        ) {
            val sentenceStarts = chapter.sentenceStarts
            var blockStart = segmentStart
            while (blockStart < segmentEnd) {
                // 「句子不跨页」开启时才切句子块：以 cue 句子起点切块，一个句子块（可能多行）
                // 整体放入页面，放不下则整块推到下一页；句子块内部正常断行。
                // 关闭时 sentenceStarts 为空，块退化为整段 —— 此时不能再做"整块入页"判断，
                // 否则长段会把整页切掉、在页底部留下成片空白；应回到贪婪填满（行排满才翻页）。
                val usesSentenceBlocks = sentenceStarts.isNotEmpty()
                val blockEnd = if (usesSentenceBlocks) {
                    sentenceStarts.filter { it > blockStart && it < segmentEnd }.minOrNull() ?: segmentEnd
                } else {
                    segmentEnd
                }
                if (usesSentenceBlocks) {
                    // 预测量块高度（按当前行宽逐行模拟）
                    val blockLineCount = measureTextLines(text, blockStart, blockEnd)
                    if (currentLines.isNotEmpty() && y + blockLineCount * lineHeight > visibleHeight.toFloat()) {
                        pageLineGroups += currentLines
                        pageStarts += pageStart
                        pageStart = blockStart
                        currentLines = mutableListOf()
                        y = 0f
                    }
                }
                var lineStart = blockStart
                while (lineStart < blockEnd) {
                    val firstLine = lineStart == paragraphStart
                    val blockIndentEm = styleLookup.startIndentEmAt(lineStart)
                    val hasBorder = styleLookup.borderSidesAt(lineStart) != 0
                    val boxPadEm = if (hasBorder) 0.6f else 0f
                    val firstEm = if (firstLine) {
                        val cssFirst = styleLookup.firstLineIndentEmAt(lineStart)
                        when {
                            cssFirst != null -> cssFirst
                            blockIndentEm > 0f -> 0f
                            else -> null
                        }
                    } else {
                        0f
                    }
                    val indentWidth = if (firstEm == null) {
                        contentPaint.measureText(config.paragraphIndent) + config.textSizePx * boxPadEm
                    } else {
                        config.textSizePx * (blockIndentEm + boxPadEm + firstEm).coerceIn(0f, 6.5f)
                    }
                    val rightBoxPad = if (hasBorder) config.textSizePx * 0.6f else 0f
                    val count = contentPaint.breakText(
                        text,
                        lineStart,
                        blockEnd,
                        true,
                        (visibleWidth - indentWidth - rightBoxPad).coerceAtLeast(1f),
                        null
                    ).coerceAtLeast(1).let { count ->
                        val safeCount = fitBreakCountToLineWidth(
                            text = text,
                            start = lineStart,
                            paragraphEnd = blockEnd,
                            count = count,
                            startX = indentWidth
                        )
                        adjustBreakCountForZhLayout(text, lineStart, blockEnd, safeCount)
                    }
                    val lineEnd = (lineStart + count).coerceAtMost(blockEnd)
                    val lineText = text.substring(lineStart, lineEnd)
                    if (currentLines.isNotEmpty() && y + lineHeight > visibleHeight.toFloat()) {
                        // 兜底：超长句子块（超过一页）内部仍按行翻页
                        pageLineGroups += currentLines
                        pageStarts += pageStart
                        pageStart = lineStart
                        currentLines = mutableListOf()
                        y = 0f
                    }
                    val line = createLine(
                        text = lineText,
                        chapter = chapter,
                        paragraphNum = paragraphNum,
                        chapterPosition = lineStart,
                        pagePosition = max(0, lineStart - pageStart),
                        y = y,
                        isParagraphEnd = lineEnd >= segmentEnd,
                        startX = indentWidth
                    )
                    if (config.textFullJustify && !line.isParagraphEnd && lineEnd < blockEnd) {
                        justifyTextLine(line)
                    }
                    currentLines += line
                    y += lineHeight
                    lineStart = lineEnd
                }
                blockStart = blockEnd
            }
        }

        var paragraphStart = 0
        while (paragraphStart <= text.length) {
            val paragraphEnd = text.indexOf('\n', paragraphStart).let {
                if (it < 0) text.length else it
            }
            paragraphNum += 1
            var lineStart = paragraphStart
            if (lineStart == paragraphEnd) {
                y += paragraphSpacing
            }
            // 段落里可能嵌着图片标记（例如 EPUB 中 <p>文字<img>文字</p> 被归一化后
            // 标记与文字同段）。与参考实现 legado 的默认图片样式一致：按标记把段落
            // 切成若干文字段/图片段，图片始终独占一行、按比例缩放，而不是行内小图。
            var segmentStart = paragraphStart
            while (segmentStart < paragraphEnd) {
                val markerIndex = findNextBlockImageMarker(text, chapter, segmentStart, paragraphEnd)
                if (markerIndex < 0) {
                    layoutTextSegment(
                        paragraphNum = paragraphNum,
                        paragraphStart = paragraphStart,
                        segmentStart = segmentStart,
                        segmentEnd = paragraphEnd
                    )
                    break
                }
                if (markerIndex > segmentStart) {
                    layoutTextSegment(
                        paragraphNum = paragraphNum,
                        paragraphStart = paragraphStart,
                        segmentStart = segmentStart,
                        segmentEnd = markerIndex
                    )
                }
                val (imageWidth, imageHeight) = imageSize(chapter, markerIndex, visibleHeight.toFloat())
                if (currentLines.isNotEmpty() && y + imageHeight > visibleHeight.toFloat()) {
                    pageLineGroups += currentLines
                    pageStarts += pageStart
                    pageStart = markerIndex
                    currentLines = mutableListOf()
                    y = 0f
                }
                currentLines += createImageLine(
                    chapter = chapter,
                    chapterPosition = markerIndex,
                    pagePosition = max(0, markerIndex - pageStart),
                    y = y,
                    width = imageWidth,
                    height = imageHeight
                )
                y += imageHeight + paragraphSpacing
                segmentStart = markerIndex + 1
            }
            if (paragraphEnd == text.length) break
            y += paragraphSpacing
            paragraphStart = paragraphEnd + 1
        }
        if (currentLines.isNotEmpty()) {
            pageLineGroups += currentLines
            pageStarts += pageStart
        }

        pageLineGroups.forEachIndexed { index, lines ->
            // 底对齐只对纯文字页生效：图片行的绘制矩形使用 cross 坐标，
            // 而 justifyPageBottom 只平移 lineTop/lineBase/lineBottom，会把文字推进
            // 图片的绘制区域导致文字被图片盖住（吞字）。
            // 首页不再需要单独的可用高度：预留靠"内容下移"实现（见 y 起点与 currentPageHeight）。
            if (config.textBottomJustify && lines.none { line -> line.columns.any { it is ImageColumn } }) {
                justifyPageBottom(
                    lines,
                    availableHeight = visibleHeight.toFloat()
                )
            }
            val rangeStart = pageStarts.getOrElse(index) { 0 }.coerceIn(0, text.length)
            val rangeEnd = pageStarts.getOrNull(index + 1)
                ?.coerceIn(rangeStart, text.length)
                ?: text.length
            val page = TextPage(
                index = index,
                pageInChapter = index,
                chapterPageCount = pageLineGroups.size,
                chapterIndex = chapter.chapterIndex,
                chapterSize = chapter.chaptersSize,
                charStart = rangeStart,
                charEnd = rangeEnd,
                title = chapter.title,
                text = text.substring(rangeStart, rangeEnd.coerceIn(rangeStart, text.length))
            )
            lines.forEach { line ->
                val rebased = line.copy(
                    pagePosition = line.chapterPosition - page.charStart
                )
                rebased.columns.forEach { column ->
                    when (column) {
                        is TextColumn -> {
                            column.sourceStart -= page.charStart
                            column.sourceEnd -= page.charStart
                            column.rubySourceStart -= page.charStart
                            column.rubySourceEnd -= page.charStart
                        }
                        is ImageColumn -> {
                            column.sourceStart -= page.charStart
                            column.sourceEnd -= page.charStart
                        }
                    }
                }
                page.addLine(rebased)
            }
            page.height = page.lines.maxOfOrNull { it.crossEnd } ?: visibleHeight.toFloat()
            page.width = visibleWidth.toFloat()
            chapter.addPage(page)
        }
        return chapter
    }

    /**
     * 卷页（"第一部分 xxx"等）标题页：**只标记"这是一张标题页"**（title + isVolume），
     * 一行都不生成 —— 标题由绘制端 `ContentTextView` 按 `pageTitleStyle` 绘制
     *（大一号 + 加粗、水平居中、正文区垂直居中）。
     *
     * 旧实现还在这里用 titlePaint 折行、算 `totalHeight`、逐字量宽度做居中：绘制端
     * 按 `page.isVolume` 直接跳过所有行 ⇒ 那套算术一行都没人读，留着就是第二套近似（字号
     * 或折行规则一改就与真正画出来的标题不一致）。已删。
     */
    private fun buildVolumeTitlePage(chapter: TextChapter): TextPage {
        val page = TextPage(
            index = 0,
            pageInChapter = 0,
            chapterPageCount = 1,
            chapterIndex = chapter.chapterIndex,
            chapterSize = chapter.chaptersSize,
            title = chapter.title,
            text = chapter.title,
            charStart = 0,
            charEnd = 0
        )
        page.height = visibleHeight.toFloat()
        page.width = visibleWidth.toFloat()
        return page
    }

    private fun adjustBreakCountForZhLayout(text: String, start: Int, paragraphEnd: Int, count: Int): Int {
        if (!config.useZhLayout) return count
        if (count <= 1 || start + count >= paragraphEnd) return count
        val nextChar = text[start + count]
        return if (nextChar in noLineStartChars) count - 1 else count
    }

    private fun fitBreakCountToLineWidth(
        text: String,
        start: Int,
        paragraphEnd: Int,
        count: Int,
        startX: Float
    ): Int {
        val maxWidth = visibleWidth - startX
        if (maxWidth <= 1f) return 1
        var safeCount = count.coerceIn(1, paragraphEnd - start)
        while (safeCount > 1 && measuredLineWidth(text, start, start + safeCount) > maxWidth) {
            val previousIndex = text.offsetByCodePoints(start + safeCount, -1)
            safeCount = (previousIndex - start).coerceAtLeast(1)
        }
        return safeCount
    }

    private fun measuredLineWidth(text: String, start: Int, end: Int): Float {
        var width = 0f
        var index = start
        while (index < end) {
            val codePoint = text.codePointAt(index)
            val char = String(Character.toChars(codePoint))
            width += contentPaint.measureText(char) + config.letterSpacingPx
            index += char.length
        }
        return width
    }

    private fun justifyTextLine(line: TextLine) {
        val textColumns = line.columns.filterIsInstance<TextColumn>()
        if (textColumns.size <= 1) return
        val extra = visibleWidth - line.lineEnd
        if (extra <= 0f) return
        val gap = extra / (textColumns.size - 1)
        var offset = 0f
        textColumns.forEachIndexed { index, column ->
            column.start += offset
            column.end += offset
            if (index < textColumns.lastIndex) offset += gap
        }
    }

    /** 按当前行宽模拟断行，返回 [start, end) 需要的行数（句子块翻页预测量） */
    private fun measureTextLines(text: String, start: Int, end: Int): Int {
        var count = 0
        var cursor = start
        while (cursor < end) {
            val n = contentPaint.breakText(text, cursor, end, true, visibleWidth.toFloat(), null)
                .coerceAtLeast(1)
            cursor += n
            count += 1
        }
        return count
    }

    private fun justifyPageBottom(lines: MutableList<TextLine>, availableHeight: Float) {
        if (lines.size <= 1) return
        val lastBottom = lines.last().lineBottom
        val extra = availableHeight - lastBottom
        // 门判照 legado 的 TextPage.upLinesPosition()：**只有剩余不足一行**时才摊开行距。
        // 剩余 ≥ 一行 ⇒ 什么都不做（留白留在页底）——这也是 legado 对"章末页/短页"的行为，
        // 所以我们旧口径（剩余 > 一行时按 0.45 行摊开）才是异类：它把页内行距撑开，而跨页处永远是
        // 自然间距 ⇒ 两者看起来不一致。
        if (extra >= lineHeight) return
        // 分母用 size 而不是 size-1：后者会让最后一行正好落在 availableHeight（贴着裁剪边缘），
        // 真机表现就是"页底的字被切掉半截"。用 size ⇒ 最后一行下方恰好留出一个 gap 的余量（与行间距同源，
        // 不是魔法常数），同时页内每行只被摊到 extra/size（10 行时 ≤0.1 行，肉眼与跨页间距一致）。
        val gap = extra / lines.size
        var offset = 0f
        lines.forEachIndexed { index, line ->
            // 平移只有shift(dy) 一个入口（两份坐标一起动，见 TextLine.shift 的 KDoc）。
            line.shift(offset)
            if (index < lines.lastIndex) offset += gap
        }
        // 不变量自检（只在破的时候打一行）：本文件是"先定 page.height、再在页收尾时推低行位置"，
        // 两者很容易脱钩；脱钩的表现就是"页底字被吞 / 与下一页叠字"。
        val contentBottom = maxOf(
            lines.maxOfOrNull { line -> line.lineBottom } ?: 0f,
            lines.maxOfOrNull { line -> line.crossEnd } ?: 0f
        )
        if (contentBottom > availableHeight + 0.5f || contentBottom > visibleHeight + 0.5f) {
            logDebug(LAYOUT_LOG_TAG) {
                "bottomOverflow contentBottom=$contentBottom availableHeight=$availableHeight " +
                    "visibleHeight=$visibleHeight gap=$gap lines=${lines.size}"
            }
        }
    }

    private fun createLine(
        text: String,
        chapter: TextChapter,
        paragraphNum: Int,
        chapterPosition: Int,
        pagePosition: Int,
        y: Float,
        isParagraphEnd: Boolean,
        startX: Float
    ): TextLine {
        val line = TextLine(
            text = text,
            lineTop = y,
            lineBase = y + rubyReservePx - fontMetrics.ascent,
            lineBottom = y + lineHeight,
            crossStart = y,
            crossEnd = y + lineHeight,
            paragraphNum = paragraphNum,
            chapterPosition = chapterPosition,
            pagePosition = pagePosition,
            isParagraphEnd = isParagraphEnd,
            layoutMode = M9LayoutMode.HORIZONTAL,
            startX = startX,
            rubyReservePx = rubyReservePx,
            borderSides = styleLookup.borderSidesAt(chapterPosition)
        )
        if (text.trim() == EBOOK_HR_MARKER.toString()) {
            line.addColumn(
                DividerColumn(
                    start = 0f,
                    end = visibleWidth.toFloat(),
                    sourceStart = chapterPosition,
                    sourceEnd = chapterPosition + text.length
                )
            )
            return line
        }
        var x = startX
        var local = 0
        while (local < text.length) {
            val codePoint = text.codePointAt(local)
            val char = String(Character.toChars(codePoint))
            val sourceStart = chapterPosition + local
            val sourceEnd = sourceStart + char.length
            val advance = if (codePoint == EBOOK_IMAGE_MARKER.code) {
                val image = chapter.images[sourceStart]
                if (image == null) {
                    contentPaint.measureText(char) + config.letterSpacingPx
                } else {
                    // 行内图片：外字（isInline）按 1em 方块占位，其余按行高和宽高比缩放。
                    val inlineWidth = if (image.isInline) {
                        config.textSizePx
                    } else {
                        inlineImageWidth(
                            image = image,
                            lineHeight = line.height,
                            availableWidth = (visibleWidth - x).coerceAtLeast(1f)
                        )
                    }
                    line.addColumn(
                        ImageColumn(
                            start = x,
                            end = (x + inlineWidth).coerceAtMost(visibleWidth.toFloat()),
                            image = image,
                            width = inlineWidth,
                            height = line.height,
                            sourceStart = sourceStart,
                            sourceEnd = sourceEnd
                        )
                    )
                    inlineWidth
                }
            } else {
                val fontScale = styleLookup.fontScaleAt(sourceStart)
                val width = contentPaint.measureText(char) * fontScale + config.letterSpacingPx
                val ruby = rubyByStart[sourceStart]
                val rubyStart = ruby?.absoluteStart ?: sourceStart
                val rubyEnd = ruby?.absoluteEnd ?: sourceEnd
                line.addColumn(
                    TextColumn(
                        start = x,
                        end = x + width,
                        charData = char,
                        sourceStart = sourceStart,
                        sourceEnd = sourceEnd,
                        rubyText = ruby?.text,
                        rubySourceStart = rubyStart,
                        rubySourceEnd = rubyEnd,
                        rubySpan = ruby?.span,
                        isBold = styleLookup.isBoldAt(sourceStart),
                        isItalic = styleLookup.isItalicAt(sourceStart),
                        isUnderline = styleLookup.isUnderlineAt(sourceStart),
                        isStrikethrough = styleLookup.isStrikethroughAt(sourceStart),
                        emphasisMark = styleLookup.emphasisMarkAt(sourceStart),
                        fontScale = fontScale,
                        linkTarget = chapter.linkSpans
                            .firstOrNull { sourceStart in it.start until it.end }
                            ?.toTarget()
                    )
                )
                width
            }
            x += advance
            local += char.length
        }
        if (styleLookup.isAlignEndAt(chapterPosition)) {
            val delta = (visibleWidth - x).coerceAtLeast(0f)
            if (delta > 0f) {
                line.columns.forEach { col ->
                    col.start += delta
                    col.end += delta
                }
            }
        }
        return line
    }

    private fun createImageLine(
        chapter: TextChapter,
        chapterPosition: Int,
        pagePosition: Int,
        y: Float,
        width: Float,
        height: Float
    ): TextLine {
        val imageStart = ((visibleWidth - width) / 2f).coerceAtLeast(0f)
        val imageEnd = (imageStart + width).coerceAtMost(visibleWidth.toFloat())
        val line = TextLine(
            text = EBOOK_IMAGE_MARKER.toString(),
            lineTop = y,
            lineBase = y + height,
            lineBottom = y + height,
            crossStart = y,
            crossEnd = y + height,
            paragraphNum = 0,
            chapterPosition = chapterPosition,
            pagePosition = pagePosition,
            isParagraphEnd = true,
            layoutMode = M9LayoutMode.HORIZONTAL,
            startX = 0f
        )
        chapter.images[chapterPosition]?.let { image ->
            line.addColumn(
                ImageColumn(
                    start = imageStart,
                    end = imageEnd,
                    image = image,
                    width = width,
                    height = height,
                    sourceStart = chapterPosition,
                    sourceEnd = chapterPosition + 1
                )
            )
        }
        return line
    }

    /**
     * 独立段落图片的显示尺寸：按原图比例缩放到铺满可用区域（允许放大，见
     * [fitReaderStandaloneImageSize]）。返回 (width, height)。
     * [availableHeight] 为当前页可用高度（首页需扣除章节标题预留）。
     */
    private fun imageSize(
        chapter: TextChapter,
        chapterPosition: Int,
        availableHeight: Float
    ): Pair<Float, Float> {
        val image = chapter.images[chapterPosition] ?: return lineHeight * 4f to visibleWidth.toFloat()
        val bounds = image.readBytes()?.let(::decodeBitmapBounds)
        val sourceWidth = bounds?.width?.toFloat()?.takeIf { it > 0f } ?: return lineHeight * 4f to visibleWidth.toFloat()
        val sourceHeight = bounds?.height?.toFloat()?.takeIf { it > 0f } ?: return lineHeight * 4f to visibleWidth.toFloat()
        return fitReaderStandaloneImageSize(
            sourceWidth = sourceWidth,
            sourceHeight = sourceHeight,
            maxWidth = visibleWidth.toFloat(),
            maxHeight = availableHeight
        )
    }

    /**
     * 行内图片宽度：以行高为基准按图片宽高比缩放，保证不变形，也不超出剩余行宽。
     */
    private fun inlineImageWidth(image: EbookImageRef, lineHeight: Float, availableWidth: Float): Float {
        val bounds = image.readBytes()?.let(::decodeBitmapBounds)
        val sourceWidth = bounds?.width?.toFloat()?.takeIf { it > 0f }
        val sourceHeight = bounds?.height?.toFloat()?.takeIf { it > 0f }
        if (sourceWidth == null || sourceHeight == null) return lineHeight
        return (lineHeight * sourceWidth / sourceHeight)
            .coerceAtLeast(lineHeight)
            .coerceAtMost(availableWidth)
    }

    private companion object {
        private val noLineStartChars = setOf(
            '、', '。', '，', '．', '：', '；', '！', '？',
            '）', ')', ']', '】', '}', '』', '」', '》',
            '…', '—', '～'
        )
    }
}
