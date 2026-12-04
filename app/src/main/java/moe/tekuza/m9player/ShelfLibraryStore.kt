package moe.tekuza.m9player

import android.content.Context
import java.util.UUID

/**
 * 书架库里的一个「书架」。书的归属放在书架上而不是书上，和 Hoshi 的 BookShelf 一致：
 * 一本书最多属于一个书架；不在任何书架里的书显示在虚拟的「未分类」里。
 */
internal data class BookShelf(
    val id: String,
    val name: String,
    val bookIds: List<String> = emptyList()
)

internal enum class ShelfNameValidation {
    Blank,
    Duplicate,
    Valid
}

/** 虚拟「未分类」在各个语言下的名字，不能拿来当真实书架名，否则列表里会出现两个。 */
private val RESERVED_VIRTUAL_SHELF_NAMES = setOf("未分类", "未分類", "Uncategorized")

internal fun validateShelfName(
    name: String,
    shelves: List<BookShelf>,
    excludingId: String? = null
): ShelfNameValidation {
    val trimmed = name.trim()
    return when {
        trimmed.isEmpty() -> ShelfNameValidation.Blank
        trimmed in RESERVED_VIRTUAL_SHELF_NAMES -> ShelfNameValidation.Duplicate
        shelves.any { it.id != excludingId && it.name == trimmed } -> ShelfNameValidation.Duplicate
        else -> ShelfNameValidation.Valid
    }
}

/**
 * 新建书架。name 非法（空/重名）时返回 null，调用方不要改状态。
 */
internal fun addShelf(
    shelves: List<BookShelf>,
    name: String,
    id: String = UUID.randomUUID().toString()
): List<BookShelf>? {
    if (validateShelfName(name, shelves) != ShelfNameValidation.Valid) return null
    return shelves + BookShelf(id = id, name = name.trim(), bookIds = emptyList())
}

/**
 * 改名只改书架本身，不动 bookIds。返回 null 表示空名/重名/书架不存在。
 */
internal fun renameShelf(
    shelves: List<BookShelf>,
    id: String,
    name: String
): List<BookShelf>? {
    if (shelves.none { it.id == id }) return null
    if (validateShelfName(name, shelves, excludingId = id) != ShelfNameValidation.Valid) return null
    val trimmed = name.trim()
    return shelves.map { shelf ->
        if (shelf.id == id) shelf.copy(name = trimmed) else shelf
    }
}

/** 删除书架只删分组，书本身回到「未分类」。 */
internal fun deleteShelf(shelves: List<BookShelf>, id: String): List<BookShelf> =
    shelves.filterNot { it.id == id }

/** 把书架从 fromIndex 移到 toIndex；返回 null 表示索引无效/没变化。 */
internal fun moveShelfTo(
    shelves: List<BookShelf>,
    fromIndex: Int,
    toIndex: Int
): List<BookShelf>? {
    if (fromIndex !in shelves.indices || toIndex !in shelves.indices || fromIndex == toIndex) {
        return null
    }
    val mutable = shelves.toMutableList()
    val moving = mutable.removeAt(fromIndex)
    mutable.add(toIndex, moving)
    return mutable
}

/**
 * 把一批书移动到一个书架（targetShelfId = null 表示移到未分类）。
 * 先从未分类/其它书架移除，再追加到目标书架，所以一本书永远只在一个架子里。
 */
internal fun moveBooksToShelf(
    shelves: List<BookShelf>,
    bookIds: Collection<String>,
    targetShelfId: String?
): List<BookShelf> {
    val ids = bookIds.filter { it.isNotBlank() }.distinct()
    if (ids.isEmpty()) return shelves
    if (targetShelfId != null && shelves.none { it.id == targetShelfId }) return shelves
    return shelves.map { shelf ->
        val withoutMoved = shelf.bookIds.filterNot { it in ids }
        if (shelf.id == targetShelfId) {
            shelf.copy(bookIds = (withoutMoved + ids).distinct())
        } else if (withoutMoved.size != shelf.bookIds.size) {
            shelf.copy(bookIds = withoutMoved)
        } else {
            shelf
        }
    }
}

internal fun createShelfAndMoveBooks(
    shelves: List<BookShelf>,
    name: String,
    bookIds: Collection<String>,
    id: String = UUID.randomUUID().toString()
): List<BookShelf>? {
    val withShelf = addShelf(shelves, name, id) ?: return null
    return moveBooksToShelf(withShelf, bookIds, id)
}

internal fun normalizedShelfBookIds(
    shelves: List<BookShelf>,
    validBookIds: Set<String>
): List<BookShelf> {
    // 一本书只保留在它出现的第一个书架里：数据损坏/旧格式也不会让同一本书算两次。
    val claimed = mutableSetOf<String>()
    return shelves.map { shelf ->
        shelf.copy(
            bookIds = shelf.bookIds.filter { bookId ->
                bookId in validBookIds && claimed.add(bookId)
            }
        )
    }
}

