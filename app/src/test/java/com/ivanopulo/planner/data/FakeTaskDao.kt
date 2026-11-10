package com.ivanopulo.planner.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

class FakeTaskDao : TaskDao {
    private val rows = MutableStateFlow<Map<String, TaskEntity>>(emptyMap())

    val all: Collection<TaskEntity> get() = rows.value.values

    override fun observeRange(from: String, to: String): Flow<List<TaskEntity>> = rows.map { map ->
        map.values
            .filter { !it.deleted && it.date != null && it.date in from..to }
            .sortedWith(compareBy({ it.date }, { it.position }, { it.id }))
    }

    override fun observeUndated(): Flow<List<TaskEntity>> = rows.map { map ->
        map.values.filter { !it.deleted && it.date == null }.sortedWith(byPosition)
    }

    override suspend fun getAll(): List<TaskEntity> = rows.value.values.toList()

    override suspend fun get(id: String): TaskEntity? = rows.value[id]

    override suspend fun listIn(date: String?): List<TaskEntity> = activeIn(rows.value, date)

    override fun observeIdsIn(date: String?): Flow<List<String>> =
        rows.map { map -> activeIn(map, date).map { it.id } }

    override suspend fun doneIds(date: String?): List<String> =
        rows.value.values.filter { !it.deleted && it.done && it.date == date }.map { it.id }

    override suspend fun nextPosition(date: String?): Int =
        (rows.value.values.filter { !it.deleted && it.date == date }.maxOfOrNull { it.position } ?: -1) + 1

    override suspend fun upsert(task: TaskEntity) {
        rows.value = rows.value + (task.id to task)
    }

    override suspend fun upsertAll(tasks: List<TaskEntity>) {
        upsertAllCalls++
        rows.value = rows.value + tasks.associateBy { it.id }
    }

    var upsertAllCalls = 0
        private set

    private val byPosition = compareBy<TaskEntity>({ it.position }, { it.id })

    private fun activeIn(map: Map<String, TaskEntity>, date: String?) =
        map.values.filter { !it.deleted && it.date == date }.sortedWith(byPosition)
}
