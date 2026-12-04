package moe.tekuza.m9player

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ManualReorderStateTest {
    private val items = listOf(
        ReorderItem("a", "s1", Rect(0f, 0f, 100f, 100f)),
        ReorderItem("b", "s1", Rect(0f, 100f, 100f, 200f)),
        ReorderItem("c", "s2", Rect(0f, 300f, 100f, 400f)),
    )

    @Test
    fun noMovementRenamesInsteadOfReordering() {
        var renamed: String? = null
        var dropped = false
        val state = ManualReorderState()
        state.onRename = { renamed = it }
        state.onDrop = { _, _, _, _ -> dropped = true }
        state.begin("a", Offset(10f, 10f), items[0].bounds)
        state.end()
        assertEquals("a", renamed)
        assertTrue(!dropped)
    }

    @Test
    fun movementTargetsNearestBookAndDropsAfterIt() {
        var dropped: Triple<String, String?, Boolean>? = null
        val state = ManualReorderState()
        state.onDrop = { id, _, target, after -> dropped = Triple(id, target, after) }
        state.begin("a", Offset(10f, 10f), items[0].bounds)
        state.update(Offset(50f, 150f), items, 0f)
        state.end()
        assertEquals(Triple("a", "b", true), dropped)
    }

    @Test
    fun crossSectionTargetGetsDisplaced() {
        val state = ManualReorderState()
        state.begin("a", Offset(10f, 10f), items[0].bounds)
        state.update(Offset(50f, 250f), items, 0f)
        assertEquals("s2", state.targetSectionKey)
        assertEquals("c", state.targetId)
        assertTrue(state.displacement.containsKey("c"))
    }

    @Test
    fun everyDisplacedCardMovesExactlyOneSlot() {
        val grid = listOf(
            ReorderItem("a", "", Rect(0f, 0f, 100f, 100f)),
            ReorderItem("b", "", Rect(110f, 0f, 210f, 100f)),
            ReorderItem("c", "", Rect(0f, 110f, 100f, 210f)),
            ReorderItem("d", "", Rect(110f, 110f, 210f, 210f)),
        )
        val state = ManualReorderState()
        state.begin("a", Offset(10f, 10f), grid[0].bounds)
        state.update(Offset(160f, 160f), grid, 0f)

        state.displacement.forEach { (id, delta) ->
            val item = grid.first { it.id == id }
            val from = grid.indexOfFirst { it.id == id }
            val movedTopLeft = item.bounds.topLeft + delta
            val to = grid.indexOfFirst { it.bounds.topLeft == movedTopLeft }
            assertTrue("$id moved to $movedTopLeft, not an existing slot", to >= 0)
            assertEquals("$id must move exactly one slot", 1, kotlin.math.abs(to - from))
        }
    }

    @Test
    fun targetSectionCardsMapToDistinctFinalSlots() {
        val grid = listOf(
            ReorderItem("a", "s1", Rect(0f, 0f, 100f, 100f)),
            ReorderItem("b", "s1", Rect(0f, 100f, 100f, 200f)),
            ReorderItem("c", "s2", Rect(0f, 300f, 100f, 400f)),
            ReorderItem("d", "s2", Rect(110f, 300f, 210f, 400f)),
        )
        val state = ManualReorderState()
        state.begin("a", Offset(10f, 10f), grid[0].bounds)
        state.update(Offset(10f, 300f), grid, 0f)

        val c = state.displacement["c"]
        val d = state.displacement["d"]
        assertTrue(c != null && d != null)
        // c 去右列，d 去下一行左列；旧 shiftDown 会让它们撞到同一槽位。
        assertEquals(Offset(110f, 0f), c)
        assertEquals(Offset(-110f, 100f), d)
    }

    @Test
    fun crossSectionDisplacementWorksAfterSourceSectionDisposed() {
        val initial = listOf(
            ReorderItem("a", "s1", Rect(0f, 0f, 100f, 100f)),
            ReorderItem("b", "s1", Rect(110f, 0f, 210f, 100f)),
            ReorderItem("c", "s2", Rect(0f, 300f, 100f, 400f)),
            ReorderItem("d", "s2", Rect(110f, 300f, 210f, 400f)),
        )
        val state = ManualReorderState()
        state.begin("a", Offset(10f, 10f), initial[0].bounds)
        state.update(Offset(10f, 10f), initial, 12f)

        // 模拟 LazyColumn 滚动后 s1 被回收，items 里只剩 s2。
        val afterScroll = listOf(
            ReorderItem("c", "s2", Rect(0f, 100f, 100f, 200f)),
            ReorderItem("d", "s2", Rect(110f, 100f, 210f, 200f)),
        )
        state.update(Offset(10f, 100f), afterScroll, 12f)

        assertEquals("s2", state.targetSectionKey)
        assertEquals("c", state.targetId)
        assertEquals(Offset(110f, 0f), state.displacement["c"])
        assertEquals(Offset(-110f, 112f), state.displacement["d"])
    }

    @Test
    fun horizontalCrossSectionSplitUsesXAxisForPlaceAfter() {
        val grid = listOf(
            ReorderItem("a", "s1", Rect(0f, 0f, 100f, 100f)),
            ReorderItem("c", "s2", Rect(0f, 200f, 100f, 300f)),
            ReorderItem("d", "s2", Rect(110f, 200f, 210f, 300f)),
        )
        val state = ManualReorderState()
        // 抓在卡片中心，targetPoint == fingerAt，便于断言左右半区。
        state.begin("a", Offset(50f, 50f), grid[0].bounds)

        // 命中 c 的左下半区：横向在中心左侧，placeAfter 必须为 false（左侧蓝条）。
        state.update(Offset(25f, 280f), grid, 12f, horizontalCrossSectionSplit = true)
        assertEquals("c", state.targetId)
        assertEquals(false, state.targetPlaceAfter)

        // 移到 c 的右上半区：横向在中心右侧，placeAfter 必须为 true（中间蓝条）。
        state.update(Offset(75f, 220f), grid, 12f, horizontalCrossSectionSplit = true)
        assertEquals("c", state.targetId)
        assertEquals(true, state.targetPlaceAfter)
    }

    @Test
    fun oddCountGridShiftsLastCardRightInsteadOfDown() {
        val grid = listOf(
            ReorderItem("a", "s1", Rect(0f, 0f, 100f, 100f)),
            ReorderItem("c", "s2", Rect(0f, 200f, 100f, 300f)),
            ReorderItem("d", "s2", Rect(112f, 200f, 212f, 300f)),
            ReorderItem("e", "s2", Rect(0f, 312f, 100f, 412f)),
        )
        val state = ManualReorderState()
        state.begin("a", Offset(50f, 50f), grid[0].bounds)
        state.update(
            fingerAt = Offset(25f, 250f),
            items = grid,
            itemGapPx = 12f,
            horizontalCrossSectionSplit = true,
            gridColumns = 2,
        )

        // s2 原有 3 本（奇数），插入到最前时，最后一张 e 应右移到同行第 2 列，而不是下掉一行。
        assertEquals(Offset(112f, 0f), state.displacement["c"])
        assertEquals(Offset(-112f, 112f), state.displacement["d"])
        assertEquals(Offset(112f, 0f), state.displacement["e"])
    }
}
