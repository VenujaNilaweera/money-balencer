package com.moneybalancer.app.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject

private const val LATEST = "https://api.github.com/repos/VenujaNilaweera/money-balencer/releases/latest"

/** A newer version, as published on GitHub. */
data class Release(val version: String, val notes: String, val url: String, val bytes: Long, val sha256: String?)

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Found(val release: Release) : UpdateState
    data class Downloading(val release: Release, val percent: Int) : UpdateState
    data class Ready(val release: Release, val file: File) : UpdateState
    data class Failed(val reason: String) : UpdateState
}

/** The only part of the app that uses the internet, and only when asked to look for a new version. */
class Updater(private val context: Context, private val address: String = LATEST) {
    val state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val installed: String get() = context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()

    suspend fun check() = working {
        state.value = UpdateState.Checking
        val answer = open(address).run { inputStream.bufferedReader().use { it.readText() } }
        val release = readRelease(answer, Build.SUPPORTED_ABIS.toList())
        state.value = if (release != null && isNewer(release.version, installed)) UpdateState.Found(release) else UpdateState.UpToDate
    }

    suspend fun download(release: Release) = working {
        state.value = UpdateState.Downloading(release, 0)
        val file = File(context.cacheDir, "update").apply { deleteRecursively(); mkdirs() }.resolve("money-balancer.apk")
        val sum = MessageDigest.getInstance("SHA-256")
        var done = 0L
        open(release.url).inputStream.use { from ->
            file.outputStream().use { to ->
                val part = ByteArray(64 * 1024)
                while (true) {
                    ensureActive() // leaving the page or pressing Stop ends it here
                    val size = from.read(part)
                    if (size < 0) break
                    to.write(part, 0, size)
                    sum.update(part, 0, size)
                    done += size
                    state.value = UpdateState.Downloading(release, (done * 100 / release.bytes.coerceAtLeast(1)).toInt().coerceAtMost(100))
                }
            }
        }
        val got = sum.digest().joinToString("") { "%02x".format(it) }
        if (done != release.bytes || release.sha256 != null && got != release.sha256) {
            file.delete()
            throw IOException("The download is damaged")
        }
        state.value = UpdateState.Ready(release, file)
    }

    fun forget() { state.value = UpdateState.Idle }

    val mayInstall get() = context.packageManager.canRequestPackageInstalls()

    fun askToInstall() = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))

    /** Opens Android's own installer, which also refuses anything not signed with this app's key. */
    fun install(file: File): Intent = Intent(Intent.ACTION_VIEW)
        .setDataAndType(FileProvider.getUriForFile(context, "${context.packageName}.files", file), "application/vnd.android.package-archive")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)

    private suspend fun working(block: suspend CoroutineScope.() -> Unit) = withContext(Dispatchers.IO) {
        try {
            block()
        } catch (e: CancellationException) {
            state.value = UpdateState.Idle
            throw e
        } catch (e: NothingPublished) {
            state.value = UpdateState.UpToDate
        } catch (e: IOException) {
            Log.w("Updater", "No update", e)
            state.value = UpdateState.Failed(
                if (e.message == "The download is damaged") "The download was damaged. Try again."
                else "GitHub couldn't be reached. Check the internet connection and try again.",
            )
        } catch (e: Exception) {
            Log.w("Updater", "No update", e)
            state.value = UpdateState.Failed("The answer from GitHub couldn't be read. Try again later.")
        }
    }

    private class NothingPublished : IOException()

    private fun open(url: String): HttpURLConnection = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 15_000
        readTimeout = 30_000
        setRequestProperty("User-Agent", "MoneyBalancer")
        if (responseCode == 404 && url == address) throw NothingPublished()
        if (responseCode != 200) throw IOException("Answer $responseCode")
    }
}

/** Picks the file for this phone's processor. Null when the release has none. */
internal fun readRelease(json: String, processors: List<String>): Release? {
    val release = JSONObject(json)
    val files = release.getJSONArray("assets").let { list -> (0 until list.length()).map(list::getJSONObject) }
    val file = processors.firstNotNullOfOrNull { abi -> files.find { it.getString("name").endsWith("$abi.apk") } } ?: return null
    return Release(
        version = release.getString("tag_name").removePrefix("v"),
        notes = release.optString("body").trim(),
        url = file.getString("browser_download_url"),
        bytes = file.getLong("size"),
        sha256 = file.optString("digest").takeIf { it.startsWith("sha256:") }?.removePrefix("sha256:"),
    )
}

internal fun isNewer(offered: String, installed: String): Boolean {
    fun parts(version: String) = version.split('.').map { part -> part.takeWhile { it.isDigit() }.toIntOrNull() ?: 0 }
    val a = parts(offered)
    val b = parts(installed)
    for (i in 0 until maxOf(a.size, b.size)) {
        val difference = a.getOrElse(i) { 0 } - b.getOrElse(i) { 0 }
        if (difference != 0) return difference > 0
    }
    return false
}
