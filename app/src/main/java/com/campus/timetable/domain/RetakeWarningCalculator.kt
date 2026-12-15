package com.campus.timetable.domain

import com.campus.timetable.data.local.entity.AttendanceRecordEntity
import com.campus.timetable.data.local.entity.CourseScheduleEntity

enum class RetakeWarningLevel(val label: String, val colorHex: String) {
    NONE("无", "#10B981"),      // 绿色
    LOW("低", "#3B82F6"),       // 蓝色
    MEDIUM("中", "#F59E0B"),    // 黄色
    HIGH("高", "#F97316"),      // 橙色
    RETAKE("重修", "#EF4444")   // 红色
}

enum class LeaveCalcMode(val label: String, val desc: String) {
    EQUAL("请假与旷课同等计入", "1 课时请假 = 1 课时缺勤（默认）"),
    RATIO("多次请假折算 1 次旷课", "按设定次数折算为等效缺勤课时"),
    IGNORE("请假不计入重修上限", "仅统计旷课课时，请假不触发重修警告")
}

data class AttendanceRuleConfig(
    val retakeLimitDenominator: Int = 4,            // 默认 1/4 总课时
    val leaveCalcMode: LeaveCalcMode = LeaveCalcMode.EQUAL,
    val leaveRatioCount: Int = 3                    // 默认 3 次请假折算 1 次旷课
)

data class CourseLeaveOverride(
    val leaveCalcMode: LeaveCalcMode,
    val leaveRatioCount: Int = 3
) {
    fun shortLabel(): String = when (leaveCalcMode) {
        LeaveCalcMode.EQUAL -> "同等计入"
        LeaveCalcMode.RATIO -> "${leaveRatioCount}请=1旷"
        LeaveCalcMode.IGNORE -> "请假不计入"
    }
}

data class AttendanceSummary(
    val totalPeriods: Int,
    val retakeLimitPeriods: Int,
    val absentCount: Int,
    val absentPeriods: Int,
    val leaveTotalCount: Int,
    val leaveTotalPeriods: Int,
    val leaveNormalOrClearedCount: Int,
    val leaveNormalOrClearedPeriods: Int,
    val pendingClearCount: Int,
    val pendingClearPeriods: Int,
    val totalAbnormalPeriods: Int,
    val warningLevel: RetakeWarningLevel
)

/**
 * 重修警告核心算法（纯整数课时计算，支持全局规则 + 单课请假折算覆盖）
 */
object RetakeWarningCalculator {

    const val STATUS_ABSENT = "ABSENT"
    const val STATUS_LEAVE_NORMAL = "LEAVE_NORMAL"
    const val STATUS_LEAVE_PENDING_CLEAR = "LEAVE_PENDING_CLEAR"
    const val STATUS_LEAVE_CLEARED = "LEAVE_CLEARED"

    @Volatile
    var activeRule: AttendanceRuleConfig = AttendanceRuleConfig()

    @Volatile
    var courseLeaveOverrides: Map<Long, CourseLeaveOverride> = emptyMap()

    fun resolveRuleForCourse(
        courseId: Long?,
        baseRule: AttendanceRuleConfig = activeRule
    ): AttendanceRuleConfig {
        val override = if (courseId != null && courseId > 0L) courseLeaveOverrides[courseId] else null
        return if (override != null) {
            baseRule.copy(
                leaveCalcMode = override.leaveCalcMode,
                leaveRatioCount = override.leaveRatioCount.coerceIn(2, 10)
            )
        } else {
            baseRule
        }
    }

    fun calculateRetakeLimit(
        totalPeriods: Int,
        denominator: Int = activeRule.retakeLimitDenominator
    ): Int {
        if (totalPeriods <= 0) return 0
        val safeDenom = denominator.coerceIn(1, 20)
        return (totalPeriods + safeDenom - 1) / safeDenom
    }

