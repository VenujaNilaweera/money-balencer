package com.moneybalancer.app.ui.components

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect

/** One of Android's permissions, and the way to ask for it. */
class Permission(
    val isGranted: Boolean,
    /** Android no longer shows its question, so it can only be allowed in the phone's settings. */
    val isBlocked: Boolean,
    val ask: () -> Unit,
)

@Composable
fun rememberPermission(name: String, onAnswer: (Boolean) -> Unit = {}): Permission {
    val context = LocalContext.current
    val activity = LocalActivity.current
    fun check() = ContextCompat.checkSelfPermission(context, name) == PackageManager.PERMISSION_GRANTED
    var isGranted by remember { mutableStateOf(check()) }
    var isBlocked by rememberSaveable { mutableStateOf(false) }
    val answered by rememberUpdatedState(onAnswer)
    val question = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { yes ->
        isGranted = yes
        isBlocked = !yes && activity?.shouldShowRequestPermissionRationale(name) == false
        answered(yes)
    }
    // It may have been changed in the phone's settings meanwhile.
    LifecycleResumeEffect(name) {
        isGranted = check()
        onPauseOrDispose {}
    }
    return Permission(isGranted, isBlocked && !isGranted) {
        if (isBlocked) openAppInfo(context) else question.launch(name)
    }
}

/** This app's page in the phone's settings, where permissions are changed. */
fun openAppInfo(context: Context) {
    context.startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
    )
}
