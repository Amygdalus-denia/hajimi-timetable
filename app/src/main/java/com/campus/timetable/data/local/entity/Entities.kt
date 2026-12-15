package com.campus.timetable.data.local.entity

import androidx.room.Entity
import androidx.room.ColumnInfo
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 1. 课表实体 (Timetable)
 */
@Entity(tableName = "timetables")
data class TimetableEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val semesterStartDate: String, // 日期格式，如 "2026-09-01"
    val currentWeek: Int = 1,
    val totalWeeks: Int = 20,
    val periodsPerDay: Int = 12,
    val periodTimesJson: String = "[]", // 每节课起止时间 JSON
    val isCurrent: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * 2. 课程实体 (Course)
 */
@Entity(
    tableName = "courses",
    foreignKeys = [
        ForeignKey(
            entity = TimetableEntity::class,
            parentColumns = ["id"],
            childColumns = ["timetableId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("timetableId")]
)
data class CourseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timetableId: Long,
    val name: String,
    val colorHex: String = "#4CAF50",
    val defaultTeacher: String = "",
    val defaultLocation: String = "",
    val credits: Float? = null,
    val notes: String = "",
    val rollCallType: String = "UNEDITED",   // UNEDITED, QR_CODE, FACE_ID, MANUAL
    val skipRiskLevel: String = "UNEDITED",  // UNEDITED, SAFE, NORMAL, DANGER, HIGH_DANGER
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * 3. 课程时间段实体 (CourseSchedule) - 支持一门课多个时间段
 */
@Entity(
    tableName = "course_schedules",
    foreignKeys = [
        ForeignKey(
            entity = CourseEntity::class,
            parentColumns = ["id"],
            childColumns = ["courseId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("courseId")]
)
data class CourseScheduleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val courseId: Long,
    val dayOfWeek: Int,           // 1=周一 .. 7=周日
    val startPeriod: Int,         // 开始节次
    val endPeriod: Int,           // 结束节次
    val weeksJson: String,        // 上课周数列表 JSON，例如 "[1,2,3,4,5]"
    val weekType: String = "ALL", // ALL, ODD, EVEN, CUSTOM
    val customStartTime: String? = null,
    val customEndTime: String? = null,
    val location: String = "",
    val teacher: String = ""
)

/**
 * 4. 考勤记录实体 (AttendanceRecord)
 */
@Entity(
    tableName = "attendance_records",
    foreignKeys = [
        ForeignKey(
            entity = CourseEntity::class,
            parentColumns = ["id"],
            childColumns = ["courseId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("courseId"), Index("scheduleId")]
)
data class AttendanceRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val courseId: Long,
    val scheduleId: Long,
    val weekNumber: Int,
    val date: String,       // 如 "2026-09-08"
    val periodCount: Int,   // 本次课占用的实际课时数，用于精确计算重修警告
    val status: String,     // ABSENT(旷课), LEAVE_NORMAL(普通请假), LEAVE_PENDING_CLEAR(待销假), LEAVE_CLEARED(已销假)
    val updatedAt: Long = System.currentTimeMillis()
)

/**
 * 5. 任务实体 (Task)
 * 删除课程或课表时外键置空 (SET_NULL)，防止关联任务被无提示永久删除
 */
@Entity(
    tableName = "tasks",
    foreignKeys = [
        ForeignKey(
            entity = TimetableEntity::class,
            parentColumns = ["id"],
            childColumns = ["timetableId"],
            onDelete = ForeignKey.SET_NULL
        ),
        ForeignKey(
            entity = CourseEntity::class,
            parentColumns = ["id"],
            childColumns = ["courseId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index("timetableId"), Index("courseId")]
)
data class TaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timetableId: Long? = null,
    val courseId: Long? = null,
    val title: String,
    val description: String = "",
    val deadlineMillis: Long,
    val isCompleted: Boolean = false,
    val completedAt: Long? = null,
    val isDeleted: Boolean = false,
    val deletedAt: Long? = null,
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * 6. 全局外观与系统设置实体 (AppSettings)
 */
@Entity(tableName = "app_settings")
data class AppSettingsEntity(
    @PrimaryKey val id: Int = 1,
    val showSaturday: Boolean = true,
    val showSunday: Boolean = true,
    val showNonCurrentWeekCourses: Boolean = false,
    val cellHeightDp: Int = 60,
    val cardCornerRadiusDp: Int = 8,
    val backgroundType: String = "COLOR", // COLOR 或 IMAGE
    val backgroundValue: String = "#F7F9FC",
    val cardAlpha: Float = 0.72f,
    val globalUiAlpha: Float = 0.78f,
    val showRetakeWarning: Boolean = true,
    val retakeWarningMinLevel: String = "LOW",
    val retakeWarningAlpha: Float = 0.78f,
    val showRiskWarning: Boolean = true,
    val riskWarningMinLevel: String = "SAFE",
    val riskWarningAlpha: Float = 0.78f,
    val backgroundImageScale: Float = 1.0f,
    val backgroundImageCropPosition: String = "CENTER",
    val bottomBarAlpha: Float = 0.56f,
    val weekHeaderAlpha: Float = 0.48f,
    val popupMenuAlpha: Float = 0.92f,
    @ColumnInfo(defaultValue = "0.9") val taskCardAlpha: Float = 0.9f,
    @ColumnInfo(defaultValue = "'#EAF2FF'") val taskCardColorHex: String = "#EAF2FF",
    @ColumnInfo(defaultValue = "0.82") val scheduleTaskCardAlpha: Float = 0.82f,
    @ColumnInfo(defaultValue = "'BLACK'") val scheduleTextColorMode: String = "BLACK",
    val textColorHex: String = "#FFFFFF",
    val textSizeSp: Int = 12,
    val vibrationEnabled: Boolean = true
)

/**
 * 7. 操作撤销历史实体 (OperationHistory) - 保留最近 20 次
 */
@Entity(tableName = "operation_history")
data class OperationHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val actionType: String,
    val description: String,
    val snapshotJson: String,
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * 8. 完整版本备份快照实体 (BackupSnapshot)
 */
@Entity(tableName = "backup_snapshots")
data class BackupSnapshotEntity(
    @PrimaryKey val id: Int = 1, // 始终保留最近一次完整修改前的备份
    val reason: String,
    val fullDataJson: String,
    val createdAt: Long = System.currentTimeMillis()
)
