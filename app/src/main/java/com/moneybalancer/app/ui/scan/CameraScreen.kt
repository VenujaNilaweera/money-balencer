package com.moneybalancer.app.ui.scan

import android.Manifest
import android.net.Uri
import android.util.Size
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.compose.CameraXViewfinder
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceRequest
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.camera.viewfinder.core.ImplementationMode
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.moneybalancer.app.R
import com.moneybalancer.app.ui.components.*
import com.moneybalancer.app.ui.components.rememberPermission
import com.moneybalancer.app.ui.motion.PullToClose
import com.moneybalancer.app.ui.theme.moneyColors
import java.io.File
import kotlinx.coroutines.awaitCancellation

/** Takes a photo of a bill, or picks one from the gallery. [onPhoto] gets the picture to read. */
@Composable
fun CameraScreen(photoFile: () -> File, onPhoto: (Uri) -> Unit, onClose: () -> Unit) {
    LightStatusBarText()
    val permission = rememberPermission(Manifest.permission.CAMERA)
    LaunchedEffect(Unit) { if (!permission.isGranted) permission.ask() }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { photo ->
        if (photo != null) onPhoto(photo)
    }
    fun openGallery() =
        gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))

    PullToClose(onClose = onClose) {
        Surface(Modifier.fillMaxSize(), color = moneyColors.hero, contentColor = moneyColors.onHero) {
            if (permission.isGranted) {
                Viewfinder(photoFile, onPhoto, ::openGallery, onClose)
            } else {
                Column(Modifier.safeDrawingPadding().padding(8.dp)) {
                    CloseButton(onClose)
                    Column(
                        Modifier.weight(1f).fillMaxWidth().padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                    ) {
                        Text("Allow the camera to scan bills", style = MaterialTheme.typography.headlineSmall)
                        Text(
                            "The photo is read on this phone and deleted straight after.",
                            color = moneyColors.onHeroQuiet,
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Button(
                            onClick = permission.ask,
                            colors = ButtonDefaults.buttonColors(moneyColors.onHero, moneyColors.hero),
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp),
                        ) { Text(if (permission.isBlocked) "Open phone settings" else "Allow camera") }
                        TextButton(
                            onClick = { openGallery() },
                            colors = ButtonDefaults.textButtonColors(contentColor = moneyColors.onHero),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        ) { Text("Choose a photo instead") }
                    }
                }
            }
        }
    }
}

@Composable
private fun Viewfinder(photoFile: () -> File, onPhoto: (Uri) -> Unit, onGallery: () -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var picture by remember { mutableStateOf<SurfaceRequest?>(null) }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var message by remember { mutableStateOf("Lay the bill flat, with the total in view") }
    var isLit by remember { mutableStateOf(false) }
    var isTaking by remember { mutableStateOf(false) }
    val capture = remember { billCapture() }

    LaunchedEffect(owner) {
        val cameras = ProcessCameraProvider.awaitInstance(context)
        val preview = Preview.Builder().setResolutionSelector(fourByThree().build()).build()
        preview.setSurfaceProvider { picture = it }
        try {
            camera = cameras.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, capture)
            awaitCancellation()
        } catch (_: IllegalArgumentException) {
            message = "This phone's camera can't be used here. Choose a photo instead."
        } finally {
            cameras.unbindAll()
        }
    }

    fun take() {
        isTaking = true
        val file = photoFile()
        capture.takePicture(
            ImageCapture.OutputFileOptions.Builder(file).build(),
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(output: ImageCapture.OutputFileResults) = onPhoto(file.toUri())
                override fun onError(error: ImageCaptureException) {
                    isTaking = false
                    message = "The photo couldn't be taken. Try again."
                }
            },
        )
    }

    Column(Modifier.safeDrawingPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            CloseButton(onClose)
            if (camera?.cameraInfo?.hasFlashUnit() == true) {
                IconButton(onClick = { isLit = !isLit; camera?.cameraControl?.enableTorch(isLit) }) {
                    Icon(
                        painterResource(if (isLit) R.drawable.ic_flash_on else R.drawable.ic_flash_off),
                        if (isLit) "Turn the light off" else "Turn the light on",
                    )
                }
            }
        }
        Box(
            Modifier.weight(1f).padding(horizontal = 16.dp).clip(MaterialTheme.shapes.large),
            contentAlignment = Alignment.Center,
        ) {
            picture?.let { CameraXViewfinder(
                it, Modifier.fillMaxSize(),
                implementationMode = ImplementationMode.EMBEDDED, // moves and shrinks with the page
                contentScale = ContentScale.Crop,
            ) }
        }
        Text(
            message,
            Modifier.padding(horizontal = 24.dp, vertical = 16.dp).semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
        Row(
            Modifier.fillMaxWidth().padding(start = 32.dp, end = 32.dp, bottom = 24.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onGallery, Modifier.size(56.dp)) {
                Icon(painterResource(R.drawable.ic_image), "Choose a photo", Modifier.size(28.dp))
            }
            Surface(
                onClick = { take() },
                enabled = camera != null && !isTaking,
                shape = CircleShape,
                color = moneyColors.onHero,
                modifier = Modifier.size(76.dp).semantics { contentDescription = "Take the photo" },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (isTaking) CircularProgressIndicator(color = moneyColors.hero)
                    else Box(Modifier.size(60.dp).background(moneyColors.hero, CircleShape).padding(3.dp)
                        .background(moneyColors.onHero, CircleShape))
                }
            }
            Spacer(Modifier.size(56.dp)) // keeps the shutter in the middle
        }
    }
}

@Composable
private fun CloseButton(onClose: () -> Unit) {
    IconButton(onClick = onClose) { Icon(painterResource(R.drawable.ic_close), "Close") }
}

private fun fourByThree() =
    ResolutionSelector.Builder().setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)

/** Sharp enough for small print, without the size of a full 50-megapixel photo. */
private fun billCapture() = ImageCapture.Builder()
    .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
    .setResolutionSelector(
        fourByThree().setResolutionStrategy(
            ResolutionStrategy(Size(4000, 3000), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER),
        ).build(),
    )
    .build()

/** The camera screen is dark in both themes, so the clock and battery need light text here. */
@Composable
private fun LightStatusBarText() {
    val view = LocalView.current
    val window = LocalActivity.current?.window ?: return
    DisposableEffect(Unit) {
        val bars = WindowCompat.getInsetsController(window, view)
        val before = bars.isAppearanceLightStatusBars
        bars.isAppearanceLightStatusBars = false
        onDispose { bars.isAppearanceLightStatusBars = before }
    }
}
