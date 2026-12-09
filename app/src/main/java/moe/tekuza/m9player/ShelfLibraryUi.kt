package moe.tekuza.m9player

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.zIndex
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/* -------------------------------------------------------------------------
 * 主页/书架库共用的入口
 * ---------------------------------------------------------------------- */

/**
 * 主页/书架库标题旁的 Shelves 入口。
 * 关闭书架库时保留一个不可点的图标（用户要求“就是单纯图标”），不隐藏入口。
 */
@Composable
@OptIn(ExperimentalFoundationApi::class)
internal fun ShelfLibraryEntryIcon(
    enabled: Boolean,
    active: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tint = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
        active -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val interaction = if (enabled) {
        Modifier.combinedClickable(
            onClick = onClick,
            onLongClick = onLongClick
        )
    } else {
        Modifier
    }
    Icon(
        painter = painterResource(R.drawable.ic_shelves_24dp),
        contentDescription = stringResource(R.string.shelf_library_title),
        tint = tint,
        modifier = modifier
            .then(interaction)
            .padding(6.dp)
            .size(24.dp)
    )
}

@Composable
internal fun ShelfMoveMenu(
    expanded: Boolean,
    shelves: List<BookShelf>,
    selectedCount: Int,
    onDismiss: () -> Unit,
    onMoveToShelf: (String?) -> Unit,
    onCreateShelf: () -> Unit,
    modifier: Modifier = Modifier
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        modifier = modifier
    ) {
        if (selectedCount > 0) {
            Text(
                text = stringResource(R.string.shelf_move_selected_count, selectedCount),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
            HorizontalDivider()
        }
        DropdownMenuItem(
            text = { Text(stringResource(R.string.shelf_new_shelf_menu)) },
            leadingIcon = { Icon(Icons.Outlined.Add, contentDescription = null) },
            onClick = {
                onDismiss()
                onCreateShelf()
            }
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.shelf_uncategorized)) },
            leadingIcon = { Icon(Icons.Outlined.Inbox, contentDescription = null) },
            onClick = {
                onDismiss()
                onMoveToShelf(null)
            }
        )
        if (shelves.isNotEmpty()) {
            HorizontalDivider()
            shelves.forEach { shelf ->
                DropdownMenuItem(
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(shelf.name)
                            Text(
                                text = stringResource(R.string.shelf_book_count, shelf.bookIds.size),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    onClick = {
                        onDismiss()
                        onMoveToShelf(shelf.id)
                    }
                )
            }
        }
    }
}

/** 顶栏左侧的书架库入口，附带多选时的「移到书架」菜单。 */
@Composable
internal fun ShelfLibraryHeaderEntry(
    enabled: Boolean,
    active: Boolean,
    selectedCount: Int,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    shelves: List<BookShelf>,
    menuExpanded: Boolean,
    onMenuDismiss: () -> Unit,
    onMoveToShelf: (String?) -> Unit,
    onCreateShelf: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier) {
        ShelfLibraryEntryIcon(
            enabled = enabled,
            active = active,
            onClick = onClick,
            // 未进入书架库时，这个入口只是“进入书架库”的按钮；
            // 长按新建书架只在书架库内部（active）生效。
            onLongClick = if (active) onLongClick else ({})
        )
        ShelfMoveMenu(
            expanded = menuExpanded,
            shelves = shelves,
            selectedCount = selectedCount,
            onDismiss = onMenuDismiss,
            onMoveToShelf = onMoveToShelf,
            onCreateShelf = onCreateShelf
        )
    }
}

/** 主页/书架库共用的「显示」菜单；两边各自持有状态，互不覆盖。 */
@Composable
internal fun LibraryDisplayMenu(
    expanded: Boolean,
    sort: HomeLibrarySort,
    view: HomeLibraryView,
    coverAspect: HomeCoverAspect,
    onDismiss: () -> Unit,
    onSortChange: (HomeLibrarySort) -> Unit,
    onViewChange: (HomeLibraryView) -> Unit,
    onCoverAspectChange: (HomeCoverAspect) -> Unit
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss
    ) {
        HomeLibrarySort.entries.forEach { option ->
            DropdownMenuItem(
                text = { Text(stringResource(homeSortLabelRes(option))) },
                leadingIcon = if (sort == option) {
                    { Icon(Icons.Outlined.Check, contentDescription = null) }
                } else {
                    null
                },
                onClick = {
                    onSortChange(option)
                    onDismiss()
                }
            )
        }
        HorizontalDivider()
        DropdownMenuItem(
            text = {
                Text(
                    "${stringResource(R.string.home_display_menu)}：" +
                        if (view == HomeLibraryView.BOOKSHELF) {
                            stringResource(R.string.home_display_bookshelf)
                        } else {
                            stringResource(R.string.home_display_list)
                        }
                )
            },
            onClick = {
                onViewChange(
                    if (view == HomeLibraryView.BOOKSHELF) {
                        HomeLibraryView.LIST
                    } else {
                        HomeLibraryView.BOOKSHELF
                    }
                )
                onDismiss()
            }
        )
        DropdownMenuItem(
            text = {
                Text(
                    if (coverAspect == HomeCoverAspect.BOOK) {
                        stringResource(R.string.home_cover_aspect_book)
                    } else {
                        stringResource(R.string.home_cover_aspect_square)
                    }
                )
            },
            onClick = {
                onCoverAspectChange(
                    if (coverAspect == HomeCoverAspect.BOOK) {
                        HomeCoverAspect.SQUARE
                    } else {
                        HomeCoverAspect.BOOK
                    }
                )
                onDismiss()
            }
        )
    }
}

/* -------------------------------------------------------------------------
 * 书架库浏览页
 * ---------------------------------------------------------------------- */

internal data class ShelfLibrarySection(
    val key: String,
    val shelf: BookShelf?,
    val name: String,
    val books: List<ReaderBook>
) {
    val indexLabel: String
        get() = name.trim().take(1).uppercase(Locale.ROOT).ifBlank { "?" }
}

