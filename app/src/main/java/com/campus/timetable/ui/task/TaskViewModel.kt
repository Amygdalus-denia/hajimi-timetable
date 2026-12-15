package com.campus.timetable.ui.task

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.campus.timetable.data.local.entity.TaskEntity
import com.campus.timetable.data.repository.TimetableRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private data class TaskFilterConfig(
    val listMode: TaskListMode = TaskListMode.ACTIVE,
    val activeSortBy: TaskSortBy = TaskSortBy.DEADLINE,
    val activeSortOrder: SortOrder = SortOrder.ASC,
    val completedSortOrder: SortOrder = SortOrder.DESC,
    val deletedSortOrder: SortOrder = SortOrder.DESC
)

class TaskViewModel(
    private val repository: TimetableRepository
) : ViewModel() {

    private val filterConfig = MutableStateFlow(TaskFilterConfig())

    val uiState: StateFlow<TaskUiState> = combine(
        repository.observeAllTasks(),
        repository.observeAllTimetables(),
        repository.observeAllCourses(),
        filterConfig
    ) { allTasks, timetables, courses, cfg ->
        val now = System.currentTimeMillis()
        val courseMap = courses.associateBy { it.id }
        val timetableMap = timetables.associateBy { it.id }

        val filtered = when (cfg.listMode) {
            TaskListMode.ACTIVE -> allTasks.filter { !it.isDeleted && !it.isCompleted }
            TaskListMode.COMPLETED -> allTasks.filter { !it.isDeleted && it.isCompleted }
            TaskListMode.DELETED -> allTasks.filter { it.isDeleted }
        }

        val sorted = when (cfg.listMode) {
            TaskListMode.ACTIVE -> {
                val ascList = when (cfg.activeSortBy) {
                    TaskSortBy.DEADLINE -> filtered.sortedBy { it.deadlineMillis }
                    TaskSortBy.CREATED_AT -> filtered.sortedBy { it.createdAt }
                }
                if (cfg.activeSortOrder == SortOrder.ASC) ascList else ascList.reversed()
            }
            TaskListMode.COMPLETED -> {
                val ascList = filtered.sortedBy { it.completedAt ?: 0L }
                if (cfg.completedSortOrder == SortOrder.ASC) ascList else ascList.reversed()
            }
            TaskListMode.DELETED -> {
                val ascList = filtered.sortedBy { it.deletedAt ?: 0L }
                if (cfg.deletedSortOrder == SortOrder.ASC) ascList else ascList.reversed()
            }
        }

        val displayItems = sorted.map { task ->
            val linkedCourse = task.courseId?.let { courseMap[it] }
            val linkedTimetable = task.timetableId?.let { timetableMap[it] }
            TaskDisplayItem(
                task = task,
                courseName = linkedCourse?.name,
                courseColorHex = linkedCourse?.colorHex,
                timetableName = linkedTimetable?.name,
                isOverdue = !task.isCompleted && !task.isDeleted && task.deadlineMillis < now
            )
        }

        TaskUiState(
            listMode = cfg.listMode,
            activeSortBy = cfg.activeSortBy,
            activeSortOrder = cfg.activeSortOrder,
            completedSortOrder = cfg.completedSortOrder,
            deletedSortOrder = cfg.deletedSortOrder,
            items = displayItems,
            timetables = timetables,
            courses = courses
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = TaskUiState()
    )

    fun setListMode(mode: TaskListMode) {
        filterConfig.value = filterConfig.value.copy(listMode = mode)
    }

    fun setActiveSortBy(sortBy: TaskSortBy) {
        filterConfig.value = filterConfig.value.copy(activeSortBy = sortBy)
    }

    fun setCurrentSortOrder(order: SortOrder) {
        val current = filterConfig.value
        filterConfig.value = when (current.listMode) {
            TaskListMode.ACTIVE -> current.copy(activeSortOrder = order)
            TaskListMode.COMPLETED -> current.copy(completedSortOrder = order)
            TaskListMode.DELETED -> current.copy(deletedSortOrder = order)
        }
    }

    fun saveTask(task: TaskEntity, onSaved: () -> Unit = {}) {
        viewModelScope.launch {
            repository.saveTask(task)
            onSaved()
        }
    }

    fun completeTask(taskId: Long) {
        viewModelScope.launch {
            repository.completeTask(taskId)
        }
    }

    fun restoreCompletedTask(taskId: Long) {
        viewModelScope.launch {
            repository.restoreCompletedTask(taskId)
        }
    }

    fun softDeleteTask(taskId: Long) {
        viewModelScope.launch {
            repository.softDeleteTask(taskId)
        }
    }

    fun restoreDeletedTask(taskId: Long) {
        viewModelScope.launch {
            repository.restoreDeletedTask(taskId)
        }
    }
}

class TaskViewModelFactory(
    private val repository: TimetableRepository
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(TaskViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return TaskViewModel(repository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}