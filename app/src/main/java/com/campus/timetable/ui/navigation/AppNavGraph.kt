package com.campus.timetable.ui.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.campus.timetable.data.local.dao.CourseWithSchedules
import com.campus.timetable.data.local.entity.CourseEntity
import com.campus.timetable.data.local.entity.TaskEntity
import com.campus.timetable.ui.attendance.CourseDetailBottomSheet
import com.campus.timetable.ui.course.CourseEditorScreen
import com.campus.timetable.ui.importer.EduImportScreen
import com.campus.timetable.ui.schedule.ScheduleScreen
import com.campus.timetable.ui.schedule.ScheduleViewModel
import com.campus.timetable.ui.settings.CourseManagementScreen
import com.campus.timetable.ui.settings.GlobalSettingsScreen
import com.campus.timetable.ui.settings.AppearanceDisplaySettingsScreen
import com.campus.timetable.ui.settings.AboutScreen
import com.campus.timetable.ui.settings.UpdateHistoryScreen
import com.campus.timetable.ui.settings.TimeSettingsScreen
import com.campus.timetable.ui.task.SortOrder
import com.campus.timetable.ui.task.TaskDetailBottomSheet
import com.campus.timetable.ui.task.TaskDisplayItem
import com.campus.timetable.ui.task.TaskEditorDialog
import com.campus.timetable.ui.task.TaskListMode
import com.campus.timetable.ui.task.TaskScreen
import com.campus.timetable.ui.task.TaskSortBy
import com.campus.timetable.ui.task.TaskViewModel
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.campus.timetable.data.local.LocalPrefsManager
import kotlinx.coroutines.delay

sealed class BottomNavItem(val route: String, val label: String, val icon: ImageVector) {
    data object Schedule : BottomNavItem("schedule", "课表", Icons.Default.CalendarMonth)
    data object Tasks : BottomNavItem("tasks", "任务", Icons.Default.TaskAlt)
}

