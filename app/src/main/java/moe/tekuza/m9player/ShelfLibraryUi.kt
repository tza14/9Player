package moe.tekuza.m9player

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.offset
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import java.util.Locale
import kotlin.math.roundToInt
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
    val unshelvedId = "__uncategorized__"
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
        manualOrderIndex
    ) {
        buildList {
            shelves.forEach { shelf ->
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
            if (unshelvedBooks.isNotEmpty()) {
                add(
                    ShelfLibrarySection(
                        key = unshelvedId,
                        shelf = null,
                        name = unshelvedName,
                        books = sortShelfBooks(unshelvedBooks, sort, snapshots, manualOrderIndex)
                    )
                )
            }
        }
    }

    val scope = rememberCoroutineScope()
    val manualSortEnabled = sort == HomeLibrarySort.MANUAL &&
        !isSelectionMode &&
        !coverFocusEditMode
    val density = LocalDensity.current
    var draggingBookId by remember { mutableStateOf<String?>(null) }
    var dragSourceSectionKey by remember { mutableStateOf<String?>(null) }
    var dragSourceIndex by remember { mutableIntStateOf(-1) }
    var dragStartRoot by remember { mutableStateOf(Offset.Zero) }
    var dragFingerRoot by remember { mutableStateOf(Offset.Zero) }
    var dragMoved by remember { mutableStateOf(false) }
    var targetSectionKey by remember { mutableStateOf<String?>(null) }
    var targetBookId by remember { mutableStateOf<String?>(null) }
    var targetShelfId by remember { mutableStateOf<String?>(null) }
    var targetIndex by remember { mutableIntStateOf(0) }
    var targetPlaceAfter by remember { mutableStateOf(false) }
    val bookBounds = remember { mutableStateMapOf<String, Rect>() }
    val headerBounds = remember { mutableStateMapOf<String, Rect>() }
    var pageBounds by remember { mutableStateOf<Rect?>(null) }
    var listViewportBounds by remember { mutableStateOf<Rect?>(null) }
    val draggedBook = books.firstOrNull { it.id == draggingBookId }
    val targetShelfName = when {
        targetSectionKey == null -> null
        targetShelfId == null -> unshelvedName
        else -> shelves.firstOrNull { it.id == targetShelfId }?.name ?: unshelvedName
    }
    val displacementByBook: Map<String, Offset> = run {
        if (
            draggingBookId == null ||
            targetSectionKey == null ||
            targetSectionKey != dragSourceSectionKey
        ) {
            return@run emptyMap()
        }
        val section = sections.firstOrNull { it.key == targetSectionKey } ?: return@run emptyMap()
        val books = section.books
        val sourceIndex = books.indexOfFirst { it.id == draggingBookId }
        val targetIndex = books.indexOfFirst { it.id == targetBookId }
        if (sourceIndex < 0 || targetIndex < 0 || sourceIndex == targetIndex) {
            return@run emptyMap()
        }
        val result = mutableMapOf<String, Offset>()
        if (sourceIndex < targetIndex) {
            for (index in sourceIndex + 1..targetIndex) {
                val previous = bookBounds[books[index - 1].id] ?: continue
                val current = bookBounds[books[index].id] ?: continue
                result[books[index].id] = previous.topLeft - current.topLeft
            }
        } else {
            for (index in targetIndex until sourceIndex) {
                val next = bookBounds[books[index + 1].id] ?: continue
                val current = bookBounds[books[index].id] ?: continue
                result[books[index].id] = next.topLeft - current.topLeft
            }
        }
        result
    }
    fun resetManualDrag() {
        draggingBookId = null
        dragSourceSectionKey = null
        dragSourceIndex = -1
        dragStartRoot = Offset.Zero
        dragFingerRoot = Offset.Zero
        dragMoved = false
        targetSectionKey = null
        targetBookId = null
        targetShelfId = null
        targetIndex = 0
        targetPlaceAfter = false
    }
    fun updateManualTarget() {
        if (draggingBookId == null) return
        val finger = dragFingerRoot
        val header = sections.firstOrNull { headerBounds[it.key]?.contains(finger) == true }
        if (header != null) {
            targetSectionKey = header.key
            targetBookId = header.books.lastOrNull()?.id
            targetShelfId = header.shelf?.id
            targetIndex = header.books.size
            targetPlaceAfter = true
            return
        }
        var bestSection: ShelfLibrarySection? = null
        var bestBook: ReaderBook? = null
        var bestRect: Rect? = null
        var bestDistance = Float.MAX_VALUE
        sections.forEach sectionLoop@ { section ->
            if (section.key in collapsedShelfIds) return@sectionLoop
            section.books.forEach bookLoop@ { book ->
                if (book.id == draggingBookId) return@bookLoop
                val rect = bookBounds[book.id] ?: return@bookLoop
                val distance = (rect.center - finger).getDistanceSquared()
                if (distance < bestDistance) {
                    bestDistance = distance
                    bestSection = section
                    bestBook = book
                    bestRect = rect
                }
            }
        }
        val section = bestSection
        val book = bestBook
        val rect = bestRect
        if (section == null || book == null || rect == null) {
            targetSectionKey = null
            targetBookId = null
            targetShelfId = null
            targetIndex = 0
            targetPlaceAfter = false
            return
        }
        targetSectionKey = section.key
        targetBookId = book.id
        targetShelfId = section.shelf?.id
        targetIndex = section.books.indexOfFirst { it.id == book.id }
        val sourceIndex = if (section.key == dragSourceSectionKey) {
            section.books.indexOfFirst { it.id == draggingBookId }
        } else {
            -1
        }
        targetPlaceAfter = if (sourceIndex >= 0) {
            targetIndex > sourceIndex
        } else {
            when {
                finger.y > rect.center.y -> true
                finger.y < rect.center.y -> false
                else -> finger.x > rect.center.x
            }
        }
    }
    fun startManualDragAtRoot(bookId: String, fingerRoot: Offset) {
        val sourceSection = sections.firstOrNull { section ->
            section.books.any { it.id == bookId }
        }
        draggingBookId = bookId
        dragSourceSectionKey = sourceSection?.key
        dragSourceIndex = sourceSection?.books?.indexOfFirst { it.id == bookId } ?: -1
        dragStartRoot = fingerRoot
        dragFingerRoot = fingerRoot
        dragMoved = false
        targetSectionKey = null
        targetBookId = null
        targetShelfId = null
        targetIndex = 0
        targetPlaceAfter = false
        updateManualTarget()
    }
    fun moveManualDrag(total: Offset) {
        if (draggingBookId == null) return
        dragFingerRoot = dragStartRoot + total
        dragMoved = true
        updateManualTarget()
    }
    fun endManualDrag() {
        val id = draggingBookId ?: return
        val moved = dragMoved
        val sectionKey = dragSourceSectionKey
        val targetSection = targetSectionKey
        val targetBook = targetBookId
        val targetShelf = targetShelfId
        val placeAfter = targetPlaceAfter
        val sourceShelf = sections.firstOrNull { it.key == sectionKey }?.shelf?.id
        resetManualDrag()
        if (!moved) {
            books.firstOrNull { it.id == id }?.let(onRenameBook)
            return
        }
        if (targetSection == null) return
        if (targetBook != null || targetShelf != sourceShelf) {
            onMoveBookInManualOrder(id, targetShelf, targetBook, placeAfter)
        }
    }
    LaunchedEffect(draggingBookId) {
        while (draggingBookId != null) {
            val viewport = listViewportBounds
            val finger = dragFingerRoot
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
    val indexEntries = remember(sections, collapsedShelfIds) {
        var cursor = 0
        sections.map { section ->
            val headerIndex = cursor
            cursor += 1
            if (section.key !in collapsedShelfIds) cursor += 1
            headerIndex to section
        }
    }
    val firstVisibleIndex by remember { derivedStateOf { listState.firstVisibleItemIndex } }
    val activeIndexKey = remember(firstVisibleIndex, indexEntries) {
        indexEntries.lastOrNull { it.first <= firstVisibleIndex }?.second?.key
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
                        ?: return@awaitEachGesture
                    awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
                    startManualDragAtRoot(hitBookId, finger)
                    var total = Offset.Zero
                    var moved = false
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        val delta = change.positionChange()
                        if (delta != Offset.Zero) {
                            total += delta
                            moved = true
                            moveManualDrag(total)
                            change.consume()
                        }
                    }
                    if (moved) {
                        endManualDrag()
                    } else {
                        resetManualDrag()
                        books.firstOrNull { it.id == hitBookId }?.let(onRenameBook)
                    }
                }
            }
    ) {
        LazyColumn(
            state = listState,
            userScrollEnabled = draggingBookId == null,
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
                    ShelfLibraryHeader(
                        section = section,
                        isCollapsed = section.key in collapsedShelfIds,
                        isSelectionMode = isSelectionMode,
                        selectedBookIds = selectedBookIds,
                        isActive = section.shelf?.id != null && section.shelf.id == activeShelfId,
                        isDropTarget = targetSectionKey == section.key,
                        onBounds = { bounds -> headerBounds[section.key] = bounds },
                        onClick = {
                            if (isSelectionMode) {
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
                if (section.key !in collapsedShelfIds) {
                    item(key = "shelf-books-${section.key}") {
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
                                displacementByBook = displacementByBook,
                                onBookBounds = { id, bounds -> bookBounds[id] = bounds },
                                onToggleCoverFocus = onToggleCoverFocus,
                                onAdjustCover = onAdjustCover,
                                onToggleBookSelection = onToggleBookSelection,
                                onOpenBook = onOpenBook,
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
                                displacementByBook = displacementByBook,
                                onBookBounds = { id, bounds -> bookBounds[id] = bounds },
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
                    if (entry.second.key in collapsedShelfIds) {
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
            val bounds = pageBounds!!
            val widthPx = with(density) { 120.dp.toPx() }
            val heightOffsetPx = with(density) { 96.dp.toPx() }
            val x = (dragFingerRoot.x - bounds.left - widthPx / 2f)
                .coerceIn(0f, (bounds.width - widthPx).coerceAtLeast(0f))
            val y = (dragFingerRoot.y - bounds.top - heightOffsetPx)
                .coerceIn(0f, (bounds.height - heightOffsetPx).coerceAtLeast(0f))
            val dropLabel = if (targetSectionKey != null) {
                stringResource(R.string.shelf_drop_to, targetShelfName ?: unshelvedName)
            } else {
                null
            }
            ShelfDragPreview(
                book = draggedBook,
                coverAspect = coverAspect,
                targetLabel = dropLabel,
                modifier = Modifier
                    .offset { IntOffset(x.roundToInt(), y.roundToInt()) }
                    .zIndex(10f)
            )
        }
    }
}

@Composable
private fun ShelfDragPreview(
    book: ReaderBook,
    coverAspect: HomeCoverAspect,
    targetLabel: String?,
    modifier: Modifier = Modifier
) {
    val displayCover = book.displayCoverFor(coverAspect)
    Surface(
        modifier = modifier.width(120.dp),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f),
        shadowElevation = 10.dp
    ) {
        Column(
            modifier = Modifier.padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(
                        if (coverAspect == HomeCoverAspect.BOOK) {
                            ReaderBookCoverAspectRatio
                        } else {
                            1f
                        }
                    )
                    .clip(RoundedCornerShape(8.dp))
            ) {
                if (displayCover != null) {
                    BookCoverThumbnail(
                        coverUri = displayCover.uri,
                        modifier = Modifier.fillMaxSize(),
                        coverFocus = book.coverFocus,
                        coverAdjustment = if (coverAspect == HomeCoverAspect.BOOK) {
                            book.bookCoverAdjustment
                        } else {
                            null
                        },
                        useStartFocus = coverAspect == HomeCoverAspect.BOOK
                    )
                } else {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                    ) {}
                }
            }
            Text(
                text = book.title,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (!targetLabel.isNullOrBlank()) {
                Text(
                    text = targetLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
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
    isDropTarget: Boolean,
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
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { onBounds(it.boundsInRoot()) }
            .clip(RoundedCornerShape(10.dp))
            .background(container)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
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
                key(book.id) {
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
    val animatedDisplacement by animateOffsetAsState(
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
            .alpha(if (isDragging) 0.25f else 1f)
            .onGloballyPositioned { onBookBounds(it.boundsInRoot()) }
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
            .offset {
                IntOffset(
                    animatedDisplacement.x.roundToInt(),
                    animatedDisplacement.y.roundToInt()
                )
            },
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        border = if (isDropTarget) {
            BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
        } else {
            null
        }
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
                if (displayCover != null) {
                    BookCoverThumbnail(
                        coverUri = displayCover.uri,
                        modifier = Modifier.fillMaxSize(),
                        coverFocus = book.coverFocus,
                        coverAdjustment = if (coverAspect == HomeCoverAspect.BOOK) {
                            book.bookCoverAdjustment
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
            key(book.id) {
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
    val animatedDisplacement by animateOffsetAsState(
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
            .alpha(if (isDragging) 0.25f else 1f)
            .onGloballyPositioned { onBookBounds(it.boundsInRoot()) }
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
            .offset {
                IntOffset(
                    animatedDisplacement.x.roundToInt(),
                    animatedDisplacement.y.roundToInt()
                )
            },
        colors = CardDefaults.cardColors(containerColor = hoshiCardBackgroundColor()),
        border = if (isDropTarget) {
            BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
        } else {
            null
        }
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
                if (displayCover != null) {
                    BookCoverThumbnail(
                        coverUri = displayCover.uri,
                        modifier = Modifier.fillMaxSize(),
                        coverFocus = book.coverFocus,
                        coverAdjustment = if (coverAspect == HomeCoverAspect.BOOK) {
                            book.bookCoverAdjustment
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
