package moe.tekuza.m9player

import de.manhhao.hoshi.Frequency
import de.manhhao.hoshi.KanjiEntry
import de.manhhao.hoshi.Pitch
import de.manhhao.hoshi.PitchEntry
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * JNI 用 `GetMethodID` 按字符串签名找 Kotlin 构造器：签名写错**编译期不会报**，
 * 运行时返回 null → `NewObject` 直接 abort（是"查词闪退"，不是"查词为空"）。
 * 这里把 Kotlin 类的真实构造器描述符和 `hoshidicts_jni.cpp` 里的字符串钉在一起，
 * 谁改了数据类而没改 JNI，测试就会红。
 */
class HoshiJniSignatureTest {
    private fun descriptor(vararg parameterTypes: Class<*>): String = buildString {
        append('(')
        parameterTypes.forEach { append(typeDescriptor(it)) }
        append(")V")
    }

    private fun typeDescriptor(type: Class<*>): String = when {
        type == Int::class.javaPrimitiveType -> "I"
        type == IntArray::class.java -> "[I"
        type.isArray -> "[" + typeDescriptor(requireNotNull(type.componentType))
        else -> "L" + type.name.replace('.', '/') + ";"
    }

    @Test
    fun jniConstructorSignaturesMatchKotlinClasses() {
        val jni = File("src/main/cpp/hoshidicts_jni.cpp").readText()

        val pitch = descriptor(
            Int::class.javaPrimitiveType!!,
            String::class.java,
            IntArray::class.java,
            IntArray::class.java,
        )
        val pitchEntry = descriptor(
            String::class.java,
            Array<Pitch>::class.java,
            Array<String>::class.java,
        )
        val kanjiEntry = descriptor(
            String::class.java,
            String::class.java,
            String::class.java,
            Array<String>::class.java,
        )
        val frequency = descriptor(Int::class.javaPrimitiveType!!, String::class.java)

        assertTrue("Pitch ctor $pitch 未在 JNI 中出现", jni.contains("\"$pitch\""))
        assertTrue("PitchEntry ctor $pitchEntry 未在 JNI 中出现", jni.contains("\"$pitchEntry\""))
        assertTrue("KanjiEntry ctor $kanjiEntry 未在 JNI 中出现", jni.contains("\"$kanjiEntry\""))
        assertTrue("Frequency ctor $frequency 未在 JNI 中出现", jni.contains("\"$frequency\""))

        assertTrue(jni.contains("de/manhhao/hoshi/Pitch"))
        assertTrue(jni.contains("de/manhhao/hoshi/PitchEntry"))
        assertTrue(jni.contains("de/manhhao/hoshi/KanjiEntry"))
        assertTrue(jni.contains("de/manhhao/hoshi/Frequency"))
    }

    /**
     * 弹窗渲染侧：音调数据现在是 `{position, pattern, nasal, devoice}` 对象数组，
     * 旧的 `pitchPositions`（int 数组）消费点必须全部消失，否则音调行会静默变空。
     */
    @Test
    fun popupPitchRenderingUsesPitchObjects() {
        val popupJs = File("src/main/assets/hoshi-popup/popup.js").readText()
        val popupHtml = File(
            "src/main/java/moe/tekuza/m9player/hoshi/features/dictionary/LookupPopupHtml.kt"
        ).readText()

        assertTrue(popupJs.contains("pitchGroup.pitches"))
        assertTrue(popupJs.contains("pitch.position"))
        assertFalse(
            "popup.js 仍在按 pitchPositions 渲染音调",
            popupJs.contains("pitchGroup.pitchPositions") || popupJs.contains("pitchData.pitchPositions"),
        )

        assertTrue(popupHtml.contains("put(\"position\", pitch.position)"))
        assertTrue(popupHtml.contains("put(\"pattern\", pitch.pattern)"))
        assertTrue(popupHtml.contains("put(\"transcriptions\""))
    }
}