private fun sortShelfBooks(
    books: List<ReaderBook>,
    sort: HomeLibrarySort,
    snapshots: Map<String, BookReaderPlaybackSnapshot>,
    manualOrderIndex: Map<String, Int>
): List<ReaderBook> = when (sort) {
    HomeLibrarySort.TITLE -> books.sortedWith(
        compareBy({ it.title.lowercase(Locale.ROOT) }, { it.id })
    )
    HomeLibrarySort.RECENT -> books.sortedWith(
        compareByDescending<ReaderBook> {
            maxOf(it.addedAtMs, snapshots[it.id]?.updatedAtMs ?: 0L)
        }.thenBy { it.title.lowercase(Locale.ROOT) }.thenBy { it.id }
    )
    HomeLibrarySort.MANUAL -> books.sortedBy { manualOrderIndex[it.id] ?: Int.MAX_VALUE }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
internal fun ShelfLibraryPage(
    books: List<ReaderBook>,
    shelves: List<BookShelf>,
    selectedBookIds: Set<String>,
    isSelectionMode: Boolean,
    snapshots: Map<String, BookReaderPlaybackSnapshot>,
    coverAspect: HomeCoverAspect,
    sort: HomeLibrarySort,
    manualOrder: List<String>,
    sectionOrder: List<String> = emptyList(),
    view: HomeLibraryView,
    coverFocusEditMode: Boolean,
    collapsedShelfIds: Set<String>,
    activeShelfId: String?,
    onToggleShelf: (String) -> Unit,
    onShelfLongPress: (BookShelf) -> Unit,
    onToggleShelfBooks: (List<String>) -> Unit,
    onToggleBookSelection: (String) -> Unit,
    onMoveBookInManualOrder: (String, String?, String?, Boolean) -> Unit,
    onOpenBook: (ReaderBook) -> Unit,
    onRenameBook: (ReaderBook) -> Unit,
    onToggleCoverFocus: (ReaderBook) -> Unit,
    onAdjustCover: (ReaderBook) -> Unit,
    onAddShelf: () -> Unit,
    onMoveShelf: (String, String, Boolean) -> Unit,
    listState: LazyListState,
    statusText: String? = null,
    statusIsError: Boolean = false,
    modifier: Modifier = Modifier
) {
    val unshelvedName = stringResource(R.string.shelf_uncategorized)
    val shelfByBookId = remember(shelves) {
        buildMap {
            shelves.forEach { shelf ->
                shelf.bookIds.forEach { bookId ->
                    if (!containsKey(bookId)) put(bookId, shelf.id)
                }
            }
        }
    }
    val unshelvedBooks = remember(books, shelfByBookId) {
        books.filter { shelfByBookId[it.id] == null }
    }
    val manualOrderIndex = remember(manualOrder) {
        manualOrder.withIndex().associate { (index, id) -> id to index }
    }
    val sections = remember(
        books,
        shelves,
        shelfByBookId,
        sort,
        snapshots,
        unshelvedName,
        manualOrderIndex,
        sectionOrder
    ) {
        val shelfById = shelves.associateBy { it.id }
        val orderedKeys = reconcileShelfSectionOrder(sectionOrder, shelves)
        buildList {
            orderedKeys.forEach { key ->
                if (key == UNSHELVED_SECTION_KEY) {
                    if (unshelvedBooks.isNotEmpty()) {
                        add(
                            ShelfLibrarySection(
                                key = UNSHELVED_SECTION_KEY,
                                shelf = null,
                                name = unshelvedName,
                                books = sortShelfBooks(unshelvedBooks, sort, snapshots, manualOrderIndex)
                            )
                        )
                    }
                } else {
                    val shelf = shelfById[key] ?: return@forEach
                    // 没有书的书架不出现在书架库浏览页里；它仍然保留在书架设置中。
                    val shelfBooks = sortShelfBooks(
                        books.filter { shelfByBookId[it.id] == shelf.id },
                        sort,
                        snapshots,
                        manualOrderIndex
                    )
                    if (shelfBooks.isNotEmpty()) {
                        add(
                            ShelfLibrarySection(
                                key = shelf.id,
                                shelf = shelf,
                                name = shelf.name,
                                books = shelfBooks
                            )
                        )
                    }
                }
            }
        }
    }

    val scope = rememberCoroutineScope()
    val manualSortEnabled = sort == HomeLibrarySort.MANUAL &&
        !isSelectionMode &&
        !coverFocusEditMode
    val density = LocalDensity.current
    val manualReorder = remember { ManualReorderState() }
    manualReorder.onRename = { bookId ->
        books.firstOrNull { it.id == bookId }?.let(onRenameBook)
    }
    manualReorder.onDrop = { bookId, sectionKey, targetBookId, placeAfter ->
        sections.firstOrNull { it.key == sectionKey }?.let { targetSection ->
            onMoveBookInManualOrder(
                bookId,
                targetSection.shelf?.id,
                targetBookId,
                placeAfter,
            )
        }
    }
    val draggingBookId = manualReorder.draggingId
    val displacementByBook = manualReorder.displacement
    val targetSectionKey = manualReorder.targetSectionKey
    val targetBookId = manualReorder.targetId
    val targetPlaceAfter = manualReorder.targetPlaceAfter
    var dragStartRoot by remember { mutableStateOf(Offset.Zero) }
    var draggingShelfKey by remember { mutableStateOf<String?>(null) }
    var shelfDragStartRoot by remember { mutableStateOf(Offset.Zero) }
    var shelfDragFingerRoot by remember { mutableStateOf(Offset.Zero) }
    var shelfDragStartBounds by remember { mutableStateOf<Rect?>(null) }
    var shelfDragGrabOffset by remember { mutableStateOf(Offset.Zero) }
    var shelfDragEnteredTargets by remember { mutableStateOf(false) }
    var shelfDragTargetKey by remember { mutableStateOf<String?>(null) }
    var suppressBookClickId by remember { mutableStateOf<String?>(null) }
    var suppressHeaderClickKey by remember { mutableStateOf<String?>(null) }
    val bookBounds = remember { mutableStateMapOf<String, Rect>() }
    val headerBounds = remember { mutableStateMapOf<String, Rect>() }
    var pageBounds by remember { mutableStateOf<Rect?>(null) }
    var listViewportBounds by remember { mutableStateOf<Rect?>(null) }
    // 拖动浮层不能依赖“当前还在 bookBounds 里的这一帧”：自动滚动把源卡片
    // 移出 LazyColumn 后 bounds 可能暂时缺失，浮层会跳到左上角或消失。
    var dragPreviewStartBounds by remember { mutableStateOf<Rect?>(null) }
    var dragPreviewBook by remember { mutableStateOf<ReaderBook?>(null) }
    val draggedBook = books.firstOrNull { it.id == draggingBookId } ?: dragPreviewBook

    val latestSections by rememberUpdatedState(sections)
    val latestBooks by rememberUpdatedState(books)
    val latestView by rememberUpdatedState(view)
    val latestOnRenameBook by rememberUpdatedState(onRenameBook)
    val latestOnShelfLongPress by rememberUpdatedState(onShelfLongPress)
    val latestOnMoveShelf by rememberUpdatedState(onMoveShelf)

    fun currentDragItemGapPx(): Float = with(density) {
        (if (latestView == HomeLibraryView.BOOKSHELF) 12.dp else 10.dp).toPx()
    }
    fun reorderItems(): List<ReorderItem> = latestSections.flatMap { section ->
        section.books.mapNotNull { book ->
            bookBounds[book.id]?.let { bounds ->
                ReorderItem(book.id, section.key, bounds)
            }
        }
    }
    fun updateManualTarget() {
        if (manualReorder.draggingId == null) return
        val isBookshelf = latestView == HomeLibraryView.BOOKSHELF
        manualReorder.update(
            fingerAt = manualReorder.finger,
            items = reorderItems(),
            itemGapPx = currentDragItemGapPx(),
            horizontalCrossSectionSplit = isBookshelf,
            gridColumns = if (isBookshelf) 2 else 1,
        )
    }
    fun startManualDragAtRoot(bookId: String, fingerRoot: Offset) {
        // 长按后的抬手不能被卡片的 onClick 当成普通点击（否则会直接打开书）。
        suppressBookClickId = bookId
        val bounds = bookBounds[bookId] ?: return
        dragStartRoot = fingerRoot
        dragPreviewStartBounds = bounds
        dragPreviewBook = latestBooks.firstOrNull { it.id == bookId }
        manualReorder.begin(bookId, fingerRoot, bounds)
    }
    fun moveManualDrag(total: Offset) {
        if (manualReorder.draggingId == null) return
        val isBookshelf = latestView == HomeLibraryView.BOOKSHELF
        manualReorder.update(
            fingerAt = dragStartRoot + total,
            items = reorderItems(),
            itemGapPx = currentDragItemGapPx(),
            horizontalCrossSectionSplit = isBookshelf,
            gridColumns = if (isBookshelf) 2 else 1,
        )
    }
    fun endManualDrag() {
        manualReorder.end()
        dragStartRoot = Offset.Zero
        dragPreviewStartBounds = null
        dragPreviewBook = null
    }
    fun resetManualDrag() {
        manualReorder.cancel()
        dragStartRoot = Offset.Zero
        dragPreviewStartBounds = null
        dragPreviewBook = null
    }

    fun resetShelfDrag() {
        draggingShelfKey = null
        shelfDragStartRoot = Offset.Zero
        shelfDragFingerRoot = Offset.Zero
        shelfDragStartBounds = null
        shelfDragGrabOffset = Offset.Zero
        shelfDragEnteredTargets = false
        shelfDragTargetKey = null
    }
    fun startShelfDrag(sectionKey: String, fingerRoot: Offset) {
        val bounds = headerBounds[sectionKey] ?: return
        suppressHeaderClickKey = sectionKey
        draggingShelfKey = sectionKey
        shelfDragStartRoot = fingerRoot
        shelfDragFingerRoot = fingerRoot
        shelfDragStartBounds = bounds
        shelfDragGrabOffset = fingerRoot - bounds.topLeft
        shelfDragEnteredTargets = false
        shelfDragTargetKey = sectionKey
    }
    fun updateShelfDragTarget() {
        val sourceKey = draggingShelfKey ?: return
        val height = shelfDragStartBounds?.height ?: 0f
        val centerY = shelfDragFingerRoot.y - shelfDragGrabOffset.y + height / 2f
        val candidates = latestSections.mapNotNull { section ->
            headerBounds[section.key]?.let { bounds -> section to bounds }
        }
        val directHit = candidates.firstOrNull { (_, bounds) ->
            centerY in bounds.top..bounds.bottom
        }
        if (directHit != null) {
            // 仅在真正命中其他书架条后才开启越界最近吸附，避免展开态折叠瞬间
            // 手指仍停在下方空白区时立即吸附到末尾书架。
            if (directHit.first.key != sourceKey) {
                shelfDragEnteredTargets = true
            }
            shelfDragTargetKey = directHit.first.key
            return
        }
        if (!shelfDragEnteredTargets) {
            shelfDragTargetKey = sourceKey
            return
        }
        val target = candidates.minByOrNull { (_, bounds) ->
            kotlin.math.abs(bounds.center.y - centerY)
        }
        shelfDragTargetKey = target?.first?.key ?: sourceKey
    }
    fun moveShelfDrag(total: Offset) {
        if (draggingShelfKey == null) return
        shelfDragFingerRoot = shelfDragStartRoot + total
        updateShelfDragTarget()
    }
    fun endShelfDrag() {
        val sourceKey = draggingShelfKey ?: return
        val targetKey = shelfDragTargetKey
        val currentSections = latestSections
        val sourceIndex = currentSections.indexOfFirst { it.key == sourceKey }
        val targetIndex = currentSections.indexOfFirst { it.key == targetKey }
        resetShelfDrag()
        if (targetKey != null && targetIndex >= 0 && sourceIndex >= 0 && targetIndex != sourceIndex) {
            latestOnMoveShelf(sourceKey, targetKey, targetIndex > sourceIndex)
        }
    }
    val headerDisplacementByKey: Map<String, Offset> = run {
        if (draggingShelfKey == null || shelfDragTargetKey == null) {
            return@run emptyMap()
        }
        val sourceIndex = sections.indexOfFirst { it.key == draggingShelfKey }
        val targetIndex = sections.indexOfFirst { it.key == shelfDragTargetKey }
        if (sourceIndex < 0 || targetIndex < 0 || sourceIndex == targetIndex) {
            return@run emptyMap()
        }
        val result = mutableMapOf<String, Offset>()
        if (sourceIndex < targetIndex) {
            for (index in sourceIndex + 1..targetIndex) {
                val previous = headerBounds[sections[index - 1].key] ?: continue
                val current = headerBounds[sections[index].key] ?: continue
                result[sections[index].key] = previous.topLeft - current.topLeft
            }
        } else {
            for (index in targetIndex until sourceIndex) {
                val next = headerBounds[sections[index + 1].key] ?: continue
                val current = headerBounds[sections[index].key] ?: continue
                result[sections[index].key] = next.topLeft - current.topLeft
            }
        }
        result
    }
    val effectiveCollapsedShelfIds = remember(collapsedShelfIds, draggingShelfKey, sections) {
        if (draggingShelfKey != null) sections.mapTo(mutableSetOf()) { it.key } else collapsedShelfIds
    }
    val indexEntries = remember(sections, effectiveCollapsedShelfIds) {
        var cursor = 0
        sections.map { section ->
            val headerIndex = cursor
            cursor += 1
            if (section.key !in effectiveCollapsedShelfIds) cursor += 1
            headerIndex to section
        }
    }
    val firstVisibleIndex by remember { derivedStateOf { listState.firstVisibleItemIndex } }
    val activeIndexKey = remember(firstVisibleIndex, indexEntries) {
        indexEntries.lastOrNull { it.first <= firstVisibleIndex }?.second?.key
    }
    val guardedOpenBook: (ReaderBook) -> Unit = { book ->
        if (suppressBookClickId == book.id) {
            suppressBookClickId = null
        } else {
            onOpenBook(book)
        }
    }
    LaunchedEffect(suppressBookClickId, draggingBookId) {
        if (suppressBookClickId != null && draggingBookId == null) {
            delay(300)
            suppressBookClickId = null
        }
    }
    LaunchedEffect(suppressHeaderClickKey, draggingShelfKey) {
        if (suppressHeaderClickKey != null && draggingShelfKey == null) {
            delay(300)
            suppressHeaderClickKey = null
        }
    }
    LaunchedEffect(draggingBookId) {
        while (manualReorder.draggingId != null) {
            val viewport = listViewportBounds
            // 必须每帧从状态机读当前手指位置；直接的 dragFingerRoot 是
            // composition 捕获值，effect 不重启的话会永远停在拖起时的位置。
            val finger = manualReorder.finger
            if (viewport != null) {
                val edge = with(density) { 72.dp.toPx() }
                val maxStep = with(density) { 26.dp.toPx() }
                val delta = when {
                    finger.y < viewport.top + edge -> {
                        -(((viewport.top + edge - finger.y) / edge).coerceIn(0f, 1f) * maxStep)
                    }
                    finger.y > viewport.bottom - edge -> {
                        ((finger.y - (viewport.bottom - edge)) / edge).coerceIn(0f, 1f) * maxStep
                    }
                    else -> 0f
                }
                if (delta != 0f) {
                    listState.scrollBy(delta)
                    updateManualTarget()
                }
            }
            delay(16)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { pageBounds = it.boundsInRoot() }
            .pointerInput(manualSortEnabled) {
                if (!manualSortEnabled) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val page = pageBounds ?: return@awaitEachGesture
                    val finger = page.topLeft + down.position
                    val hitBookId = bookBounds.entries
                        .firstOrNull { (_, bounds) -> bounds.contains(finger) }
                        ?.key
                    val hitHeaderKey = if (hitBookId == null) {
                        headerBounds.entries
                            .firstOrNull { (_, bounds) -> bounds.contains(finger) }
                            ?.key
                    } else {
                        null
                    }
                    if (hitBookId == null && hitHeaderKey == null) {
                        return@awaitEachGesture
                    }
                    awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
                    // 和主页一致：长按本身不拿起卡片/书架条；先等手指真正移动超过
                    // 阈值，才开始拖拽。外层 Box 坐标在 LazyColumn 收缩时稳定不变，
                    // 避免书架条收缩时产生跳变导致不跟手。
                    if (hitBookId != null) {
                        suppressBookClickId = hitBookId
                    } else if (hitHeaderKey != null) {
                        suppressHeaderClickKey = hitHeaderKey
                    }
                    var total = Offset.Zero
                    var activation = Offset.Zero
                    var dragging = false
                    val dragSlop = with(density) { 8.dp.toPx() }
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            // 长按已经成立，抬手必须在这里吞掉；否则子节点的
                            // combinedClickable 还会再收到一次 onClick。
                            change.consume()
                            break
                        }
                        val delta = change.positionChange()
                        if (delta != Offset.Zero) {
                            total += delta
                            if (!dragging) {
                                activation += delta
                                if (activation.getDistance() < dragSlop) {
                                    change.consume()
                                    continue
                                }
                                dragging = true
                                if (hitBookId != null) {
                                    startManualDragAtRoot(hitBookId, finger)
                                } else if (hitHeaderKey != null) {
                                    startShelfDrag(hitHeaderKey, finger)
                                }
                            }
                            if (hitBookId != null) {
                                moveManualDrag(total)
                            } else {
                                moveShelfDrag(total)
                            }
                            change.consume()
                        }
                    }
                    if (hitBookId != null) {
                        if (dragging) {
                            endManualDrag()
                        } else {
                            resetManualDrag()
                            latestBooks.firstOrNull { it.id == hitBookId }?.let(latestOnRenameBook)
                        }
                    } else if (hitHeaderKey != null) {
                        if (dragging) {
                            endShelfDrag()
                        } else {
                            resetShelfDrag()
                            latestSections.firstOrNull { it.key == hitHeaderKey }?.shelf?.let(latestOnShelfLongPress)
                        }
                    }
                }
            }
    ) {
        LazyColumn(
            state = listState,
            userScrollEnabled = draggingBookId == null && draggingShelfKey == null,
            // 索引是浮在内容上的，不再用 end padding 给它让位；
            // 这样书架库的卡片宽度和主页完全一致。
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { listViewportBounds = it.boundsInRoot() },
            contentPadding = PaddingValues(bottom = 72.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            sections.forEach { section ->
                item(key = "shelf-header-${section.key}") {
                    DisposableEffect(section.key) {
                        onDispose { headerBounds.remove(section.key) }
                    }
                    ShelfLibraryHeader(
                        section = section,
                        isCollapsed = section.key in effectiveCollapsedShelfIds,
                        isSelectionMode = isSelectionMode,
                        selectedBookIds = selectedBookIds,
                        isActive = section.shelf?.id != null && section.shelf.id == activeShelfId,
                        isDragging = draggingShelfKey == section.key,
                        isDropTarget = shelfDragTargetKey == section.key && draggingShelfKey != section.key,
                        manualSortEnabled = manualSortEnabled,
                        displacement = headerDisplacementByKey[section.key] ?: Offset.Zero,
                        onBounds = { bounds -> headerBounds[section.key] = bounds },
                        onClick = {
                            if (suppressHeaderClickKey == section.key) {
                                suppressHeaderClickKey = null
                            } else if (isSelectionMode) {
                                onToggleShelfBooks(section.books.map { it.id })
                            } else {
                                onToggleShelf(section.key)
                            }
                        },
                        onLongClick = {
                            section.shelf?.let(onShelfLongPress)
                        },
                        onToggleSelection = {
                            onToggleShelfBooks(section.books.map { it.id })
                        }
                    )
                }
                if (section.key !in effectiveCollapsedShelfIds) {
                    item(key = "shelf-books-${section.key}") {
                        val latestSectionBooks by rememberUpdatedState(section.books)
                        DisposableEffect(section.key) {
                            onDispose {
                                latestSectionBooks.forEach { bookBounds.remove(it.id) }
                            }
                        }
                        // 让位是 offset，不会改变 section 测量高度；把向下
                        // 让出的空间补成 section 的额外底部高度，避免卡片
                        // 画到下一段上面。
                        val sectionBookIds = section.books.mapTo(mutableSetOf()) { it.id }
                        // 跨书架拖入且最后一行已满时，末尾追加/插到最后一本前后都不生成
                        // 下一行空槽位：追加用右侧蓝条，插到最后一本前用中间蓝条。
                        // 同书架内拖动不会增加行数，必须走正常让位动画。
                        val lastRowFull = view == HomeLibraryView.BOOKSHELF &&
                            draggingBookId != null &&
                            draggingBookId !in sectionBookIds &&
                            section.books.size >= 2 &&
                            section.books.size % 2 == 0
                        val lastBook = section.books.lastOrNull()
                        val secondLastBook = section.books.getOrNull(section.books.lastIndex - 1)
                        val insertBeforeSecondLast = lastRowFull &&
                            targetBookId == secondLastBook?.id &&
                            !targetPlaceAfter
                        val appendAtEnd = lastRowFull &&
                            targetBookId == lastBook?.id &&
                            targetPlaceAfter
                        val insertBeforeLast = lastRowFull && (
                            (targetBookId == lastBook?.id && !targetPlaceAfter) ||
                                (targetBookId == secondLastBook?.id && targetPlaceAfter)
                            )
                        val effectiveDisplacement = if (
                            insertBeforeSecondLast || insertBeforeLast || appendAtEnd
                        ) {
                            emptyMap()
                        } else {
                            displacementByBook.filterKeys { it in sectionBookIds }
                        }
                        logDebug("ManualReorder") {
                            "bars section=${section.name} start=$insertBeforeSecondLast " +
                                "before=$insertBeforeLast append=$appendAtEnd " +
                                "size=${section.books.size} view=$view target=$targetBookId " +
                                "after=$targetPlaceAfter disp=${effectiveDisplacement.size}"
                        }
                        val extraBottomPx = effectiveDisplacement.values
                            .maxOfOrNull { it.y.coerceAtLeast(0f) }
                            ?: 0f
                        val animatedExtraBottom by animateDpAsState(
                            targetValue = with(density) { extraBottomPx.toDp() },
                            animationSpec = spring(
                                stiffness = Spring.StiffnessMediumLow,
                                dampingRatio = Spring.DampingRatioNoBouncy,
                            ),
                            label = "shelf-section-extra-bottom-${section.key}",
                        )
                        val lastCardHeight = section.books.lastOrNull()
                            ?.let { bookBounds[it.id]?.height }
                            ?.let { with(density) { it.toDp() } }
                            ?: 80.dp
                        Box(Modifier.padding(bottom = animatedExtraBottom)) {
                            Box(Modifier.fillMaxWidth()) {
                        if (view == HomeLibraryView.BOOKSHELF) {
                            ShelfBookGrid(
                                books = section.books,
                                selectedBookIds = selectedBookIds,
                                isSelectionMode = isSelectionMode,
                                snapshots = snapshots,
                                coverAspect = coverAspect,
                                coverFocusEditMode = coverFocusEditMode,
                                manualSortEnabled = manualSortEnabled,
                                draggingBookId = draggingBookId,
                                dropTargetBookId = targetBookId,
                                displacementByBook = effectiveDisplacement,
                                onBookBounds = { id, bounds -> bookBounds[id] = bounds },
                                onToggleCoverFocus = onToggleCoverFocus,
                                onAdjustCover = onAdjustCover,
                                onToggleBookSelection = onToggleBookSelection,
                                onOpenBook = guardedOpenBook,
                                onRenameBook = onRenameBook
                            )
                        } else {
                            ShelfBookList(
                                books = section.books,
                                selectedBookIds = selectedBookIds,
                                isSelectionMode = isSelectionMode,
                                snapshots = snapshots,
                                coverAspect = coverAspect,
                                coverFocusEditMode = coverFocusEditMode,
                                manualSortEnabled = manualSortEnabled,
                                draggingBookId = draggingBookId,
                                dropTargetBookId = targetBookId,
                                displacementByBook = effectiveDisplacement,
                                onBookBounds = { id, bounds -> bookBounds[id] = bounds },
                                onToggleCoverFocus = onToggleCoverFocus,
                                onAdjustCover = onAdjustCover,
                                onToggleBookSelection = onToggleBookSelection,
                                onOpenBook = guardedOpenBook,
                                onRenameBook = onRenameBook
                            )
                        }
                                val insertionBar = when {
                                    insertBeforeSecondLast -> Alignment.BottomStart to PaddingValues(start = 2.dp)
                                    appendAtEnd -> Alignment.BottomEnd to PaddingValues(end = 2.dp)
                                    insertBeforeLast -> Alignment.BottomCenter to PaddingValues(0.dp)
                                    else -> null
                                }
                                if (insertionBar != null) {
                                    Box(
                                        modifier = Modifier
                                            .align(insertionBar.first)
                                            .padding(insertionBar.second)
                                            .width(4.dp)
                                            .height(lastCardHeight)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(MaterialTheme.colorScheme.primary)
                                    )
                                }
                            }
                        }
                    }
                }
            }
            if (sections.isEmpty()) {
                item(key = "shelf-empty") {
                    Text(
                        text = stringResource(R.string.shelf_empty_hint),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 24.dp)
                    )
                }
            }
            item(key = "shelf-add") {
                TextButton(onClick = onAddShelf) {
                    Icon(Icons.Outlined.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.shelf_add_shelf))
                }
            }
            if (!statusText.isNullOrBlank()) {
                item(key = "shelf-status") {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = hoshiPanelBackgroundColor()
                        )
                    ) {
                        Text(
                            text = statusText,
                            color = if (statusIsError) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }
        }

        if (indexEntries.size > 1) {
            ShelfIndexRail(
                entries = indexEntries,
                activeKey = activeIndexKey,
                onSelect = { entry ->
                    if (entry.second.key in effectiveCollapsedShelfIds) {
                        onToggleShelf(entry.second.key)
                    }
                    scope.launch {
                        listState.animateScrollToItem(entry.first)
                    }
                },
                onDragSelect = { entry ->
                    scope.launch {
                        listState.scrollToItem(entry.first)
                    }
                },
                modifier = Modifier
                    .align(Alignment.CenterEnd)
            )
        }
        if (draggingBookId != null && draggedBook != null && pageBounds != null) {
            val page = pageBounds!!
            // 始终以起拖时的未裁剪尺寸为准，避免原槽位滚出屏幕后尺寸异常或消失。
            val draggedBounds = dragPreviewStartBounds ?: bookBounds[draggingBookId]
            val widthPx = draggedBounds?.width ?: with(density) { 120.dp.toPx() }
            val heightPx = draggedBounds?.height ?: 0f
            val widthDp = with(density) { widthPx.toDp() }
            val heightDp = heightPx.takeIf { it > 0f }?.let { with(density) { it.toDp() } }
            ShelfDragPreview(
                book = draggedBook,
                view = view,
                coverAspect = coverAspect,
                width = widthDp,
                height = heightDp,
                playbackPercent = snapshots[draggedBook.id]?.progressPercent ?: 0,
                modifier = Modifier
                    .zIndex(10f)
                    .graphicsLayer {
                        // 在绘制层读取 finger，手指移动时不触发整页重组。
                        val translation = draggedBounds
                            ?.let { manualReorder.translationFor(draggingBookId, it) }
                            ?: Offset.Zero
                        val rawX = (draggedBounds?.topLeft?.x ?: page.left) - page.left + translation.x
                        val rawY = (draggedBounds?.topLeft?.y ?: page.top) - page.top + translation.y
                        // 浮层不能跑出书架视口；否则会飘到标题栏/底栏外。
                        translationX = rawX.coerceIn(0f, (page.width - widthPx).coerceAtLeast(0f))
                        translationY = rawY.coerceIn(0f, (page.height - heightPx).coerceAtLeast(0f))
                        alpha = if (view == HomeLibraryView.BOOKSHELF) 0.92f else 0.97f
                    }
            )
        }
        val draggedShelfSection = draggingShelfKey?.let { key ->
            sections.firstOrNull { it.key == key }
        }
        if (draggedShelfSection != null && pageBounds != null) {
            val page = pageBounds!!
            val bounds = shelfDragStartBounds ?: headerBounds[draggedShelfSection.key]
            val widthPx = bounds?.width ?: page.width
            val heightPx = bounds?.height ?: 0f
            val widthDp = with(density) { widthPx.toDp() }
            Surface(
                modifier = Modifier
                    .zIndex(10f)
                    .graphicsLayer {
                        val rawX = shelfDragFingerRoot.x - shelfDragGrabOffset.x - page.left
                        val rawY = shelfDragFingerRoot.y - shelfDragGrabOffset.y - page.top
                        translationX = rawX.coerceIn(0f, (page.width - widthPx).coerceAtLeast(0f))
                        translationY = rawY.coerceIn(0f, (page.height - heightPx).coerceAtLeast(0f))
                    }
                    .width(widthDp),
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f),
                shadowElevation = 10.dp
            ) {
                ShelfLibraryHeader(
                    section = draggedShelfSection,
                    isCollapsed = true,
                    isSelectionMode = false,
                    selectedBookIds = emptySet(),
                    isActive = draggedShelfSection.shelf?.id != null &&
                        draggedShelfSection.shelf.id == activeShelfId,
                    isDragging = false,
                    isDropTarget = false,
                    manualSortEnabled = false,
                    displacement = Offset.Zero,
                    onBounds = {},
                    onClick = {},
                    onLongClick = {},
                    onToggleSelection = {}
                )
            }
        }
    }
}

