package moe.tekuza.m9player

import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.charset.StandardCharsets

/*
 * 解析结果的落盘缓存。
 *
 * 背景（实测，模拟机）：`loadEpubDocumentFromCache` 花 **571ms**（20 章 / 19 图）——"解压条目"的缓存
 * 已经命中（`EpubReaderCacheStore`），慢的是**每次启动都重新把 HTML 转成正文并分章**。把这一步的结果
 * 落盘后，第二次打开可以直接读回来（目标 <100ms）。
 *
 * 设计要点：
 * - 正文走**每章一个纯文本文件**（避免给整本书做 JSON 转义，读写都便宜）；
 * - 元数据（章名/层级/图片/ruby）走 TSV（比 JSON 快得多，ruby 多的书差别明显）；
 * - 列表类字段用 TSV 行 + `\\t`/`\\n` 转义；
 * - **失败安全**：写完后立刻回读并与内存中的文档比对指纹（章数、每章字数、图片数、ruby 数、层级/卷标记），
 *   任何不一致就删掉缓存、退回内存里这份解析结果。这样将来实体加字段忘了同步，最坏也只是"缓存不生效"，
 *   不会读出错误的书。
 */
/**
 * 解析缓存的**结构版本**：解析逻辑或落盘结构一有变化就必须 +1。
 * 别指望 stamp 里的条目缓存版本兜住它 —— 那只在"重新解包"时才变；回读指纹也只自检
 * "缓存 vs 它自己的 manifest"，同样发现不了逻辑变化。这个常量是唯一的显式作废开关。
 */
private const val EPUB_DOC_CACHE_VERSION = 11
private const val EPUB_DOC_DIR = "reader_doc_v1"
private const val EPUB_DOC_MANIFEST = "manifest.json"

/** 与 EbookReaderCore 里的 tag 同名（那里的是文件私有），日志仍归到同一个 tag 下便于过滤。 */
private const val DOC_CACHE_LOG_TAG = "EbookReaderCore"

/**
 * 解析缓存的失效键：条目缓存目录里 `reader_index.json` 的文本指纹 + charset + 章节详细度 + 版本。
 * 条目缓存因换书/换 charset 而重建时这个值就变 ⇒ 解析缓存自然失效（不必额外读源文件 mtime）。
 * 读不到 index 时返回 null ⇒ 完全不用解析缓存（宁可不省时间，也不能读错书）。
 *
 * **章节详细度必须在这个键里**：切档会改变分章结果（同一个文件从"一章"变成"六章"），
 * 不带上它的话切了设置仍会命中旧解析，看起来就是"设置没生效"。
 */
internal fun epubDocumentCacheStamp(
    root: File,
    preferredCharsetName: String?,
    chapterDetailMode: ReaderChapterDetailMode
): String? {
    val index = File(root, "reader_index.json")
    if (!index.isFile) return null
    return runCatching {
        val text = index.readText(StandardCharsets.UTF_8)
        "$EPUB_DOC_CACHE_VERSION:${text.hashCode()}:${text.length}:${preferredCharsetName.orEmpty()}:" +
            chapterDetailMode.name
    }.getOrNull()
}

private fun docCacheDir(root: File): File = File(root, EPUB_DOC_DIR)

/**
 * 读缓存。任何异常/版本不符/指纹不符都返回 null（调用方走正常解析）。
 *
 * @param stamp 失效键的一部分：缓存目录里 `reader_index.json` 的文本指纹 + charset。
 *              条目缓存重建（换书/换 charset）时这个值会变 ⇒ 解析缓存自然失效。
 */
