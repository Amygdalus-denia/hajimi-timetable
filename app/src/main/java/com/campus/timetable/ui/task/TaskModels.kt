package com.campus.timetable.ui.task

import com.campus.timetable.data.local.entity.CourseEntity
import com.campus.timetable.data.local.entity.TaskEntity
import com.campus.timetable.data.local.entity.TimetableEntity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class TaskSortBy(val label: String) {
    DEADLINE("按截止时间"),
    CREATED_AT("按添加时间")
}

enum class SortOrder(val label: String) {
    ASC("正序"),
    DESC("倒序")
}

enum class TaskListMode(val title: String) {
    ACTIVE("任务"),
    COMPLETED("已完成任务"),
    DELETED("已删除任务")
}

data class TaskDisplayItem(
    val task: TaskEntity,
    val courseName: String?,
    val courseColorHex: String?,
    val timetableName: String?,
    val isOverdue: Boolean
)

data class TaskUiState(
    val listMode: TaskListMode = TaskListMode.ACTIVE,
    val activeSortBy: TaskSortBy = TaskSortBy.DEADLINE,
    val activeSortOrder: SortOrder = SortOrder.ASC,
    val completedSortOrder: SortOrder = SortOrder.DESC,
    val deletedSortOrder: SortOrder = SortOrder.DESC,
    val items: List<TaskDisplayItem> = emptyList(),
    val timetables: List<TimetableEntity> = emptyList(),
    val courses: List<CourseEntity> = emptyList()
)

fun formatDeadlineFull(millis: Long): String {
    val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
    return sdf.format(Date(millis))
}

fun formatTimeOnly(millis: Long): String {
    val sdf = SimpleDateFormat("HH:mm", Locale.getDefault())
    return sdf.format(Date(millis))
}

fun formatDateOnly(millis: Long): String {
    val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
    return sdf.format(Date(millis))
}