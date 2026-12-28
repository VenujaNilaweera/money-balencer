package com.moneybalancer.app.widget

import android.content.Context
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import android.util.Log
import com.moneybalancer.app.MainActivity
import com.moneybalancer.app.R

/** The menu that opens when the app's icon is held. */
fun offerShortcuts(context: Context) {
    val manager = context.getSystemService(ShortcutManager::class.java) ?: return
    fun shortcut(id: String, label: String, icon: Int, action: String) = ShortcutInfo.Builder(context, id)
        .setShortLabel(label).setIcon(Icon.createWithResource(context, icon)).setIntent(MainActivity.intent(context, action)).build()
    try {
        manager.dynamicShortcuts = listOf(
            shortcut("add", "Add an entry", R.drawable.shortcut_add, MainActivity.ADD_ENTRY),
            shortcut("scan", "Scan a bill", R.drawable.shortcut_scan, MainActivity.SCAN),
            shortcut("say", "Say it", R.drawable.shortcut_say, MainActivity.SPEAK),
        )
    } catch (e: IllegalStateException) {
        Log.w("Shortcuts", "Not while the phone is locked", e)
    }
}
