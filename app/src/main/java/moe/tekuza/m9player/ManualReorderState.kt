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
    private var targetAnchorCenter = Offset.Zero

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
        targetAnchorCenter = Offset.Zero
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
        horizontalCrossSectionSplit: Boolean = false,
        gridColumns: Int = 1,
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
        val sourceSectionKey = sourceItem?.sectionKey ?: startSectionKey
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
        val target = candidates.firstOrNull { it.bounds.contains(targetPoint) }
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
        val targetChanged = targetSectionKey != target.sectionKey || targetId != target.id
        if (targetChanged) {
            // 目标卡片的实时 bounds 会被让位动画移动；用第一次命中时的
            // 中心做 after 判断，避免 bounds 抖动导致 after 每秒翻转几十次。
            targetAnchorCenter = target.bounds.center
        }
        val rawPlaceAfter = if (sourceIndexInTargetSection >= 0) {
            targetIndex > sourceIndexInTargetSection
        } else if (horizontalCrossSectionSplit) {
            targetPoint.x > targetAnchorCenter.x ||
                (targetPoint.x == targetAnchorCenter.x && targetPoint.y > targetAnchorCenter.y)
        } else {
            targetPoint.y > targetAnchorCenter.y ||
                (targetPoint.y == targetAnchorCenter.y && targetPoint.x > targetAnchorCenter.x)
        }
        val nextPlaceAfter = rawPlaceAfter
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
        displacement = buildDisplacement(
            items = items,
            sourceId = id,
            sourceSectionKey = sourceSectionKey,
            sourceIndex = startIndex,
            targetSectionKey = target.sectionKey,
            targetIndex = targetIndex,
            placeAfter = targetPlaceAfter,
            itemGapPx = itemGapPx,
            gridColumns = gridColumns,
        )
        reorderLog {
            "target id=$id section=${target.sectionKey} target=${target.id} " +
                "sourceIndex=$startIndex targetIndex=$targetIndex after=$targetPlaceAfter " +
                "disp=${displacement.entries.joinToString { "${it.key.take(8)}:${it.value}" }}"
        }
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
        targetAnchorCenter = Offset.Zero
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
        gridColumns: Int,
    ): Map<String, Offset> {
        if (sourceSectionKey == null || sourceIndex < 0 || targetIndex < 0) {
            return emptyMap()
        }
        // 源 section 滚出 LazyColumn 被回收后，items 里可能暂时没有 sourceItem；
        // 用起拖时保存的 bounds 占位即可继续计算目标 section 的让位。
        val sourceItem = items.firstOrNull { it.id == sourceId }
            ?: startBounds?.let { ReorderItem(sourceId, sourceSectionKey, it) }
            ?: return emptyMap()
        val result = mutableMapOf<String, Offset>()
        val targetItems = items.filter { it.sectionKey == targetSectionKey }
        if (targetItems.isEmpty()) return emptyMap()

        if (targetSectionKey != sourceSectionKey) {
            val insertIndex = (targetIndex + if (placeAfter) 1 else 0)
                .coerceIn(0, targetItems.size)
            val targetFinal = targetItems.toMutableList().apply {
                add(insertIndex, sourceItem)
            }
            mapToFinalSlots(targetItems, targetFinal, sourceId, itemGapPx, gridColumns, result)

            val sourceItems = items.filter { it.sectionKey == sourceSectionKey }
            if (closeSourceGap) {
                val sourceFinal = sourceItems.filterNot { it.id == sourceId }
                mapToFinalSlots(sourceItems, sourceFinal, sourceId, itemGapPx, gridColumns, result)
            }
            return result
        }

        val base = targetItems.filterNot { it.id == sourceId }
        val baseTargetIndex = targetIndex - if (sourceIndex < targetIndex) 1 else 0
        val insertIndex = (baseTargetIndex + if (placeAfter) 1 else 0)
            .coerceIn(0, base.size)
        val finalOrder = base.toMutableList().apply { add(insertIndex, sourceItem) }
        mapToFinalSlots(targetItems, finalOrder, sourceId, itemGapPx, gridColumns, result)
        return result
    }

    private fun mapToFinalSlots(
        sectionItems: List<ReorderItem>,
        finalOrder: List<ReorderItem>,
        sourceId: String,
        itemGapPx: Float,
        gridColumns: Int,
        result: MutableMap<String, Offset>,
    ) {
        val finalIndexById = finalOrder.withIndex().associate { it.value.id to it.index }
        for (item in sectionItems) {
            if (item.id == sourceId) continue
            val newIndex = finalIndexById[item.id] ?: continue
            val slot = sectionSlotTopLeft(sectionItems, newIndex, itemGapPx, gridColumns)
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
        gridColumns: Int,
    ): Offset {
        if (index < sectionItems.size) {
            return sectionItems[index].bounds.topLeft
        }
        val last = sectionItems.last().bounds
        val firstLeft = sectionItems.first().bounds.left
        // 多列网格且新槽位不在行首（例如奇数本书的末尾）时，虚拟槽位在同行右侧一列，
        // 避免最后一张卡竖着往下掉一行并撑开多余空白。
        if (gridColumns > 1 && index % gridColumns != 0) {
            val colStep = if (sectionItems.size >= 2) {
                sectionItems[1].bounds.left - firstLeft
            } else {
                last.width + itemGapPx
            }
            return Offset(last.left + colStep, last.top)
        }
        return Offset(firstLeft, last.bottom + itemGapPx)
    }
}