@Composable
private fun ShelfCoverImage(
    book: ReaderBook,
    displayCover: ReaderBookDisplayCover?,
    coverAspect: HomeCoverAspect,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(modifier = modifier) {
        if (displayCover != null) {
            val squareEbookCover =
                coverAspect == HomeCoverAspect.SQUARE &&
                    displayCover.source == ReaderBookCoverSource.EBOOK
            BookCoverThumbnail(
                coverUri = displayCover.uri,
                modifier = if (squareEbookCover) {
                    Modifier
                        .width(maxWidth * ReaderBookCoverAspectRatio)
                        .height(maxWidth)
                        .align(Alignment.Center)
                } else {
                    Modifier.fillMaxSize()
                },
                coverFocus = book.coverFocus,
                coverAdjustment = if (coverAspect == HomeCoverAspect.BOOK) {
                    effectiveBookCoverAdjustment(book)
                } else {
                    null
                },
                useStartFocus = coverAspect == HomeCoverAspect.BOOK
            )
        } else {
            Surface(
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
            ) {}
        }
    }
}

/**
 * 未裁剪的 root 坐标矩形：Compose 的 boundsInRoot() 会在滚出屏幕时裁剪尺寸，
 * 完全滚出时甚至退化成 Rect.Zero，导致让位位移把卡片吸向左上角。
 */
