package com.moneybalancer.app.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject

private const val LATEST = "https://api.github.com/repos/VenujaNilaweera/money-balencer/releases/latest"

/** A newer version, as published on GitHub. */
data class Release(val version: String, val notes: String, val url: String, val bytes: Long, val sha256: String?)

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Found(val release: Release) : UpdateState
    /** [isWaiting] while the connection is gone and it is about to try again. */
    data class Downloading(val release: Release, val bytes: Long, val isWaiting: Boolean = false) : UpdateState {
        val percent get() = (bytes * 100 / release.bytes.coerceAtLeast(1)).toInt().coerceIn(0, 100)
    }
    data class Ready(val release: Release, val file: File) : UpdateState
    /** With a [release], the download stopped and goes on from there when tried again. */
    data class Failed(val reason: String, val release: Release? = null) : UpdateState
}

/** How long to wait before each new try, in ms. Starts over whenever something arrives. */
private val WAITS = listOf(1_000L, 3_000L, 5_000L, 10_000L, 20_000L, 30_000L, 60_000L, 60_000L, 60_000L, 60_000L)
private const val ROOM_TO_SPARE = 20L * 1024 * 1024

/**
 * The only part of the app that uses the internet, and only when asked to look for a new version.
 * What was downloaded is kept, so a lost connection or a closed app costs nothing.
 */
class Updater(private val context: Context, private val address: String = LATEST, private val waits: List<Long> = WAITS) {
    private val folder = File(context.cacheDir, "update")
    val installed: String get() = context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
    val state = MutableStateFlow(leftFromLastTime())

    /** Stop and Download pressed right after each other must not write to the same file. */
    private val oneAtATime = Mutex()

    private fun fileOf(version: String) = File(folder, "$NAME$version.apk")
    private fun partOf(version: String) = File(folder, "$NAME$version.part")
    /** Says what is being downloaded, for as long as it is. */
    private fun planOf(version: String) = File(folder, "$NAME$version.json")

    /** The download that was going on when the phone ended the app. Null when it finished, failed or was stopped. */
    fun interrupted(): Release? {
        val plan = folder.listFiles().orEmpty().find { it.extension == "json" && isNewer(it.version, installed) } ?: return null
        return try {
            JSONObject(plan.readText()).run {
                Release(getString("version"), getString("notes"), getString("url"), getLong("bytes"), optString("sha256").ifEmpty { null })
            }
        } catch (e: JSONException) {
            Log.w("Updater", "Unreadable plan", e)
            null
        }
    }

    private fun Release.asJson() = JSONObject().put("version", version).put("notes", notes).put("url", url).put("bytes", bytes).put("sha256", sha256.orEmpty())

    /** A finished download that wasn't installed yet is offered again. Files of installed versions go. */
    private fun leftFromLastTime(): UpdateState {
        val files = folder.listFiles().orEmpty()
        files.filter { !it.name.startsWith(NAME) || !isNewer(it.version, installed) }.forEach { it.delete() }
        val ready = files.filter { it.exists() && it.extension == "apk" }.maxByOrNull { it.lastModified() } ?: return UpdateState.Idle
        return UpdateState.Ready(Release(ready.version, "", "", ready.length(), null), ready)
    }

    private val File.version get() = nameWithoutExtension.removePrefix(NAME)

    suspend fun check() = withContext(Dispatchers.IO) {
        val before = state.value
        state.value = UpdateState.Checking
        state.value = try {
            val release = readRelease(open(address).run { inputStream.bufferedReader().use { it.readText() } }, Build.SUPPORTED_ABIS.toList())
            when {
                release == null || !isNewer(release.version, installed) -> UpdateState.UpToDate
                fileOf(release.version).length() == release.bytes -> UpdateState.Ready(release, fileOf(release.version))
                else -> UpdateState.Found(release)
            }
        } catch (e: CancellationException) {
            state.value = before
            throw e
        } catch (e: Refused) {
            if (e.code == 404) UpdateState.UpToDate else UpdateState.Failed(UNREACHABLE)
        } catch (e: IOException) {
            Log.w("Updater", "No answer", e)
            UpdateState.Failed(UNREACHABLE)
        } catch (e: JSONException) {
            Log.w("Updater", "Not an answer", e)
            UpdateState.Failed("The answer from GitHub couldn't be read. Try again later.")
        }
    }

    /** Goes on where it stopped before, and waits for the connection to come back when it is lost. */
    suspend fun download(release: Release) = oneAtATime.withLock { withContext(Dispatchers.IO) { fetchAll(release) } }

