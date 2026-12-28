package com.moneybalancer.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.moneybalancer.app.update.UpdateState
import com.moneybalancer.app.update.Updater
import com.moneybalancer.app.update.isNewer
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.security.MessageDigest
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowBuild

/** Checks and downloads from a small server that answers the way GitHub does. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class UpdaterTest {
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply { start() }
    private val home = "http://127.0.0.1:${server.address.port}"
    private val apk = ByteArray(200_000) { (it * 31).toByte() }
    private val updater = Updater(ApplicationProvider.getApplicationContext<Context>(), "$home/latest")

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
