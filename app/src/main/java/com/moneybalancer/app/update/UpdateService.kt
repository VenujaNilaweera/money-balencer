package com.moneybalancer.app.update

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.moneybalancer.app.MoneyApp
import com.moneybalancer.app.reminder.Notices
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val STOP = "STOP"
private const val LONGEST_MS = 60 * 60_000L

/** Downloads an update while the app is minimised or the screen is off, and shows how far it is in a notification. */
class UpdateService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val updater get() = (application as MoneyApp).updater
    private val notices by lazy { Notices(this) }
    private var work: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val release = intent?.release()
        if (intent?.action == STOP || release == null) {
            finish()
            return START_NOT_STICKY
        }
        if (work?.isActive == true) return START_REDELIVER_INTENT
        try {
            ServiceCompat.startForeground(
                this, Notices.UPDATE_ID, notices.downloading(UpdateState.Downloading(release, 0)), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } catch (e: IllegalStateException) {
            // Android restarted this after it was ended and doesn't let it go on now. The part so far is kept.
            Log.w("UpdateService", "Not allowed to run now", e)
            stopSelf()
            return START_NOT_STICKY
        }
        notices.clearUpdate()
        work = scope.launch {
            val awake = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "MoneyBalancer:update")
            awake.acquire(LONGEST_MS)
            // Shown twice a second at most: Android drops notifications that change faster.
            val shown = launch {
                updater.state.collect {
                    if (it is UpdateState.Downloading) notices.show(it)
                    delay(500)
                }
            }
            try {
                updater.download(release)
            } finally {
                shown.cancel()
                awake.release()
            }
            when (val end = updater.state.value) {
                is UpdateState.Ready -> notices.updateReady(end.release)
                is UpdateState.Failed -> notices.updateFailed(end)
                else -> Unit
            }
            finish()
        }
        // If Android ends the app, it starts this again with the same update, which goes on where it was.
        return START_REDELIVER_INTENT
    }

    /** Android 15 ends downloads that take hours. */
    override fun onTimeout(startId: Int, fgsType: Int) = finish()

    private fun finish() {
        work?.cancel()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        fun start(context: Context, release: Release) = ContextCompat.startForegroundService(context, intent(context, release))

        fun stop(context: Context) { context.startService(stopping(context)) }

        internal fun stopping(context: Context) = Intent(context, UpdateService::class.java).setAction(STOP)

        internal fun intent(context: Context, release: Release) = Intent(context, UpdateService::class.java)
            .putExtra("version", release.version).putExtra("notes", release.notes).putExtra("url", release.url)
            .putExtra("bytes", release.bytes).putExtra("sha256", release.sha256)

        private fun Intent.release(): Release? {
            return Release(
                getStringExtra("version") ?: return null, getStringExtra("notes").orEmpty(),
                getStringExtra("url") ?: return null, getLongExtra("bytes", 0), getStringExtra("sha256"),
            )
        }
    }
}
