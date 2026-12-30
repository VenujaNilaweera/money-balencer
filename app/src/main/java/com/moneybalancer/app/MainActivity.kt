package com.moneybalancer.app

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager.LayoutParams.FLAG_SECURE
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.IntentCompat
import androidx.core.view.WindowCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.moneybalancer.app.settings.ThemeChoice
import com.moneybalancer.app.ui.Ask
import com.moneybalancer.app.ui.MoneyAppUi
import com.moneybalancer.app.ui.feel.Feel
import com.moneybalancer.app.ui.feel.FeelsTouch
import com.moneybalancer.app.ui.lock.LockScreen
import com.moneybalancer.app.ui.theme.MoneyTheme
import com.moneybalancer.app.update.UpdateService
import com.moneybalancer.app.update.UpdateState
import com.moneybalancer.app.widget.offerShortcuts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A FragmentActivity because the fingerprint prompt needs one. */
class MainActivity : FragmentActivity() {
    private val model: MoneyViewModel by viewModels()
    private val app get() = application as MoneyApp
    private var asked by mutableStateOf<Ask?>(null)
    private var sharedPicture by mutableStateOf<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) take(intent)
        lifecycleScope.launch(Dispatchers.IO) {
            offerShortcuts(this@MainActivity)
            // Some phones end the app when it is swiped away, and the download with it.
            val unfinished = app.updater.takeIf { it.state.value == UpdateState.Idle }?.interrupted() ?: return@launch
            withContext(Dispatchers.Main) { if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) UpdateService.start(app, unfinished) }
        }
        setContent {
            val settings = app.settings
            val isDark = when (settings.theme) {
                ThemeChoice.PHONE -> isSystemInDarkTheme()
                ThemeChoice.LIGHT -> false
                ThemeChoice.DARK -> true
            }
            LaunchedEffect(isDark) {
                WindowCompat.getInsetsController(window, window.decorView).run {
                    isAppearanceLightStatusBars = !isDark
                    isAppearanceLightNavigationBars = !isDark
                }
            }
            // Keeps amounts out of the recent-apps picture and of screenshots.
            LaunchedEffect(settings.lockOn) {
                window.setFlags(if (settings.lockOn) FLAG_SECURE else 0, FLAG_SECURE)
            }
            val feel = remember { Feel(this, settings) }
            MoneyTheme(isDark) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    // Holds on to a half-typed entry while the lock screen covers it.
                    val screens = rememberSaveableStateHolder()
                    if (app.lock.isLocked) LockScreen(onUnlock = app.lock::unlock)
                    else screens.SaveableStateProvider("app") { FeelsTouch(feel::invoke) { Unlocked() } }
                }
            }
        }
    }

    @Composable
    private fun Unlocked() {
        val state by model.state.collectAsStateWithLifecycle()
        val scan by model.scan.collectAsStateWithLifecycle()
        val added by model.added.collectAsStateWithLifecycle()
        val opening by model.opening.collectAsStateWithLifecycle()
        state?.let {
            MoneyAppUi(
                state = it,
                scan = scan,
                added = added,
                settings = app.settings,
                actions = model,
                asked = asked,
                onAskHandled = { asked = null },
                opening = opening,
                sharedPicture = sharedPicture,
                onPictureHandled = { sharedPicture = null },
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        take(intent)
    }

    private fun take(intent: Intent) {
        // Reopened from the list of recent apps, the same thing would be asked for again.
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        when (intent.action) {
            ADD_ENTRY -> asked = Ask.Add
            SCAN -> asked = Ask.Scan
            SPEAK -> asked = Ask.Speak
            FILL -> asked = Ask.Fill(intent.getStringExtra("about").orEmpty())
            SHOW_UPDATE -> asked = Ask.ShowUpdate
            USUAL -> asked = Ask.Usual
            PAYMENT -> asked = Ask.Payment(intent.getStringExtra("about").orEmpty())
            INSTALL_UPDATE -> lifecycleScope.launch { installUpdate() }
            Intent.ACTION_SEND -> sharedPicture = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)?.takeIf { it.scheme == "content" }
        }
    }

    /** From the notification that the download is done. Android asks about unknown apps itself if it has to. */
    private suspend fun installUpdate() {
        val ready = app.updater.state.value as? UpdateState.Ready
        if (ready == null) asked = Ask.ShowUpdate
        else {
            app.bookkeeper.backUpBeforeUpdate()
            startActivity(app.updater.install(ready.file))
        }
    }

    override fun onStart() {
        super.onStart()
        app.isOnScreen = true
        model.opened()
        model.refreshToday()
        app.lock.onReturn()
    }

    override fun onStop() {
        super.onStop()
        app.isOnScreen = false
        model.isTurning = isChangingConfigurations
        if (!isChangingConfigurations) app.lock.onLeave()
        // The quick buttons or the lock may have been changed.
        app.writeScope.launch { app.widgets.draw() }
    }

    companion object {
        const val ADD_ENTRY = "com.moneybalancer.app.ADD_ENTRY"
        const val SCAN = "com.moneybalancer.app.SCAN"
        const val SPEAK = "com.moneybalancer.app.SPEAK"
        const val FILL = "com.moneybalancer.app.FILL"
        const val USUAL = "com.moneybalancer.app.USUAL"
        const val PAYMENT = "com.moneybalancer.app.PAYMENT"
        const val SHOW_UPDATE = "com.moneybalancer.app.SHOW_UPDATE"
        const val INSTALL_UPDATE = "com.moneybalancer.app.INSTALL_UPDATE"

        fun intent(context: Context, action: String, about: String = ""): Intent = Intent(context, MainActivity::class.java)
            .setAction(action).putExtra("about", about).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)

        /** Opens the app for one of the actions above, from a notification or the widget. */
        fun opening(context: Context, action: String, about: String = ""): PendingIntent = PendingIntent.getActivity(
            context, (action + about).hashCode(), intent(context, action, about), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
