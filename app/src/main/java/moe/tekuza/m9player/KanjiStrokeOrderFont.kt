package moe.tekuza.m9player

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Downloads the Kanji stroke-order font on demand, matching Hoshi Reader Android's
 * dictionary-page entry. The font is never fetched while rendering a popup.
 */
internal object KanjiStrokeOrderFont {
    private const val FONT_URL =
        "https://drive.google.com/uc?export=download&id=1TELymEhF0YMK0Ma-fQlpHNmZLg9Xw3zx"
    private const val FILE_NAME = "KanjiStrokeOrders.ttf"
    private const val EXPECTED_SIZE = 18_076_964L
    private const val EXPECTED_SHA256 =
        "15525b225e9a9f08445eabdb5cac5c145431ac845107e3109b3fdcbfb77ac733"

    fun file(context: Context): File = File(context.filesDir, "fonts/$FILE_NAME")

    fun isInstalled(context: Context): Boolean {
        val file = file(context)
        return file.isFile && file.length() == EXPECTED_SIZE
    }

    suspend fun install(context: Context): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val target = file(context)
            target.parentFile?.mkdirs()
            val temp = File(target.parentFile, "$FILE_NAME.part")
            temp.delete()
            try {
                val connection = URL(FONT_URL).openConnection() as HttpURLConnection
                connection.instanceFollowRedirects = true
                connection.connectTimeout = 15_000
                connection.readTimeout = 60_000
                connection.requestMethod = "GET"
                try {
                    connection.connect()
                    check(connection.responseCode in 200..299) {
                        "Font server returned HTTP ${connection.responseCode}"
                    }
                    val declared = connection.contentLengthLong
                    check(declared < 0 || declared == EXPECTED_SIZE) {
                        "Font download size does not match the catalog"
                    }
                    val digest = MessageDigest.getInstance("SHA-256")
                    var total = 0L
                    connection.inputStream.use { input ->
                        FileOutputStream(temp).use { output ->
                            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                            while (true) {
                                val count = input.read(buffer)
                                if (count < 0) break
                                if (count == 0) continue
                                total += count
                                check(total <= EXPECTED_SIZE) {
                                    "Font download exceeds the catalog size"
                                }
                                digest.update(buffer, 0, count)
                                output.write(buffer, 0, count)
                            }
                            output.fd.sync()
                        }
                    }
                    check(total == EXPECTED_SIZE) { "Font download is incomplete" }
                    val actual = digest.digest().joinToString("") { "%02x".format(it) }
                    check(actual.equals(EXPECTED_SHA256, ignoreCase = true)) {
                        "Font download failed integrity verification"
                    }
                    check(temp.renameTo(target)) { "Unable to store downloaded font" }
                } finally {
                    connection.disconnect()
                }
            } finally {
                temp.delete()
            }
        }
    }
}
