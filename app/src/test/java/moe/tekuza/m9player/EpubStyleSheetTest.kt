package moe.tekuza.m9player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.ZipFile

class EpubStyleSheetTest {
    private val sampleCss = """
        @page { margin-top: 5pt; margin-bottom: 5pt; }
        /* comment */
        .bold { font-weight: bold; }
        .gothic { font-family: sans-serif; font-weight: bold; }
        .none { display: none; font-weight: bold; }
        .gaiji { display: inline-block; height: 1em; width: 1em; }
        .tcy { -webkit-text-combine: horizontal; text-combine: horizontal; }
        .jitsuki { text-align: end; }
        .small { font-size: 0.83333em; }
        .large { font-size: 1.29167em; font-weight: bold; }
        .huge { font-size: 3em; }
        .tiny { font-size: 0.3em; }
    """.trimIndent()

    @Test
    fun parsesCssRulesAndSpecificity() {
        val sheet = EpubStyleSheet.parse(sampleCss)

        assertEquals(true, sheet.resolve("span", "gothic").bold)
        assertEquals(true, sheet.resolve("b").bold)
        assertEquals(true, sheet.resolve("strong").bold)
        assertEquals(false, sheet.resolve("b", "", "font-weight: normal").bold)
        assertEquals(true, sheet.resolve("h1", "none").hidden)
        assertEquals(true, sheet.resolve("img", "gaiji").inlineImage)
        assertNull(sheet.resolve("img", "calibre2").inlineImage)
        assertEquals(true, sheet.resolve("span", "tcy").tcy)
        assertEquals(true, sheet.resolve("p", "jitsuki").alignEnd)
        assertEquals(0.83333f, sheet.resolve("span", "small").fontScale!!, 0.001f)
        assertEquals(1.29167f, sheet.resolve("span", "large").fontScale!!, 0.001f)
        assertEquals(1.4f, sheet.resolve("span", "huge").fontScale!!, 0.001f)
        assertEquals(0.75f, sheet.resolve("span", "tiny").fontScale!!, 0.001f)
    }

    @Test
    fun stripsDisplayNoneAndExtractsNestedStyleSpans() {
        val sheet = EpubStyleSheet.parse(sampleCss)
        val html = """
            <h1 class="none">第一夜<br/>トラウマを否定せよ</h1>
            <p><span class="gothic">哲人</span> <span class="bold">世界は<span class="tcy">18</span>歳</span></p>
            <p class="jitsuki">古賀史健</p>
        """.trimIndent()

        val preprocessed = preprocessStyledHtml(html, sheet)
        assertFalse("display:none text must be stripped", preprocessed.html.contains("トラウマを否定せよ"))

        val plain = preprocessed.html.replace(Regex("<[^>]+>"), "")
        val parsed = plain.parseRubyAndStyleMarkers(
            styles = preprocessed.styles,
            links = preprocessed.links,
            anchors = preprocessed.anchors,
        )
        val text = parsed.text
        val lookup = ChapterStyleLookup(parsed.styleSpans)

        val tetsujinStart = text.indexOf("哲人")
        assertTrue(tetsujinStart >= 0)
        assertTrue(lookup.isBoldAt(tetsujinStart))
        assertTrue(lookup.isBoldAt(tetsujinStart + 1))

        val eighteenStart = text.indexOf("18")
        assertTrue(eighteenStart >= 0)
        assertTrue(lookup.isBoldAt(eighteenStart))
        assertEquals(eighteenStart + 2, lookup.tcyEndAt(eighteenStart))

        val authorStart = text.indexOf("古賀史健")
        assertTrue(authorStart >= 0)
        assertTrue(lookup.isAlignEndAt(authorStart))
    }

    @Test
    fun inlineGaijiDoesNotTriggerCrossedImageStop() {
        val chapters = listOf(
            EbookChapter(
                title = "Ch1",
                text = "前文${EBOOK_IMAGE_MARKER}後文",
                images = mapOf(
                    2 to EbookImageRef(
                        path = "images/00008.gif",
                        altText = "",
                        mediaType = "image/gif",
                        isInline = true,
                    ),
                ),
            ),
        )
        val crossed = findCrossedEbookImage(
            chapters = chapters,
            previousMatch = EbookCueMatch(cueIndex = 0, chapterIndex = 0, rawStart = 0, rawEnd = 2),
            currentMatch = EbookCueMatch(cueIndex = 1, chapterIndex = 0, rawStart = 3, rawEnd = 5),
        )
        assertNull("Inline gaiji should not pause audiobook playback", crossed)
    }