private fun LayoutCoordinates.unclippedBoundsInRoot(): Rect {
    val topLeft = positionInRoot()
    return Rect(topLeft, size.toSize())
}

@Composable
private fun ShelfDragPreview(
    book: ReaderBook,
    view: HomeLibraryView,
    coverAspect: HomeCoverAspect,
    width: androidx.compose.ui.unit.Dp,
    height: androidx.compose.ui.unit.Dp?,
    playbackPercent: Int,
    modifier: Modifier = Modifier
) {
    val sizedModifier = modifier
        .width(width)
        .then(if (height != null) Modifier.height(height) else Modifier)
    // 列表模式保留阴影卡面，书架模式与主页一致用透明背景直接浮起卡片。
    if (view == HomeLibraryView.LIST) {
        Surface(
            modifier = sizedModifier,
            shape = RoundedCornerShape(12.dp),
            color = Color.Transparent,
            shadowElevation = 10.dp
        ) {
            ShelfBookListRow(
                book = book,
                selected = false,
                isSelectionMode = false,
                playbackPercent = playbackPercent,
                coverAspect = coverAspect,
                coverFocusEditMode = false,
                manualSortEnabled = false,
                isDragging = false,
                isDropTarget = false,
                displacement = Offset.Zero,
                onBookBounds = {},
                onToggleCoverFocus = {},
                onAdjustCover = {},
                onToggleBookSelection = {},
                onOpenBook = {},
                onRenameBook = {},
            )
        }
    } else {
        Box(modifier = sizedModifier) {
            ShelfBookCard(
                book = book,
                cardWidth = width,
                selected = false,
                isSelectionMode = false,
                playbackPercent = playbackPercent,
                coverAspect = coverAspect,
                coverFocusEditMode = false,
                manualSortEnabled = false,
                isDragging = false,
                isDropTarget = false,
                displacement = Offset.Zero,
                onBookBounds = {},
                onToggleCoverFocus = {},
                onAdjustCover = {},
                onToggleBookSelection = {},
                onOpenBook = {},
                onRenameBook = {},
            )
        }
    }
}

