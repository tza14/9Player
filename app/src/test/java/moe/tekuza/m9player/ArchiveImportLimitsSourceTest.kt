package moe.tekuza.m9player

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 词典导入链路的**源码级守卫**：native 侧目前没有测试目标（真测试需要一个 ctest target，
 * 见 `app/src/main/cpp/CMakeLists.txt` 里被 `CMAKE_DISABLE_TESTING` 挡住的那些），
 * 所以这里只钉"边界检查还在、媒体是流式写出"。
 *
 * **已知且已被接受的风险（2026-11-15 决定：与上游 hoshidicts 保持一致，不恢复 9Player 旧加固）**：
 * - 中央目录声明的大小不再有上限（`kMaxBankBytes` / 单条媒体 / 媒体总量 / 条目数均已移除），
 *   恶意 ZIP 可以让 native `resize()` 一个巨大 buffer → OOM/abort。
 * - 中央目录文件名长度没有对剩余字节的校验（`name_len` 只受 `pos + 46 > file.size` 保护），
 *   构造的 ZIP 可越界读最多 64KB。
 * 这两条是上游行为；恢复加固需要重新引入上限常量与 `is_safe_zip_entry_name`，
 * 并同步改写本文件的断言。Kotlin 侧只限制**压缩包体积**（`HOSHI_IMPORT_ARCHIVE_MAX_BYTES`），
 * 不限制解压后大小。
 *
 * 不写按名字的负断言（换个变量名就失效，属于假守卫）。
 */
class ArchiveImportLimitsSourceTest {
    @Test
    fun nativeHoshiImporterBoundsChecksAndStreamsMediaWrites() {
        val source = File("src/main/cpp/hoshidicts/src/importer.cpp").readText()
        val zipSource = File("src/main/cpp/hoshidicts/src/zip/zip.cpp").readText()
        val zipHeader = File("src/main/cpp/hoshidicts/src/zip/zip.hpp").readText()

        // 中央目录：先卡记录头长度，再卡本地文件头偏移，最后卡数据区间。
        assertTrue(zipSource.contains("pos + 46 > file.size"))
        assertTrue(zipSource.contains("lfh_offset > file.size || file.size - lfh_offset < 30"))
        assertTrue(zipSource.contains("e.data_offset > file.size || file.size - e.data_offset < data_size"))
        // 没有 EOCD 的极小文件直接拒绝。
        assertTrue(zipSource.contains("file.size < 22"))
        // 未被 PNG 之类改写过的镜像：声明的大小字段仍然来自中央目录。
        assertTrue(zipHeader.contains("uncompressed_size"))
        // 词典目录名必须经过消毒，不能直接用 ZIP 内的 title 拼路径。
        assertTrue(source.contains("safe_dictionary_dir_name"))
        // 媒体按块流式写盘，不把整个媒体条目读进内存再写。
        assertTrue(source.contains("media.write(buf.data()"))
    }

    @Test
    fun dictionaryImportAndMediaResponsesHaveExplicitByteLimits() {
        val store = File("src/main/java/moe/tekuza/m9player/DictionarySqlStore.kt").readText()
        val media = File("src/main/java/moe/tekuza/m9player/DictionaryMediaBytes.kt").readText()
        val jni = File("src/main/cpp/hoshidicts_jni.cpp").readText()

        assertTrue(store.contains("HOSHI_IMPORT_ARCHIVE_MAX_BYTES"))
        assertTrue(media.contains("DICTIONARY_MEDIA_RESPONSE_MAX_BYTES"))
        assertTrue(media.contains("readDictionaryMediaBytesLimited"))
        assertTrue(jni.contains("kMaxJavaMediaBytes"))
        assertTrue(jni.contains("entry.size > kMaxJavaMediaBytes"))
        assertTrue(jni.contains("obj->query.get_media_file(dict_name_str, media_path_str)"))
        assertTrue(jni.indexOf("obj->query.get_media_file(dict_name_str, media_path_str)") < jni.indexOf("get_imported_media_file(obj, root, media_path_str)"))
        assertTrue(jni.contains("read_media_index(root_path)"))
    }
}