    fun evaluateWarningLevel(
        abnormalPeriods: Int,
        retakeLimitPeriods: Int
    ): RetakeWarningLevel {
        if (abnormalPeriods <= 0) return RetakeWarningLevel.NONE
        if (retakeLimitPeriods <= 0) return RetakeWarningLevel.RETAKE

        return when {
            abnormalPeriods >= retakeLimitPeriods -> RetakeWarningLevel.RETAKE
            abnormalPeriods * 4 >= retakeLimitPeriods * 3 -> RetakeWarningLevel.HIGH
            abnormalPeriods * 4 >= retakeLimitPeriods * 2 -> RetakeWarningLevel.MEDIUM
            abnormalPeriods * 4 >= retakeLimitPeriods -> RetakeWarningLevel.LOW
            else -> RetakeWarningLevel.NONE
        }
    }

    fun calculateCourseTotalPeriods(schedules: List<CourseScheduleEntity>): Int {
        return schedules.sumOf { schedule ->
            val weekCount = countWeeks(schedule.weeksJson)
            val periodsPerSession = (schedule.endPeriod - schedule.startPeriod + 1).coerceAtLeast(1)
            weekCount * periodsPerSession
        }
    }

    fun summarize(
        schedules: List<CourseScheduleEntity>,
        records: List<AttendanceRecordEntity>,
        rule: AttendanceRuleConfig? = null
    ): AttendanceSummary {
        val courseId = schedules.firstOrNull()?.courseId ?: records.firstOrNull()?.courseId
        val effectiveRule = rule ?: resolveRuleForCourse(courseId, activeRule)

        val totalPeriods = calculateCourseTotalPeriods(schedules)
        val retakeLimit = calculateRetakeLimit(totalPeriods, effectiveRule.retakeLimitDenominator)

        var absentCount = 0
        var absentPeriods = 0
        var leaveNormalOrClearedCount = 0
        var leaveNormalOrClearedPeriods = 0
        var pendingClearCount = 0
        var pendingClearPeriods = 0

        records.forEach { rec ->
            val p = rec.periodCount.coerceAtLeast(1)
            when (rec.status) {
                STATUS_ABSENT -> {
                    absentCount++
                    absentPeriods += p
                }
                STATUS_LEAVE_NORMAL, STATUS_LEAVE_CLEARED -> {
                    leaveNormalOrClearedCount++
                    leaveNormalOrClearedPeriods += p
                }
                STATUS_LEAVE_PENDING_CLEAR -> {
                    pendingClearCount++
                    pendingClearPeriods += p
                }
            }
        }

        val leaveTotalCount = leaveNormalOrClearedCount + pendingClearCount
        val leaveTotalPeriods = leaveNormalOrClearedPeriods + pendingClearPeriods

        val effectiveLeavePeriods = when (effectiveRule.leaveCalcMode) {
            LeaveCalcMode.EQUAL -> leaveTotalPeriods
            LeaveCalcMode.RATIO -> leaveTotalPeriods / effectiveRule.leaveRatioCount.coerceAtLeast(1)
            LeaveCalcMode.IGNORE -> 0
        }

        val totalAbnormalPeriods = absentPeriods + effectiveLeavePeriods
        val level = evaluateWarningLevel(totalAbnormalPeriods, retakeLimit)

        return AttendanceSummary(
            totalPeriods = totalPeriods,
            retakeLimitPeriods = retakeLimit,
            absentCount = absentCount,
            absentPeriods = absentPeriods,
            leaveTotalCount = leaveTotalCount,
            leaveTotalPeriods = leaveTotalPeriods,
            leaveNormalOrClearedCount = leaveNormalOrClearedCount,
            leaveNormalOrClearedPeriods = leaveNormalOrClearedPeriods,
            pendingClearCount = pendingClearCount,
            pendingClearPeriods = pendingClearPeriods,
            totalAbnormalPeriods = totalAbnormalPeriods,
            warningLevel = level
        )
    }

    private fun countWeeks(weeksJson: String): Int {
        val trimmed = weeksJson.trim().removePrefix("[").removeSuffix("]").trim()
        if (trimmed.isEmpty()) return 0
        return trimmed.split(",")
            .mapNotNull { it.trim().toIntOrNull() }
            .distinct()
            .size
    }
}