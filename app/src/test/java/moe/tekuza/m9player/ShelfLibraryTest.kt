package moe.tekuza.m9player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShelfLibraryTest {
    private val fiction = BookShelf(id = "fiction", name = "小说", bookIds = listOf("a", "b"))
    private val nonfiction = BookShelf(id = "nonfiction", name = "非虚构", bookIds = listOf("c"))

    @Test
    fun addShelfTrimsNameAndRejectsBlankOrDuplicate() {
        val added = addShelf(listOf(fiction), "  推理  ", id = "mystery")
        assertNotNull(added)
        assertEquals("推理", added!!.last().name)
        assertEquals("mystery", added.last().id)
        assertTrue(added.last().bookIds.isEmpty())

        assertNull(addShelf(listOf(fiction), "   "))
        assertNull(addShelf(listOf(fiction), "小说"))
    }

    @Test
    fun renameShelfDoesNotTouchBookIdsAndRejectsDuplicate() {
        val renamed = renameShelf(listOf(fiction, nonfiction), "fiction", " 文学 ")
        assertNotNull(renamed)
        assertEquals("文学", renamed!!.first().name)
        assertEquals(listOf("a", "b"), renamed.first().bookIds)
        assertNull(renameShelf(listOf(fiction, nonfiction), "fiction", "非虚构"))
        assertNull(renameShelf(listOf(fiction), "missing", "新名字"))
    }

    @Test
    fun movingBooksRemovesThemFromThePreviousShelf() {
        val moved = moveBooksToShelf(
            shelves = listOf(fiction, nonfiction),
            bookIds = listOf("a", "c"),
            targetShelfId = "nonfiction"
        )
        assertEquals(listOf("b"), moved.first { it.id == "fiction" }.bookIds)
        assertEquals(listOf("a", "c"), moved.first { it.id == "nonfiction" }.bookIds)
    }

    @Test
    fun movingToUncategorizedOnlyRemovesMembership() {
        val moved = moveBooksToShelf(
            shelves = listOf(fiction, nonfiction),
            bookIds = listOf("a"),
            targetShelfId = null
        )
        assertEquals(listOf("b"), moved.first { it.id == "fiction" }.bookIds)
        assertEquals(listOf("c"), moved.first { it.id == "nonfiction" }.bookIds)
    }

    @Test
    fun createShelfAndMoveBooksCreatesAndMovesAtomically() {
        val result = createShelfAndMoveBooks(
            shelves = listOf(fiction),
            name = "待读",
            bookIds = listOf("a", "c"),
            id = "toread"
        )
        assertNotNull(result)
        assertEquals(listOf("b"), result!!.first().bookIds)
        assertEquals(listOf("a", "c"), result.last().bookIds)
        assertEquals("待读", result.last().name)
    }

    @Test
    fun createShelfAndMoveBooksRejectsDuplicateNameWithoutTouchingBooks() {
        val result = createShelfAndMoveBooks(
            shelves = listOf(fiction),
            name = "小说",
            bookIds = listOf("a"),
            id = "duplicate"
        )
        assertNull(result)
    }

    @Test
    fun deleteShelfOnlyDropsGrouping() {
        val result = deleteShelf(listOf(fiction, nonfiction), "fiction")
        assertEquals(listOf(nonfiction), result)
        assertEquals(listOf("a", "b"), fiction.bookIds)
    }

    @Test
    fun moveShelfToReordersAndIgnoresInvalidIndexes() {
        val shelves = listOf(fiction, nonfiction)
        assertEquals(listOf("nonfiction", "fiction"), moveShelfTo(shelves, 0, 1)!!.map { it.id })
        assertNull(moveShelfTo(shelves, 0, 0))
        assertNull(moveShelfTo(shelves, -1, 0))
        assertNull(moveShelfTo(shelves, 0, 5))
    }

    @Test
    fun normalizationDropsDeletedBooksAndRemapsChangedIds() {
        val normalized = normalizedShelfBookIds(
            shelves = listOf(fiction.copy(bookIds = listOf("a", "gone"))),
            validBookIds = setOf("a")
        )
        assertEquals(listOf("a"), normalized.first().bookIds)

        val deduplicated = normalizedShelfBookIds(
            shelves = listOf(
                BookShelf("one", "一", listOf("a")),
                BookShelf("two", "二", listOf("a", "b"))
            ),
            validBookIds = setOf("a", "b")
        )
        assertEquals(listOf("a"), deduplicated.first().bookIds)
        assertEquals(listOf("b"), deduplicated.last().bookIds)

        val remapped = remapShelfBookIds(
            shelves = listOf(fiction),
            oldToNewBookId = mapOf("a" to "a2"),
            validBookIds = setOf("a2", "b")
        )
        assertEquals(listOf("a2", "b"), remapped.first().bookIds)
    }

    @Test
    fun libraryManualOrderKeepsItsOwnOrderAndReconcilesMissingBooks() {
        assertEquals(
            listOf("b", "a", "c"),
            reconcileShelfLibraryOrder(
                order = listOf("b", "gone", "a", "b"),
                booksInHomeOrder = listOf("a", "b", "c")
            )
        )
        assertEquals(
            listOf("a", "b"),
            reconcileShelfLibraryOrder(
                order = emptyList(),
                booksInHomeOrder = listOf("a", "b")
            )
        )
    }

    @Test
    fun libraryManualOrderRemapsBookIdsAndDropsInvalidIds() {
        assertEquals(
            listOf("a2", "b"),
            remapShelfLibraryOrder(
                order = listOf("a", "b", "c"),
                oldToNewBookId = mapOf("a" to "a2"),
                validBookIds = setOf("a2", "b")
            )
        )
    }

    @Test
    fun validationReportsBlankDuplicateAndValid() {
        assertEquals(ShelfNameValidation.Blank, validateShelfName(" ", listOf(fiction)))
        assertEquals(ShelfNameValidation.Duplicate, validateShelfName("小说", listOf(fiction)))
        assertEquals(
            ShelfNameValidation.Valid,
            validateShelfName("小说", listOf(fiction), excludingId = "fiction")
        )
        assertEquals(ShelfNameValidation.Valid, validateShelfName("新书架", listOf(fiction)))
        assertEquals(ShelfNameValidation.Duplicate, validateShelfName("未分类", listOf(fiction)))
        assertFalse(validateShelfName("新书架", listOf(fiction)) == ShelfNameValidation.Blank)
    }

    @Test
    fun moveShelfSectionOrderAllowsDraggingUncategorizedAndNamedShelves() {
        val shelves = listOf(fiction, nonfiction)
        assertEquals(
            listOf("fiction", "nonfiction", UNSHELVED_SECTION_KEY),
            reconcileShelfSectionOrder(emptyList(), shelves)
        )

        // 把「未分类」拖到最前面
        val (shelves1, order1) = moveShelfSectionInOrder(
            order = emptyList(),
            shelves = shelves,
            sourceKey = UNSHELVED_SECTION_KEY,
            targetKey = "fiction",
            placeAfter = false
        )
        assertEquals(listOf(UNSHELVED_SECTION_KEY, "fiction", "nonfiction"), order1)
        assertEquals(listOf("fiction", "nonfiction"), shelves1.map { it.id })

        // 把 nonfiction 拖到 fiction 前面
        val (shelves2, order2) = moveShelfSectionInOrder(
            order = order1,
            shelves = shelves1,
            sourceKey = "nonfiction",
            targetKey = "fiction",
            placeAfter = false
        )
        assertEquals(listOf(UNSHELVED_SECTION_KEY, "nonfiction", "fiction"), order2)
        assertEquals(listOf("nonfiction", "fiction"), shelves2.map { it.id })
    }
}
