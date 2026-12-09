package moe.tekuza.m9player.legado.reader.provider

import moe.tekuza.m9player.isReaderChar
import moe.tekuza.m9player.legado.reader.M9LayoutMode
import moe.tekuza.m9player.EbookDocument
import moe.tekuza.m9player.legado.reader.M9ReadBookConfig
import moe.tekuza.m9player.legado.reader.entities.TextChapter
import moe.tekuza.m9player.legado.reader.entities.TextPage

/**
 * Counts "reader characters" (digits, Latin letters, kana and CJK ideographs) in the given range,
 * excluding punctuation, whitespace, ruby/HTML residue and other non-matchable code points.
 * Counts Unicode code points, so surrogate pairs (e.g. 𛿠) count as one character.
 */
internal fun String.readerCharCount(fromIndex: Int = 0, toIndex: Int = length): Int {
    var count = 0
    var index = fromIndex.coerceIn(0, length)
    val end = toIndex.coerceIn(index, length)
    while (index < end) {
        val codePoint = Character.codePointAt(this, index)
        if (codePoint.isReaderChar()) count += 1
        index += Character.charCount(codePoint)
    }
    return count
}

internal fun shouldReserveBookRubySpace(document: EbookDocument, showRubyText: Boolean): Boolean {
    val hasEmphasis = document.chapters.any { chapter ->
        chapter.styleSpans.any { it.emphasisMark.isNotEmpty() }
    }
    if (hasEmphasis) return true
    return showRubyText && document.chapters.any { it.rubySpans.isNotEmpty() }
}

