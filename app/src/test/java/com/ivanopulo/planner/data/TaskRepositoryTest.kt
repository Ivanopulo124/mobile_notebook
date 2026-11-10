package com.ivanopulo.planner.data

import com.ivanopulo.planner.domain.TaskColor
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class TaskRepositoryTest {
    private val dao = FakeTaskDao()
    private var now = 1_000L
    private var nextId = 0
    private var localChanges = 0
    private val repository = TaskRepository(
        dao,
        clock = { now },
        newId = { "t${nextId++}" },
        onLocalChange = { localChanges++ },
    )

    private val monday = LocalDate.of(2026, 10, 26)
    private val tuesday = monday.plusDays(1)

    @Test
    fun movedTaskGoesToEndOfTargetDay() = runBlocking {
        repository.add(tuesday, "existing 1")
        repository.add(tuesday, "existing 2")
        repository.add(monday, "moving")

        repository.move("t2", tuesday)

        val tuesdayTasks = repository.observeWeek(monday).first()[tuesday].orEmpty()
        assertEquals(listOf("existing 1", "existing 2", "moving"), tuesdayTasks.map { it.title })
        assertNull(repository.observeWeek(monday).first()[monday])
    }

    @Test
    fun moveToSomedayAndBack() = runBlocking {
        repository.add(monday, "task")

        repository.move("t0", null)
        assertEquals(listOf("task"), repository.observeSomeday().first().map { it.title })
        assertTrue(repository.observeWeek(monday).first().isEmpty())

        repository.move("t0", tuesday)
        assertTrue(repository.observeSomeday().first().isEmpty())
        assertEquals(tuesday, repository.observeWeek(monday).first()[tuesday]!!.single().date)
    }

    @Test
    fun deleteHidesTaskAndRestoreBringsItBack() = runBlocking {
        repository.add(monday, "task")

        repository.delete("t0")
        assertTrue(repository.observeWeek(monday).first().isEmpty())
        assertTrue(dao.all.single().deleted)

        repository.restore("t0")
        assertEquals("task", repository.observeWeek(monday).first()[monday]!!.single().title)
    }

    @Test
    fun colorIsStoredAndCleared() = runBlocking {
        repository.add(monday, "task")

        repository.setColor("t0", TaskColor.GREEN)
        assertEquals(TaskColor.GREEN, repository.observeWeek(monday).first()[monday]!!.single().color)

        repository.setColor("t0", null)
        assertNull(repository.observeWeek(monday).first()[monday]!!.single().color)
    }

    @Test
    fun unchangedEditKeepsUpdatedAt() = runBlocking {
        repository.add(monday, "task")
        now = 2_000L

        repository.rename("t0", "task")
        repository.move("t0", monday)
        assertEquals(1_000L, dao.all.single().updatedAt)

        repository.rename("t0", "renamed")
        assertEquals(2_000L, dao.all.single().updatedAt)
    }

    @Test
    fun deleteDoneRemovesOnlyDoneTasksOfThatDay() = runBlocking {
        repository.add(monday, "done")
        repository.add(monday, "open")
        repository.add(tuesday, "done elsewhere")
        repository.setDone("t0", true)
        repository.setDone("t2", true)

        val deleted = repository.deleteDone(monday)

        assertEquals(listOf("t0"), deleted)
        val week = repository.observeWeek(monday).first()
        assertEquals(listOf("open"), week[monday]!!.map { it.title })
        assertEquals(listOf("done elsewhere"), week[tuesday]!!.map { it.title })
    }

    @Test
    fun deleteDoneInOtherAndRestore() = runBlocking {
        repository.add(null, "first")
        repository.add(null, "second")
        repository.add(null, "open")
        repository.setDone("t0", true)
        repository.setDone("t1", true)

        val deleted = repository.deleteDone(null)
        assertEquals(listOf("open"), repository.observeSomeday().first().map { it.title })

        deleted.forEach { repository.restore(it) }
        assertEquals(listOf("first", "second", "open"), repository.observeSomeday().first().map { it.title })
    }

    @Test
    fun moveUpAndDownSwapWithNeighbour() = runBlocking {
        listOf("a", "b", "c").forEach { repository.add(monday, it) }

        repository.moveUp("t2")
        assertEquals(listOf("a", "c", "b"), titlesOn(monday))

        repository.moveDown("t0")
        assertEquals(listOf("c", "a", "b"), titlesOn(monday))
    }

    @Test
    fun moveAtEdgeChangesNothing() = runBlocking {
        listOf("a", "b").forEach { repository.add(monday, it) }
        now = 2_000L
        localChanges = 0

        repository.moveUp("t0")
        repository.moveDown("t1")

        assertEquals(listOf("a", "b"), titlesOn(monday))
        assertTrue(dao.all.all { it.updatedAt == 1_000L })
        assertEquals(0, localChanges)
    }

    @Test
    fun moveTouchesOnlyTheSwappedPairInOneWrite() = runBlocking {
        listOf("a", "b", "c", "d").forEach { repository.add(monday, it) }
        repository.add(tuesday, "other day")
        now = 2_000L
        localChanges = 0

        repository.moveDown("t1")

        assertEquals(
            mapOf("a" to 1_000L, "b" to 2_000L, "c" to 2_000L, "d" to 1_000L, "other day" to 1_000L),
            dao.all.associate { it.title to it.updatedAt },
        )
        assertEquals(1, dao.upsertAllCalls)
        assertEquals(1, localChanges)
    }

    @Test
    fun moveSkipsDeletedTasks() = runBlocking {
        listOf("a", "b", "c").forEach { repository.add(null, it) }
        repository.delete("t1")

        repository.moveUp("t2")

        assertEquals(listOf("c", "a"), repository.observeSomeday().first().map { it.title })
    }

    @Test
    fun moveSettlesEqualPositionsLeftBySync() = runBlocking {
        // Two devices added tasks to the same day offline, so their positions collide.
        listOf("t0" to "a", "t1" to "b", "t2" to "c").forEach { (id, title) ->
            dao.upsert(TaskEntity(id, monday.toString(), title, false, 0, null, 1_000L, false))
        }

        repository.moveUp("t2")

        assertEquals(listOf("a", "c", "b"), titlesOn(monday))
        assertEquals(listOf(0, 1, 2), dao.all.sortedBy { it.position }.map { it.position })
    }

    @Test
    fun observeOrderFollowsMoves() = runBlocking {
        listOf("a", "b").forEach { repository.add(monday, it) }

        repository.moveUp("t1")

        assertEquals(listOf("t1", "t0"), repository.observeOrder(monday).first())
        assertTrue(repository.observeOrder(null).first().isEmpty())
    }

    private suspend fun titlesOn(date: LocalDate) =
        repository.observeWeek(monday).first()[date].orEmpty().map { it.title }
}
