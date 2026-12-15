package com.campus.timetable.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import androidx.room.Update
import com.campus.timetable.data.local.entity.AppSettingsEntity
import com.campus.timetable.data.local.entity.AttendanceRecordEntity
import com.campus.timetable.data.local.entity.BackupSnapshotEntity
import com.campus.timetable.data.local.entity.CourseEntity
import com.campus.timetable.data.local.entity.CourseScheduleEntity
import com.campus.timetable.data.local.entity.OperationHistoryEntity
import com.campus.timetable.data.local.entity.TaskEntity
import com.campus.timetable.data.local.entity.TimetableEntity
import kotlinx.coroutines.flow.Flow

data class CourseWithSchedules(
    @Embedded val course: CourseEntity,
    @Relation(parentColumn = "id", entityColumn = "courseId")
    val schedules: List<CourseScheduleEntity>
)

@Dao
interface TimetableDao {
    @Query("SELECT * FROM timetables WHERE isCurrent = 1 LIMIT 1")
    fun observeCurrentTimetable(): Flow<TimetableEntity?>

    @Query("SELECT * FROM timetables ORDER BY createdAt ASC")
    fun observeAllTimetables(): Flow<List<TimetableEntity>>

    @Query("SELECT COUNT(*) FROM timetables")
    suspend fun getTimetableCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTimetable(timetable: TimetableEntity): Long

    @Update
    suspend fun updateTimetable(timetable: TimetableEntity)

    @Query("UPDATE timetables SET isCurrent = 0")
    suspend fun clearCurrentTimetableFlag()