internal class TextPageFactory(
    private val config: M9ReadBookConfig,
    private val emptyPageText: String,
    /** 句尾处理（句子不跨页）：按章节索引的句子起点集合（章节坐标） */
    private val sentenceStartsByChapter: Map<Int, Set<Int>> = emptyMap(),
    /** 句尾处理（句子不跨页）：按章节索引的句子结尾集合（章节坐标） */
    private val sentenceEndsByChapter: Map<Int, Set<Int>> = emptyMap(),
    /**
     * 竖排章首标题的**上留白**（px，来源 = `PageView.bodyTitleTopSpacingDp`）。
     * 绘制侧把标题列顶放在 `paddingTop + 上留白`（`ContentTextView.drawVerticalBodyTitle`），
     * 所以测量侧算"一列能放几个字"时必须从正文区高度里扣掉同一份留白，否则会多留列宽。
     */
    private val titleTopSpacingPx: Float = 0f
) {
    fun createPages(
        document: EbookDocument,
        contentWidthPx: Int,
        contentHeightPx: Int,
        firstPageReservePx: Float = 0f
    ): List<TextPage> {
        val reserveRubySpace = shouldReserveBookRubySpace(document, config.showRubyText)
        val chapters = document.chapters.mapIndexed { index, _ ->
            layoutChapter(document, index, contentWidthPx, contentHeightPx, firstPageReservePx, reserveRubySpace)
        }
        val allPages = chapters.flatMap { it.pages }.ifEmpty {
            listOf(
                TextPage(
                    index = 0,
                    pageInChapter = 0,
                    chapterPageCount = 1,
                    globalIndex = 0,
                    totalPages = 1,
                    chapterIndex = 0,
                    chapterSize = 1,
                    title = document.title,
                    text = emptyPageText,
                    charStart = 0,
                    charEnd = 0
                )
            )
        }
        return assignGlobalPageNumbers(allPages, document, contentWidthPx, contentHeightPx)
    }

    /**
     * 页脚/进度的"总章数"口径覆盖：模拟阅读下应传"已解锁章数"，与目录、进度条一致
     *（legado 也是把 simulatedChapterSize 当 chapterSize 传进排版）；为空表示用真实章数。
     */
    var chapterCountOverride: Int? = null

    fun createChapterPages(
        document: EbookDocument,
        chapterIndex: Int,
        contentWidthPx: Int,
        contentHeightPx: Int,
        firstPageReservePx: Float = 0f
    ): List<TextPage> {
        val safeIndex = chapterIndex.coerceIn(0, document.chapters.lastIndex.coerceAtLeast(0))
        val reserveRubySpace = shouldReserveBookRubySpace(document, config.showRubyText)
        val pages = document.chapters.getOrNull(safeIndex)
            ?.let { layoutChapter(document, safeIndex, contentWidthPx, contentHeightPx, firstPageReservePx, reserveRubySpace).pages }
            .orEmpty()
        return assignGlobalPageNumbers(
            pages.ifEmpty {
                listOf(
                    TextPage(
                        index = 0,
                        pageInChapter = 0,
                        chapterPageCount = 1,
                        globalIndex = 0,
                        totalPages = 1,
                        chapterIndex = safeIndex,
                        chapterSize = chapterCountOverride ?: document.chapters.size.coerceAtLeast(1),
                        title = document.title,
                        text = emptyPageText,
                        charStart = 0,
                        charEnd = 0
                    )
                )
            },
            document,
            contentWidthPx,
            contentHeightPx
        )
    }

    private fun layoutChapter(
        document: EbookDocument,
        index: Int,
        contentWidthPx: Int,
        contentHeightPx: Int,
        firstPageReservePx: Float,
        reserveRubySpace: Boolean
    ): TextChapter {
        val chapter = document.chapters[index]
        val effectiveIsVolume = chapter.isVolume && chapter.text.isBlank() && chapter.images.isEmpty()
        val textChapter = TextChapter(
            chapterIndex = index,
            title = chapter.title,
            text = chapter.text,
            chaptersSize = chapterCountOverride ?: document.chapters.size,
            images = chapter.images,
            rubySpans = if (config.showRubyText) chapter.rubySpans else emptyList(),
            styleSpans = chapter.styleSpans,
            linkSpans = chapter.linkSpans,
            isVolume = effectiveIsVolume,
            sentenceStarts = sentenceStartsByChapter[index] ?: emptySet(),
            sentenceEnds = sentenceEndsByChapter[index] ?: emptySet()
        )
        // 竖排：预留量的是**宽度**（标题占几列 × 列宽），不是高度。调用方按横排口径量出来的
        // firstPageReservePx > 0 只表示"本章有章首标题"，这里换成竖排自己的量法（=0 仍表示不显示标题）。
        // 列长扣掉标题上留白：绘制侧标题列顶 = 上留白（画布已按 paddingTop 平移，见 ContentTextView），
        // 两侧必须是同一个"可用列长"，否则测量会多算出一列。
        val reserveForLayout = when (config.layoutMode) {
            M9LayoutMode.VERTICAL ->
                if (firstPageReservePx > 0f) {
                    VerticalTextChapterLayout.titleColumnReserve(
                        config,
                        chapter.title,
                        (contentHeightPx - titleTopSpacingPx).coerceAtLeast(1f)
                    ).toFloat()
                } else {
                    0f
                }
            M9LayoutMode.HORIZONTAL -> firstPageReservePx
        }
        val laidOut = when (config.layoutMode) {
            M9LayoutMode.HORIZONTAL -> TextChapterLayout(
                config, contentWidthPx, contentHeightPx, reserveForLayout, reserveRubySpace
            ).layout(textChapter)
            M9LayoutMode.VERTICAL -> VerticalTextChapterLayout(
                config, contentWidthPx, contentHeightPx, reserveForLayout, reserveRubySpace
            ).layout(textChapter)
        }
        // 每页都盖上"自己是怎么排出来的"：卷页没有行，绘制端只能靠这个标记决定标题走竖排还是横排。
        laidOut.pages.forEach { page ->
            page.layoutMode = config.layoutMode
            if (effectiveIsVolume) page.isVolume = true
        }
        return laidOut
    }

    private fun assignGlobalPageNumbers(
        pages: List<TextPage>,
        document: EbookDocument,
        contentWidthPx: Int,
        contentHeightPx: Int
    ): List<TextPage> {
        val total = pages.size.coerceAtLeast(1)
        val chapterCount = document.chapters.size.coerceAtLeast(1)
        val chapterSemanticOffsets = IntArray(chapterCount)
        var semanticTotal = 0
        document.chapters.forEachIndexed { index, chapter ->
            chapterSemanticOffsets[index] = semanticTotal
            semanticTotal += chapter.text.readerCharCount()
        }
        val rawCursor = IntArray(chapterCount)
        val semanticCursor = IntArray(chapterCount)
        return pages.mapIndexed { index, page ->
            page.globalIndex = index
            page.totalPages = total
            val chapterIndex = page.chapterIndex.takeIf { it in 0 until chapterCount } ?: 0
            val chapterText = document.chapters.getOrNull(chapterIndex)?.text.orEmpty()
            val pageStart = page.charStart.coerceIn(0, chapterText.length)
            val pageEnd = page.charEnd.coerceIn(pageStart, chapterText.length)
            val gapChars = if (pageStart >= rawCursor[chapterIndex]) {
                chapterText.readerCharCount(rawCursor[chapterIndex], pageStart)
            } else {
                0
            }
            val pageChars = chapterText.readerCharCount(pageStart, pageEnd)
            val chapterBase = chapterSemanticOffsets[chapterIndex]
            page.documentCharStart = chapterBase + semanticCursor[chapterIndex] + gapChars
            page.documentCharEnd = page.documentCharStart + pageChars
            page.documentCharCount = semanticTotal
            rawCursor[chapterIndex] = pageEnd
            semanticCursor[chapterIndex] += gapChars + pageChars
            if (page.height <= 0f) page.height = contentHeightPx.toFloat()
            if (page.width <= 0f) page.width = contentWidthPx.toFloat()
            page
        }
    }
}