internal fun loadCachedEbookDocument(root: File, stamp: String): EbookDocument? {
    val dir = docCacheDir(root)
    return runCatching {
        val manifestFile = File(dir, EPUB_DOC_MANIFEST)
        if (!manifestFile.isFile) return null
        val manifest = JSONObject(manifestFile.readText(StandardCharsets.UTF_8))
        if (manifest.optInt("version", -1) != EPUB_DOC_CACHE_VERSION) return null
        if (manifest.optString("stamp") != stamp) return null

        val chaptersJson = manifest.getJSONArray("chapters")
        val chapters = ArrayList<EbookChapter>(chaptersJson.length())
        for (index in 0 until chaptersJson.length()) {
            val item = chaptersJson.getJSONObject(index)
            val body = File(dir, bodyName(index))
            if (!body.isFile) return null
            val text = body.readText(StandardCharsets.UTF_8)
            val images = readImages(File(dir, imageName(index)))
            val ruby = readRuby(File(dir, rubyName(index)))
            val styles = readStyles(File(dir, styleName(index)))
            val links = readLinks(File(dir, linkName(index)))
            val anchors = readAnchors(File(dir, anchorName(index)))
            chapters += EbookChapter(
                title = item.getString("title"),
                text = text,
                sourcePath = item.optString("sourcePath").takeIf { it.isNotEmpty() },
                images = images,
                rubySpans = ruby,
                styleSpans = styles,
                linkSpans = links,
                anchorOffsets = anchors,
                isVolume = item.optBoolean("isVolume"),
                level = item.optInt("level"),
                isGroup = item.optBoolean("isGroup"),
                titleFromMarkup = item.optBoolean("titleFromMarkup", true),
                mergesIntoPrevious = item.optBoolean("mergesIntoPrevious")
            )
        }
        val document = EbookDocument(
            title = manifest.getString("title"),
            format = manifest.getString("format"),
            chapters = chapters
        )
        // 回读校验：内容对不上就当作没有缓存（宁可不省时间，也不能读出错的书）。
        if (!fingerprintMatches(document, manifest)) return null
        logDebug(DOC_CACHE_LOG_TAG) {
            "docCache hit chapters=${document.chapters.size} dir=${dir.name}"
        }
        document
    }.getOrNull()
}

/**
 * 写缓存。写完后回读校验，不一致就把缓存文件删掉（只记日志，绝不影响本次阅读）。
 * 图片带内联字节（data: URI）时直接放弃缓存 —— 那种图不是文件后端，序列化代价与风险都不划算。
 */
internal fun saveCachedEbookDocument(root: File, document: EbookDocument, stamp: String) {
    if (document.chapters.any { chapter -> chapter.images.values.any { it.bytes != null } }) {
        logDebug(DOC_CACHE_LOG_TAG) { "docCache skip (inline image bytes)" }
        return
    }
    val dir = docCacheDir(root)
    runCatching {
        dir.mkdirs()
        document.chapters.forEachIndexed { index, chapter ->
            File(dir, bodyName(index)).writeText(chapter.text, StandardCharsets.UTF_8)
            writeImages(File(dir, imageName(index)), chapter.images)
            writeRuby(File(dir, rubyName(index)), chapter.rubySpans)
            writeStyles(File(dir, styleName(index)), chapter.styleSpans)
            writeLinks(File(dir, linkName(index)), chapter.linkSpans)
            writeAnchors(File(dir, anchorName(index)), chapter.anchorOffsets)
        }
        // 章数变少时清掉多余的旧文件，避免下次读到陈旧分片。
        cleanStaleShards(dir, document.chapters.size)
        val manifest = JSONObject().apply {
            put("version", EPUB_DOC_CACHE_VERSION)
            put("stamp", stamp)
            put("title", document.title)
            put("format", document.format)
            put("chapters", JSONArray().apply {
                document.chapters.forEach { chapter ->
                    put(JSONObject().apply {
                        put("title", chapter.title)
                        put("sourcePath", chapter.sourcePath.orEmpty())
                        put("isVolume", chapter.isVolume)
                        put("level", chapter.level)
                        put("isGroup", chapter.isGroup)
                        put("titleFromMarkup", chapter.titleFromMarkup)
                        put("mergesIntoPrevious", chapter.mergesIntoPrevious)
                        put("textLength", chapter.text.length)
                        put("imageCount", chapter.images.size)
                        put("rubyCount", chapter.rubySpans.size)
                        put("styleCount", chapter.styleSpans.size)
                        put("linkCount", chapter.linkSpans.size)
                        put("anchorCount", chapter.anchorOffsets.size)
                    })
                }
            })
        }
        File(dir, EPUB_DOC_MANIFEST).writeText(manifest.toString(), StandardCharsets.UTF_8)

        val verified = loadCachedEbookDocument(root, stamp)
        if (verified == null) {
            dir.deleteRecursively()
            Log.w(DOC_CACHE_LOG_TAG, "docCache verify failed; cache discarded")
        } else {
            logDebug(DOC_CACHE_LOG_TAG) {
                "docCache stored chapters=${document.chapters.size} dir=${dir.name}"
            }
        }
    }.onFailure { error ->
        Log.w(DOC_CACHE_LOG_TAG, "docCache write failed: ${error.message}")
        dir.deleteRecursively()
    }
}

