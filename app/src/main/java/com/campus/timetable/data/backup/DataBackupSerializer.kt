package com.campus.timetable.data.backup

import com.campus.timetable.data.local.entity.AttendanceRecordEntity
import com.campus.timetable.data.local.entity.CourseEntity
import com.campus.timetable.data.local.entity.CourseScheduleEntity
import com.campus.timetable.data.local.entity.TaskEntity
import com.campus.timetable.data.local.entity.TimetableEntity
import org.json.JSONArray
import org.json.JSONObject

data class FullBackupData(
    val schemaVersion: Int = DataBackupSerializer.CURRENT_SCHEMA_VERSION,
    val exportedAt: Long = System.currentTimeMillis(),
    val timetables: List<TimetableEntity>,
    val courses: List<CourseEntity>,
    val schedules: List<CourseScheduleEntity>,
    val attendanceRecords: List<AttendanceRecordEntity>,
    val tasks: List<TaskEntity>
)

data class BackupPreviewInfo(
    val schemaVersion: Int,
    val exportedAt: Long,
    val timetableCount: Int,
    val courseCount: Int,
    val scheduleCount: Int,
    val attendanceCount: Int,
    val taskCount: Int,
    val data: FullBackupData
)

sealed class JsonValidationResult {
    data class Valid(val preview: BackupPreviewInfo) : JsonValidationResult()
    data class Invalid(val reason: String) : JsonValidationResult()
}

object DataBackupSerializer {

    const val CURRENT_SCHEMA_VERSION = 1
    private const val APP_IDENTIFIER = "com.campus.timetable"

    fun serialize(data: FullBackupData, prettyPrint: Boolean = false): String {
        val root = JSONObject().apply {
            put("appId", APP_IDENTIFIER)
            put("schemaVersion", data.schemaVersion)
            put("exportedAt", data.exportedAt)

            put("timetables", JSONArray().apply {
                data.timetables.forEach { t ->
                    put(JSONObject().apply {
                        put("id", t.id)
                        put("name", t.name)
                        put("semesterStartDate", t.semesterStartDate)
                        put("currentWeek", t.currentWeek)
                        put("totalWeeks", t.totalWeeks)
                        put("periodsPerDay", t.periodsPerDay)
                        put("periodTimesJson", t.periodTimesJson)
                        put("isCurrent", t.isCurrent)
                        put("createdAt", t.createdAt)
                    })
                }
            })

            put("courses", JSONArray().apply {
                data.courses.forEach { c ->
                    put(JSONObject().apply {
                        put("id", c.id)
                        put("timetableId", c.timetableId)
                        put("name", c.name)
                        put("colorHex", c.colorHex)
                        put("defaultTeacher", c.defaultTeacher)
                        put("defaultLocation", c.defaultLocation)
                        put("credits", c.credits?.toDouble() ?: JSONObject.NULL)
                        put("notes", c.notes)
                        put("rollCallType", c.rollCallType)
                        put("skipRiskLevel", c.skipRiskLevel)
                        put("createdAt", c.createdAt)
                    })
                }
            })

            put("schedules", JSONArray().apply {
                data.schedules.forEach { s ->
                    put(JSONObject().apply {
                        put("id", s.id)
                        put("courseId", s.courseId)
                        put("dayOfWeek", s.dayOfWeek)
                        put("startPeriod", s.startPeriod)
                        put("endPeriod", s.endPeriod)
                        put("weeksJson", s.weeksJson)
                        put("weekType", s.weekType)
                        put("customStartTime", s.customStartTime ?: JSONObject.NULL)
                        put("customEndTime", s.customEndTime ?: JSONObject.NULL)
                        put("location", s.location)
                        put("teacher", s.teacher)
                    })
                }
            })

            put("attendanceRecords", JSONArray().apply {
                data.attendanceRecords.forEach { a ->
                    put(JSONObject().apply {
                        put("id", a.id)
                        put("courseId", a.courseId)
                        put("scheduleId", a.scheduleId)
                        put("weekNumber", a.weekNumber)
                        put("date", a.date)
                        put("periodCount", a.periodCount)
                        put("status", a.status)
                        put("updatedAt", a.updatedAt)
                    })
                }
            })

            put("tasks", JSONArray().apply {
                data.tasks.forEach { task ->
                    put(JSONObject().apply {
                        put("id", task.id)
                        put("timetableId", task.timetableId ?: JSONObject.NULL)
                        put("courseId", task.courseId ?: JSONObject.NULL)
                        put("title", task.title)
                        put("description", task.description)
                        put("deadlineMillis", task.deadlineMillis)
                        put("isCompleted", task.isCompleted)
                        put("completedAt", task.completedAt ?: JSONObject.NULL)
                        put("isDeleted", task.isDeleted)
                        put("deletedAt", task.deletedAt ?: JSONObject.NULL)
                        put("createdAt", task.createdAt)
                    })
                }
            })
        }
        return if (prettyPrint) root.toString(2) else root.toString()
    }

