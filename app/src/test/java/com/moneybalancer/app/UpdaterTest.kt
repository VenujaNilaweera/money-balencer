package com.moneybalancer.app

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.moneybalancer.app.update.Release
import com.moneybalancer.app.update.UpdateService
import com.moneybalancer.app.update.UpdateState
import com.moneybalancer.app.update.Updater
import com.moneybalancer.app.update.isNewer
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.security.MessageDigest
import java.util.Collections
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowBuild

/** Checks and downloads from a small server that answers the way GitHub does. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class UpdaterTest {
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply { start() }
    private val home = "http://127.0.0.1:${server.address.port}"
    private val apk = ByteArray(200_000) { (it * 31).toByte() }
    private val updater = Updater(ApplicationProvider.getApplicationContext<Context>(), "$home/latest", waits = listOf(10, 10, 10))

    private fun answer(path: String, code: Int, body: ByteArray) = server.createContext(path) {
        it.sendResponseHeaders(code, body.size.toLong())
        it.responseBody.use { out -> out.write(body) }
    }

    private fun publish(version: String, sha: String) = answer(
        "/latest", 200,
        """{"tag_name":"v$version","body":"- Better","assets":[
            {"name":"money-balancer-$version-armeabi-v7a.apk","size":1,"browser_download_url":"$home/other"},
            {"name":"money-balancer-$version-arm64-v8a.apk","size":${apk.size},"browser_download_url":"$home/apk","digest":"sha256:$sha"}]}""".toByteArray(),
    )

    private val sha = MessageDigest.getInstance("SHA-256").digest(apk).joinToString("") { "%02x".format(it) }

    init { ShadowBuild.setSupportedAbis(arrayOf("arm64-v8a", "armeabi-v7a")) }

    @After fun stop() = server.stop(0)

    @Test fun findsAndDownloadsTheRightFile() = runBlocking {
        publish("99.0.1", sha)
        answer("/apk", 200, apk)
        updater.check()
        val release = (updater.state.value as UpdateState.Found).release
        assertEquals("99.0.1", release.version)
        assertEquals("- Better", release.notes)
        updater.download(release)
        assertArrayEquals(apk, (updater.state.value as UpdateState.Ready).file.readBytes())
    }

    /** Sends the file like GitHub, but breaks off after [breaks] bytes, as often as there are breaks. */
    private fun shaky(vararg breaks: Int): List<Long> {
        val asked = Collections.synchronizedList(mutableListOf<Long>())
        server.createContext("/apk") {
            val from = it.requestHeaders.getFirst("Range")?.removePrefix("bytes=")?.removeSuffix("-")?.toInt() ?: 0
            asked += from.toLong()
            it.sendResponseHeaders(if (from > 0) 206 else 200, (apk.size - from).toLong())
            val end = breaks.getOrNull(asked.size - 1)?.let { size -> from + size } ?: apk.size
            it.responseBody.write(apk, from, end - from)
            it.responseBody.flush()
            it.close()
        }
        return asked
    }

    private suspend fun found(): Release {
        publish("99.0.1", sha)
        updater.check()
        return (updater.state.value as UpdateState.Found).release
    }

    @Test fun aLostConnectionGoesOnWhereItStopped() = runBlocking {
        val asked = shaky(50_000, 60_000)
        updater.download(found())
        assertArrayEquals(apk, (updater.state.value as UpdateState.Ready).file.readBytes())
        assertEquals("$asked", 3, asked.size)
        assertTrue("$asked", asked[1] > 0 && asked[2] > asked[1])
    }

    @Test fun aDownloadThePhoneEndedIsRemembered() = runBlocking {
        val asked = shaky(50_000, 0)
        val release = found()
        var remembered: Release? = null
        val work = launch(Dispatchers.IO) { updater.download(release) }
        while (asked.isEmpty()) delay(5)
        // What another start of the app would find at this moment.
        withTimeout(5_000) { while (remembered == null) { remembered = updater.interrupted(); delay(1) } }
        assertEquals(release, remembered)
        work.join()
        assertTrue("${updater.state.value}", updater.state.value is UpdateState.Ready)
        assertEquals(null, updater.interrupted())
    }

    @Test fun givingUpKeepsWhatThereIs() = runBlocking {
        val asked = shaky(50_000, 0, 0, 0, 0)
        val release = found()
        updater.download(release)
        assertEquals(release, (updater.state.value as UpdateState.Failed).release)
        val before = asked.size
        updater.download(release)
        assertTrue("${updater.state.value}", updater.state.value is UpdateState.Ready)
        assertTrue("$asked", asked[before] > 0)
    }

    @Test fun aFinishedDownloadIsStillThereAfterARestart() = runBlocking {
        answer("/apk", 200, apk)
        updater.download(found())
        val again = Updater(ApplicationProvider.getApplicationContext<Context>(), "$home/latest")
        assertEquals("99.0.1", (again.state.value as UpdateState.Ready).release.version)
        again.check()
        assertTrue("${again.state.value}", again.state.value is UpdateState.Ready)
    }

    @Test fun theServiceShowsProgressAndThenThatItIsReady() {
        val app = ApplicationProvider.getApplicationContext<MoneyApp>()
        val release = Release("99.0.1", "", "$home/apk", apk.size.toLong(), sha)
        answer("/apk", 200, apk)
        val service = Robolectric.buildService(UpdateService::class.java, UpdateService.intent(app, release)).create().startCommand(0, 1)
        val shown = shadowOf(service.get()).lastForegroundNotification
        assertEquals(100, shown.extras.getInt(Notification.EXTRA_PROGRESS_MAX))
        assertEquals("Stop", shown.actions.single().title)
        val notices = shadowOf(app.getSystemService(NotificationManager::class.java))
        val end = System.currentTimeMillis() + 10_000
        while (notices.getNotification("update", 1) == null && System.currentTimeMillis() < end) {
            Thread.sleep(20)
            shadowOf(Looper.getMainLooper()).idle()
        }
        assertEquals("Version 99.0.1 is ready", notices.getNotification("update", 1).extras.getString(Notification.EXTRA_TITLE))
        assertTrue(shadowOf(service.get()).isStoppedBySelf)
    }

    @Test fun aDamagedDownloadIsThrownAway() = runBlocking {
        publish("99.0.1", "0".repeat(64))
        answer("/apk", 200, apk)
        updater.check()
        updater.download((updater.state.value as UpdateState.Found).release)
        assertTrue("${updater.state.value}", (updater.state.value as UpdateState.Failed).reason.contains("damaged"))
    }

    @Test fun anOldOrMissingReleaseIsNoUpdate() = runBlocking {
        updater.check() // nothing there: 404
        assertEquals(UpdateState.UpToDate, updater.state.value)
        publish("1.0.0", sha)
        updater.check()
        assertEquals(UpdateState.UpToDate, updater.state.value)
    }

    @Test fun withoutInternetItSaysSo() = runBlocking {
        server.stop(0)
        updater.check()
        assertTrue((updater.state.value as UpdateState.Failed).reason.contains("internet"))
    }

    @Test fun comparesVersionsAsNumbers() {
        assertTrue(isNewer("1.1.10", "1.1.9"))
        assertTrue(isNewer("1.2.0", "1.1.99"))
        assertFalse(isNewer("1.1.9", "1.1.9"))
        assertFalse(isNewer("1.0.9", "1.1.0"))
        assertTrue(isNewer("1.1.3", "1.1.2-dev"))
    }

    /** Asks GitHub itself and downloads the newest release. Skipped unless GITHUB_CHECK is set. */
    @Test fun findsTheRealRelease() = runBlocking {
        assumeTrue(System.getenv("GITHUB_CHECK") != null)
        val real = Updater(ApplicationProvider.getApplicationContext<Context>())
        real.check()
        val release = (real.state.value as UpdateState.Found).release
        real.download(release)
        val ready = real.state.value as UpdateState.Ready
        println("Found ${release.version}, ${ready.file.length()} bytes, SHA-256 ${release.sha256}\n${release.notes}")
        assertEquals(release.bytes, ready.file.length())
    }
}
