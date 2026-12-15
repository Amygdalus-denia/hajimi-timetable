package com.campus.timetable.domain

import com.campus.timetable.data.local.entity.AttendanceRecordEntity
import com.campus.timetable.data.local.entity.CourseScheduleEntity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class RetakeWarningCalculatorTest {

    @Before
    fun setUp() {
        RetakeWarningCalculator.activeRule = AttendanceRuleConfig()
        RetakeWarningCalculator.courseLeaveOverrides = emptyMap()
    }

    @After
    fun tearDown() {
        RetakeWarningCalculator.activeRule = AttendanceRuleConfig()
        RetakeWarningCalculator.courseLeaveOverrides = emptyMap()
    }

    @Test
    fun `default retake limit rounds up 1_4 of total periods`() {
        assertEquals(0, RetakeWarningCalculator.calculateRetakeLimit(0))
        assertEquals(8, RetakeWarningCalculator.calculateRetakeLimit(32))
        assertEquals(9, RetakeWarningCalculator.calculateRetakeLimit(33))
        assertEquals(12, RetakeWarningCalculator.calculateRetakeLimit(48))
    }

    @Test
    fun `custom retake denominator calculates accurately`() {
        // 32 课时按 1/3 向上取整 = 11；按 1/5 向上取整 = 7
        assertEquals(11, RetakeWarningCalculator.calculateRetakeLimit(32, denominator = 3))
        assertEquals(7, RetakeWarningCalculator.calculateRetakeLimit(32, denominator = 5))
    }

    @Test
    fun `warning level thresholds match exact integer ratios`() {
        val limit = 8
        assertEquals(RetakeWarningLevel.NONE, RetakeWarningCalculator.evaluateWarningLevel(0, limit))
        assertEquals(RetakeWarningLevel.NONE, RetakeWarningCalculator.evaluateWarningLevel(1, limit))
        assertEquals(RetakeWarningLevel.LOW, RetakeWarningCalculator.evaluateWarningLevel(2, limit))
        assertEquals(RetakeWarningLevel.MEDIUM, RetakeWarningCalculator.evaluateWarningLevel(4, limit))
        assertEquals(RetakeWarningLevel.HIGH, RetakeWarningCalculator.evaluateWarningLevel(6, limit))
        assertEquals(RetakeWarningLevel.RETAKE, RetakeWarningCalculator.evaluateWarningLevel(8, limit))
    }

    @Test
    fun `leave ratio mode and ignore mode affect abnormal periods`() {
        val schedules = listOf(
            CourseScheduleEntity(
                id = 1L, courseId = 10L, dayOfWeek = 1, startPeriod = 1, endPeriod = 2,
                weeksJson = (1..16).toList().toString(), weekType = "ALL"
            )
        )
        // 累计 6 课时请假 + 2 课时旷课
        val records = listOf(
            AttendanceRecordEntity(courseId = 10L, scheduleId = 1L, weekNumber = 1, date = "2026-03-02", periodCount = 2, status = RetakeWarningCalculator.STATUS_ABSENT),
            AttendanceRecordEntity(courseId = 10L, scheduleId = 1L, weekNumber = 2, date = "2026-03-09", periodCount = 2, status = RetakeWarningCalculator.STATUS_LEAVE_NORMAL),
            AttendanceRecordEntity(courseId = 10L, scheduleId = 1L, weekNumber = 3, date = "2026-03-16", periodCount = 2, status = RetakeWarningCalculator.STATUS_LEAVE_PENDING_CLEAR),
            AttendanceRecordEntity(courseId = 10L, scheduleId = 1L, weekNumber = 4, date = "2026-03-23", periodCount = 2, status = RetakeWarningCalculator.STATUS_LEAVE_CLEARED)
        )

        // 1. 默认同等计入：2 + 6 = 8（达到 32/4=8，触发重修）
        val equalSummary = RetakeWarningCalculator.summarize(schedules, records, AttendanceRuleConfig(4, LeaveCalcMode.EQUAL, 3))
        assertEquals(8, equalSummary.totalAbnormalPeriods)
        assertEquals(RetakeWarningLevel.RETAKE, equalSummary.warningLevel)

        // 2. 3请=1旷：2 + (6 / 3) = 4（达到 4/8，触发中级）
        val ratioSummary = RetakeWarningCalculator.summarize(schedules, records, AttendanceRuleConfig(4, LeaveCalcMode.RATIO, 3))
        assertEquals(4, ratioSummary.totalAbnormalPeriods)
        assertEquals(RetakeWarningLevel.MEDIUM, ratioSummary.warningLevel)

        // 3. 请假不计入：仅算旷课 2 课时（达到 2/8，触发低级）
        val ignoreSummary = RetakeWarningCalculator.summarize(schedules, records, AttendanceRuleConfig(4, LeaveCalcMode.IGNORE, 3))
        assertEquals(2, ignoreSummary.totalAbnormalPeriods)
        assertEquals(RetakeWarningLevel.LOW, ignoreSummary.warningLevel)
    }

    @Test
    fun `per course leave override takes precedence over global rule`() {
        val schedules = listOf(
            CourseScheduleEntity(
                id = 1L, courseId = 99L, dayOfWeek = 2, startPeriod = 1, endPeriod = 2,
                weeksJson = (1..16).toList().toString(), weekType = "ALL"
            )
        )
        val records = listOf(
            AttendanceRecordEntity(courseId = 99L, scheduleId = 1L, weekNumber = 1, date = "2026-03-03", periodCount = 6, status = RetakeWarningCalculator.STATUS_LEAVE_NORMAL)
        )

        RetakeWarningCalculator.activeRule = AttendanceRuleConfig(4, LeaveCalcMode.EQUAL, 3)
        RetakeWarningCalculator.courseLeaveOverrides = mapOf(
            99L to CourseLeaveOverride(LeaveCalcMode.IGNORE, 3)
        )

        val summary = RetakeWarningCalculator.summarize(schedules, records)
        assertEquals(0, summary.totalAbnormalPeriods)
        assertEquals(RetakeWarningLevel.NONE, summary.warningLevel)
    }
}