    @Test
    fun parsesRealKirawareruYukiStylesheetAndXhtml() {
        val epub = File("../third_party/123/嫌われる勇気.epub")
        if (!epub.isFile) return
        ZipFile(epub).use { zip ->
            val css = zip.getEntry("stylesheet.css")?.let {
                zip.getInputStream(it).readBytes().toString(Charsets.UTF_8)
            }.orEmpty()
            val sheet = EpubStyleSheet.parse(css)
            assertEquals(true, sheet.resolve("span", "gothic").bold)
            assertEquals(true, sheet.resolve("span", "bold").bold)
            assertEquals(true, sheet.resolve("h1", "none").hidden)
            assertEquals(true, sheet.resolve("img", "gaiji").inlineImage)
            assertEquals(true, sheet.resolve("span", "tcy").tcy)
            assertEquals(true, sheet.resolve("p", "jitsuki").alignEnd)

            var boldSpanCount = 0
            var tcySpanCount = 0
            var alignEndCount = 0
            var topBottomBorderCount = 0
            var hangingIndentCount = 0
            var hrCount = 0
            var hiddenCount = 0
            zip.entries().asSequence()
                .filter { it.name.endsWith(".xhtml") || it.name.endsWith(".html") }
                .forEach { entry ->
                    val xhtml = zip.getInputStream(entry).readBytes().toString(Charsets.UTF_8)
                    val body = Regex("(?is)<body[^>]*>(.*?)(?:</body>|$)")
                        .find(xhtml)?.groupValues?.getOrNull(1) ?: return@forEach
                    if (body.contains("""class="none"""")) hiddenCount++
                    hrCount += Regex("(?i)<hr\\b[^>]*>").findAll(body).count()
                    val pre = preprocessStyledHtml(body, sheet)
                    val stripped = pre.html.replace(Regex("<[^>]+>"), "")
                    val spans = stripped.parseRubyAndStyleMarkers(
                        styles = pre.styles,
                        links = pre.links,
                        anchors = pre.anchors,
                    ).styleSpans
                    boldSpanCount += spans.count { it.bold }
                    tcySpanCount += spans.count { it.tcy }
                    alignEndCount += spans.count { it.alignEnd }
                    topBottomBorderCount += spans.count {
                        it.borderSides == (EPUB_BORDER_TOP or EPUB_BORDER_BOTTOM)
                    }
                    hangingIndentCount += spans.count { it.startIndentEm > 0f && (it.firstLineIndentEm ?: 0f) < 0f }
                }
            assertTrue("Expected >1500 bold spans in 嫌われる勇気.epub, got $boldSpanCount", boldSpanCount > 1500)
            assertTrue("Expected >70 tcy spans in 嫌われる勇気.epub, got $tcySpanCount", tcySpanCount > 70)
            assertEquals("Expected 2 jitsuki paragraphs in 嫌われる勇気.epub", 2, alignEndCount)
            assertEquals("Expected 1 top+bottom bordered div.figure1 in 嫌われる勇気.epub", 1, topBottomBorderCount)
            assertTrue("Expected >=9 hanging indent paragraphs in 嫌われる勇気.epub, got $hangingIndentCount", hangingIndentCount >= 9)
            assertEquals("Expected 2 <hr> dividers in 嫌われる勇気.epub", 2, hrCount)
            assertEquals("Expected 6 files with h1.none", 6, hiddenCount)
        }
    }

    @Test
    fun filenameStyleXhtmlFallbackTitlesMergeIntoAdjacentChapters() {
        val chapters = listOf(
            EbookChapter(
                title = "嫌われる勇気",
                text = "表紙テキスト",
                sourcePath = "text/part0000_split_000.html",
                titleFromMarkup = true,
            ),
            EbookChapter(
                title = "foreword.xhtml",
                text = "まえがき本文",
                sourcePath = "text/part0002.html",
                titleFromMarkup = false,
            ),
            EbookChapter(
                title = "第一夜トラウマを否定せよ",
                text = "第一夜本文",
                sourcePath = "text/part0005_split_000.html",
                titleFromMarkup = true,
            ),
            EbookChapter(
                title = "ch1.xhtml",
                text = "第一夜つづき",
                sourcePath = "text/part0005_split_001.html",
                titleFromMarkup = false,
            ),
        )
        val merged = mergeSpinePartsIntoChapters(chapters)
        assertEquals(listOf("嫌われる勇気", "第一夜トラウマを否定せよ"), merged.map { it.title })
        assertTrue(merged[0].text.contains("まえがき本文"))
        assertTrue(merged[1].text.contains("第一夜つづき"))
    }

    @Test
    fun coverImagePlusForewordDoesNotSwallowTocChapter() {
        val chapters = listOf(
            EbookChapter(
                title = "嫌われる勇気",
                text = EBOOK_IMAGE_MARKER.toString(),
                sourcePath = "text/part0000_split_000.html",
                images = mapOf(
                    0 to EbookImageRef(path = "cover.jpg", altText = "", mediaType = "image/jpeg")
                ),
                titleFromMarkup = true,
            ),
            EbookChapter(
                title = "foreword.xhtml",
                text = "まえがき",
                sourcePath = "text/part0002.html",
                titleFromMarkup = false,
            ),
            EbookChapter(
                title = "foreword2.xhtml",
                text = "扉の先へと進みましょう",
                sourcePath = "text/part0003_split_001.html",
                titleFromMarkup = false,
            ),
            EbookChapter(
                title = "目次",
                text = "第一夜 トラウマを否定せよ",
                sourcePath = "text/part0004.html",
                titleFromMarkup = true,
            ),
            EbookChapter(
                title = "第一夜トラウマを否定せよ",
                text = "知られざる第三の巨頭",
                sourcePath = "text/part0005_split_000.html",
                titleFromMarkup = true,
            ),
        )
        val merged = mergeSpinePartsIntoChapters(chapters)
        assertEquals(listOf("嫌われる勇気", "目次", "第一夜トラウマを否定せよ"), merged.map { it.title })
        assertTrue(merged[0].text.contains("扉の先へと進みましょう"))
        assertFalse(merged[0].text.contains("第一夜"))
        assertEquals("第一夜 トラウマを否定せよ", merged[1].text)
    }

    @Test
    fun hiddenTitleAnchorPagePlusCoverAndForewordDoNotSwallowTocChapter() {
        val chapters = listOf(
            // 模拟 part0000_split_000.html：有目录条目「嫌われる勇気」，但正文仅含 display:none 标题
            EbookChapter(
                title = "嫌われる勇気",
                text = "",
                sourcePath = "text/part0000_split_000.html",
                titleFromMarkup = true,
            ),
            EbookChapter(
                title = "cover.xhtml",
                text = EBOOK_IMAGE_MARKER.toString(),
                sourcePath = "text/part0000_split_001.html",
                images = mapOf(
                    0 to EbookImageRef(path = "cover.jpg", altText = "", mediaType = "image/jpeg")
                ),
                titleFromMarkup = false,
            ),
            EbookChapter(
                title = "foreword.xhtml",
                text = "まえがき",
                sourcePath = "text/part0002.html",
                titleFromMarkup = false,
            ),
            EbookChapter(
                title = "foreword2.xhtml",
                text = "扉の先へと進みましょう",
                sourcePath = "text/part0003_split_001.html",
                titleFromMarkup = false,
            ),
            EbookChapter(
                title = "目次",
                text = "第一夜 トラウマを否定せよ",
                sourcePath = "text/part0004.html",
                titleFromMarkup = true,
            ),
            EbookChapter(
                title = "第一夜トラウマを否定せよ",
                text = "知られざる第三の巨頭",
                sourcePath = "text/part0005_split_000.html",
                titleFromMarkup = true,
            ),
        )
        val merged = mergeSpinePartsIntoChapters(chapters)
        assertEquals(listOf("嫌われる勇気", "目次", "第一夜トラウマを否定せよ"), merged.map { it.title })
        assertTrue(merged[0].text.contains("扉の先へと進みましょう"))
        assertFalse(merged[0].text.contains("第一夜"))
        assertEquals("第一夜 トラウマを否定せよ", merged[1].text)
    }

    @Test
    fun extractsInternalEpubLinksAndResolvesTargetChapter() {
        val html = """
            <ol>
                <li><a href="part0005_split_003.html#sigil_toc_id_2">知られざる「第三の巨頭」</a></li>
                <li><a href="https://example.com">外部リンク</a></li>
            </ol>
        """.trimIndent()
        val pre = preprocessStyledHtml(html, EpubStyleSheet.EMPTY, htmlBasePath = "text")
        assertEquals(1, pre.links.size)
        val target = pre.links.values.first()
        assertEquals("text/part0005_split_003.html", target.targetPath)
        assertEquals("sigil_toc_id_2", target.fragment)

        val chapters = listOf(
            EbookChapter(title = "目次", text = "...", sourcePath = "text/part0004.html"),
            EbookChapter(
                title = "知られざる「第三の巨頭」",
                text = "前置き\n見出し本文",
                sourcePath = "text/part0005_split_003.html",
                anchorOffsets = mapOf("sigil_toc_id_2" to 4),
            ),
        )
        assertEquals(1, resolveInternalLinkChapterIndex(chapters, target))
        assertEquals(
            ResolvedEpubLink(chapterIndex = 1, charOffset = 4),
            resolveInternalLinkDestination(chapters, target, currentChapterIndex = 0),
        )
        // 同文件内锚点跳转（如脚注 #fn1）
        val sameFileChapters = listOf(
            EbookChapter(
                title = "Ch1",
                text = "本文注釈先",
                sourcePath = "text/ch1.html",
                anchorOffsets = mapOf("fn1" to 2),
            ),
        )
        assertEquals(
            ResolvedEpubLink(chapterIndex = 0, charOffset = 2),
            resolveInternalLinkDestination(
                sameFileChapters,
                EbookLinkTarget(targetPath = "", fragment = "fn1"),
                currentChapterIndex = 0,
            ),
        )
    }

    @Test
    fun parsesEmphasisItalicUnderlineStrikethroughAndAnchors() {
        val css = """
            .sesame { -epub-text-emphasis-style: filled sesame; }
            .circle { text-emphasis: open circle; }
            .custom { -webkit-text-emphasis-style: '・'; }
            .ital { font-style: italic; }
            .deco { text-decoration: underline line-through; }
        """.trimIndent()
        val sheet = EpubStyleSheet.parse(css)
        assertEquals("\uFE45", sheet.resolve("span", "sesame").emphasisMark)
        assertEquals("\u25CB", sheet.resolve("span", "circle").emphasisMark)
        assertEquals("・", sheet.resolve("span", "custom").emphasisMark)
        assertEquals(true, sheet.resolve("i").italic)
        assertEquals(true, sheet.resolve("em").italic)
        assertEquals(true, sheet.resolve("u").underline)
        assertEquals(true, sheet.resolve("s").strikethrough)
        assertEquals(true, sheet.resolve("del").strikethrough)
        assertEquals(true, sheet.resolve("span", "deco").underline)
        assertEquals(true, sheet.resolve("span", "deco").strikethrough)

        val html = """<p id="p1"><span class="sesame">強調</span><em>斜体</em><u>下線</u><s>取消</s></p>"""
        val pre = preprocessStyledHtml(html, sheet)
        assertEquals("p1", pre.anchors.values.first())
        val plain = pre.html.replace(Regex("<[^>]+>"), "")
        val parsed = plain.parseRubyAndStyleMarkers(
            styles = pre.styles,
            links = pre.links,
            anchors = pre.anchors,
        )
        val text = parsed.text
        assertEquals(0, parsed.anchorOffsets["p1"])
        val lookup = ChapterStyleLookup(parsed.styleSpans)
        assertEquals("\uFE45", lookup.emphasisMarkAt(text.indexOf("強")))
        assertTrue(lookup.isItalicAt(text.indexOf("斜")))
        assertTrue(lookup.isUnderlineAt(text.indexOf("下")))
        assertTrue(lookup.isStrikethroughAt(text.indexOf("取")))
    }

    @Test
    fun volumeAnchorMergedWithImagesAndIntroClearsIsVolume() {
        val chapters = listOf(
            EbookChapter(
                title = "目次",
                text = "第一夜 トラウマを否定せよ",
                sourcePath = "text/part0004.html",
                titleFromMarkup = true,
            ),
            // 模拟 part0005_split_000.html：仅含 display:none 标题且目录带子条目（isGroup=true, isVolume=true）
            EbookChapter(
                title = "第一夜トラウマを否定せよ",
                text = "",
                sourcePath = "text/part0005_split_000.html",
                isVolume = true,
                isGroup = true,
                titleFromMarkup = true,
            ),
            EbookChapter(
                title = "ch1.xhtml",
                text = EBOOK_IMAGE_MARKER.toString(),
                sourcePath = "text/part0005_split_001.html",
                images = mapOf(
                    0 to EbookImageRef(path = "images/00004.jpeg", altText = "", mediaType = "image/jpeg")
                ),
                titleFromMarkup = false,
            ),
            EbookChapter(
                title = "ch1.xhtml",
                text = "${EBOOK_IMAGE_MARKER}\n\n書斎に入ると青年は腰をかけた。",
                sourcePath = "text/part0005_split_002.html",
                images = mapOf(
                    0 to EbookImageRef(path = "images/00005.jpeg", altText = "", mediaType = "image/jpeg")
                ),
                titleFromMarkup = false,
            ),
        )
        val merged = mergeSpinePartsIntoChapters(chapters)
        assertEquals(listOf("目次", "第一夜トラウマを否定せよ"), merged.map { it.title })
        val night1 = merged[1]
        assertFalse("Merged chapter with images/text must not remain isVolume=true", night1.isVolume)
        assertTrue("TOC group flag should be preserved", night1.isGroup)
        assertEquals(2, night1.images.size)
        assertTrue(night1.text.contains("書斎に入ると青年は腰をかけた。"))
    }
}