@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun ShelfLibraryHeader(
    section: ShelfLibrarySection,
    isCollapsed: Boolean,
    isSelectionMode: Boolean,
    selectedBookIds: Set<String>,
    isActive: Boolean,
    isDragging: Boolean,
    isDropTarget: Boolean,
    manualSortEnabled: Boolean,
    displacement: Offset,
    onBounds: (Rect) -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onToggleSelection: () -> Unit
) {
    val bookIds = section.books.map { it.id }
    val allSelected = bookIds.isNotEmpty() && selectedBookIds.containsAll(bookIds)
    val someSelected = bookIds.any { it in selectedBookIds }
    val container = when {
        isDropTarget -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
        isSelectionMode && someSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        isActive -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
        else -> hoshiPanelBackgroundColor()
    }
    val animatedDisplacementState = animateOffsetAsState(
        targetValue = displacement,
        animationSpec = spring(
            stiffness = Spring.StiffnessMediumLow,
            dampingRatio = Spring.DampingRatioNoBouncy,
        ),
        label = "shelf-header-displacement-${section.key}",
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (isDragging) 0f else 1f)
            // 必须在视觉位移外层记录槽位，否则 bounds 会把自己/别人的
            // 让位位移算进去，目标检测和让位计算会互相追着跑。
            .onGloballyPositioned {
                onBounds(it.unclippedBoundsInRoot())
            }
            .graphicsLayer {
                val disp = animatedDisplacementState.value
                translationX = disp.x
                translationY = disp.y
            }
            .clip(RoundedCornerShape(10.dp))
            .background(container)
            .combinedClickable(
                onClick = onClick,
                onLongClick = if (manualSortEnabled) null else onLongClick,
            )
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = if (isCollapsed) Icons.Outlined.ExpandMore else Icons.Outlined.ExpandLess,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = section.name,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = stringResource(R.string.shelf_book_count, section.books.size),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (isSelectionMode) {
            TriStateCheckbox(
                state = when {
                    allSelected -> ToggleableState.On
                    someSelected -> ToggleableState.Indeterminate
                    else -> ToggleableState.Off
                },
                onClick = onToggleSelection,
                enabled = bookIds.isNotEmpty()
            )
        }
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun ShelfBookGrid(
    books: List<ReaderBook>,
    selectedBookIds: Set<String>,
    isSelectionMode: Boolean,
    snapshots: Map<String, BookReaderPlaybackSnapshot>,
    coverAspect: HomeCoverAspect,
    coverFocusEditMode: Boolean,
    manualSortEnabled: Boolean,
    draggingBookId: String?,
    dropTargetBookId: String?,
    displacementByBook: Map<String, Offset>,
    onBookBounds: (String, Rect) -> Unit,
    onToggleCoverFocus: (ReaderBook) -> Unit,
    onAdjustCover: (ReaderBook) -> Unit,
    onToggleBookSelection: (String) -> Unit,
    onOpenBook: (ReaderBook) -> Unit,
    onRenameBook: (ReaderBook) -> Unit
) {
    if (books.isEmpty()) return
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        // 和主页使用同一套两列宽度，避免书架库看起来比主页窄。
        val cardWidth = (maxWidth - 12.dp) / 2
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            maxItemsInEachRow = 2
        ) {
            books.forEach { book ->
                key(book.id, coverAspect) {
                    ShelfBookCard(
                        book = book,
                        cardWidth = cardWidth,
                        selected = book.id in selectedBookIds,
                        isSelectionMode = isSelectionMode,
                        playbackPercent = snapshots[book.id]?.progressPercent ?: 0,
                        coverAspect = coverAspect,
                        coverFocusEditMode = coverFocusEditMode,
                        manualSortEnabled = manualSortEnabled,
                        isDragging = draggingBookId == book.id,
                        isDropTarget = dropTargetBookId == book.id,
                        displacement = displacementByBook[book.id] ?: Offset.Zero,
                        onBookBounds = { bounds -> onBookBounds(book.id, bounds) },
                        onToggleCoverFocus = onToggleCoverFocus,
                        onAdjustCover = onAdjustCover,
                        onToggleBookSelection = onToggleBookSelection,
                        onOpenBook = onOpenBook,
                        onRenameBook = onRenameBook
                    )
                }
            }
        }
    }
}

