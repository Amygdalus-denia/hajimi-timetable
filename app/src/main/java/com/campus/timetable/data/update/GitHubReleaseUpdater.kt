package com.campus.timetable.data.update

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

data class AppRelease(
    val version: String,
    val notes: String,
    val apkUrl: String,
    val sha256: String?
)

sealed interface ReleaseCheckResult {
    data class UpdateAvailable(val release: AppRelease) : ReleaseCheckResult
    data object UpToDate : ReleaseCheckResult
    data object NoRelease : ReleaseCheckResult
}

object GitHubReleaseUpdater {
    private const val API_URL = "https://api.github.com/repos/Amygdalus-denia/hajimi-timetable/releases/latest"

    fun check(currentVersion: String): ReleaseCheckResult {
        val connection = (URL(API_URL).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8_000
            readTimeout = 12_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "HajimiTimetable-Android")
        }
        try {
            if (connection.responseCode == HttpURLConnection.HTTP_NOT_FOUND) return ReleaseCheckResult.NoRelease
            if (connection.responseCode !in 200..299) error("GitHub 响应 ${connection.responseCode}")
            val json = connection.inputStream.bufferedReader().use { JSONObject(it.readText()) }
            val releaseVersion = json.optString("tag_name").removePrefix("v").removePrefix("V")
            if (!isNewer(releaseVersion, currentVersion)) return ReleaseCheckResult.UpToDate
            val apk = json.optJSONArray("assets")?.let { assets ->
                (0 until assets.length()).map { assets.getJSONObject(it) }
                    .firstOrNull { it.optString("name").endsWith(".apk", ignoreCase = true) }
            } ?: return ReleaseCheckResult.NoRelease
            val downloadUrl = apk.optString("browser_download_url")
            val parsed = URL(downloadUrl)
            require(parsed.protocol == "https" && parsed.host.equals("github.com", ignoreCase = true)) {
                "Release APK 地址不受信任"
            }
            val digest = apk.optString("digest").takeIf { it.startsWith("sha256:") }?.substringAfter(':')
            return ReleaseCheckResult.UpdateAvailable(
                AppRelease(releaseVersion, json.optString("body"), downloadUrl, digest)
            )
        } finally {
            connection.disconnect()
        }
    }

    fun download(context: Context, release: AppRelease): File {
        val url = URL(release.apkUrl)
        require(url.protocol == "https" && url.host.equals("github.com", ignoreCase = true)) {
            "下载地址不受信任"
        }
        val connection = (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "HajimiTimetable-Android")
        }
        val folder = File(context.cacheDir, "updates").apply { mkdirs() }
        val target = File(folder, "hajimi-timetable-${release.version}.apk")
        val temp = File(folder, "download.tmp")
        try {
            check(connection.responseCode in 200..299) { "APK 下载失败：${connection.responseCode}" }
            val declaredLength = connection.contentLengthLong
            require(declaredLength <= 250L * 1024 * 1024) { "APK 文件过大" }
            connection.inputStream.use { input -> temp.outputStream().buffered().use { output -> input.copyTo(output) } }
            require(temp.length() > 0L && (declaredLength <= 0L || temp.length() == declaredLength)) { "APK 下载不完整" }
            release.sha256?.let { expected ->
                val actual = MessageDigest.getInstance("SHA-256").digest(temp.readBytes())
                    .joinToString("") { "%02x".format(it) }
                require(actual.equals(expected, ignoreCase = true)) { "APK 校验失败，请稍后重试" }
            }
            check(temp.renameTo(target)) { "无法保存下载的 APK" }
            return target
        } finally {
            connection.disconnect()
            temp.delete()
        }
    }

    private fun isNewer(candidate: String, installed: String): Boolean {
        fun parts(value: String): List<Int>? {
            val chunks = value.removePrefix("v").removePrefix("V").substringBefore('-').split('.')
            val parsed = chunks.map { it.toIntOrNull() ?: return null }
            return parsed.takeIf { it.isNotEmpty() }
        }
        val remote = parts(candidate) ?: return false
        val local = parts(installed) ?: return false
        for (index in 0 until maxOf(remote.size, local.size)) {
            val a = remote.getOrElse(index) { 0 }
            val b = local.getOrElse(index) { 0 }
            if (a != b) return a > b
        }
        return false
    }
}
