package com.moneybalancer.app.bank

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.provider.Telephony
import android.util.Log
import com.moneybalancer.app.MoneyApp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private const val JOB_ID = 7

/**
 * The second way to notice a payment, for phones that keep [MessageReceiver] from being woken. Android
 * itself watches the list of messages and starts this when it changes, so nothing runs while waiting.
 */
class MessageWatch : JobService() {
    private var reading: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        val app = application as MoneyApp
        reading = app.writeScope.launch {
            try {
                app.bookkeeper.readInbox()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("MessageWatch", "The messages couldn't be read", e)
            }
            // It fires once. Set before this one ends, it also hears what came in meanwhile.
            schedule(app)
            jobFinished(params, false)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        reading?.cancel()
        return true
    }

    companion object {
        /** Watches while messages are read, and stops when that is turned off. Safe to call at any time. */
        fun update(app: MoneyApp) {
            val jobs = app.getSystemService(JobScheduler::class.java)
            if (!app.settings.messagesOn) jobs.cancel(JOB_ID)
            // Setting it again would stop the one that may just have started the app.
            else if (jobs.getPendingJob(JOB_ID) == null) schedule(app)
        }

        private fun schedule(app: Context) {
            if (!(app as MoneyApp).settings.messagesOn) return
            val job = JobInfo.Builder(JOB_ID, ComponentName(app, MessageWatch::class.java))
                .addTriggerContentUri(JobInfo.TriggerContentUri(Telephony.Sms.CONTENT_URI, JobInfo.TriggerContentUri.FLAG_NOTIFY_FOR_DESCENDANTS))
                .setTriggerContentUpdateDelay(2_000)
                .setTriggerContentMaxDelay(15_000)
                .build()
            try {
                app.getSystemService(JobScheduler::class.java).schedule(job)
            } catch (e: RuntimeException) {
                Log.w("MessageWatch", "This phone doesn't let messages be watched", e)
            }
        }
    }
}