/** 书架库中「未分类」分组的固定 key，可与命名书架一起参与手动排序。 */
internal const val UNSHELVED_SECTION_KEY = "__uncategorized__"

/** 书架分段顺序：保留已有顺序，删掉失效 id，漏掉的书架按 shelves 顺序补入，未分类默认补到末尾。 */
internal fun reconcileShelfSectionOrder(
    order: List<String>,
    shelves: List<BookShelf>
): List<String> {
    val validShelfIds = shelves.mapTo(mutableSetOf()) { it.id }
    val seen = mutableSetOf<String>()
    val result = mutableListOf<String>()
    order.forEach { key ->
        if ((key == UNSHELVED_SECTION_KEY || key in validShelfIds) && seen.add(key)) {
            result += key
        }
    }
    shelves.forEach { shelf ->
        if (seen.add(shelf.id)) result += shelf.id
    }
    if (seen.add(UNSHELVED_SECTION_KEY)) {
        result += UNSHELVED_SECTION_KEY
    }
    return result
}

/**
 * 书架库中手动拖动书架条（含「未分类」）后的重排：
 * 返回更新后的命名书架列表（保持相对顺序一致）和完整的分段顺序。
 */
internal fun moveShelfSectionInOrder(
    order: List<String>,
    shelves: List<BookShelf>,
    sourceKey: String,
    targetKey: String,
    placeAfter: Boolean
): Pair<List<BookShelf>, List<String>> {
    val current = reconcileShelfSectionOrder(order, shelves).toMutableList()
    if (sourceKey == targetKey) return shelves to current
    val fromIndex = current.indexOf(sourceKey)
    if (fromIndex < 0) return shelves to current
    val moving = current.removeAt(fromIndex)
    val targetIndex = current.indexOf(targetKey)
    if (targetIndex < 0) return shelves to reconcileShelfSectionOrder(order, shelves)
    current.add(
        (targetIndex + if (placeAfter) 1 else 0).coerceIn(0, current.size),
        moving
    )
    val shelfById = shelves.associateBy { it.id }
    val nextShelves = current.mapNotNull { shelfById[it] }
    return nextShelves to current
}

/** 书架库自己的手动顺序：保留已有顺序，删掉失效 id，再把漏掉的书按主页顺序补到末尾。 */
internal fun reconcileShelfLibraryOrder(
    order: List<String>,
    booksInHomeOrder: List<String>
): List<String> {
    val valid = booksInHomeOrder.toSet()
    val seen = mutableSetOf<String>()
    val result = mutableListOf<String>()
    order.forEach { id ->
        if (id in valid && seen.add(id)) result += id
    }
    booksInHomeOrder.forEach { id ->
        if (seen.add(id)) result += id
    }
    return result
}

internal fun remapShelfLibraryOrder(
    order: List<String>,
    oldToNewBookId: Map<String, String>,
    validBookIds: Set<String>
): List<String> {
    val seen = mutableSetOf<String>()
    return order.mapNotNull { oldId ->
        val newId = oldToNewBookId[oldId] ?: oldId
        newId.takeIf { it in validBookIds && seen.add(it) }
    }
}

/** 刷新/重建后书 id 可能变，先按旧 id → 新 id 映射，再丢掉已经不存在的书。 */
internal fun remapShelfBookIds(
    shelves: List<BookShelf>,
    oldToNewBookId: Map<String, String>,
    validBookIds: Set<String>
): List<BookShelf> = normalizedShelfBookIds(
    shelves = shelves.map { shelf ->
        shelf.copy(
            bookIds = shelf.bookIds.mapNotNull { oldId ->
                val newId = oldToNewBookId[oldId] ?: oldId
                newId.takeIf { it in validBookIds }
            }
        )
    },
    validBookIds = validBookIds
)

private const val SHELF_LIBRARY_PREFS = "shelf_library_prefs"
private const val KEY_SHELF_LIBRARY_ENABLED = "shelf_library_enabled"

internal fun loadShelfLibraryEnabled(context: Context): Boolean =
    context.getSharedPreferences(SHELF_LIBRARY_PREFS, Context.MODE_PRIVATE)
        .getBoolean(KEY_SHELF_LIBRARY_ENABLED, false)

internal fun saveShelfLibraryEnabled(context: Context, enabled: Boolean) {
    context.getSharedPreferences(SHELF_LIBRARY_PREFS, Context.MODE_PRIVATE)
        .edit()
        .putBoolean(KEY_SHELF_LIBRARY_ENABLED, enabled)
        .apply()
}

