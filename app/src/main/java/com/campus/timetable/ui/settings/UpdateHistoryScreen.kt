package com.campus.timetable.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

private data class VersionHistoryEntry(
    val version: String,
    val sections: List<Pair<String, List<String>>>
)

private val VERSION_HISTORY = listOf(
    VersionHistoryEntry(
        version = "1.2.0",
        sections = listOf(
            "功能更新" to listOf(
                "关于页和启动时可检查 GitHub 最新版本，并下载 Release 中的 APK。",
                "首次使用时提供考勤、重修警告和课程任务功能指引。"
            ),
            "外观更新" to listOf(
                "课表顶部栏和底部导航栏新增雾透效果及独立透明度调节。",
                "当前日期增加色块标记，星期标题简化为单字。",
                "优化课程名称和地点字号层级，卡片与日期标记增加可开关的阴影。"
            )
        )
    ),
    VersionHistoryEntry(
        version = "1.1.8",
        sections = listOf(
            "外观更新" to listOf(
                "修正关于页应用图标的显示比例。",
                "周数和时间文字可切换黑色或白色。",
                "课程颜色增加自定义色盘和区分度更高的预设色。"
            )
        )
    ),
    VersionHistoryEntry(
        version = "1.1.7",
        sections = listOf(
            "功能更新" to listOf("课程管理页可集中查看、编辑和删除异常考勤记录。"),
            "外观更新" to listOf(
                "任务界面沿用课表背景，并可设置任务卡片颜色和透明度。",
                "课表任务小卡片新增透明度选项，课表底部增加滚动空间。",
                "透明度设置下限调整为 0%。"
            )
        )
    ),
    VersionHistoryEntry(
        version = "1.1.6",
        sections = listOf(
            "界面更新" to listOf(
                "课程操作按钮改为简洁的文字按钮。",
                "编辑课程从底部进入，返回后保留课程详情弹层。",
                "右上角弹出菜单恢复纯色无描边样式。"
            )
        )
    ),
    VersionHistoryEntry(
        version = "1.1.1",
        sections = listOf(
            "功能与外观" to listOf(
                "默认学期第一天设为 8 月 31 日。",
                "整理透明度与提示显示设置，并完善背景图裁切和缩放设置。"
            )
        )
    )
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpdateHistoryScreen(onBack: () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("历史更新内容") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                }
            )
        }
    ) { insets ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(insets)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            VERSION_HISTORY.forEach { entry ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.24f)
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            "版本 ${entry.version}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        entry.sections.forEach { (category, notes) ->
                            Text(category, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            notes.forEach { note ->
                                Text("• $note", style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