@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun ShelfBookCard(
    book: ReaderBook,
    cardWidth: androidx.compose.ui.unit.Dp,
    selected: Boolean,
    isSelectionMode: Boolean,
    playbackPercent: Int,
    coverAspect: HomeCoverAspect,
    coverFocusEditMode: Boolean,
    manualSortEnabled: Boolean,
    isDragging: Boolean,
    isDropTarget: Boolean,
    displacement: Offset,
    onBookBounds: (Rect) -> Unit,
    onToggleCoverFocus: (ReaderBook) -> Unit,
    onAdjustCover: (ReaderBook) -> Unit,
    onToggleBookSelection: (String) -> Unit,
    onOpenBook: (ReaderBook) -> Unit,
    onRenameBook: (ReaderBook) -> Unit
) {
    val displayCover = book.displayCoverFor(coverAspect)
    val canEditCoverFocus = coverFocusEditMode &&
        coverAspect == HomeCoverAspect.BOOK &&
        displayCover?.source == ReaderBookCoverSource.AUDIO
    val animatedDisplacementState = animateOffsetAsState(
        targetValue = displacement,
        animationSpec = spring(
            stiffness = Spring.StiffnessMediumLow,
            dampingRatio = Spring.DampingRatioNoBouncy
        ),
        label = "shelf-book-displacement-${book.id}"
    )
    Card(
        modifier = Modifier
            .width(cardWidth)
            .alpha(if (isDragging) 0f else 1f)
            .onGloballyPositioned { onBookBounds(it.unclippedBoundsInRoot()) }
            .combinedClickable(
                onClick = {
                    if (isSelectionMode) onToggleBookSelection(book.id) else onOpenBook(book)
                },
                onLongClick = if (manualSortEnabled) {
                    null
                } else {
                    {
                        if (isSelectionMode) onToggleBookSelection(book.id) else onRenameBook(book)
                    }
                }
            )
            .graphicsLayer {
                val disp = animatedDisplacementState.value
                translationX = disp.x
                translationY = disp.y
            },
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        border = null
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(
                        if (coverAspect == HomeCoverAspect.BOOK) {
                            ReaderBookCoverAspectRatio
                        } else {
                            1f
                        }
                    )
                    .clip(RoundedCornerShape(12.dp))
                    .then(
                        if (canEditCoverFocus) {
                            Modifier.combinedClickable(
                                onClick = { onToggleCoverFocus(book) },
                                onLongClick = { onAdjustCover(book) }
                            )
                        } else {
                            Modifier
                        }
                    )
            ) {
                ShelfCoverImage(
                    book = book,
                    displayCover = displayCover,
                    coverAspect = coverAspect,
                    modifier = Modifier.fillMaxSize()
                )
                if (canEditCoverFocus) {
                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp),
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f)
                    ) {
                        Text(
                            text = if (book.coverFocus == HomeCoverCropFocus.START) "左" else "中",
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                if (selected) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
                    )
                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp),
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier
                                .padding(3.dp)
                                .size(16.dp)
                        )
                    }
                }
                BookAttachmentBadges(
                    hasSubtitle = book.srtUri != null,
                    hasEbook = book.ebookUri != null,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(6.dp)
                )
                if (book.inHome) {
                    ShelfInHomeBadge(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(6.dp)
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "$playbackPercent%",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LinearProgressIndicator(
                    progress = { (playbackPercent / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier
                        .weight(1f)
                        .height(3.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.72f),
                    trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                )
            }
            Text(
                text = book.title,
                style = MaterialTheme.typography.titleSmall,
                minLines = 2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 2.dp)
            )
        }
    }
}