/** 指纹：章数 + 每章 title/字数/图片数/ruby 数/层级/卷标记，全部来自 manifest。 */
private fun fingerprintMatches(document: EbookDocument, manifest: JSONObject): Boolean {
    val chaptersJson = manifest.optJSONArray("chapters") ?: return false
    if (chaptersJson.length() != document.chapters.size) return false
    document.chapters.forEachIndexed { index, chapter ->
        val item = chaptersJson.optJSONObject(index) ?: return false
        if (item.optString("title") != chapter.title) return false
        if (item.optInt("textLength", -1) != chapter.text.length) return false
        if (item.optInt("imageCount", -1) != chapter.images.size) return false
        if (item.optInt("rubyCount", -1) != chapter.rubySpans.size) return false
        if (item.optInt("styleCount", -1) != chapter.styleSpans.size) return false
        if (item.optInt("linkCount", -1) != chapter.linkSpans.size) return false
        if (item.optInt("anchorCount", -1) != chapter.anchorOffsets.size) return false
        if (item.optBoolean("isVolume") != chapter.isVolume) return false
        if (item.optInt("level") != chapter.level) return false
        if (item.optBoolean("isGroup") != chapter.isGroup) return false
        if (item.optBoolean("titleFromMarkup", true) != chapter.titleFromMarkup) return false
        if (item.optBoolean("mergesIntoPrevious") != chapter.mergesIntoPrevious) return false
    }
    return true
}

private fun bodyName(index: Int): String = "body_%04d.txt".format(index)

private fun imageName(index: Int): String = "image_%04d.tsv".format(index)

private fun rubyName(index: Int): String = "ruby_%04d.tsv".format(index)

private fun styleName(index: Int): String = "style_%04d.tsv".format(index)

private fun linkName(index: Int): String = "link_%04d.tsv".format(index)

private fun anchorName(index: Int): String = "anchor_%04d.tsv".format(index)

private fun cleanStaleShards(dir: File, chapterCount: Int) {
    val prefixes = listOf("body_", "image_", "ruby_", "style_", "link_", "anchor_")
    dir.listFiles().orEmpty().forEach { file ->
        val prefix = prefixes.firstOrNull { file.name.startsWith(it) } ?: return@forEach
        val index = file.name.removePrefix(prefix).substringBefore('.').toIntOrNull() ?: return@forEach
        if (index >= chapterCount) file.delete()
    }
}

private fun writeImages(file: File, images: Map<Int, EbookImageRef>) {
    if (images.isEmpty()) {
        file.delete()
        return
    }
    val lines = images.entries.sortedBy { it.key }.joinToString(separator = "\n") { (offset, ref) ->
        listOf(
            offset.toString(),
            escape(ref.path),
            escape(ref.altText),
            escape(ref.mediaType.orEmpty()),
            escape(ref.filePath.orEmpty()),
            ref.origin.name,
            if (ref.isInline) "1" else "0"
        ).joinToString(separator = "\t")
    }
    file.writeText(lines, StandardCharsets.UTF_8)
}

