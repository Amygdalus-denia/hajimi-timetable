package com.campus.timetable.ui.schedule

import androidx.compose.ui.graphics.Color
import com.campus.timetable.data.local.dao.CourseWithSchedules
import com.campus.timetable.data.local.entity.AppSettingsEntity
import com.campus.timetable.data.local.entity.CourseEntity
import com.campus.timetable.data.local.entity.CourseScheduleEntity
import com.campus.timetable.data.local.entity.TaskEntity
import com.campus.timetable.data.local.entity.TimetableEntity
import org.json.JSONArray
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

data class PeriodTime(
    val period: Int,
    val startTime: String,
    val endTime: String
)

data class DisplayCourseCard(
    val course: CourseEntity,
    val schedule: CourseScheduleEntity,
    val isCurrentWeekActive: Boolean
)

data class MappedTaskItem(
    val task: TaskEntity,
    val weekNumber: Int,
    val dayOfWeek: Int,
    val minutesOfDay: Int,
    val timeText: String
)

data class ScheduleUiState(
    val timetable: TimetableEntity? = null,
    val settings: AppSettingsEntity = AppSettingsEntity(),
    val viewingWeek: Int = 1,
    val coursesWithSchedules: List<CourseWithSchedules> = emptyList(),
    val activeTasks: List<TaskEntity> = emptyList(),
    val periodTimes: List<PeriodTime> = defaultPeriodTimes(12)
)

fun defaultPeriodTimes(periodsPerDay: Int): List<PeriodTime> {
    val presets = listOf(
        PeriodTime(1, "08:00", "08:45"),
        PeriodTime(2, "08:55", "09:40"),
        PeriodTime(3, "10:00", "10:45"),
        PeriodTime(4, "10:55", "11:40"),
        PeriodTime(5, "14:00", "14:45"),
        PeriodTime(6, "14:55", "15:40"),
        PeriodTime(7, "16:00", "16:45"),
        PeriodTime(8, "16:55", "17:40"),
        PeriodTime(9, "19:00", "19:45"),
        PeriodTime(10, "19:55", "20:40"),
        PeriodTime(11, "20:50", "21:35"),
        PeriodTime(12, "21:45", "22:30")
    )
    return (1..periodsPerDay).map { p ->
        presets.getOrElse(p - 1) { PeriodTime(p, "--:--", "--:--") }
    }
}

fun parsePeriodTimes(json: String, periodsPerDay: Int): List<PeriodTime> {
    if (json.isBlank() || json == "[]") return defaultPeriodTimes(periodsPerDay)
    return try {
        val array = JSONArray(json)
        val list = mutableListOf<PeriodTime>()
        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)
            list.add(
                PeriodTime(
                    period = obj.optInt("period", i + 1),
                    startTime = obj.optString("startTime", "--:--"),
                    endTime = obj.optString("endTime", "--:--")
                )
            )
        }
        if (list.size >= periodsPerDay) list.take(periodsPerDay) else defaultPeriodTimes(periodsPerDay)
    } catch (_: Exception) {
        defaultPeriodTimes(periodsPerDay)
    }
}

fun parseTimeToMinutes(timeStr: String): Int? {
    val parts = timeStr.trim().split(":")
    if (parts.size != 2) return null
    val h = parts[0].toIntOrNull() ?: return null
    val m = parts[1].toIntOrNull() ?: return null
    return h * 60 + m
}

fun parseWeeks(weeksJson: String): Set<Int> {
    return try {
        val array = JSONArray(weeksJson)
        buildSet {
            for (i in 0 until array.length()) {
                add(array.getInt(i))
            }
        }
    } catch (_: Exception) {
        emptySet()
    }
}

fun parseColorSafe(hex: String, fallback: Color): Color {
    return try {
        Color(android.graphics.Color.parseColor(hex))
    } catch (_: Exception) {
        fallback
    }
}

fun calculateWeekHeaderDates(semesterStartDate: String, weekNumber: Int): Pair<Int, List<String>> {
    val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
    val calendar = Calendar.getInstance()
    try {
        val parsed = sdf.parse(semesterStartDate)
        if (parsed != null) calendar.time = parsed
    } catch (_: Exception) {
    }
    calendar.firstDayOfWeek = Calendar.MONDAY
    calendar.set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
    calendar.add(Calendar.DAY_OF_YEAR, (weekNumber - 1) * 7)

    val month = calendar.get(Calendar.MONTH) + 1
    val days = (0..6).map { offset ->
        val c = calendar.clone() as Calendar
        c.add(Calendar.DAY_OF_YEAR, offset)
        c.get(Calendar.DAY_OF_MONTH).toString()
    }
    return month to days
}

/**
 * 将任务截止时间戳映射到课表的 (周数, 星期, 当天分钟数)
 */
fun mapTaskToSchedulePosition(
    task: TaskEntity,
    semesterStartDate: String,
    totalWeeks: Int
): MappedTaskItem? {
    val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
    val week1Monday = Calendar.getInstance()
    try {
        val parsed = sdf.parse(semesterStartDate)
        if (parsed != null) week1Monday.time = parsed
    } catch (_: Exception) {
    }
    week1Monday.firstDayOfWeek = Calendar.MONDAY
    week1Monday.set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
    week1Monday.set(Calendar.HOUR_OF_DAY, 12)
    week1Monday.set(Calendar.MINUTE, 0)
    week1Monday.set(Calendar.SECOND, 0)
    week1Monday.set(Calendar.MILLISECOND, 0)

    val taskCal = Calendar.getInstance().apply { timeInMillis = task.deadlineMillis }
    val hour = taskCal.get(Calendar.HOUR_OF_DAY)
    val minute = taskCal.get(Calendar.MINUTE)
    val minutesOfDay = hour * 60 + minute
    val timeText = String.format(Locale.getDefault(), "%02d:%02d", hour, minute)

    val taskNoon = (taskCal.clone() as Calendar).apply {
        set(Calendar.HOUR_OF_DAY, 12)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }

    val diffMillis = taskNoon.timeInMillis - week1Monday.timeInMillis
    val diffDays = Math.round(diffMillis / 86_400_000.0).toInt()
    if (diffDays < 0) return null

    val weekNumber = diffDays / 7 + 1
    val dayOfWeek = diffDays % 7 + 1
    if (weekNumber !in 1..totalWeeks) return null

    return MappedTaskItem(
        task = task,
        weekNumber = weekNumber,
        dayOfWeek = dayOfWeek,
        minutesOfDay = minutesOfDay,
        timeText = timeText
    )
}