package com.campus.timetable.data.repository

import com.campus.timetable.data.backup.DataBackupSerializer
import com.campus.timetable.data.backup.FullBackupData
import com.campus.timetable.data.backup.JsonValidationResult
import com.campus.timetable.data.importer.ParsedCourseDraft
import com.campus.timetable.data.local.dao.CourseWithSchedules
import com.campus.timetable.data.local.dao.TimetableDao
import com.campus.timetable.data.local.entity.AppSettingsEntity
import com.campus.timetable.data.local.entity.AttendanceRecordEntity
import com.campus.timetable.data.local.entity.BackupSnapshotEntity
import com.campus.timetable.data.local.entity.CourseEntity
import com.campus.timetable.data.local.entity.CourseScheduleEntity
import com.campus.timetable.data.local.entity.OperationHistoryEntity
import com.campus.timetable.data.local.entity.TaskEntity
import com.campus.timetable.data.local.entity.TimetableEntity
import com.campus.timetable.domain.RetakeWarningCalculator
import kotlinx.coroutines.flow.Flow
import java.util.Calendar
import java.util.Locale

class TimetableRepository(private val timetableDao: TimetableDao) {

    fun observeCurrentTimetable(): Flow<TimetableEntity?> = timetableDao.observeCurrentTimetable()
    fun observeAllTimetables(): Flow<List<TimetableEntity>> = timetableDao.observeAllTimetables()
    fun observeSettings(): Flow<AppSettingsEntity?> = timetableDao.observeSettings()
    fun observeCoursesWithSchedules(timetableId: Long): Flow<List<CourseWithSchedules>> =
        timetableDao.observeCoursesWithSchedules(timetableId)
    fun observeAllCourses(): Flow<List<CourseEntity>> = timetableDao.observeAllCourses()
    fun observeExistingCourseNames(timetableId: Long): Flow<List<String>> =
        timetableDao.observeExistingCourseNames(timetableId)
    fun observeAttendanceByTimetable(timetableId: Long): Flow<List<AttendanceRecordEntity>> =
        timetableDao.observeAttendanceByTimetable(timetableId)
    fun observeAllTasks(): Flow<List<TaskEntity>> = timetableDao.observeAllTasks()
    fun observeActiveTasks(): Flow<List<TaskEntity>> = timetableDao.observeActiveTasks()
    fun observeOperationHistory(): Flow<List<OperationHistoryEntity>> = timetableDao.observeOperationHistory()
    fun observeBackupSnapshot(): Flow<BackupSnapshotEntity?> = timetableDao.observeBackupSnapshot()

    suspend fun getCourseWithSchedulesById(courseId: Long): CourseWithSchedules? =
        timetableDao.getCourseWithSchedulesById(courseId)

    suspend fun ensureInitialized() {
        timetableDao.insertDefaultSettings(AppSettingsEntity())
        if (timetableDao.getTimetableCount() == 0) {
            val firstDayOfSemester = String.format(Locale.US, "%04d-08-31", Calendar.getInstance().get(Calendar.YEAR))
            timetableDao.insertTimetable(
                TimetableEntity(
                    name = "默认课表",
                    semesterStartDate = firstDayOfSemester,
                    currentWeek = 1,
                    totalWeeks = 20,
                    periodsPerDay = 12,
                    isCurrent = true
                )
            )
        }
    }

    private suspend fun captureCurrentSnapshotJson(prettyPrint: Boolean = false): String {
        val data = FullBackupData(
            timetables = timetableDao.getAllTimetablesOnce(),
            courses = timetableDao.getAllCoursesOnce(),
            schedules = timetableDao.getAllSchedulesOnce(),
            attendanceRecords = timetableDao.getAllAttendanceOnce(),
            tasks = timetableDao.getAllTasksOnce()
        )
        return DataBackupSerializer.serialize(data, prettyPrint = prettyPrint)
    }