    private suspend fun fetchAll(release: Release) {
        val part = partOf(release.version)
        try {
            folder.mkdirs()
            folder.listFiles().orEmpty().filter { it != part }.forEach { it.delete() }
            if (folder.usableSpace < release.bytes - part.length() + ROOM_TO_SPARE) {
                state.value = UpdateState.Failed("There isn't enough free space on the phone. Make some room and try again.", release)
                return
            }
            planOf(release.version).writeText(release.asJson().toString())
            var wasDamaged = false
            var tries = 0
            while (true) {
                val before = part.length()
                state.value = UpdateState.Downloading(release, before)
                try {
                    fetch(release, part)
                    if (isWhole(part, release)) break
                    part.delete()
                    if (wasDamaged) {
                        state.value = UpdateState.Failed("The download was damaged. Try again.", release)
                        return
                    }
                    wasDamaged = true
                } catch (e: IOException) {
                    currentCoroutineContext().ensureActive()
                    Log.w("Updater", "Download interrupted at ${part.length()}", e)
                    if (part.length() > before) tries = 0
                    if (e is Refused && e.code == 416) part.delete() // GitHub has no such place in the file
                    if (e is Refused && e.code in 400..499 || tries == waits.size) {
                        state.value = UpdateState.Failed("The connection was lost. Try again, and it goes on from there.", release)
                        return
                    }
                    state.value = UpdateState.Downloading(release, part.length(), isWaiting = true)
                    delay(waits[tries++])
                }
            }
            val file = fileOf(release.version)
            if (!part.renameTo(file)) throw IOException("The finished download couldn't be renamed")
            state.value = UpdateState.Ready(release, file)
        } catch (e: CancellationException) {
            state.value = UpdateState.Found(release)
            throw e
        } catch (e: Exception) {
            Log.w("Updater", "Download failed", e)
            state.value = UpdateState.Failed("The download stopped. Try again.", release)
        } finally {
            planOf(release.version).delete()
        }
    }

    /** Adds what is still missing to [part]. */
    private suspend fun fetch(release: Release, part: File) = coroutineScope {
        if (part.length() > release.bytes) part.delete()
        var done = part.length()
        if (done == release.bytes) return@coroutineScope
        val connection = open(release.url, from = done)
        // Reading can hang for half a minute on a dead connection, and Stop shouldn't wait for that.
        val watch = launch { try { awaitCancellation() } finally { connection.disconnect() } }
        try {
            if (connection.responseCode != HttpURLConnection.HTTP_PARTIAL) done = 0 // it sends everything again
            connection.inputStream.use { from ->
                FileOutputStream(part, done > 0).use { to ->
                    val piece = ByteArray(64 * 1024)
                    while (true) {
                        ensureActive()
                        val size = from.read(piece)
                        if (size < 0) break
                        to.write(piece, 0, size)
                        done += size
                        state.value = UpdateState.Downloading(release, done)
                    }
                }
            }
        } finally {
            watch.cancel()
        }
        if (done < release.bytes) throw IOException("It ended early, at $done of ${release.bytes}")
    }

    private fun isWhole(file: File, release: Release): Boolean {
        if (file.length() != release.bytes) return false
        if (release.sha256 == null) return true
        val sum = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { from ->
            val piece = ByteArray(64 * 1024)
            while (true) {
                val size = from.read(piece)
                if (size < 0) break
                sum.update(piece, 0, size)
            }
        }
        return sum.digest().joinToString("") { "%02x".format(it) } == release.sha256
    }

    val mayInstall get() = context.packageManager.canRequestPackageInstalls()

    fun askToInstall() = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))

    /** Opens Android's own installer, which also refuses anything not signed with this app's key. */
    fun install(file: File): Intent = Intent(Intent.ACTION_VIEW)
        .setDataAndType(FileProvider.getUriForFile(context, "${context.packageName}.files", file), "application/vnd.android.package-archive")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)

    private class Refused(val code: Int) : IOException("Answer $code")

    private fun open(url: String, from: Long = 0): HttpURLConnection = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 15_000
        readTimeout = 30_000
        setRequestProperty("User-Agent", "MoneyBalancer")
        if (from > 0) setRequestProperty("Range", "bytes=$from-")
        if (responseCode !in 200..299) throw Refused(responseCode)
    }
}

private const val NAME = "money-balancer-"
private const val UNREACHABLE = "GitHub couldn't be reached. Check the internet connection and try again."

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
