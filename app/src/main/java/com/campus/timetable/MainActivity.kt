package com.campus.timetable

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.campus.timetable.data.local.AppDatabase
import com.campus.timetable.data.repository.TimetableRepository
import com.campus.timetable.ui.navigation.MainAppScaffold
import com.campus.timetable.ui.schedule.ScheduleViewModel
import com.campus.timetable.ui.schedule.ScheduleViewModelFactory
import com.campus.timetable.ui.task.TaskViewModel
import com.campus.timetable.ui.task.TaskViewModelFactory
import com.campus.timetable.ui.theme.MyApplicationTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val database = AppDatabase.getInstance(applicationContext)
        val repository = TimetableRepository(database.timetableDao())

        setContent {
            MyApplicationTheme(darkTheme = false) {
                val scheduleViewModel: ScheduleViewModel = viewModel(
                    factory = ScheduleViewModelFactory(repository)
                )
                val taskViewModel: TaskViewModel = viewModel(
                    factory = TaskViewModelFactory(repository)
                )
                MainAppScaffold(
                    scheduleViewModel = scheduleViewModel,
                    taskViewModel = taskViewModel
                )
            }
        }
    }
}