    @Query("SELECT * FROM app_settings WHERE id = 1")
    fun observeSettings(): Flow<AppSettingsEntity?>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertDefaultSettings(settings: AppSettingsEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveSettings(settings: AppSettingsEntity)

    @Transaction
    @Query("SELECT * FROM courses WHERE timetableId = :timetableId ORDER BY createdAt ASC")
    fun observeCoursesWithSchedules(timetableId: Long): Flow<List<CourseWithSchedules>>

    @Query("SELECT * FROM courses ORDER BY createdAt ASC")
    fun observeAllCourses(): Flow<List<CourseEntity>>

    @Transaction
    @Query("SELECT * FROM courses WHERE id = :courseId LIMIT 1")
    suspend fun getCourseWithSchedulesById(courseId: Long): CourseWithSchedules?

    @Query("SELECT DISTINCT name FROM courses WHERE timetableId = :timetableId ORDER BY name ASC")
    fun observeExistingCourseNames(timetableId: Long): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertCourse(course: CourseEntity): Long

    @Update
    suspend fun updateCourse(course: CourseEntity)

    @Delete
    suspend fun deleteCourse(course: CourseEntity)

    @Query("DELETE FROM courses WHERE timetableId = :timetableId")
    suspend fun deleteAllCoursesByTimetable(timetableId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSchedules(schedules: List<CourseScheduleEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSchedule(schedule: CourseScheduleEntity): Long

    @Update
    suspend fun updateSchedule(schedule: CourseScheduleEntity)

    @Query("SELECT id FROM course_schedules WHERE courseId = :courseId")
    suspend fun getScheduleIdsByCourseId(courseId: Long): List<Long>

    @Query("DELETE FROM course_schedules WHERE id IN (:scheduleIds)")
    suspend fun deleteSchedulesByIds(scheduleIds: List<Long>)

    @Transaction
    suspend fun saveCourseWithSchedules(
        course: CourseEntity,
        schedules: List<CourseScheduleEntity>
    ): Long {
        val courseId = if (course.id == 0L) {
            insertCourse(course)
        } else {
            updateCourse(course)
            course.id
        }
        val existingIds = getScheduleIdsByCourseId(courseId)
        val incomingIds = schedules.mapNotNull { if (it.id != 0L) it.id else null }.toSet()
        val toDelete = existingIds.filterNot { it in incomingIds }
        if (toDelete.isNotEmpty()) deleteSchedulesByIds(toDelete)

        schedules.forEach { slot ->
            if (slot.id == 0L) insertSchedule(slot.copy(courseId = courseId))
            else updateSchedule(slot.copy(courseId = courseId))
        }
        return courseId
    }

    @Query("SELECT * FROM attendance_records WHERE courseId IN (SELECT id FROM courses WHERE timetableId = :timetableId) ORDER BY weekNumber ASC, id ASC")
    fun observeAttendanceByTimetable(timetableId: Long): Flow<List<AttendanceRecordEntity>>

    @Query("SELECT * FROM attendance_records WHERE courseId = :courseId AND scheduleId = :scheduleId AND weekNumber = :weekNumber LIMIT 1")
    suspend fun getSessionAttendance(courseId: Long, scheduleId: Long, weekNumber: Int): AttendanceRecordEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAttendance(record: AttendanceRecordEntity): Long

    @Update
    suspend fun updateAttendance(record: AttendanceRecordEntity)

    @Query("DELETE FROM attendance_records WHERE id = :recordId")
    suspend fun deleteAttendanceRecordById(recordId: Long)

    @Query("DELETE FROM attendance_records WHERE courseId = :courseId AND scheduleId = :scheduleId AND weekNumber = :weekNumber")
    suspend fun deleteSessionAttendance(courseId: Long, scheduleId: Long, weekNumber: Int)

    @Query("UPDATE attendance_records SET status = :newStatus, updatedAt = :updatedAt WHERE id = :recordId")
    suspend fun updateAttendanceStatusById(recordId: Long, newStatus: String, updatedAt: Long)

    @Query("SELECT * FROM tasks ORDER BY deadlineMillis ASC")
    fun observeAllTasks(): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks WHERE isCompleted = 0 AND isDeleted = 0 ORDER BY deadlineMillis ASC")
    fun observeActiveTasks(): Flow<List<TaskEntity>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertTask(task: TaskEntity): Long

    @Update
    suspend fun updateTask(task: TaskEntity)

    @Query("UPDATE tasks SET isCompleted = :isCompleted, completedAt = :completedAt WHERE id = :taskId")
    suspend fun setTaskCompleted(taskId: Long, isCompleted: Boolean, completedAt: Long?)

    @Query("UPDATE tasks SET isDeleted = :isDeleted, deletedAt = :deletedAt WHERE id = :taskId")
    suspend fun setTaskDeleted(taskId: Long, isDeleted: Boolean, deletedAt: Long?)

    @Query("SELECT * FROM timetables ORDER BY id ASC")
    suspend fun getAllTimetablesOnce(): List<TimetableEntity>

    @Query("SELECT * FROM courses ORDER BY id ASC")
    suspend fun getAllCoursesOnce(): List<CourseEntity>

    @Query("SELECT * FROM course_schedules ORDER BY id ASC")
    suspend fun getAllSchedulesOnce(): List<CourseScheduleEntity>

    @Query("SELECT * FROM attendance_records ORDER BY id ASC")
    suspend fun getAllAttendanceOnce(): List<AttendanceRecordEntity>

    @Query("SELECT * FROM tasks ORDER BY id ASC")
    suspend fun getAllTasksOnce(): List<TaskEntity>

    @Query("DELETE FROM tasks")
    suspend fun deleteAllTasks()

    @Query("DELETE FROM attendance_records")
    suspend fun deleteAllAttendance()

    @Query("DELETE FROM course_schedules")
    suspend fun deleteAllSchedules()

    @Query("DELETE FROM courses")
    suspend fun deleteAllCourses()

    @Query("DELETE FROM timetables")
    suspend fun deleteAllTimetables()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTimetables(list: List<TimetableEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCourses(list: List<CourseEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAttendanceList(list: List<AttendanceRecordEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTasks(list: List<TaskEntity>)

    @Transaction
    suspend fun replaceAllCoreData(
        timetables: List<TimetableEntity>,
        courses: List<CourseEntity>,
        schedules: List<CourseScheduleEntity>,
        attendanceRecords: List<AttendanceRecordEntity>,
        tasks: List<TaskEntity>
    ) {
        deleteAllTasks()
        deleteAllAttendance()
        deleteAllSchedules()
        deleteAllCourses()
        deleteAllTimetables()
        insertTimetables(timetables)
        insertCourses(courses)
        insertSchedules(schedules)
        insertAttendanceList(attendanceRecords)
        insertTasks(tasks)
    }

    @Query("SELECT * FROM operation_history ORDER BY id DESC")
    fun observeOperationHistory(): Flow<List<OperationHistoryEntity>>

    @Query("SELECT * FROM operation_history ORDER BY id DESC LIMIT 1")
    suspend fun getLatestOperationHistory(): OperationHistoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOperationHistory(item: OperationHistoryEntity)

    @Query("DELETE FROM operation_history WHERE id = :id")
    suspend fun deleteOperationHistoryById(id: Long)

    @Query("DELETE FROM operation_history WHERE id NOT IN (SELECT id FROM operation_history ORDER BY id DESC LIMIT :limit)")
    suspend fun trimOperationHistory(limit: Int = 20)

    @Query("SELECT * FROM backup_snapshots WHERE id = 1")
    fun observeBackupSnapshot(): Flow<BackupSnapshotEntity?>

    @Query("SELECT * FROM backup_snapshots WHERE id = 1")
    suspend fun getBackupSnapshotOnce(): BackupSnapshotEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveBackupSnapshot(snapshot: BackupSnapshotEntity)
}