@Composable
private fun ShelfBookList(
    books: List<ReaderBook>,
    selectedBookIds: Set<String>,
    isSelectionMode: Boolean,
    snapshots: Map<String, BookReaderPlaybackSnapshot>,
    coverAspect: HomeCoverAspect,
    coverFocusEditMode: Boolean,
    manualSortEnabled: Boolean,
    draggingBookId: String?,
    dropTargetBookId: String?,
    displacementByBook: Map<String, Offset>,
    onBookBounds: (String, Rect) -> Unit,
    onToggleCoverFocus: (ReaderBook) -> Unit,
    onAdjustCover: (ReaderBook) -> Unit,
    onToggleBookSelection: (String) -> Unit,
    onOpenBook: (ReaderBook) -> Unit,
    onRenameBook: (ReaderBook) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        books.forEach { book ->
            key(book.id, coverAspect) {
                ShelfBookListRow(
                    book = book,
                    selected = book.id in selectedBookIds,
                    isSelectionMode = isSelectionMode,
                    playbackPercent = snapshots[book.id]?.progressPercent ?: 0,
                    coverAspect = coverAspect,
                    coverFocusEditMode = coverFocusEditMode,
                    manualSortEnabled = manualSortEnabled,
                    isDragging = draggingBookId == book.id,
                    isDropTarget = dropTargetBookId == book.id,
                    displacement = displacementByBook[book.id] ?: Offset.Zero,
                    onBookBounds = { bounds -> onBookBounds(book.id, bounds) },
                    onToggleCoverFocus = onToggleCoverFocus,
                    onAdjustCover = onAdjustCover,
                    onToggleBookSelection = onToggleBookSelection,
                    onOpenBook = onOpenBook,
                    onRenameBook = onRenameBook
                )
            }
        }
    }
}