    private suspend fun recordPreMutationSnapshot(actionType: String, description: String) {
        val snapshotJson = captureCurrentSnapshotJson(prettyPrint = false)
        val now = System.currentTimeMillis()
        timetableDao.insertOperationHistory(
            OperationHistoryEntity(
                actionType = actionType,
                description = description,
                snapshotJson = snapshotJson,
                createdAt = now
            )
        )
        timetableDao.trimOperationHistory(limit = 20)
        timetableDao.saveBackupSnapshot(
            BackupSnapshotEntity(id = 1, reason = description, fullDataJson = snapshotJson, createdAt = now)
        )
    }

    suspend fun undoLastOperation(): Result<String> {
        val latest = timetableDao.getLatestOperationHistory()
            ?: return Result.failure(IllegalStateException("当前没有可撤销的操作"))
        return when (val parsed = DataBackupSerializer.parseAndValidate(latest.snapshotJson)) {
            is JsonValidationResult.Invalid -> Result.failure(IllegalStateException(parsed.reason))
            is JsonValidationResult.Valid -> {
                val d = parsed.preview.data
                timetableDao.replaceAllCoreData(d.timetables, d.courses, d.schedules, d.attendanceRecords, d.tasks)
                timetableDao.deleteOperationHistoryById(latest.id)
                Result.success("已撤销：${latest.description}")
            }
        }
    }

    suspend fun restoreLatestBackup(): Result<String> {
        val snapshot = timetableDao.getBackupSnapshotOnce()
            ?: return Result.failure(IllegalStateException("暂无可恢复的版本备份"))
        return when (val parsed = DataBackupSerializer.parseAndValidate(snapshot.fullDataJson)) {
            is JsonValidationResult.Invalid -> Result.failure(IllegalStateException(parsed.reason))
            is JsonValidationResult.Valid -> {
                val d = parsed.preview.data
                timetableDao.replaceAllCoreData(d.timetables, d.courses, d.schedules, d.attendanceRecords, d.tasks)
                Result.success("已恢复至备份版本（${snapshot.reason}前）")
            }
        }
    }

    suspend fun exportFullDataAsJson(): String = captureCurrentSnapshotJson(prettyPrint = true)