private const val ROUTE_MAIN_TABS = "main_tabs"
private const val ROUTE_COURSE_ADD = "course_add"
private const val ROUTE_COURSE_EDIT = "course_edit/{courseId}"
private const val ROUTE_TIME_SETTINGS = "time_settings"
private const val ROUTE_COURSE_MANAGEMENT = "course_management"
private const val ROUTE_GLOBAL_SETTINGS = "global_settings"
private const val ROUTE_APPEARANCE_DISPLAY = "appearance_display"
private const val ROUTE_ABOUT = "about"
private const val ROUTE_UPDATE_HISTORY = "update_history"
private const val ROUTE_EDU_IMPORT = "edu_import"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainAppScaffold(
    scheduleViewModel: ScheduleViewModel,
    taskViewModel: TaskViewModel
) {
    val navController = rememberNavController()
    val navItems = listOf(BottomNavItem.Schedule, BottomNavItem.Tasks)

    var currentTabRoute by rememberSaveable { mutableStateOf(BottomNavItem.Schedule.route) }

    val scheduleUiState by scheduleViewModel.uiState.collectAsState()
    val existingCourseNames by scheduleViewModel.existingCourseNames.collectAsState()
    val allAttendanceRecords by scheduleViewModel.attendanceRecords.collectAsState()
    val operationHistory by scheduleViewModel.operationHistory.collectAsState()
    val latestBackup by scheduleViewModel.latestBackupSnapshot.collectAsState()
    val taskUiState by taskViewModel.uiState.collectAsState()
    val context = LocalContext.current
    val localPrefs = remember(context) { LocalPrefsManager(context) }
    @Suppress("DEPRECATION")
    val currentVersionName = remember(context) {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
            .getOrNull() ?: "1.1.8"
    }
    var showReleaseNotes by remember(currentVersionName) { mutableStateOf(false) }
    LaunchedEffect(currentVersionName) {
        if (localPrefs.shouldShowUpdateNotes(currentVersionName)) showReleaseNotes = true
    }
    val attendanceRule by localPrefs.attendanceRule.collectAsState()
    val courseLeaveOverrides by localPrefs.courseLeaveOverrides.collectAsState()
    val appearancePresets by localPrefs.appearancePresets.collectAsState()
    val timePresets by localPrefs.timePresets.collectAsState()

    val currentSemesterWeek = scheduleUiState.timetable?.currentWeek ?: 1
    val isViewingCurrentWeek = scheduleUiState.viewingWeek == currentSemesterWeek

    var selectedCoursePair by remember { mutableStateOf<Pair<Long, Long>?>(null) }
    var isCourseSheetEditorOpen by remember { mutableStateOf(false) }
    var coursePendingDelete by remember { mutableStateOf<CourseEntity?>(null) }

    var showScheduleMoreMenu by remember { mutableStateOf(false) }
    var showAddTaskTypeMenu by remember { mutableStateOf(false) }
    var showTaskMoreMenu by remember { mutableStateOf(false) }
    var taskEditorState by remember { mutableStateOf<Pair<Boolean, TaskEntity?>?>(null) }
    var selectedTaskId by remember { mutableStateOf<Long?>(null) }

    NavHost(
        navController = navController,
        startDestination = ROUTE_MAIN_TABS,
        enterTransition = {
            slideIntoContainer(
                towards = AnimatedContentTransitionScope.SlideDirection.Left,
                animationSpec = tween(150, easing = FastOutSlowInEasing)
            )
        },
        exitTransition = { fadeOut(animationSpec = tween(150), targetAlpha = 0.94f) },
        popEnterTransition = { fadeIn(animationSpec = tween(150), initialAlpha = 0.94f) },
        popExitTransition = {
            slideOutOfContainer(
                towards = AnimatedContentTransitionScope.SlideDirection.Right,
                animationSpec = tween(150, easing = FastOutSlowInEasing)
            )
        }
    ) {
        composable(ROUTE_MAIN_TABS) {
            Scaffold(
                topBar = {
                    if (currentTabRoute == BottomNavItem.Schedule.route) {
                        TopAppBar(
                            title = {
                                Column(
                                    modifier = Modifier.clickable(enabled = !isViewingCurrentWeek) {
                                        scheduleViewModel.jumpToCurrentWeek()
                                    }
                                ) {
                                    val weekAndTimeTextColor = if (scheduleUiState.settings.scheduleTextColorMode == "WHITE") Color.White else Color.Black
                                    Text(
                                        text = "第 ${scheduleUiState.viewingWeek} 周",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = weekAndTimeTextColor
                                    )
                                    Text(
                                        text = if (isViewingCurrentWeek) {
                                            scheduleUiState.timetable?.name ?: "默认课表"
                                        } else {
                                            "非本周 · 点击返回第 $currentSemesterWeek 周"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (isViewingCurrentWeek) {
                                            weekAndTimeTextColor.copy(alpha = 0.78f)
                                        } else {
                                            weekAndTimeTextColor
                                        }
                                    )
                                }
                            },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = scheduleUiState.settings.weekHeaderAlpha)
                            ),
                            actions = {
                                IconButton(onClick = { navController.navigate(ROUTE_COURSE_ADD) }) {
                                    Icon(Icons.Default.Add, contentDescription = "添加课程")
                                }
                                // 阶段八：教务系统导入入口
                                IconButton(onClick = { navController.navigate(ROUTE_EDU_IMPORT) }) {
                                    Icon(Icons.Default.Download, contentDescription = "教务系统导入")
                                }
                                Box {
                                    IconButton(onClick = { showScheduleMoreMenu = true }) {
                                        Icon(Icons.Default.MoreVert, contentDescription = "课表设置")
                                    }
                                    DropdownMenu(
                                        expanded = showScheduleMoreMenu,
                                        onDismissRequest = { showScheduleMoreMenu = false },
                                        shape = RoundedCornerShape(18.dp),
                                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = scheduleUiState.settings.popupMenuAlpha),
                                        tonalElevation = 0.dp,
                                        shadowElevation = 0.dp,
                                        border = null
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text("时间设置") },
                                            onClick = {
                                                showScheduleMoreMenu = false
                                                navController.navigate(ROUTE_TIME_SETTINGS)
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("课程管理") },
                                            onClick = {
                                                showScheduleMoreMenu = false
                                                navController.navigate(ROUTE_COURSE_MANAGEMENT)
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("全局设置") },
                                            onClick = {
                                                showScheduleMoreMenu = false
                                                navController.navigate(ROUTE_GLOBAL_SETTINGS)
                                            }
                                        )
                                    }
                                }
                            }
                        )
                    } else {
                        TopAppBar(
                            title = {
                                val currentSortLabel = when (taskUiState.listMode) {
                                    TaskListMode.ACTIVE -> "${taskUiState.activeSortBy.label} · ${taskUiState.activeSortOrder.label}"
                                    TaskListMode.COMPLETED -> "完成时间 · ${taskUiState.completedSortOrder.label}"
                                    TaskListMode.DELETED -> "删除时间 · ${taskUiState.deletedSortOrder.label}"
                                }
                                Column {
                                    Text(taskUiState.listMode.title, style = MaterialTheme.typography.titleLarge)
                                    Text(
                                        text = currentSortLabel,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            },
                            navigationIcon = {
                                if (taskUiState.listMode != TaskListMode.ACTIVE) {
                                    IconButton(onClick = { taskViewModel.setListMode(TaskListMode.ACTIVE) }) {
                                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回待办任务")
                                    }
                                }
                            },
                            actions = {
                                if (taskUiState.listMode == TaskListMode.ACTIVE) {
                                    Box {
                                        IconButton(onClick = { showAddTaskTypeMenu = true }) {
                                            Icon(Icons.Default.Add, contentDescription = "添加任务")
                                        }
                                        DropdownMenu(
                                            expanded = showAddTaskTypeMenu,
                                            onDismissRequest = { showAddTaskTypeMenu = false },
                                            shape = RoundedCornerShape(18.dp),
                                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = scheduleUiState.settings.popupMenuAlpha),
                                            tonalElevation = 0.dp,
                                            shadowElevation = 0.dp,
                                            border = null
                                        ) {
                                            DropdownMenuItem(
                                                text = { Text("自定义任务") },
                                                onClick = {
                                                    showAddTaskTypeMenu = false
                                                    taskEditorState = false to null
                                                }
                                            )
                                            DropdownMenuItem(
                                                text = { Text("课程任务") },
                                                onClick = {
                                                    showAddTaskTypeMenu = false
                                                    taskEditorState = true to null
                                                }
                                            )
                                        }
                                    }
                                }

                                Box {
                                    IconButton(onClick = { showTaskMoreMenu = true }) {
                                        Icon(Icons.Default.MoreVert, contentDescription = "更多选项")
                                    }
                                    DropdownMenu(
                                        expanded = showTaskMoreMenu,
                                        onDismissRequest = { showTaskMoreMenu = false },
                                        shape = RoundedCornerShape(18.dp),
                                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = scheduleUiState.settings.popupMenuAlpha),
                                        tonalElevation = 0.dp,
                                        shadowElevation = 0.dp,
                                        border = null
                                    ) {
                                        if (taskUiState.listMode == TaskListMode.ACTIVE) {
                                            DropdownMenuItem(
                                                text = { Text("按截止时间排序${if (taskUiState.activeSortBy == TaskSortBy.DEADLINE) " ✓" else ""}") },
                                                onClick = {
                                                    taskViewModel.setActiveSortBy(TaskSortBy.DEADLINE)
                                                    showTaskMoreMenu = false
                                                }
                                            )
                                            DropdownMenuItem(
                                                text = { Text("按添加时间排序${if (taskUiState.activeSortBy == TaskSortBy.CREATED_AT) " ✓" else ""}") },
                                                onClick = {
                                                    taskViewModel.setActiveSortBy(TaskSortBy.CREATED_AT)
                                                    showTaskMoreMenu = false
                                                }
                                            )
                                            HorizontalDivider()
                                        }

                                        val currentOrder = when (taskUiState.listMode) {
                                            TaskListMode.ACTIVE -> taskUiState.activeSortOrder
                                            TaskListMode.COMPLETED -> taskUiState.completedSortOrder
                                            TaskListMode.DELETED -> taskUiState.deletedSortOrder
                                        }
                                        DropdownMenuItem(
                                            text = { Text("正序排列${if (currentOrder == SortOrder.ASC) " ✓" else ""}") },
                                            onClick = {
                                                taskViewModel.setCurrentSortOrder(SortOrder.ASC)
                                                showTaskMoreMenu = false
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("倒序排列${if (currentOrder == SortOrder.DESC) " ✓" else ""}") },
                                            onClick = {
                                                taskViewModel.setCurrentSortOrder(SortOrder.DESC)
                                                showTaskMoreMenu = false
                                            }
                                        )
                                        HorizontalDivider()
                                        DropdownMenuItem(
                                            text = { Text("已完成任务") },
                                            onClick = {
                                                taskViewModel.setListMode(TaskListMode.COMPLETED)
                                                showTaskMoreMenu = false
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("已删除任务") },
                                            onClick = {
                                                taskViewModel.setListMode(TaskListMode.DELETED)
                                                showTaskMoreMenu = false
                                            }
                                        )
                                    }
                                }
                            }
                        )
                    }
                },
                bottomBar = {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = scheduleUiState.settings.bottomBarAlpha)) {
                        navItems.forEach { item ->
                            NavigationBarItem(
                                selected = currentTabRoute == item.route,
                                onClick = { currentTabRoute = item.route },
                                icon = { Icon(item.icon, contentDescription = item.label) },
                                label = { Text(item.label) }
                            )
                        }
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = innerPadding.calculateTopPadding())
                ) {
                    ScheduleScreen(
                        uiState = scheduleUiState,
                        attendanceRecords = allAttendanceRecords,
                        attendanceRule = attendanceRule,
                        courseLeaveOverrides = courseLeaveOverrides,
                        onWeekChanged = { scheduleViewModel.setViewingWeek(it) },
                        onJumpToCurrentWeek = { scheduleViewModel.jumpToCurrentWeek() },
                        onCourseClick = { card -> selectedCoursePair = card.course.id to card.schedule.id },
                        onTaskClick = { task -> selectedTaskId = task.id },
                        onInsertSampleCourses = { scheduleViewModel.insertSampleCourses() }
                    )

                    if (currentTabRoute == BottomNavItem.Tasks.route) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.background)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = {}
                                )
                        ) {
                            TaskScreen(
                                uiState = taskUiState,
                                settings = scheduleUiState.settings,
                                onTaskClick = { item -> selectedTaskId = item.task.id },
                                onCompleteTask = { taskViewModel.completeTask(it) },
                                onRestoreCompletedTask = { taskViewModel.restoreCompletedTask(it) },
                                onRestoreDeletedTask = { taskViewModel.restoreDeletedTask(it) },
                                onEditTask = { task -> taskEditorState = (task.courseId != null) to task },
                                onDeleteTask = { taskViewModel.softDeleteTask(it) }
                            )
                        }
                    }
                }
            }
        }

        composable(ROUTE_COURSE_ADD) {
            val timetable = scheduleUiState.timetable
            if (timetable != null) {
                CourseEditorScreen(
                    timetableId = timetable.id,
                    totalWeeks = timetable.totalWeeks,
                    periodsPerDay = timetable.periodsPerDay,
                    existingCourseNames = existingCourseNames,
                    initialData = null,
                    onBack = { navController.popBackStack() },
                    onSave = { course, schedules ->
                        scheduleViewModel.saveCourseWithSchedules(course, schedules) {
                            navController.popBackStack()
                        }
                    }
                )
            }
        }

        composable(
            route = ROUTE_COURSE_EDIT,
            arguments = listOf(navArgument("courseId") { type = NavType.LongType })
        ) { backStackEntry ->
            val courseId = backStackEntry.arguments?.getLong("courseId") ?: 0L
            val timetable = scheduleUiState.timetable
            var loadedData by remember(courseId) { mutableStateOf<CourseWithSchedules?>(null) }

            LaunchedEffect(courseId) {
                loadedData = scheduleViewModel.getCourseWithSchedulesById(courseId)
            }

            val courseAttendance = remember(allAttendanceRecords, courseId) {
                allAttendanceRecords.filter { it.courseId == courseId }
            }

            if (timetable != null && loadedData != null) {
                CourseEditorScreen(
                    timetableId = timetable.id,
                    totalWeeks = timetable.totalWeeks,
                    periodsPerDay = timetable.periodsPerDay,
                    existingCourseNames = existingCourseNames,
                    initialData = loadedData,
                    attendanceRecords = courseAttendance,
                    onClearPendingLeave = { recordId -> scheduleViewModel.clearPendingLeave(recordId) },
                    onBack = { navController.popBackStack() },
                    onSave = { course, schedules ->
                        scheduleViewModel.saveCourseWithSchedules(course, schedules) {
                            navController.popBackStack()
                        }
                    }
                )
            } else {
                Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background))
            }
        }

        composable(ROUTE_TIME_SETTINGS) {
            val currentTimetable = scheduleUiState.timetable
            if (currentTimetable != null) {
                TimeSettingsScreen(
                    timetable = currentTimetable,
                    timePresets = timePresets,
                    onSaveTimePreset = { presetName, snapshot ->
                        localPrefs.saveTimePreset(presetName, snapshot)
                    },
                    onDeleteTimePreset = { id -> localPrefs.deleteTimePreset(id) },
                    onBack = { navController.popBackStack() },
                    onSave = { updated ->
                        scheduleViewModel.updateTimetable(updated)
                        navController.popBackStack()
                    }
                )
            }
        }

        composable(ROUTE_COURSE_MANAGEMENT) {
            CourseManagementScreen(
                courses = scheduleUiState.coursesWithSchedules,
                onBack = { navController.popBackStack() },
                onAddCourse = { navController.navigate(ROUTE_COURSE_ADD) },
                onEditCourse = { courseId -> navController.navigate("course_edit/$courseId") },
                onDeleteCourse = { course -> scheduleViewModel.deleteCourse(course) },
                onClearAllCourses = { scheduleViewModel.clearAllCourses() },
                attendanceRecords = allAttendanceRecords,
                onUpdateAttendanceRecord = { record -> scheduleViewModel.updateAttendanceRecord(record) },
                onDeleteAttendanceRecord = { recordId -> scheduleViewModel.deleteAttendanceRecord(recordId) }
            )
        }

        composable(ROUTE_GLOBAL_SETTINGS) {
            GlobalSettingsScreen(
                settings = scheduleUiState.settings,
                courses = scheduleUiState.coursesWithSchedules.map { it.course },
                attendanceRule = attendanceRule,
                courseLeaveOverrides = courseLeaveOverrides,
                appearancePresets = appearancePresets,
                operationHistory = operationHistory,
                latestBackup = latestBackup,
                onBack = { navController.popBackStack() },
                onOpenDisplaySettings = { navController.navigate(ROUTE_APPEARANCE_DISPLAY) },
                onOpenAbout = { navController.navigate(ROUTE_ABOUT) },
                onUpdateSettings = { updated -> scheduleViewModel.updateSettings(updated) },
                onUpdateAttendanceRule = { rule -> localPrefs.updateAttendanceRule(rule) },
                onSetCourseLeaveOverride = { courseId, override ->
                    localPrefs.setCourseLeaveOverride(courseId, override)
                },
                onSaveAppearancePreset = { name, s -> localPrefs.saveAppearancePreset(name, s) },
                onDeleteAppearancePreset = { id -> localPrefs.deleteAppearancePreset(id) },
                onUndoLastOperation = { onResult -> scheduleViewModel.undoLastOperation(onResult) },
                onRestoreLatestBackup = { onResult -> scheduleViewModel.restoreLatestBackup(onResult) },
                onRequestExportJson = { onReady -> scheduleViewModel.exportFullDataAsJson(onReady) },
                onConfirmImportJson = { data, onResult -> scheduleViewModel.importValidatedBackup(data, onResult) }
            )
        }

        composable(ROUTE_APPEARANCE_DISPLAY) {
            AppearanceDisplaySettingsScreen(
                settings = scheduleUiState.settings,
                onBack = { navController.popBackStack() },
                onUpdateSettings = { scheduleViewModel.updateSettings(it) }
            )
        }

        composable(ROUTE_ABOUT) {
            AboutScreen(
                onBack = { navController.popBackStack() },
                onOpenUpdateHistory = { navController.navigate(ROUTE_UPDATE_HISTORY) }
            )
        }

        composable(ROUTE_UPDATE_HISTORY) {
            UpdateHistoryScreen(onBack = { navController.popBackStack() })
        }

        // 阶段八：教务系统导入路由
        composable(ROUTE_EDU_IMPORT) {
            EduImportScreen(
                currentTimetableName = scheduleUiState.timetable?.name ?: "默认课表",
                onBack = { navController.popBackStack() },
                onImportAsNewTimetable = { newName, drafts, onDone ->
                    scheduleViewModel.importEduCoursesAsNew(newName, drafts, onDone)
                },
                onImportOverwriteCurrent = { drafts, mergeAttendance, onDone ->
                    scheduleViewModel.importEduCoursesOverwriteCurrent(drafts, mergeAttendance, onDone)
                }
            )
        }
    }

    val pair = selectedCoursePair
    if (pair != null) {
        val (courseId, scheduleId) = pair
        val cws = scheduleUiState.coursesWithSchedules.find { it.course.id == courseId }
        val schedule = cws?.schedules?.find { it.id == scheduleId } ?: cws?.schedules?.firstOrNull()
        if (cws != null && schedule != null) {
            val courseAttendance = remember(allAttendanceRecords, courseId) {
                allAttendanceRecords.filter { it.courseId == courseId }
            }
            CourseDetailBottomSheet(
                courseWithSchedules = cws,
                selectedSchedule = schedule,
                viewingWeek = scheduleUiState.viewingWeek,
                currentSemesterWeek = currentSemesterWeek,
                semesterStartDate = scheduleUiState.timetable?.semesterStartDate ?: "",
                attendanceRecords = courseAttendance,
                onDismiss = { selectedCoursePair = null },
                onSetSessionStatus = { status, date, periodCount ->
                    scheduleViewModel.setSessionAttendanceStatus(
                        courseId, schedule.id, scheduleUiState.viewingWeek, date, periodCount, status
                    )
                },
                onClearPendingLeave = { recordId -> scheduleViewModel.clearPendingLeave(recordId) },
                onDeleteCourse = {
                    coursePendingDelete = cws.course
                    selectedCoursePair = null
                },
                onCopyCourse = {
                    scheduleViewModel.copyCourse(courseId)
                    selectedCoursePair = null
                },
                onEditCourse = {
                    isCourseSheetEditorOpen = true
                }
            )
        }
    }

    if (isCourseSheetEditorOpen) {
        val courseId = pair?.first
        val editorCourse = courseId?.let { id ->
            scheduleUiState.coursesWithSchedules.find { it.course.id == id }
        }
        val timetable = scheduleUiState.timetable
        if (editorCourse != null && timetable != null) {
            val editorAttendance = remember(allAttendanceRecords, courseId) {
                allAttendanceRecords.filter { it.courseId == courseId }
            }
            CourseSheetEditorOverlay(
                timetableId = timetable.id,
                totalWeeks = timetable.totalWeeks,
                periodsPerDay = timetable.periodsPerDay,
                existingCourseNames = existingCourseNames,
                initialData = editorCourse,
                attendanceRecords = editorAttendance,
                onClearPendingLeave = { recordId -> scheduleViewModel.clearPendingLeave(recordId) },
                onDismissed = { isCourseSheetEditorOpen = false },
                onSave = { course, schedules, onSaved ->
                    scheduleViewModel.saveCourseWithSchedules(course, schedules, onSaved)
                }
            )
        } else {
            LaunchedEffect(isCourseSheetEditorOpen, editorCourse, timetable) {
                if (editorCourse == null || timetable == null) isCourseSheetEditorOpen = false
            }
        }
    }

    val editorParams = taskEditorState
    if (editorParams != null) {
        val (isCourseTask, editingTask) = editorParams
        TaskEditorDialog(
            isCourseTask = isCourseTask,
            initialTask = editingTask,
            timetables = taskUiState.timetables,
            courses = taskUiState.courses,
            onDismiss = { taskEditorState = null },
            onSave = { task -> taskViewModel.saveTask(task) { taskEditorState = null } }
        )
    }

    val activeTaskId = selectedTaskId
    if (activeTaskId != null) {
        val foundItem = taskUiState.items.find { it.task.id == activeTaskId }
            ?: scheduleUiState.activeTasks.find { it.id == activeTaskId }?.let { rawTask ->
                val c = taskUiState.courses.find { it.id == rawTask.courseId }
                TaskDisplayItem(
                    task = rawTask,
                    courseName = c?.name,
                    courseColorHex = c?.colorHex,
                    timetableName = null,
                    isOverdue = !rawTask.isCompleted && !rawTask.isDeleted && rawTask.deadlineMillis < System.currentTimeMillis()
                )
            }
        if (foundItem != null) {
            TaskDetailBottomSheet(
                item = foundItem,
                onDismiss = { selectedTaskId = null },
                onComplete = { taskViewModel.completeTask(foundItem.task.id); selectedTaskId = null },
                onRestoreCompleted = { taskViewModel.restoreCompletedTask(foundItem.task.id); selectedTaskId = null },
                onRestoreDeleted = { taskViewModel.restoreDeletedTask(foundItem.task.id); selectedTaskId = null },
                onEdit = {
                    val t = foundItem.task
                    selectedTaskId = null
                    taskEditorState = (t.courseId != null) to t
                },
                onDelete = { taskViewModel.softDeleteTask(foundItem.task.id); selectedTaskId = null }
            )
        }
    }

    val deletingCourse = coursePendingDelete
    if (deletingCourse != null) {
        AlertDialog(
            onDismissRequest = { coursePendingDelete = null },
            title = { Text("确认删除课程？") },
            text = { Text("确定要删除「${deletingCourse.name}」及其所有上课时间段吗？关联的任务不会被删除，将继续保留在任务列表中。") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        scheduleViewModel.deleteCourse(deletingCourse)
                        coursePendingDelete = null
                    }
                ) { Text("确认删除") }
            },
            dismissButton = { TextButton(onClick = { coursePendingDelete = null }) { Text("取消") } }
        )
    }

    if (showReleaseNotes) {
        val dismissReleaseNotes = {
            localPrefs.markUpdateNotesShown(currentVersionName)
            showReleaseNotes = false
        }
        AlertDialog(
            onDismissRequest = dismissReleaseNotes,
            title = { Text("版本更新 · $currentVersionName") },
            text = {
                Column {
                    Text("外观更新", color = MaterialTheme.colorScheme.primary)
                    Text("• 周数和时间文字可切换黑色或白色。")
                    Text("• 课程编辑新增自定义色盘和区分度更高的预设色。")
                    Text("功能更新", color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp))
                    Text("• 关于页面新增历史更新内容。")
                    Text("上次更新 · 1.1.7", color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp))
                    Text("• 增加考勤记录管理、任务背景与卡片设置，并改善课表底部滚动空间。")
                }
            },
            confirmButton = {
                TextButton(onClick = dismissReleaseNotes) { Text("知道了") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CourseSheetEditorOverlay(
    timetableId: Long,
    totalWeeks: Int,
    periodsPerDay: Int,
    existingCourseNames: List<String>,
    initialData: CourseWithSchedules,
    attendanceRecords: List<com.campus.timetable.data.local.entity.AttendanceRecordEntity>,
    onClearPendingLeave: (Long) -> Unit,
    onDismissed: () -> Unit,
    onSave: (CourseEntity, List<com.campus.timetable.data.local.entity.CourseScheduleEntity>, () -> Unit) -> Unit
) {
    var visible by remember { mutableStateOf(false) }
    var enterStarted by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        visible = true
        enterStarted = true
    }
    LaunchedEffect(visible, enterStarted) {
        if (enterStarted && !visible) {
            delay(280)
            onDismissed()
        }
    }

    Dialog(
        onDismissRequest = { visible = false },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        AnimatedVisibility(
            visible = visible,
            enter = slideInVertically(
                initialOffsetY = { it },
                animationSpec = tween(260, easing = FastOutSlowInEasing)
            ) + fadeIn(animationSpec = tween(180)),
            exit = slideOutVertically(
                targetOffsetY = { it },
                animationSpec = tween(260, easing = FastOutSlowInEasing)
            ) + fadeOut(animationSpec = tween(180))
        ) {
            androidx.compose.foundation.layout.Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
            ) {
                CourseEditorScreen(
                    timetableId = timetableId,
                    totalWeeks = totalWeeks,
                    periodsPerDay = periodsPerDay,
                    existingCourseNames = existingCourseNames,
                    initialData = initialData,
                    attendanceRecords = attendanceRecords,
                    onClearPendingLeave = onClearPendingLeave,
                    onBack = { visible = false },
                    onSave = { course, schedules ->
                        onSave(course, schedules) { visible = false }
                    }
                )
            }
        }
    }
}