@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun ShelfBookListRow(
    book: ReaderBook,
    selected: Boolean,
    isSelectionMode: Boolean,
    playbackPercent: Int,
    coverAspect: HomeCoverAspect,
    coverFocusEditMode: Boolean,
    manualSortEnabled: Boolean,
    isDragging: Boolean,
    isDropTarget: Boolean,
    displacement: Offset,
    onBookBounds: (Rect) -> Unit,
    onToggleCoverFocus: (ReaderBook) -> Unit,
    onAdjustCover: (ReaderBook) -> Unit,
    onToggleBookSelection: (String) -> Unit,
    onOpenBook: (ReaderBook) -> Unit,
    onRenameBook: (ReaderBook) -> Unit
) {
    val displayCover = book.displayCoverFor(coverAspect)
    val canEditCoverFocus = coverFocusEditMode &&
        coverAspect == HomeCoverAspect.BOOK &&
        displayCover?.source == ReaderBookCoverSource.AUDIO
    val animatedDisplacementState = animateOffsetAsState(
        targetValue = displacement,
        animationSpec = spring(
            stiffness = Spring.StiffnessMediumLow,
            dampingRatio = Spring.DampingRatioNoBouncy
        ),
        label = "shelf-book-row-displacement-${book.id}"
    )
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (isDragging) 0f else 1f)
            .onGloballyPositioned { onBookBounds(it.unclippedBoundsInRoot()) }
            .combinedClickable(
                onClick = {
                    if (isSelectionMode) onToggleBookSelection(book.id) else onOpenBook(book)
                },
                onLongClick = if (manualSortEnabled) {
                    null
                } else {
                    {
                        if (isSelectionMode) onToggleBookSelection(book.id) else onRenameBook(book)
                    }
                }
            )
            .graphicsLayer {
                val disp = animatedDisplacementState.value
                translationX = disp.x
                translationY = disp.y
            },
        colors = CardDefaults.cardColors(containerColor = hoshiCardBackgroundColor()),
        border = null
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .width(84.dp)
                    .then(
                        if (coverAspect == HomeCoverAspect.BOOK) {
                            Modifier.aspectRatio(ReaderBookCoverAspectRatio)
                        } else {
                            Modifier.height(84.dp)
                        }
                    )
                    .clip(RoundedCornerShape(10.dp))
                    .then(
                        if (canEditCoverFocus) {
                            Modifier.combinedClickable(
                                onClick = { onToggleCoverFocus(book) },
                                onLongClick = { onAdjustCover(book) }
                            )
                        } else {
                            Modifier
                        }
                    )
            ) {
                ShelfCoverImage(
                    book = book,
                    displayCover = displayCover,
                    coverAspect = coverAspect,
                    modifier = Modifier.fillMaxSize()
                )
                if (canEditCoverFocus) {
                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(4.dp),
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f)
                    ) {
                        Text(
                            text = if (book.coverFocus == HomeCoverCropFocus.START) "左" else "中",
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }
                }
                if (selected) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
                    )
                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(4.dp),
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier
                                .padding(2.dp)
                                .size(15.dp)
                        )
                    }
                }
                BookAttachmentBadges(
                    hasSubtitle = book.srtUri != null,
                    hasEbook = book.ebookUri != null,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(4.dp)
                )
                if (book.inHome) {
                    ShelfInHomeBadge(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(4.dp)
                    )
                }
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 84.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = book.title,
                    style = MaterialTheme.typography.titleSmall,
                    minLines = 2,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                LinearProgressIndicator(
                    progress = { (playbackPercent / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.72f),
                    trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                )
                Spacer(Modifier.weight(1f, fill = true))
                Text(
                    text = "$playbackPercent%",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ShelfIndexRail(
    entries: List<Pair<Int, ShelfLibrarySection>>,
    activeKey: String?,
    onSelect: (Pair<Int, ShelfLibrarySection>) -> Unit,
    onDragSelect: (Pair<Int, ShelfLibrarySection>) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val itemHeight = 24.dp
    val itemSpacing = 2.dp
    val itemHeightPx = with(density) { itemHeight.toPx() }
    val itemSpacingPx = with(density) { itemSpacing.toPx() }
    val railHeight = itemHeight * entries.size +
        itemSpacing * (entries.size - 1).coerceAtLeast(0)
    fun entryAt(y: Float): Pair<Int, ShelfLibrarySection> {
        val index = ((y + itemSpacingPx / 2f) / (itemHeightPx + itemSpacingPx))
            .toInt()
            .coerceIn(entries.indices)
        return entries[index]
    }
    Column(
        modifier = modifier
            .width(24.dp)
            .height(railHeight)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.86f))
            .pointerInput(entries) {
                detectVerticalDragGestures(
                    onDragStart = { offset -> onDragSelect(entryAt(offset.y)) },
                    onVerticalDrag = { change, _ ->
                        onDragSelect(entryAt(change.position.y))
                        change.consume()
                    },
                    onDragEnd = {},
                    onDragCancel = {}
                )
            },
        verticalArrangement = Arrangement.spacedBy(itemSpacing),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        entries.forEach { entry ->
            val active = entry.second.key == activeKey
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(itemHeight)
                    .clip(CircleShape)
                    .background(
                        if (active) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
                    )
                    .clickable { onSelect(entry) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = entry.second.indexLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (active) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
        }
    }
}

/* -------------------------------------------------------------------------
 * 书架设置页
 * ---------------------------------------------------------------------- */

@Composable
@OptIn(ExperimentalFoundationApi::class)
internal fun ShelfSettingsPage(
    shelves: List<BookShelf>,
    books: List<ReaderBook>,
    onBack: () -> Unit,
    onAddShelf: (String) -> Unit,
    onRequestRename: (BookShelf) -> Unit,
    onRequestDelete: (BookShelf) -> Unit,
    onMoveUp: (String) -> Unit,
    onMoveDown: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var newShelfName by remember { mutableStateOf("") }
    var showDeleteActions by remember { mutableStateOf(false) }
    val bookCountById = remember(books) { books.map { it.id }.toSet() }
    val validation = validateShelfName(newShelfName, shelves)
    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = null)
            }
            Text(
                text = stringResource(R.string.shelf_settings_title),
                style = MaterialTheme.typography.titleLarge
            )
            Spacer(Modifier.weight(1f))
            OutlinedButton(onClick = { showDeleteActions = !showDeleteActions }) {
                Icon(
                    imageVector = Icons.Outlined.Delete,
                    contentDescription = stringResource(R.string.shelf_delete_shelf),
                    tint = if (showDeleteActions) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
        ) {
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.shelf_add_shelf),
            style = MaterialTheme.typography.titleSmall
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = newShelfName,
                onValueChange = { newShelfName = it.take(40) },
                singleLine = true,
                label = { Text(stringResource(R.string.shelf_name_label)) },
                isError = validation == ShelfNameValidation.Duplicate,
                supportingText = if (validation == ShelfNameValidation.Duplicate) {
                    { Text(stringResource(R.string.shelf_name_exists)) }
                } else {
                    null
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = {
                    onAddShelf(newShelfName)
                    newShelfName = ""
                },
                enabled = validation == ShelfNameValidation.Valid
            ) {
                Icon(Icons.Outlined.Add, contentDescription = null)
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.shelf_add))
            }
        }
        Spacer(Modifier.height(12.dp))
        if (shelves.isEmpty()) {
            Text(
                text = stringResource(R.string.shelf_settings_empty),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 12.dp)
            )
        }
        shelves.forEachIndexed { index, shelf ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                colors = CardDefaults.cardColors(containerColor = hoshiPanelBackgroundColor())
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .combinedClickable(
                                onClick = {},
                                onLongClick = { onRequestRename(shelf) }
                            )
                            .padding(vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = shelf.name,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(
                                R.string.shelf_book_count,
                                shelf.bookIds.distinct().count { it in bookCountById }
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { onMoveUp(shelf.id) },
                            enabled = index > 0
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.KeyboardArrowUp,
                                contentDescription = stringResource(R.string.shelf_move_up)
                            )
                        }
                        OutlinedButton(
                            onClick = { onMoveDown(shelf.id) },
                            enabled = index < shelves.lastIndex
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.KeyboardArrowDown,
                                contentDescription = stringResource(R.string.shelf_move_down)
                            )
                        }
                        if (showDeleteActions) {
                            OutlinedButton(onClick = { onRequestDelete(shelf) }) {
                                Icon(
                                    imageVector = Icons.Outlined.Delete,
                                    contentDescription = stringResource(R.string.shelf_delete_shelf),
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun ShelfInHomeBadge(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)
    ) {
        Icon(
            imageVector = Icons.Outlined.Home,
            contentDescription = stringResource(R.string.shelf_in_home_badge),
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .padding(4.dp)
                .size(16.dp)
        )
    }
}