    /**
     * 规范 11.3：文件格式检查 + 版本兼容性检查 + 数据结构与外键完整性检查
     */
    fun parseAndValidate(jsonString: String): JsonValidationResult {
        if (jsonString.isBlank()) {
            return JsonValidationResult.Invalid("文件内容为空，无法导入。")
        }

        val root = try {
            JSONObject(jsonString)
        } catch (_: Exception) {
            return JsonValidationResult.Invalid("JSON 格式损坏，请确认选择的是有效的课表备份文件。")
        }

        // 1. 版本兼容性检查
        if (!root.has("schemaVersion")) {
            return JsonValidationResult.Invalid("缺少版本号字段 (schemaVersion)，不是合法的备份文件。")
        }
        val version = root.optInt("schemaVersion", -1)
        if (version < 1 || version > CURRENT_SCHEMA_VERSION) {
            return JsonValidationResult.Invalid("不支持的备份版本 v$version（当前应用支持最高版本 v$CURRENT_SCHEMA_VERSION）。")
        }

        // 2. 必备数据结构检查
        val requiredKeys = listOf("timetables", "courses", "schedules", "attendanceRecords", "tasks")
        for (key in requiredKeys) {
            if (!root.has(key) || root.optJSONArray(key) == null) {
                return JsonValidationResult.Invalid("数据结构不完整：缺少 $key 数组字段。")
            }
        }

        return try {
            val timetablesArr = root.getJSONArray("timetables")
            val timetables = List(timetablesArr.length()) { i ->
                val o = timetablesArr.getJSONObject(i)
                TimetableEntity(
                    id = o.getLong("id"),
                    name = o.getString("name"),
                    semesterStartDate = o.getString("semesterStartDate"),
                    currentWeek = o.optInt("currentWeek", 1),
                    totalWeeks = o.optInt("totalWeeks", 20),
                    periodsPerDay = o.optInt("periodsPerDay", 12),
                    periodTimesJson = o.optString("periodTimesJson", "[]"),
                    isCurrent = o.optBoolean("isCurrent", i == 0),
                    createdAt = o.optLong("createdAt", System.currentTimeMillis())
                )
            }
            if (timetables.isEmpty()) {
                return JsonValidationResult.Invalid("备份文件中至少需要包含 1 个课表。")
            }
            // 确保有且至少有一个当前课表
            val normalizedTimetables = if (timetables.none { it.isCurrent }) {
                timetables.mapIndexed { idx, t -> t.copy(isCurrent = idx == 0) }
            } else {
                timetables
            }
            val validTimetableIds = normalizedTimetables.map { it.id }.toSet()

            val coursesArr = root.getJSONArray("courses")
            val courses = List(coursesArr.length()) { i ->
                val o = coursesArr.getJSONObject(i)
                val ttId = o.getLong("timetableId")
                if (ttId !in validTimetableIds) {
                    return JsonValidationResult.Invalid("课程「${o.optString("name")}」引用了不存在的课表 ID ($ttId)。")
                }
                CourseEntity(
                    id = o.getLong("id"),
                    timetableId = ttId,
                    name = o.getString("name"),
                    colorHex = o.optString("colorHex", "#3B82F6"),
                    defaultTeacher = o.optString("defaultTeacher", ""),
                    defaultLocation = o.optString("defaultLocation", ""),
                    credits = if (o.isNull("credits")) null else o.optDouble("credits").toFloat(),
                    notes = o.optString("notes", ""),
                    rollCallType = o.optString("rollCallType", "UNEDITED"),
                    skipRiskLevel = o.optString("skipRiskLevel", "UNEDITED"),
                    createdAt = o.optLong("createdAt", System.currentTimeMillis())
                )
            }
            val validCourseIds = courses.map { it.id }.toSet()

            val schedulesArr = root.getJSONArray("schedules")
            val schedules = List(schedulesArr.length()) { i ->
                val o = schedulesArr.getJSONObject(i)
                val cId = o.getLong("courseId")
                if (cId !in validCourseIds) {
                    return JsonValidationResult.Invalid("时间段记录引用了不存在的课程 ID ($cId)。")
                }
                CourseScheduleEntity(
                    id = o.getLong("id"),
                    courseId = cId,
                    dayOfWeek = o.getInt("dayOfWeek"),
                    startPeriod = o.getInt("startPeriod"),
                    endPeriod = o.getInt("endPeriod"),
                    weeksJson = o.getString("weeksJson"),
                    weekType = o.optString("weekType", "ALL"),
                    customStartTime = if (o.isNull("customStartTime")) null else o.optString("customStartTime"),
                    customEndTime = if (o.isNull("customEndTime")) null else o.optString("customEndTime"),
                    location = o.optString("location", ""),
                    teacher = o.optString("teacher", "")
                )
            }

            val attendanceArr = root.getJSONArray("attendanceRecords")
            val attendanceRecords = List(attendanceArr.length()) { i ->
                val o = attendanceArr.getJSONObject(i)
                val cId = o.getLong("courseId")
                if (cId !in validCourseIds) {
                    return JsonValidationResult.Invalid("考勤记录引用了不存在的课程 ID ($cId)。")
                }
                AttendanceRecordEntity(
                    id = o.getLong("id"),
                    courseId = cId,
                    scheduleId = o.getLong("scheduleId"),
                    weekNumber = o.getInt("weekNumber"),
                    date = o.getString("date"),
                    periodCount = o.getInt("periodCount"),
                    status = o.getString("status"),
                    updatedAt = o.optLong("updatedAt", System.currentTimeMillis())
                )
            }

            val tasksArr = root.getJSONArray("tasks")
            val tasks = List(tasksArr.length()) { i ->
                val o = tasksArr.getJSONObject(i)
                val ttId = if (o.isNull("timetableId")) null else o.getLong("timetableId")
                val cId = if (o.isNull("courseId")) null else o.getLong("courseId")
                TaskEntity(
                    id = o.getLong("id"),
                    timetableId = ttId?.takeIf { it in validTimetableIds },
                    courseId = cId?.takeIf { it in validCourseIds },
                    title = o.getString("title"),
                    description = o.optString("description", ""),
                    deadlineMillis = o.getLong("deadlineMillis"),
                    isCompleted = o.optBoolean("isCompleted", false),
                    completedAt = if (o.isNull("completedAt")) null else o.getLong("completedAt"),
                    isDeleted = o.optBoolean("isDeleted", false),
                    deletedAt = if (o.isNull("deletedAt")) null else o.getLong("deletedAt"),
                    createdAt = o.optLong("createdAt", System.currentTimeMillis())
                )
            }

            val exportedAt = root.optLong("exportedAt", System.currentTimeMillis())
            val data = FullBackupData(
                schemaVersion = version,
                exportedAt = exportedAt,
                timetables = normalizedTimetables,
                courses = courses,
                schedules = schedules,
                attendanceRecords = attendanceRecords,
                tasks = tasks
            )
            JsonValidationResult.Valid(
                BackupPreviewInfo(
                    schemaVersion = version,
                    exportedAt = exportedAt,
                    timetableCount = normalizedTimetables.size,
                    courseCount = courses.size,
                    scheduleCount = schedules.size,
                    attendanceCount = attendanceRecords.size,
                    taskCount = tasks.size,
                    data = data
                )
            )
        } catch (e: Exception) {
            JsonValidationResult.Invalid("解析字段类型失败：${e.message ?: "未知错误"}")
        }
    }
}