    suspend fun importValidatedBackup(data: FullBackupData): Result<Unit> {
        return try {
            recordPreMutationSnapshot("IMPORT_JSON", "JSON 导入数据")
            timetableDao.replaceAllCoreData(
                data.timetables, data.courses, data.schedules, data.attendanceRecords, data.tasks
            )
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // ==================== 教务系统导入（含覆盖时智能合并考勤与请假数据） ====================

    private data class InsertedScheduleRef(
        val courseId: Long,
        val scheduleId: Long,
        val courseName: String,
        val dayOfWeek: Int,
        val startPeriod: Int,
        val endPeriod: Int,
        val location: String
    )

    suspend fun importParsedCoursesAsNewTimetable(
        newName: String,
        drafts: List<ParsedCourseDraft>
    ): Result<String> {
        return try {
            recordPreMutationSnapshot("EDU_IMPORT_NEW", "教务导入新建课表「$newName」")
            val current = timetableDao.getAllTimetablesOnce().firstOrNull { it.isCurrent }
            val firstDayOfSemester = String.format(Locale.US, "%04d-08-31", Calendar.getInstance().get(Calendar.YEAR))
            timetableDao.clearCurrentTimetableFlag()
            val newTimetableId = timetableDao.insertTimetable(
                TimetableEntity(
                    name = newName,
                    semesterStartDate = current?.semesterStartDate ?: firstDayOfSemester,
                    currentWeek = current?.currentWeek ?: 1,
                    totalWeeks = current?.totalWeeks ?: 20,
                    periodsPerDay = current?.periodsPerDay ?: 12,
                    periodTimesJson = current?.periodTimesJson ?: TimetableEntity(name = "", semesterStartDate = firstDayOfSemester).periodTimesJson,
                    isCurrent = true
                )
            )
            val (courseCount, _) = insertDraftsIntoTimetable(newTimetableId, drafts)
            Result.success("已创建新课表「$newName」，共导入 $courseCount 门课程（已继承当前作息与学期设置）")
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun importParsedCoursesOverwriteCurrent(
        timetableId: Long,
        drafts: List<ParsedCourseDraft>,
        mergeAttendance: Boolean = true
    ): Result<String> {
        return try {
            recordPreMutationSnapshot("EDU_IMPORT_OVERWRITE", "教务导入覆盖当前课表")

            // 1. 若勾选合并考勤数据，覆盖前先提取旧课程、旧时间段和旧考勤记录
            val oldCoursesById = timetableDao.getAllCoursesOnce()
                .filter { it.timetableId == timetableId }
                .associateBy { it.id }
            val oldCourseIds = oldCoursesById.keys
            val oldSchedulesById = timetableDao.getAllSchedulesOnce()
                .filter { it.courseId in oldCourseIds }
                .associateBy { it.id }
            val oldAttendanceRecords = if (mergeAttendance) {
                timetableDao.getAllAttendanceOnce().filter { it.courseId in oldCourseIds }
            } else {
                emptyList()
            }

            // 2. 清空旧课程并写入新解析课程
            timetableDao.deleteAllCoursesByTimetable(timetableId)
            val (courseCount, insertedRefs) = insertDraftsIntoTimetable(timetableId, drafts)

            // 3. 按“相同时间 + 相同位置”（兜底：相同时间 + 同名课程）迁移历史考勤/请假记录
            var mergedCount = 0
            if (mergeAttendance && oldAttendanceRecords.isNotEmpty() && insertedRefs.isNotEmpty()) {
                val migratedRecords = mutableListOf<AttendanceRecordEntity>()
                oldAttendanceRecords.forEach { oldRec ->
                    val oldCourse = oldCoursesById[oldRec.courseId] ?: return@forEach
                    val oldSlot = oldSchedulesById[oldRec.scheduleId] ?: return@forEach
                    val oldLoc = normalizeLocationKey(oldSlot.location.ifBlank { oldCourse.defaultLocation })

                    val matchedNew = insertedRefs.firstOrNull { ref ->
                        ref.dayOfWeek == oldSlot.dayOfWeek &&
                                ref.startPeriod == oldSlot.startPeriod &&
                                ref.endPeriod == oldSlot.endPeriod &&
                                isSameLocation(oldLoc, normalizeLocationKey(ref.location))
                    } ?: insertedRefs.firstOrNull { ref ->
                        // 兜底：若导入数据未识别到教室，则按相同上课时间 + 相同课程名匹配
                        ref.dayOfWeek == oldSlot.dayOfWeek &&
                                ref.startPeriod == oldSlot.startPeriod &&
                                ref.endPeriod == oldSlot.endPeriod &&
                                ref.courseName.equals(oldCourse.name, ignoreCase = true)
                    }

                    if (matchedNew != null) {
                        migratedRecords.add(
                            oldRec.copy(
                                id = 0L,
                                courseId = matchedNew.courseId,
                                scheduleId = matchedNew.scheduleId
                            )
                        )
                    }
                }
                if (migratedRecords.isNotEmpty()) {
                    timetableDao.insertAttendanceList(migratedRecords)
                    mergedCount = migratedRecords.size
                }
            }

            val suffix = if (mergeAttendance && mergedCount > 0) "，已合并 $mergedCount 条考勤/请假记录" else ""
            Result.success("已覆盖当前课表，共导入 $courseCount 门课程$suffix")
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun normalizeLocationKey(raw: String): String {
        return raw.lowercase(Locale.getDefault())
            .replace(Regex("""[\s\-_@#()（）\[\]【】]"""), "")
    }

    private fun isSameLocation(a: String, b: String): Boolean {
        if (a.isBlank() || b.isBlank()) return false
        return a == b || a.contains(b) || b.contains(a)
    }

    private suspend fun insertDraftsIntoTimetable(
        timetableId: Long,
        drafts: List<ParsedCourseDraft>
    ): Pair<Int, List<InsertedScheduleRef>> {
        val grouped = drafts.groupBy { it.name.trim() }
        val refs = mutableListOf<InsertedScheduleRef>()
        grouped.forEach { (courseName, items) ->
            val first = items.first()
            val courseId = timetableDao.insertCourse(
                CourseEntity(
                    timetableId = timetableId,
                    name = courseName,
                    colorHex = first.colorHex,
                    defaultTeacher = first.teacher,
                    defaultLocation = first.location
                )
            )
            items.forEach { d ->
                val newScheduleId = timetableDao.insertSchedule(
                    CourseScheduleEntity(
                        courseId = courseId,
                        dayOfWeek = d.dayOfWeek,
                        startPeriod = d.startPeriod,
                        endPeriod = d.endPeriod,
                        weeksJson = d.weeks.toString(),
                        weekType = d.weekType,
                        location = d.location,
                        teacher = d.teacher
                    )
                )
                refs.add(
                    InsertedScheduleRef(
                        courseId = courseId,
                        scheduleId = newScheduleId,
                        courseName = courseName,
                        dayOfWeek = d.dayOfWeek,
                        startPeriod = d.startPeriod,
                        endPeriod = d.endPeriod,
                        location = d.location.ifBlank { first.location }
                    )
                )
            }
        }
        return grouped.size to refs
    }

    // ==================== 业务写入操作 ====================

    suspend fun updateTimetable(timetable: TimetableEntity) {
        recordPreMutationSnapshot("UPDATE_TIMETABLE", "修改课表时间设置")
        timetableDao.updateTimetable(timetable)
    }

    suspend fun saveSettings(settings: AppSettingsEntity) {
        timetableDao.saveSettings(settings.copy(id = 1))
    }

    suspend fun clearAllCourses(timetableId: Long) {
        recordPreMutationSnapshot("CLEAR_COURSES", "清空当前课表所有课程")
        timetableDao.deleteAllCoursesByTimetable(timetableId)
    }

    suspend fun saveCourseWithSchedules(course: CourseEntity, schedules: List<CourseScheduleEntity>): Long {
        val desc = if (course.id == 0L) "添加课程「${course.name}」" else "编辑课程「${course.name}」"
        recordPreMutationSnapshot(if (course.id == 0L) "ADD_COURSE" else "EDIT_COURSE", desc)
        return timetableDao.saveCourseWithSchedules(course, schedules)
    }

    suspend fun copyCourse(courseId: Long): Long? {
        val origin = timetableDao.getCourseWithSchedulesById(courseId) ?: return null
        recordPreMutationSnapshot("COPY_COURSE", "复制课程「${origin.course.name}」")
        val copiedCourse = origin.course.copy(
            id = 0L,
            name = "${origin.course.name} (副本)",
            createdAt = System.currentTimeMillis()
        )
        val copiedSchedules = origin.schedules.map { it.copy(id = 0L, courseId = 0L) }
        return timetableDao.saveCourseWithSchedules(copiedCourse, copiedSchedules)
    }

    suspend fun deleteCourse(course: CourseEntity) {
        recordPreMutationSnapshot("DELETE_COURSE", "删除课程「${course.name}」")
        timetableDao.deleteCourse(course)
    }

    suspend fun setSessionAttendanceStatus(
        courseId: Long,
        scheduleId: Long,
        weekNumber: Int,
        date: String,
        periodCount: Int,
        status: String?
    ) {
        recordPreMutationSnapshot("UPDATE_ATTENDANCE", "修改第${weekNumber}周考勤状态")
        if (status == null) {
            timetableDao.deleteSessionAttendance(courseId, scheduleId, weekNumber)
            return
        }
        val existing = timetableDao.getSessionAttendance(courseId, scheduleId, weekNumber)
        val now = System.currentTimeMillis()
        if (existing != null) {
            timetableDao.updateAttendance(
                existing.copy(status = status, periodCount = periodCount, date = date, updatedAt = now)
            )
        } else {
            timetableDao.insertAttendance(
                AttendanceRecordEntity(
                    courseId = courseId,
                    scheduleId = scheduleId,
                    weekNumber = weekNumber,
                    date = date,
                    periodCount = periodCount,
                    status = status,
                    updatedAt = now
                )
            )
        }
    }

    suspend fun clearPendingLeave(recordId: Long) {
        recordPreMutationSnapshot("CLEAR_LEAVE", "销假处理")
        timetableDao.updateAttendanceStatusById(
            recordId, RetakeWarningCalculator.STATUS_LEAVE_CLEARED, System.currentTimeMillis()
        )
    }

    suspend fun updateAttendanceRecord(record: AttendanceRecordEntity) {
        recordPreMutationSnapshot("EDIT_ATTENDANCE", "编辑第${record.weekNumber}周考勤记录")
        timetableDao.updateAttendance(record.copy(updatedAt = System.currentTimeMillis()))
    }

    suspend fun deleteAttendanceRecord(recordId: Long) {
        recordPreMutationSnapshot("DELETE_ATTENDANCE", "删除考勤记录")
        timetableDao.deleteAttendanceRecordById(recordId)
    }

    suspend fun saveTask(task: TaskEntity): Long {
        val isNew = task.id == 0L
        recordPreMutationSnapshot(
            if (isNew) "ADD_TASK" else "EDIT_TASK",
            if (isNew) "添加任务「${task.title}」" else "编辑任务「${task.title}」"
        )
        return if (isNew) timetableDao.insertTask(task) else {
            timetableDao.updateTask(task)
            task.id
        }
    }

    suspend fun completeTask(taskId: Long) {
        recordPreMutationSnapshot("COMPLETE_TASK", "标记任务已完成")
        timetableDao.setTaskCompleted(taskId, true, System.currentTimeMillis())
    }

    suspend fun restoreCompletedTask(taskId: Long) {
        recordPreMutationSnapshot("RESTORE_COMPLETED_TASK", "恢复已完成任务")
        timetableDao.setTaskCompleted(taskId, false, null)
    }

    suspend fun softDeleteTask(taskId: Long) {
        recordPreMutationSnapshot("DELETE_TASK", "删除任务至回收站")
        timetableDao.setTaskDeleted(taskId, true, System.currentTimeMillis())
    }

    suspend fun restoreDeletedTask(taskId: Long) {
        recordPreMutationSnapshot("RESTORE_DELETED_TASK", "从回收站恢复任务")
        timetableDao.setTaskDeleted(taskId, false, null)
    }

    suspend fun insertSampleCourses(timetableId: Long) {
        recordPreMutationSnapshot("INSERT_SAMPLES", "填充示例课程")
        val mathId = timetableDao.insertCourse(
            CourseEntity(timetableId = timetableId, name = "高等数学", colorHex = "#3B82F6", defaultTeacher = "张教授", defaultLocation = "教一-201")
        )
        timetableDao.insertSchedules(
            listOf(
                CourseScheduleEntity(courseId = mathId, dayOfWeek = 1, startPeriod = 1, endPeriod = 2, weeksJson = (1..16).toList().toString(), weekType = "ALL", location = "教一-201", teacher = "张教授"),
                CourseScheduleEntity(courseId = mathId, dayOfWeek = 3, startPeriod = 3, endPeriod = 4, weeksJson = (1..16).toList().toString(), weekType = "ALL", location = "教一-201", teacher = "张教授")
            )
        )
        val csId = timetableDao.insertCourse(
            CourseEntity(timetableId = timetableId, name = "数据结构与算法", colorHex = "#10B981", defaultTeacher = "李老师", defaultLocation = "实验楼B-305")
        )
        timetableDao.insertSchedules(
            listOf(CourseScheduleEntity(courseId = csId, dayOfWeek = 2, startPeriod = 5, endPeriod = 7, weeksJson = (1..15 step 2).toList().toString(), weekType = "ODD", location = "实验楼B-305", teacher = "李老师"))
        )
        val englishId = timetableDao.insertCourse(
            CourseEntity(timetableId = timetableId, name = "大学英语", colorHex = "#F59E0B", defaultTeacher = "王老师", defaultLocation = "外语楼-402")
        )
        timetableDao.insertSchedules(
            listOf(CourseScheduleEntity(courseId = englishId, dayOfWeek = 4, startPeriod = 1, endPeriod = 2, weeksJson = (2..16 step 2).toList().toString(), weekType = "EVEN", location = "外语楼-402", teacher = "王老师"))
        )
    }
}
