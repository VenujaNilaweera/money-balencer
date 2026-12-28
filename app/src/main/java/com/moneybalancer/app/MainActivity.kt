package com.moneybalancer.app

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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.moneybalancer.app.settings.ThemeChoice
import com.moneybalancer.app.ui.MoneyAppUi
import com.moneybalancer.app.ui.feel.Feel
import com.moneybalancer.app.ui.feel.FeelsTouch
import com.moneybalancer.app.ui.lock.LockScreen
import com.moneybalancer.app.ui.theme.MoneyTheme

/** A FragmentActivity because the fingerprint prompt needs one. */
class MainActivity : FragmentActivity() {
    private val model: MoneyViewModel by viewModels()
    private val app get() = application as MoneyApp
    private var addRequested by mutableStateOf(false)
    private var sharedPicture by mutableStateOf<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) take(intent)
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
        state?.let {
            MoneyAppUi(
                state = it,
                scan = scan,
                added = added,
                settings = app.settings,
                actions = model,
                addRequested = addRequested,
                onAddHandled = { addRequested = false },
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
        when (intent.action) {
            ADD_ENTRY -> addRequested = true
            // Reopened from the list of recent apps, the same picture would come in again.
            Intent.ACTION_SEND -> if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0) sharedPicture = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)?.takeIf { it.scheme == "content" }
        }
    }

    override fun onStart() {
        super.onStart()
        model.refreshToday()
        app.lock.onReturn()
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) app.lock.onLeave()
    }

    companion object {
        const val ADD_ENTRY = "com.moneybalancer.app.ADD_ENTRY"
    }
}
