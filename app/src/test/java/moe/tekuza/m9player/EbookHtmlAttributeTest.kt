package moe.tekuza.m9player

import org.junit.Assert.assertEquals
import org.junit.Test

class EbookHtmlAttributeTest {
    @Test
    fun srcDoesNotMatchDataSrcLazyImageAttributes() {
        val tag = """
            <img alt="" data-ratio="1.361"
                data-src="https://res.weread.qq.com/wrepub/CB_3300023360_Figure-0046-2779.jpg"
                data-w="695px" src="data-url-image.jpeg" class="calibre3"/>
        """.trimIndent()

        assertEquals("data-url-image.jpeg", tag.htmlAttribute("src"))
        assertEquals(
            "https://res.weread.qq.com/wrepub/CB_3300023360_Figure-0046-2779.jpg",
            tag.htmlAttribute("data-src")
        )
    }

    @Test
    fun attributeNameMatchesAfterWhitespace() {
        assertEquals("cover.jpeg", "<img src=\"cover.jpeg\">".htmlAttribute("src"))
        assertEquals("a", "<img\nsrc='a'>".htmlAttribute("src"))
    }

    @Test
    fun attributeNameRequiresTagContext() {
        assertEquals("", "src='a'".htmlAttribute("src"))
    }
}
