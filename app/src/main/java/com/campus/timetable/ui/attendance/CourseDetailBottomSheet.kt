package com.campus.timetable.ui.attendance

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.campus.timetable.data.local.dao.CourseWithSchedules
import com.campus.timetable.data.local.entity.AttendanceRecordEntity
import com.campus.timetable.data.local.entity.CourseScheduleEntity
import com.campus.timetable.domain.AttendanceSummary
import com.campus.timetable.domain.RetakeWarningCalculator
import com.campus.timetable.ui.course.formatWeeksSummary
import com.campus.timetable.ui.schedule.parseColorSafe
import com.campus.timetable.ui.schedule.parseWeeks
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

private val COLOR_ABSENT = Color(0xFFF97316)          // 旷课：橙色
private val COLOR_LEAVE_CLEARED = Color(0xFF10B981)   // 普通请假及已销假：绿色
private val COLOR_PENDING_CLEAR = Color(0xFF3B82F6)   // 未销假：蓝色

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CourseDetailBottomSheet(
    courseWithSchedules: CourseWithSchedules,
    selectedSchedule: CourseScheduleEntity,
    viewingWeek: Int,
    currentSemesterWeek: Int,
    semesterStartDate: String,
    attendanceRecords: List<AttendanceRecordEntity>,
    onDismiss: () -> Unit,
    onSetSessionStatus: (status: String?, date: String, periodCount: Int) -> Unit,
    onClearPendingLeave: (recordId: Long) -> Unit,
    onDeleteCourse: () -> Unit,
    onCopyCourse: () -> Unit,
    onEditCourse: () -> Unit
) {
    val course = courseWithSchedules.course
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val summary = remember(courseWithSchedules.schedules, attendanceRecords) {
        RetakeWarningCalculator.summarize(courseWithSchedules.schedules, attendanceRecords)
    }

    val currentSessionRecord = remember(attendanceRecords, selectedSchedule.id, viewingWeek) {
        attendanceRecords.find {
            it.scheduleId == selectedSchedule.id && it.weekNumber == viewingWeek
        }
    }

    val (totalSessions, completedSessions, remainingSessions) = remember(
        courseWithSchedules.schedules,
        currentSemesterWeek
    ) {
        calculateSessionCounts(courseWithSchedules.schedules, currentSemesterWeek)
    }

    val sessionDate = remember(semesterStartDate, viewingWeek, selectedSchedule.dayOfWeek) {
        computeSessionDate(semesterStartDate, viewingWeek, selectedSchedule.dayOfWeek)
    }
    val sessionPeriodCount = (selectedSchedule.endPeriod - selectedSchedule.startPeriod + 1).coerceAtLeast(1)

    var showStatusMenu by remember { mutableStateOf(false) }
    var showLeaveConfirmDialog by remember { mutableStateOf(false) }
    var showClearLeaveDialog by remember { mutableStateOf(false) }

    val pendingRecords = remember(attendanceRecords) {
        attendanceRecords.filter { it.status == RetakeWarningCalculator.STATUS_LEAVE_PENDING_CLEAR }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 4.1 顶部信息：标题 + 三个副标题标签（点名方式 / 旷课风险 / 重修警告）
            Text(
                text = course.name,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                InfoTagChip(
                    label = "点名：${rollCallLabel(course.rollCallType)}",
                    color = Color(0xFF64748B)
                )
                val (riskLabel, riskColor) = skipRiskDisplay(course.skipRiskLevel)
                InfoTagChip(
                    label = "风险：$riskLabel",
                    color = riskColor
                )
                InfoTagChip(
                    label = "重修警告：${summary.warningLevel.label}",
                    color = parseColorSafe(summary.warningLevel.colorHex, Color(0xFF10B981))
                )
            }

            HorizontalDivider()

            // 4.2 第一栏：课程周数
            DetailInfoRow(
                icon = Icons.Default.CalendarToday,
                title = "课程周数",
                primaryText = formatWeeksSummary(parseWeeks(selectedSchedule.weeksJson), selectedSchedule.weekType),
                secondaryText = "总计 $totalSessions 次课 · 已上 $completedSessions 次 · 剩余 $remainingSessions 次（总 ${summary.totalPeriods} 课时）"
            )

            // 4.3 第二栏：上课地点
            DetailInfoRow(
                icon = Icons.Default.LocationOn,
                title = "上课地点",
                primaryText = selectedSchedule.location.ifBlank { course.defaultLocation.ifBlank { "未填写" } }
            )

            // 4.4 第三栏：授课教师
            DetailInfoRow(
                icon = Icons.Default.Person,
                title = "授课教师",
                primaryText = selectedSchedule.teacher.ifBlank { course.defaultTeacher.ifBlank { "未填写" } }
            )

            HorizontalDivider()

            // 4.5 第四栏：考勤统计 + 圆角颜色条
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "考勤统计（第 $viewingWeek 周视图）",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    if (pendingRecords.isNotEmpty()) {
                        Text(
                            text = "点击蓝色条销假",
                            style = MaterialTheme.typography.labelSmall,
                            color = COLOR_PENDING_CLEAR,
                            modifier = Modifier.clickable { showClearLeaveDialog = true }
                        )
                    }
                }

                // 统计数字行（未销假属于请假子状态，不重复计入请假总次数）
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    StatMiniItem("旷课", "${summary.absentCount}次(${summary.absentPeriods}节)", COLOR_ABSENT)
                    StatMiniItem("请假", "${summary.leaveTotalCount}次(${summary.leaveTotalPeriods}节)", COLOR_LEAVE_CLEARED)
                    StatMiniItem("未销假", "${summary.pendingClearCount}次", COLOR_PENDING_CLEAR)
                    StatMiniItem("上限", "${summary.retakeLimitPeriods}课时", MaterialTheme.colorScheme.onSurface)
                }

                // 圆角颜色条 + 右侧上限
                AttendanceColorBar(
                    summary = summary,
                    onClickPendingClearArea = {
                        if (pendingRecords.isNotEmpty()) {
                            showClearLeaveDialog = true
                        }
                    }
                )
            }

            HorizontalDivider()

            // 4.6 底部操作：左侧「本堂课为：正常/旷课/请假」，右侧固定「删除 / 复制 / 编辑」
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val currentStatusText = when (currentSessionRecord?.status) {
                    RetakeWarningCalculator.STATUS_ABSENT -> "旷课"
                    RetakeWarningCalculator.STATUS_LEAVE_NORMAL,
                    RetakeWarningCalculator.STATUS_LEAVE_CLEARED -> "请假"
                    RetakeWarningCalculator.STATUS_LEAVE_PENDING_CLEAR -> "请假(待销)"
                    else -> "正常"
                }
                val currentStatusColor = when (currentSessionRecord?.status) {
                    RetakeWarningCalculator.STATUS_ABSENT -> COLOR_ABSENT
                    RetakeWarningCalculator.STATUS_LEAVE_PENDING_CLEAR -> COLOR_PENDING_CLEAR
                    RetakeWarningCalculator.STATUS_LEAVE_NORMAL,
                    RetakeWarningCalculator.STATUS_LEAVE_CLEARED -> COLOR_LEAVE_CLEARED
                    else -> MaterialTheme.colorScheme.primary
                }

                Box {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = currentStatusColor.copy(alpha = 0.12f),
                        modifier = Modifier.clickable { showStatusMenu = true }
                    ) {
                        Text(
                            text = "本堂课为：$currentStatusText ▾",
                            color = currentStatusColor,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        )
                    }

                    DropdownMenu(
                        expanded = showStatusMenu,
                        onDismissRequest = { showStatusMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("正常（清除本堂异常）") },
                            onClick = {
                                showStatusMenu = false
                                onSetSessionStatus(null, sessionDate, sessionPeriodCount)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("旷课（计入 $sessionPeriodCount 课时）", color = COLOR_ABSENT) },
                            onClick = {
                                showStatusMenu = false
                                onSetSessionStatus(
                                    RetakeWarningCalculator.STATUS_ABSENT,
                                    sessionDate,
                                    sessionPeriodCount
                                )
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("请假（计入 $sessionPeriodCount 课时）", color = COLOR_LEAVE_CLEARED) },
                            onClick = {
                                showStatusMenu = false
                                showLeaveConfirmDialog = true
                            }
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onDeleteCourse) {
                        Text("删除", color = MaterialTheme.colorScheme.error)
                    }
                    TextButton(onClick = onCopyCourse) {
                        Text("复制", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = onEditCourse) {
                        Text("编辑", color = MaterialTheme.colorScheme.primary)
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    // 4.6 请假二次确认弹窗：「是否需要销假？」（默认选不需要销假，需用户确认）
    if (showLeaveConfirmDialog) {
        var needClear by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showLeaveConfirmDialog = false },
            title = { Text("是否需要销假？") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { needClear = false },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = !needClear, onClick = { needClear = false })
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("不需要销假（记录普通请假）")
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { needClear = true },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = needClear, onClick = { needClear = true })
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("需要销假（记录待销假）")
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val targetStatus = if (needClear) {
                            RetakeWarningCalculator.STATUS_LEAVE_PENDING_CLEAR
                        } else {
                            RetakeWarningCalculator.STATUS_LEAVE_NORMAL
                        }
                        onSetSessionStatus(targetStatus, sessionDate, sessionPeriodCount)
                        showLeaveConfirmDialog = false
                    }
                ) {
                    Text("确认记录")
                }
            },
            dismissButton = {
                TextButton(onClick = { showLeaveConfirmDialog = false }) {
                    Text("取消")
                }
            }
        )
    }

    // 4.7 入口一：点击蓝色未销假条弹出的销假列表弹窗
    if (showClearLeaveDialog) {
        AlertDialog(
            onDismissRequest = { showClearLeaveDialog = false },
            title = { Text("待销假记录") },
            text = {
                if (pendingRecords.isEmpty()) {
                    Text("当前没有待销假记录。")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        pendingRecords.forEach { record ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "第 ${record.weekNumber} 周（${record.periodCount}课时）",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = record.date,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Button(onClick = { onClearPendingLeave(record.id) }) {
                                    Text("销假")
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showClearLeaveDialog = false }) {
                    Text("关闭")
                }
            }
        )
    }
}

