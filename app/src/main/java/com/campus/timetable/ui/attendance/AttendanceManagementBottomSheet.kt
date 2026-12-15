package com.campus.timetable.ui.attendance

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.campus.timetable.data.local.dao.CourseWithSchedules
import com.campus.timetable.data.local.entity.AttendanceRecordEntity
import com.campus.timetable.domain.RetakeWarningCalculator

private val ATTENDANCE_STATUS_OPTIONS = listOf(
    RetakeWarningCalculator.STATUS_ABSENT to "旷课",
    RetakeWarningCalculator.STATUS_LEAVE_NORMAL to "请假",
    RetakeWarningCalculator.STATUS_LEAVE_PENDING_CLEAR to "待销假",
    RetakeWarningCalculator.STATUS_LEAVE_CLEARED to "已销假"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AttendanceManagementBottomSheet(
    courses: List<CourseWithSchedules>,
    attendanceRecords: List<AttendanceRecordEntity>,
    onDismiss: () -> Unit,
    onUpdateRecord: (AttendanceRecordEntity) -> Unit,
    onDeleteRecord: (Long) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val records = remember(attendanceRecords) {
        attendanceRecords.sortedWith(compareByDescending<AttendanceRecordEntity> { it.weekNumber }.thenByDescending { it.date })
    }
    var editingRecord by remember { mutableStateOf<AttendanceRecordEntity?>(null) }
    var deletingRecord by remember { mutableStateOf<AttendanceRecordEntity?>(null) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 680.dp)
                .padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("考勤记录", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(
                "所有异常记录集中显示在这里，可编辑记录或删除不需要的记录。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (records.isEmpty()) {
                Text(
                    "当前没有异常考勤记录。",
                    modifier = Modifier.padding(vertical = 28.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(records, key = { it.id }) { record ->
                        val course = courses.firstOrNull { it.course.id == record.courseId }
                        val schedule = course?.schedules?.firstOrNull { it.id == record.scheduleId }
                        val scheduleText = schedule?.let {
                            val day = listOf("", "一", "二", "三", "四", "五", "六", "日").getOrNull(it.dayOfWeek).orEmpty()
                            "周$day · 第${it.startPeriod}-${it.endPeriod}节"
                        }
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.22f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        course?.course?.name ?: "课程已不存在",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        "第${record.weekNumber}周 · ${record.date} · ${record.periodCount}课时",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    if (scheduleText != null) {
                                        Text(scheduleText, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Text(
                                        attendanceStatusLabel(record.status),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                TextButton(onClick = { editingRecord = record }) { Text("编辑") }
                                TextButton(onClick = { deletingRecord = record }) {
                                    Text("删除", color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    editingRecord?.let { record ->
        AttendanceRecordEditorDialog(
            record = record,
            onDismiss = { editingRecord = null },
            onSave = { updated ->
                onUpdateRecord(updated)
                editingRecord = null
            },
            onDelete = {
                editingRecord = null
                deletingRecord = record
            }
        )
    }

    deletingRecord?.let { record ->
        AlertDialog(
            onDismissRequest = { deletingRecord = null },
            title = { Text("删除考勤记录？") },
            text = { Text("将删除第${record.weekNumber}周的${attendanceStatusLabel(record.status)}记录。此操作无法直接撤销。") },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteRecord(record.id)
                    deletingRecord = null
                }) { Text("确认删除", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { deletingRecord = null }) { Text("取消") } }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun AttendanceRecordEditorDialog(
    record: AttendanceRecordEntity,
    onDismiss: () -> Unit,
    onSave: (AttendanceRecordEntity) -> Unit,
    onDelete: () -> Unit
) {
    var weekText by remember(record.id) { mutableStateOf(record.weekNumber.toString()) }
    var dateText by remember(record.id) { mutableStateOf(record.date) }
    var periodText by remember(record.id) { mutableStateOf(record.periodCount.toString()) }
    var status by remember(record.id) { mutableStateOf(record.status) }
    var errorText by remember(record.id) { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("编辑考勤记录") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 460.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = weekText,
                    onValueChange = { weekText = it.filter(Char::isDigit) },
                    label = { Text("周数") },
                    suffix = { Text("周") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true
                )
                OutlinedTextField(
                    value = dateText,
                    onValueChange = { dateText = it.take(10) },
                    label = { Text("日期") },
                    placeholder = { Text("YYYY-MM-DD") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = periodText,
                    onValueChange = { periodText = it.filter(Char::isDigit) },
                    label = { Text("课时") },
                    suffix = { Text("节") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true
                )
                Text("考勤状态", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    ATTENDANCE_STATUS_OPTIONS.forEach { (value, label) ->
                        FilterChip(selected = status == value, onClick = { status = value }, label = { Text(label) })
                    }
                }
                errorText?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val week = weekText.toIntOrNull()
                val periods = periodText.toIntOrNull()
                val dateParts = dateText.split('-')
                val month = dateParts.getOrNull(1)?.toIntOrNull()
                val day = dateParts.getOrNull(2)?.toIntOrNull()
                val dateValid = dateParts.size == 3 && dateParts[0].length == 4 &&
                    dateParts[0].toIntOrNull() != null && month != null && month in 1..12 && day != null && day in 1..31
                if (week == null || week < 1 || periods == null || periods < 1 || !dateValid) {
                    errorText = "请填写有效的周数、日期（YYYY-MM-DD）和课时。"
                } else {
                    onSave(record.copy(
                        weekNumber = week,
                        date = dateText,
                        periodCount = periods,
                        status = status,
                        updatedAt = System.currentTimeMillis()
                    ))
                }
            }) { Text("保存") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onDelete) { Text("删除记录", color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = onDismiss) { Text("取消") }
            }
        }
    )
}

private fun attendanceStatusLabel(status: String): String =
    ATTENDANCE_STATUS_OPTIONS.firstOrNull { it.first == status }?.second ?: "其他异常"
