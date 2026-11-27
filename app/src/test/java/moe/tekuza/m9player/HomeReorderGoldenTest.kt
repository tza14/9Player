package moe.tekuza.m9player

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 主页共享状态机接入前的旧行为基线。
 * 这里逐行复刻旧主页的“卡片中心命中 + contains 优先 + 上下让位”算法，
 * 用它对比 ManualReorderState，避免再次用书架库模型污染主页。
 */
class HomeReorderGoldenTest {
    private data class LegacyResult(
        val targetId: String?,
        val placeAfter: Boolean,
        val displacement: Map<String, Offset>,
    )

    private val items = listOf(
        ReorderItem("a", "home", Rect(0f, 0f, 100f, 100f)),
        ReorderItem("b", "home", Rect(110f, 0f, 210f, 100f)),
        ReorderItem("c", "home", Rect(0f, 110f, 100f, 210f)),
        ReorderItem("d", "home", Rect(110f, 110f, 210f, 210f)),
    )

    private fun legacy(
        sourceId: String,
        startFinger: Offset,
        pressOffset: Offset,
        currentFinger: Offset,
    ): LegacyResult {
        val sourceIndex = items.indexOfFirst { it.id == sourceId }
        val sourceBounds = items[sourceIndex].bounds
        // 手指抓取点换算成内容坐标时，必须连同卡片槽位原点一起减掉。
        // 旧主页代码只减了本地 pressOffset，遇到非 (0,0) 的卡片会有偏移；
        // 共享状态机保留正确的内容坐标语义。
        val targetPoint = currentFinger - (sourceBounds.topLeft + pressOffset) + sourceBounds.center
        val candidates = items
        val target = candidates.firstOrNull { it.bounds.contains(targetPoint) }
            ?: candidates.minByOrNull { (it.bounds.center - targetPoint).getDistance() }
        val targetIndex = target?.let { targetItem -> items.indexOfFirst { it.id == targetItem.id } } ?: -1
        val after = targetIndex > sourceIndex
        val result = mutableMapOf<String, Offset>()
        if (targetIndex >= 0 && targetIndex != sourceIndex) {
            if (sourceIndex < targetIndex) {
                for (index in sourceIndex + 1..targetIndex) {
                    val previous = items[index - 1].bounds.topLeft
                    val current = items[index].bounds.topLeft
                    result[items[index].id] = previous - current
                }
            } else {
                for (index in targetIndex until sourceIndex) {
                    val next = items[index + 1].bounds.topLeft
                    val current = items[index].bounds.topLeft
                    result[items[index].id] = next - current
                }
            }
        }
        return LegacyResult(target?.id, after, result)
    }

    private fun assertMatches(sourceId: String, currentFinger: Offset) {
        val pressOffset = Offset(20f, 30f)
        val startFinger = items.first { it.id == sourceId }.bounds.topLeft + pressOffset
        val expected = legacy(sourceId, startFinger, pressOffset, currentFinger)
        val state = ManualReorderState()
        state.begin(sourceId, startFinger, items.first { it.id == sourceId }.bounds)
        state.update(currentFinger, items, 12f)
        assertEquals("target for $sourceId @ $currentFinger", expected.targetId, state.targetId)
        assertEquals("after for $sourceId @ $currentFinger", expected.placeAfter, state.targetPlaceAfter)
        assertEquals("displacement for $sourceId @ $currentFinger", expected.displacement, state.displacement)
    }

    @Test
    fun draggingFirstItemToLastMatchesLegacy() {
        assertMatches("a", Offset(160f, 160f))
    }

    @Test
    fun draggingLastItemToFirstMatchesLegacy() {
        assertMatches("d", Offset(50f, 50f))
    }

    @Test
    fun draggingSecondItemLeftMatchesLegacy() {
        assertMatches("b", Offset(50f, 50f))
    }

    @Test
    fun draggingFirstItemRightMatchesLegacy() {
        assertMatches("a", Offset(160f, 50f))
    }

    @Test
    fun draggingAcrossRowsMatchesLegacy() {
        assertMatches("a", Offset(50f, 160f))
    }

    @Test
    fun targetChangesDuringOneDragMatchLegacyAtEveryStep() {
        val pressOffset = Offset(20f, 30f)
        val source = items.first { it.id == "a" }
        val startFinger = source.bounds.topLeft + pressOffset
        val state = ManualReorderState()
        state.begin("a", startFinger, source.bounds)

        // 依次拖到 d、b、c，再回 a；目标每次变化都要和旧主页算法一致。
        listOf("d", "b", "c", "a").forEach { targetId ->
            val targetBounds = items.first { it.id == targetId }.bounds
            val desiredPoint = targetBounds.center
            val currentFinger = desiredPoint - source.bounds.center + startFinger
            state.update(currentFinger, items, 12f)
            val expected = legacy("a", startFinger, pressOffset, currentFinger)
            assertEquals("target at $targetId", expected.targetId, state.targetId)
            assertEquals("after at $targetId", expected.placeAfter, state.targetPlaceAfter)
            assertEquals("displacement at $targetId", expected.displacement, state.displacement)
        }
    }

    @Test
    fun draggingFirstAwayAndBackWithoutReleaseReturnsToOriginalSlot() {
        val pressOffset = Offset(20f, 30f)
        val sourceBounds = items.first { it.id == "a" }.bounds
        val startFinger = sourceBounds.topLeft + pressOffset
        val state = ManualReorderState()
        state.begin("a", startFinger, sourceBounds)
        state.update(Offset(160f, 160f), items, 12f)
        assertEquals("d", state.targetId)

        // 不松手，直接拖回原槽位：目标必须重新是自己，让位必须清空。
        state.update(startFinger, items, 12f)
        assertEquals("a", state.targetId)
        assertEquals(false, state.targetPlaceAfter)
        assertEquals(emptyMap<String, Offset>(), state.displacement)
    }
}