private fun readImages(file: File): Map<Int, EbookImageRef> {
    if (!file.isFile) return emptyMap()
    val out = LinkedHashMap<Int, EbookImageRef>()
    file.readText(StandardCharsets.UTF_8).lineSequence().forEach { line ->
        if (line.isEmpty()) return@forEach
        val parts = line.split('\t')
        if (parts.size < 6) return@forEach
        val offset = parts[0].toIntOrNull() ?: return@forEach
        out[offset] = EbookImageRef(
            path = unescape(parts[1]),
            altText = unescape(parts[2]),
            mediaType = unescape(parts[3]).takeIf { it.isNotEmpty() },
            bytes = null,
            filePath = unescape(parts[4]).takeIf { it.isNotEmpty() },
            origin = runCatching { EbookImageOrigin.valueOf(parts[5]) }
                .getOrDefault(EbookImageOrigin.INLINE),
            isInline = parts.getOrNull(6) == "1"
        )
    }
    return out
}

private fun writeRuby(file: File, spans: List<EbookRubySpan>) {
    if (spans.isEmpty()) {
        file.delete()
        return
    }
    val lines = spans.joinToString(separator = "\n") { span ->
        val head = listOf(
            span.start.toString(),
            span.end.toString(),
            escape(span.text),
            span.kind.name,
            span.segments.size.toString()
        )
        val segments = span.segments.flatMap { segment ->
            listOf(segment.baseStart.toString(), segment.baseEnd.toString(), escape(segment.text))
        }
        (head + segments).joinToString(separator = "\t")
    }
    file.writeText(lines, StandardCharsets.UTF_8)
}

private fun writeStyles(file: File, spans: List<EbookTextStyleSpan>) {
    if (spans.isEmpty()) {
        file.delete()
        return
    }
    val lines = spans.joinToString(separator = "\n") { span ->
        listOf(
            span.start.toString(),
            span.end.toString(),
            if (span.bold) "1" else "0",
            if (span.tcy) "1" else "0",
            span.fontScale.toString(),
            if (span.alignEnd) "1" else "0",
            span.borderSides.toString(),
            span.startIndentEm.toString(),
            span.firstLineIndentEm?.toString().orEmpty(),
            if (span.italic) "1" else "0",
            if (span.underline) "1" else "0",
            if (span.strikethrough) "1" else "0",
            escape(span.emphasisMark)
        ).joinToString(separator = "\t")
    }
    file.writeText(lines, StandardCharsets.UTF_8)
}

private fun readStyles(file: File): List<EbookTextStyleSpan> {
    if (!file.isFile) return emptyList()
    val out = mutableListOf<EbookTextStyleSpan>()
    file.readText(StandardCharsets.UTF_8).lineSequence().forEach { line ->
        if (line.isEmpty()) return@forEach
        val parts = line.split('\t')
        if (parts.size < 6) return@forEach
        val start = parts[0].toIntOrNull() ?: return@forEach
        val end = parts[1].toIntOrNull() ?: return@forEach
        val fontScale = parts[4].toFloatOrNull() ?: 1f
        out += EbookTextStyleSpan(
            start = start,
            end = end,
            bold = parts[2] == "1",
            tcy = parts[3] == "1",
            fontScale = fontScale,
            alignEnd = parts[5] == "1",
            borderSides = parts.getOrNull(6)?.toIntOrNull() ?: 0,
            startIndentEm = parts.getOrNull(7)?.toFloatOrNull() ?: 0f,
            firstLineIndentEm = parts.getOrNull(8)?.takeIf { it.isNotEmpty() }?.toFloatOrNull(),
            italic = parts.getOrNull(9) == "1",
            underline = parts.getOrNull(10) == "1",
            strikethrough = parts.getOrNull(11) == "1",
            emphasisMark = parts.getOrNull(12)?.let(::unescape).orEmpty()
        )
    }
    return out
}

