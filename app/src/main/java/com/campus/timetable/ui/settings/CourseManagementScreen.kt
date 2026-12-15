package com.campus.timetable.ui.settings

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.campus.timetable.data.local.dao.CourseWithSchedules
import com.campus.timetable.data.local.entity.AttendanceRecordEntity
import com.campus.timetable.data.local.entity.CourseEntity
import com.campus.timetable.ui.attendance.AttendanceManagementBottomSheet
import com.campus.timetable.ui.schedule.parseColorSafe

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun CourseManagementScreen(
    courses: List<CourseWithSchedules>,
    onBack: () -> Unit,
    onAddCourse: () -> Unit,
    onEditCourse: (Long) -> Unit,
    onDeleteCourse: (CourseEntity) -> Unit,
    onClearAllCourses: () -> Unit,
    attendanceRecords: List<AttendanceRecordEntity> = emptyList(),
    onUpdateAttendanceRecord: (AttendanceRecordEntity) -> Unit = {},
    onDeleteAttendanceRecord: (Long) -> Unit = {}
) {
    var pendingDeleteCourse by remember { mutableStateOf<CourseEntity?>(null) }
    var showClearAllDialog by remember { mutableStateOf(false) }
    var showAttendanceManager by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("课程管理 (${courses.size})") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    TextButton(onClick = { showAttendanceManager = true }) {
                        Text("考勤记录${if (attendanceRecords.isNotEmpty()) " · ${attendanceRecords.size}" else ""}")
                    }
                    IconButton(onClick = onAddCourse) {
                        Icon(Icons.Default.Add, contentDescription = "添加课程")
                    }
                    if (courses.isNotEmpty()) {
                        IconButton(onClick = { showClearAllDialog = true }) {
                            Icon(
                                Icons.Default.DeleteSweep,
                                contentDescription = "清空课程",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        if (courses.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "当前课表暂无课程，点击右上角 + 添加课程",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                Text(
                    text = "提示：点击卡片可编辑课程，长按卡片可删除课程",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )

                // 规范 10.2：双列网格布局
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(items = courses, key = { it.course.id }) { item ->
                        val cardBg = parseColorSafe(item.course.colorHex, Color(0xFF3B82F6)).copy(alpha = 0.88f)
                        val displayLocation = item.schedules.firstOrNull { it.location.isNotBlank() }?.location
                            ?: item.course.defaultLocation
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(144.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(cardBg)
                                .combinedClickable(
                                    onClick = { onEditCourse(item.course.id) },
                                    onLongClick = { pendingDeleteCourse = item.course }
                                )
                                .padding(12.dp)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = item.course.name,
                                    color = Color.White,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = item.course.defaultTeacher.ifBlank { "未填教师" },
                                        color = Color.White.copy(alpha = 0.9f),
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = displayLocation.ifBlank { "未填地点" },
                                        color = Color.White.copy(alpha = 0.92f),
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "共 ${item.schedules.size} 个时间段",
                                        color = Color.White.copy(alpha = 0.85f),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val deleting = pendingDeleteCourse
    if (deleting != null) {
        AlertDialog(
            onDismissRequest = { pendingDeleteCourse = null },
            title = { Text("确认删除课程？") },
            text = { Text("确定要删除「${deleting.name}」吗？关联的任务将继续保留在任务列表中。") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        onDeleteCourse(deleting)
                        pendingDeleteCourse = null
                    }
                ) { Text("删除") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteCourse = null }) { Text("取消") }
            }
        )
    }

    if (showClearAllDialog) {
        AlertDialog(
            onDismissRequest = { showClearAllDialog = false },
            title = { Text("确认清空所有课程？") },
            text = { Text("此操作将清空当前课表中的全部 ${courses.size} 门课程及其考勤记录，关联任务将继续保留。") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        onClearAllCourses()
                        showClearAllDialog = false
                    }
                ) { Text("确认清空") }
            },
            dismissButton = {
                TextButton(onClick = { showClearAllDialog = false }) { Text("取消") }
            }
        )
    }

    if (showAttendanceManager) {
        AttendanceManagementBottomSheet(
            courses = courses,
            attendanceRecords = attendanceRecords,
            onDismiss = { showAttendanceManager = false },
            onUpdateRecord = onUpdateAttendanceRecord,
            onDeleteRecord = onDeleteAttendanceRecord
        )
    }
}