/**
 * 规范 4.5：圆角颜色条（橙=旷课，绿=普通请假/已销假，蓝=未销假，未占用只留边框不填充）
 */
@Composable
private fun AttendanceColorBar(
    summary: AttendanceSummary,
    onClickPendingClearArea: () -> Unit
) {
    val capacity = summary.retakeLimitPeriods.coerceAtLeast(1)
    val absent = summary.absentPeriods
    val cleared = summary.leaveNormalOrClearedPeriods
    val pending = summary.pendingClearPeriods
    val occupied = absent + cleared + pending
    val remaining = (capacity - occupied).coerceAtLeast(0)

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .height(28.dp)
                .clip(RoundedCornerShape(14.dp))
                .border(
                    width = 1.5.dp,
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
                    shape = RoundedCornerShape(14.dp)
                )
        ) {
            if (absent > 0) {
                Box(
                    modifier = Modifier
                        .weight(absent.toFloat())
                        .fillMaxHeight()
                        .background(COLOR_ABSENT),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = summary.absentCount.toString(),
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            if (cleared > 0) {
                Box(
                    modifier = Modifier
                        .weight(cleared.toFloat())
                        .fillMaxHeight()
                        .background(COLOR_LEAVE_CLEARED),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = summary.leaveNormalOrClearedCount.toString(),
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            if (pending > 0) {
                Box(
                    modifier = Modifier
                        .weight(pending.toFloat())
                        .fillMaxHeight()
                        .background(COLOR_PENDING_CLEAR)
                        .clickable { onClickPendingClearArea() },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = summary.pendingClearCount.toString(),
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            if (remaining > 0) {
                Box(
                    modifier = Modifier
                        .weight(remaining.toFloat())
                        .fillMaxHeight()
                )
            }
        }

        Text(
            text = "${summary.totalAbnormalPeriods}/${summary.retakeLimitPeriods}节",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = if (summary.totalAbnormalPeriods >= summary.retakeLimitPeriods && summary.retakeLimitPeriods > 0) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
        )
    }
}

@Composable
private fun InfoTagChip(label: String, color: Color) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = color.copy(alpha = 0.14f)
    ) {
        Text(
            text = label,
            color = color,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun DetailInfoRow(
    icon: ImageVector,
    title: String,
    primaryText: String,
    secondaryText: String? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = title,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(18.dp)
        )
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = primaryText,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
            if (!secondaryText.isNullOrBlank()) {
                Text(
                    text = secondaryText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun StatMiniItem(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(text = value, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = color)
    }
}

private fun rollCallLabel(code: String): String = when (code) {
    "QR_CODE" -> "二维码"
    "FACE_ID" -> "人脸识别"
    "MANUAL" -> "人工点名"
    else -> "未编辑"
}

private fun skipRiskDisplay(code: String): Pair<String, Color> = when (code) {
    "SAFE" -> "安全" to Color(0xFF10B981)
    "NORMAL" -> "一般" to Color(0xFFF59E0B)
    "DANGER" -> "危" to Color(0xFFF97316)
    "HIGH_DANGER" -> "高危" to Color(0xFFEF4444)
    else -> "未编辑" to Color(0xFF64748B)
}

private fun calculateSessionCounts(
    schedules: List<CourseScheduleEntity>,
    currentSemesterWeek: Int
): Triple<Int, Int, Int> {
    val cal = Calendar.getInstance()
    val todayDayOfWeek = when (cal.get(Calendar.DAY_OF_WEEK)) {
        Calendar.MONDAY -> 1
        Calendar.TUESDAY -> 2
        Calendar.WEDNESDAY -> 3
        Calendar.THURSDAY -> 4
        Calendar.FRIDAY -> 5
        Calendar.SATURDAY -> 6
        else -> 7
    }
    var total = 0
    var completed = 0
    schedules.forEach { slot ->
        parseWeeks(slot.weeksJson).forEach { week ->
            total++
            if (week < currentSemesterWeek || (week == currentSemesterWeek && slot.dayOfWeek <= todayDayOfWeek)) {
                completed++
            }
        }
    }
    return Triple(total, completed, (total - completed).coerceAtLeast(0))
}

private fun computeSessionDate(semesterStartDate: String, weekNumber: Int, dayOfWeek: Int): String {
    val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
    val cal = Calendar.getInstance()
    try {
        val parsed = sdf.parse(semesterStartDate)
        if (parsed != null) cal.time = parsed
    } catch (_: Exception) {
    }
    cal.firstDayOfWeek = Calendar.MONDAY
    cal.set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
    cal.add(Calendar.DAY_OF_YEAR, (weekNumber - 1) * 7 + (dayOfWeek - 1))
    return sdf.format(cal.time)
}
