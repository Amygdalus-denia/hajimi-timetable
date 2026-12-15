package com.campus.timetable.ui.schedule

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.campus.timetable.data.backup.FullBackupData
import com.campus.timetable.data.importer.ParsedCourseDraft
import com.campus.timetable.data.local.dao.CourseWithSchedules
import com.campus.timetable.data.local.entity.AppSettingsEntity
import com.campus.timetable.data.local.entity.AttendanceRecordEntity
import com.campus.timetable.data.local.entity.BackupSnapshotEntity
import com.campus.timetable.data.local.entity.CourseEntity
import com.campus.timetable.data.local.entity.CourseScheduleEntity
import com.campus.timetable.data.local.entity.OperationHistoryEntity
import com.campus.timetable.data.local.entity.TimetableEntity
import com.campus.timetable.data.repository.TimetableRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class ScheduleViewModel(
    private val repository: TimetableRepository
) : ViewModel() {

    private val _viewingWeek = MutableStateFlow(1)
    private var initializedWeek = false

    private val currentTimetableFlow = repository.observeCurrentTimetable()

    private val coursesFlow = currentTimetableFlow.flatMapLatest { timetable ->
        if (timetable == null) {
            flowOf(emptyList())
        } else {
            if (!initializedWeek) {
                initializedWeek = true
                _viewingWeek.value = timetable.currentWeek
            }
            repository.observeCoursesWithSchedules(timetable.id)
        }
    }

    val attendanceRecords: StateFlow<List<AttendanceRecordEntity>> =
        currentTimetableFlow.flatMapLatest { timetable ->
            if (timetable == null) flowOf(emptyList()) else repository.observeAttendanceByTimetable(timetable.id)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val existingCourseNames: StateFlow<List<String>> = currentTimetableFlow.flatMapLatest { timetable ->
        if (timetable == null) flowOf(emptyList()) else repository.observeExistingCourseNames(timetable.id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val operationHistory: StateFlow<List<OperationHistoryEntity>> =
        repository.observeOperationHistory().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val latestBackupSnapshot: StateFlow<BackupSnapshotEntity?> =
        repository.observeBackupSnapshot().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val uiState: StateFlow<ScheduleUiState> = combine(
        currentTimetableFlow,
        repository.observeSettings(),
        _viewingWeek,
        coursesFlow,
        repository.observeActiveTasks()
    ) { timetable, settings, viewingWeek, courses, activeTasks ->
        val resolvedSettings = settings ?: AppSettingsEntity()
        val periodsCount = timetable?.periodsPerDay ?: 12
        val filteredTasks = activeTasks.filter { it.timetableId == null || it.timetableId == timetable?.id }
        ScheduleUiState(
            timetable = timetable,
            settings = resolvedSettings,
            viewingWeek = viewingWeek.coerceIn(1, (timetable?.totalWeeks ?: 20).coerceAtLeast(1)),
            coursesWithSchedules = courses,
            activeTasks = filteredTasks,
            periodTimes = parsePeriodTimes(timetable?.periodTimesJson ?: "[]", periodsCount)
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ScheduleUiState())

    init {
        viewModelScope.launch { repository.ensureInitialized() }
    }

    fun setViewingWeek(week: Int) {
        val maxWeek = (uiState.value.timetable?.totalWeeks ?: 20).coerceAtLeast(1)
        _viewingWeek.value = week.coerceIn(1, maxWeek)
    }

    fun jumpToCurrentWeek() {
        _viewingWeek.value = uiState.value.timetable?.currentWeek ?: 1
    }

    fun insertSampleCourses() {
        val timetableId = uiState.value.timetable?.id ?: return
        viewModelScope.launch { repository.insertSampleCourses(timetableId) }
    }

    suspend fun getCourseWithSchedulesById(courseId: Long): CourseWithSchedules? =
        repository.getCourseWithSchedulesById(courseId)

    fun saveCourseWithSchedules(course: CourseEntity, schedules: List<CourseScheduleEntity>, onSaved: () -> Unit = {}) {
        viewModelScope.launch {
            repository.saveCourseWithSchedules(course, schedules)
            onSaved()
        }
    }

    fun copyCourse(courseId: Long, onCopied: () -> Unit = {}) {
        viewModelScope.launch {
            repository.copyCourse(courseId)
            onCopied()
        }
    }

    fun deleteCourse(course: CourseEntity, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            repository.deleteCourse(course)
            onDeleted()
        }
    }

    fun clearAllCourses(onCleared: () -> Unit = {}) {
        val timetableId = uiState.value.timetable?.id ?: return
        viewModelScope.launch {
            repository.clearAllCourses(timetableId)
            onCleared()
        }
    }

    fun updateTimetable(updated: TimetableEntity, onSaved: () -> Unit = {}) {
        viewModelScope.launch {
            repository.updateTimetable(updated)
            _viewingWeek.value = updated.currentWeek.coerceIn(1, updated.totalWeeks.coerceAtLeast(1))
            onSaved()
        }
    }

    fun updateSettings(updated: AppSettingsEntity) {
        viewModelScope.launch { repository.saveSettings(updated) }
    }

    fun setSessionAttendanceStatus(
        courseId: Long,
        scheduleId: Long,
        weekNumber: Int,
        date: String,
        periodCount: Int,
        status: String?
    ) {
        viewModelScope.launch {
            repository.setSessionAttendanceStatus(courseId, scheduleId, weekNumber, date, periodCount, status)
        }
    }

    fun clearPendingLeave(recordId: Long) {
        viewModelScope.launch { repository.clearPendingLeave(recordId) }
    }

    fun updateAttendanceRecord(record: AttendanceRecordEntity) {
        viewModelScope.launch { repository.updateAttendanceRecord(record) }
    }

    fun deleteAttendanceRecord(recordId: Long) {
        viewModelScope.launch { repository.deleteAttendanceRecord(recordId) }
    }

    fun undoLastOperation(onResult: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            repository.undoLastOperation().fold(
                onSuccess = { onResult(true, it) },
                onFailure = { onResult(false, it.message ?: "撤销失败") }
            )
        }
    }

    fun restoreLatestBackup(onResult: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            repository.restoreLatestBackup().fold(
                onSuccess = { onResult(true, it) },
                onFailure = { onResult(false, it.message ?: "恢复失败") }
            )
        }
    }

    fun exportFullDataAsJson(onReady: (String) -> Unit) {
        viewModelScope.launch { onReady(repository.exportFullDataAsJson()) }
    }

    fun importValidatedBackup(data: FullBackupData, onResult: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            repository.importValidatedBackup(data).fold(
                onSuccess = { onResult(true, "JSON 数据导入成功") },
                onFailure = { onResult(false, "导入失败（原数据未受影响）：${it.message}") }
            )
        }
    }

    // ==================== 阶段八：教务系统导入 ====================

    fun importEduCoursesAsNew(
        newName: String,
        drafts: List<ParsedCourseDraft>,
        onResult: (Boolean, String) -> Unit
    ) {
        viewModelScope.launch {
            repository.importParsedCoursesAsNewTimetable(newName, drafts).fold(
                onSuccess = {
                    _viewingWeek.value = 1
                    onResult(true, it)
                },
                onFailure = { onResult(false, "导入失败：${it.message}") }
            )
        }
    }

    fun importEduCoursesOverwriteCurrent(
        drafts: List<ParsedCourseDraft>,
        mergeAttendance: Boolean,
        onResult: (Boolean, String) -> Unit
    ) {
        val timetableId = uiState.value.timetable?.id ?: return
        viewModelScope.launch {
            repository.importParsedCoursesOverwriteCurrent(timetableId, drafts, mergeAttendance).fold(
                onSuccess = { onResult(true, it) },
                onFailure = { onResult(false, "覆盖导入失败：${it.message}") }
            )
        }
    }
}

class ScheduleViewModelFactory(
    private val repository: TimetableRepository
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(ScheduleViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return ScheduleViewModel(repository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