private fun writeLinks(file: File, spans: List<EbookLinkSpan>) {
    if (spans.isEmpty()) {
        file.delete()
        return
    }
    val lines = spans.joinToString(separator = "\n") { span ->
        listOf(
            span.start.toString(),
            span.end.toString(),
            escape(span.targetPath),
            escape(span.fragment)
        ).joinToString(separator = "\t")
    }
    file.writeText(lines, StandardCharsets.UTF_8)
}

private fun readLinks(file: File): List<EbookLinkSpan> {
    if (!file.isFile) return emptyList()
    val out = mutableListOf<EbookLinkSpan>()
    file.readText(StandardCharsets.UTF_8).lineSequence().forEach { line ->
        if (line.isEmpty()) return@forEach
        val parts = line.split('\t')
        if (parts.size < 4) return@forEach
        val start = parts[0].toIntOrNull() ?: return@forEach
        val end = parts[1].toIntOrNull() ?: return@forEach
        out += EbookLinkSpan(
            start = start,
            end = end,
            targetPath = unescape(parts[2]),
            fragment = unescape(parts[3])
        )
    }
    return out
}

private fun writeAnchors(file: File, anchors: Map<String, Int>) {
    if (anchors.isEmpty()) {
        file.delete()
        return
    }
    val lines = anchors.entries.joinToString(separator = "\n") { (id, offset) ->
        "${escape(id)}\t$offset"
    }
    file.writeText(lines, StandardCharsets.UTF_8)
}

private fun readAnchors(file: File): Map<String, Int> {
    if (!file.isFile) return emptyMap()
    val out = LinkedHashMap<String, Int>()
    file.readText(StandardCharsets.UTF_8).lineSequence().forEach { line ->
        if (line.isEmpty()) return@forEach
        val parts = line.split('\t')
        if (parts.size < 2) return@forEach
        val offset = parts[1].toIntOrNull() ?: return@forEach
        out[unescape(parts[0])] = offset
    }
    return out
}

private fun readRuby(file: File): List<EbookRubySpan> {
    if (!file.isFile) return emptyList()
    val out = ArrayList<EbookRubySpan>()
    file.readText(StandardCharsets.UTF_8).lineSequence().forEach { line ->
        if (line.isEmpty()) return@forEach
        val parts = line.split('\t')
        if (parts.size < 5) return@forEach
        val start = parts[0].toIntOrNull() ?: return@forEach
        val end = parts[1].toIntOrNull() ?: return@forEach
        val segmentCount = parts[4].toIntOrNull() ?: 0
        val segments = ArrayList<EbookRubySegment>(segmentCount)
        var cursor = 5
        repeat(segmentCount) {
            if (cursor + 2 > parts.lastIndex) return@forEach
            val baseStart = parts[cursor].toIntOrNull()
            val baseEnd = parts.getOrNull(cursor + 1)?.toIntOrNull()
            val text = parts.getOrNull(cursor + 2)
            if (baseStart == null || baseEnd == null || text == null) return@forEach
            segments += EbookRubySegment(baseStart = baseStart, baseEnd = baseEnd, text = unescape(text))
            cursor += 3
        }
        out += EbookRubySpan(
            start = start,
            end = end,
            text = unescape(parts[2]),
            kind = runCatching { EbookRubyKind.valueOf(parts[3]) }.getOrDefault(EbookRubyKind.UNKNOWN),
            segments = segments
        )
    }
    return out
}

private fun escape(value: String): String =
    value.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n").replace("\r", "\\r")

private fun unescape(value: String): String {
    val out = StringBuilder(value.length)
    var index = 0
    while (index < value.length) {
        val char = value[index]
        if (char == '\\' && index + 1 < value.length) {
            when (value[index + 1]) {
                't' -> out.append('\t')
                'n' -> out.append('\n')
                'r' -> out.append('\r')
                '\\' -> out.append('\\')
                else -> out.append(value[index + 1])
            }
            index += 2
        } else {
            out.append(char)
            index += 1
        }
    }
    return out.toString()
}
