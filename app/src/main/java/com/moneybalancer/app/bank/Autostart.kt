package com.moneybalancer.app.bank

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.moneybalancer.app.ui.components.openAppInfo

/** Xiaomi, Redmi and Poco phones wake a closed app for a message only if its Autostart is on. The app can't read that switch. */
val needsAutostart: Boolean get() = Build.MANUFACTURER.lowercase() in setOf("xiaomi", "redmi", "poco")

/** Opens the phone's list of apps that may start by themselves. */
fun openAutostart(context: Context) = try {
    context.startActivity(
        Intent().setComponent(ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")),
    )
} catch (e: RuntimeException) {
    Log.w("Autostart", "The list isn't where it usually is", e)
    openAppInfo(context) // has the switch as well
}
