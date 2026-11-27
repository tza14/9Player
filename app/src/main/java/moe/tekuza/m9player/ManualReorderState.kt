package moe.tekuza.m9player

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect

private const val MANUAL_REORDER_LOG_TAG = "ManualReorder"

/**
 * 状态机也会在 JVM 单测里运行；android.util.Log 在单测里没有实现，
 * 所以诊断日志失败时不能影响拖动逻辑。
 */
private inline fun reorderLog(message: () -> String) {
    runCatching { logDebug(MANUAL_REORDER_LOG_TAG, message) }
}

/**
 * 主页和书架库共用的手动排序状态机。
 *
 * 只负责“手指、槽位、目标、让位、落位”这些与布局无关的逻辑；
 * 容器仍然各自决定是 FlowRow 还是 LazyColumn。坐标由调用方统一传入
 * （主页传内容坐标，书架库传 root 坐标）。
 */
internal data class ReorderItem(
    val id: String,
    val sectionKey: String,
    val bounds: Rect,
)

internal class ManualReorderState {
    var draggingId by mutableStateOf<String?>(null)
        private set
    var finger by mutableStateOf(Offset.Zero)
        private set
    var moved by mutableStateOf(false)
        private set
    var targetSectionKey by mutableStateOf<String?>(null)
        private set
    var targetId by mutableStateOf<String?>(null)
        private set
    var targetPlaceAfter by mutableStateOf(false)
        private set
    var displacement by mutableStateOf<Map<String, Offset>>(emptyMap())
        private set

    private var grabOffset = Offset.Zero
    private var startBounds: Rect? = null
    private var startSectionKey: String? = null
    private var startIndex = -1

    /**
     * 跨 section 拖动时，源 section 是否在视觉上补位。
     * 书架库关掉它：源书架保持原位，避免下面的卡片被“吸”到左上角；
     * 只让目标 section 让出插入空间。
     */
    var closeSourceGap: Boolean = true

    var onDrop: (id: String, sectionKey: String, targetId: String?, placeAfter: Boolean) -> Unit =
        { _, _, _, _ -> }
    var onRename: (String) -> Unit = {}

    fun begin(id: String, fingerAtStart: Offset, bounds: Rect) {
        draggingId = id
        finger = fingerAtStart
        grabOffset = fingerAtStart - bounds.topLeft
        startBounds = bounds
        reorderLog { "begin id=$id finger=$fingerAtStart bounds=$bounds" }
        startSectionKey = null
        startIndex = -1
        moved = false
        targetSectionKey = null
        targetId = null
        targetPlaceAfter = false
        displacement = emptyMap()
    }

    fun update(
        fingerAt: Offset,
        items: List<ReorderItem>,
        itemGapPx: Float,
    ) {
        val id = draggingId ?: return
        finger = fingerAt
        moved = true
        // 和主页原实现一致：用被拖卡片中心命中槽位，而不是手指点。
        // 书架库也用它，拖动时目标判定不会因为抓在卡片边缘而偏一格。
        val targetPoint = startBounds?.let { bounds ->
            fingerAt + bounds.center - (bounds.topLeft + grabOffset)
        } ?: fingerAt
        val sourceItem = items.firstOrNull { it.id == id }
        val sourceSectionKey = sourceItem?.sectionKey
        val sourceItems = if (sourceSectionKey != null) {
            items.filter { it.sectionKey == sourceSectionKey }
        } else {
            emptyList()
        }
        if (sourceItem != null) {
            startSectionKey = sourceItem.sectionKey
            startIndex = sourceItems.indexOfFirst { it.id == id }
        }
        // 不能排除被拖卡片本身：主页原逻辑允许目标落回自己的原槽位，
        // 拖出去再拖回来时 target 仍是自己，松手不会改变顺序。
        val candidates = items
        // 目标带滞回：指针在两张卡交界处时，不要几毫秒内来回换目标。
        // 否则让位 offset 会反复反转，看起来就是卡片在乱跳/叠在一起。
        val stickyTarget = targetId?.let { currentId ->
            candidates.firstOrNull { it.id == currentId }?.takeIf { current ->
                val margin = minOf(current.bounds.width, current.bounds.height) * 0.08f
                targetPoint.x in (current.bounds.left - margin)..(current.bounds.right + margin) &&
                    targetPoint.y in (current.bounds.top - margin)..(current.bounds.bottom + margin)
            }
        }
        val target = stickyTarget
            ?: candidates.firstOrNull { it.bounds.contains(targetPoint) }
            ?: candidates.minByOrNull { (it.bounds.center - targetPoint).getDistanceSquared() }
            ?: run {
                targetSectionKey = null
                targetId = null
                targetPlaceAfter = false
                displacement = emptyMap()
                return
            }
        val targetItems = items.filter { it.sectionKey == target.sectionKey }
        val targetIndex = targetItems.indexOfFirst { it.id == target.id }
        val sourceIndexInTargetSection = targetItems.indexOfFirst { it.id == id }
        val rawPlaceAfter = if (sourceIndexInTargetSection >= 0) {
            targetIndex > sourceIndexInTargetSection
        } else {
            targetPoint.y > target.bounds.center.y ||
                (targetPoint.y == target.bounds.center.y && targetPoint.x > target.bounds.center.x)
        }
        // 跨 section 的 after 也要滞回，避免在目标卡中心线上抖动。
        val nextPlaceAfter = if (
            targetSectionKey == target.sectionKey &&
            targetId == target.id
        ) {
            val hysteresis = target.bounds.height * 0.12f
            if (targetPlaceAfter) {
                targetPoint.y > target.bounds.center.y - hysteresis
            } else {
                targetPoint.y > target.bounds.center.y + hysteresis
            }
        } else {
            rawPlaceAfter
        }
        // 目标槽位没变时不要每帧重新生成 displacement Map：
        // 每次赋值都会让整页卡片重组，首拖时尤其明显。
        if (
            targetSectionKey == target.sectionKey &&
            targetId == target.id &&
            targetPlaceAfter == nextPlaceAfter
        ) {
            return
        }
        targetSectionKey = target.sectionKey
        targetId = target.id
        targetPlaceAfter = nextPlaceAfter
        reorderLog {
            "target id=$id section=${target.sectionKey} target=${target.id} after=$nextPlaceAfter"
        }
        displacement = buildDisplacement(
            items = items,
            sourceId = id,
            sourceSectionKey = sourceItem?.sectionKey,
            sourceIndex = startIndex,
            targetSectionKey = target.sectionKey,
            targetIndex = targetIndex,
            placeAfter = targetPlaceAfter,
            itemGapPx = itemGapPx,
        )
    }

