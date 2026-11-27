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
}