    fun end() {
        val id = draggingId ?: return
        val sectionKey = targetSectionKey
        val target = targetId
        val after = targetPlaceAfter
        val wasMoved = moved
        reorderLog {
            "end id=$id moved=$wasMoved section=$sectionKey target=$target after=$after"
        }
        reset()
        if (!wasMoved) {
            onRename(id)
        } else if (sectionKey != null) {
            onDrop(id, sectionKey, target, after)
        }
    }

    fun cancel() = reset()

    fun translationFor(id: String, bounds: Rect): Offset {
        if (draggingId != id) return Offset.Zero
        return finger - bounds.topLeft - grabOffset
    }



    private fun reset() {
        draggingId = null
        finger = Offset.Zero
        grabOffset = Offset.Zero
        startBounds = null
        startSectionKey = null
        startIndex = -1
        moved = false
        targetSectionKey = null
        targetId = null
        targetPlaceAfter = false
        displacement = emptyMap()
    }

    /**
     * 先算最终顺序，再把每张卡映射到“最终 index 对应的旧槽位”。
     *
     * 不再让每张卡自己找前/后邻居：原来的 shiftDown 里第一张用 next、
     * 后面却用 previous，会让多个卡落到同一槽位，表现为叠在一起或
     * 往左上角飞。按 index 映射天然是一一对应的置换，不会重叠。
     */
    private fun buildDisplacement(
        items: List<ReorderItem>,
        sourceId: String,
        sourceSectionKey: String?,
        sourceIndex: Int,
        targetSectionKey: String,
        targetIndex: Int,
        placeAfter: Boolean,
        itemGapPx: Float,
    ): Map<String, Offset> {
        if (sourceSectionKey == null || sourceIndex < 0 || targetIndex < 0) {
            return emptyMap()
        }
        val sourceItem = items.firstOrNull { it.id == sourceId } ?: return emptyMap()
        val result = mutableMapOf<String, Offset>()
        val targetItems = items.filter { it.sectionKey == targetSectionKey }
        if (targetItems.isEmpty()) return emptyMap()

        if (targetSectionKey != sourceSectionKey) {
            val insertIndex = (targetIndex + if (placeAfter) 1 else 0)
                .coerceIn(0, targetItems.size)
            val targetFinal = targetItems.toMutableList().apply {
                add(insertIndex, sourceItem)
            }
            mapToFinalSlots(targetItems, targetFinal, sourceId, itemGapPx, result)

            val sourceItems = items.filter { it.sectionKey == sourceSectionKey }
            if (closeSourceGap) {
                val sourceFinal = sourceItems.filterNot { it.id == sourceId }
                mapToFinalSlots(sourceItems, sourceFinal, sourceId, itemGapPx, result)
            }
            return result
        }

        val base = targetItems.filterNot { it.id == sourceId }
        val baseTargetIndex = targetIndex - if (sourceIndex < targetIndex) 1 else 0
        val insertIndex = (baseTargetIndex + if (placeAfter) 1 else 0)
            .coerceIn(0, base.size)
        val finalOrder = base.toMutableList().apply { add(insertIndex, sourceItem) }
        mapToFinalSlots(targetItems, finalOrder, sourceId, itemGapPx, result)
        return result
    }

    private fun mapToFinalSlots(
        sectionItems: List<ReorderItem>,
        finalOrder: List<ReorderItem>,
        sourceId: String,
        itemGapPx: Float,
        result: MutableMap<String, Offset>,
    ) {
        val finalIndexById = finalOrder.withIndex().associate { it.value.id to it.index }
        for (item in sectionItems) {
            if (item.id == sourceId) continue
            val newIndex = finalIndexById[item.id] ?: continue
            val slot = sectionSlotTopLeft(sectionItems, newIndex, itemGapPx)
            val delta = slot - item.bounds.topLeft
            if (delta != Offset.Zero) {
                result[item.id] = delta
            }
        }
    }

    private fun sectionSlotTopLeft(
        sectionItems: List<ReorderItem>,
        index: Int,
        itemGapPx: Float,
    ): Offset {
        if (index < sectionItems.size) {
            return sectionItems[index].bounds.topLeft
        }
        // 追加到末尾时没有“下一张卡”的槽位可用。下一行左列是安全的
        // 虚拟槽位；右列卡片会自然左移一格，不会竖着掉。
        val last = sectionItems.last().bounds
        val firstLeft = sectionItems.first().bounds.left
        return Offset(firstLeft, last.bottom + itemGapPx)
    }
}
