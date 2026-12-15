package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.TipsAndUpdates
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.sensors.SensorTelemetry
import com.example.ui.ZoneTransform
import com.example.ui.components.FocusZone3dBox
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CardSurface
import com.example.ui.theme.CrimsonViolation
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElevatedSurface
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianDeep
import com.example.ui.theme.SurfaceStroke
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun PlaceZoneScreen(
    zoneTransform: ZoneTransform,
    telemetry: SensorTelemetry,
    faceDownHoldSeconds: Float,
    showPlacementHint: Boolean,
    sensorsBlockedOrMissing: Boolean,
    showDebugPanel: Boolean,
    simulateFaceDown: Boolean,
    cameraAvailable: Boolean,
    recentErrors: List<String>,
    onTopPillTap: () -> Unit,
    onTransformGesture: (Float, Float, Float, Float) -> Unit,
    onResetZone: () -> Unit,
    onStartManually: () -> Unit,
    onCameraUnavailable: () -> Unit,
    onLogError: (String) -> Unit,
    onClose: () -> Unit
) {
    BackHandler(onBack = onClose)

    val context = LocalContext.current
    val hasCameraPermission = remember(context) {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
    }

    val effectiveFaceDown = simulateFaceDown || telemetry.isFaceDown
    val effectiveTilt = if (simulateFaceDown) 180 else telemetry.tiltDeg.roundToInt()
    val effectiveX = if (simulateFaceDown) 0f else telemetry.rawX
    val effectiveY = if (simulateFaceDown) 0f else telemetry.rawY
    val effectiveZ = if (simulateFaceDown) -9.81f else telemetry.rawZ

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianDeep)
    ) {
        if (hasCameraPermission && cameraAvailable) {
            CameraFeedBackground(
                onCameraError = { msg ->
                    onLogError(msg)
                    onCameraUnavailable()
                },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            OpticalRadarFallbackBackground(modifier = Modifier.fillMaxSize())
        }

        // Subtle vignette to keep HUD crisp over bright desk surfaces
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.58f),
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.72f)
                        )
                    )
                )
        )

        // Centered interactive AR 3D Focus Zone Box
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            FocusZone3dBox(
                transform = zoneTransform,
                sensorPitchDeg = telemetry.pitchDeg,
                sensorRollDeg = telemetry.rollDeg,
                isFaceDownReady = effectiveFaceDown,
                onTransformGesture = onTransformGesture
            )
        }

        // Top HUD + Bottom Controls respecting safe areas
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = CircleShape,
                        color = ObsidianBg.copy(alpha = 0.82f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f))
                    ) {
                        IconButton(
                            onClick = onClose,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("close_place_zone_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close Place Zone",
                                tint = Color.White
                            )
                        }
                    }

                    LiveSensorDebugPill(
                        rawZ = effectiveZ,
                        tiltDeg = effectiveTilt,
                        isFaceDown = effectiveFaceDown,
                        holdSeconds = faceDownHoldSeconds,
                        onTap = onTopPillTap,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 8.dp)
                    )

                    Surface(
                        shape = CircleShape,
                        color = ObsidianBg.copy(alpha = 0.82f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f))
                    ) {
                        IconButton(
                            onClick = onResetZone,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("reset_zone_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Reset Zone Position",
                                tint = Color.White
                            )
                        }
                    }
                }

                // Visible Debug Panel (toggled with 5 taps on the top pill)
                AnimatedVisibility(
                    visible = showDebugPanel,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    SensorDebugPanel(
                        rawX = effectiveX,
                        rawY = effectiveY,
                        rawZ = effectiveZ,
                        tiltDeg = effectiveTilt,
                        baselineZ = telemetry.faceUpBaselineZ,
                        permissionState = telemetry.sensorPermissionState,
                        hasAccelerometer = telemetry.hasAccelerometer,
                        recentErrors = recentErrors
                    )
                }

                // Clear warning if sensors are unavailable / blocked in preview
                AnimatedVisibility(
                    visible = sensorsBlockedOrMissing,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = CrimsonViolation.copy(alpha = 0.22f),
                        border = BorderStroke(1.dp, CrimsonViolation.copy(alpha = 0.75f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sensors_blocked_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = null,
                                tint = CrimsonViolation,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Open this app in its own browser tab / install the APK. Sensors are blocked in preview.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                // 10-second placement hint
                AnimatedVisibility(
                    visible = showPlacementHint && !sensorsBlockedOrMissing,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = AmberWarning.copy(alpha = 0.18f),
                        border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.65f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("placement_hint_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.TipsAndUpdates,
                                contentDescription = null,
                                tint = AmberWarning,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Place your phone flat, screen down, on a hard surface.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = ObsidianBg.copy(alpha = 0.84f),
                    border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Focus zone placed. Drag to reposition. Pinch to resize. Rotate to align. Place your phone face-down inside to begin.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                    )
                }

                Button(
                    onClick = onStartManually,
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElevatedSurface.copy(alpha = 0.94f),
                        contentColor = TextPrimary
                    ),
                    border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.65f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("start_manually_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = null,
                        tint = ElectricBlue,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Start manually",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun LiveSensorDebugPill(
    rawZ: Float,
    tiltDeg: Int,
    isFaceDown: Boolean,
    holdSeconds: Float,
    onTap: () -> Unit,
    modifier: Modifier = Modifier
) {
    val borderColor = if (isFaceDown) EmeraldSuccess else CrimsonViolation.copy(alpha = 0.8f)

    Surface(
        shape = RoundedCornerShape(50),
        color = ObsidianBg.copy(alpha = 0.86f),
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onTap)
            .testTag("sensor_debug_pill")
    ) {
        val zFormatted = String.format(Locale.US, "%.1f", rawZ)
        val holdFormatted = String.format(Locale.US, "%.1f", holdSeconds)
        val annotated = buildAnnotatedString {
            withStyle(
                SpanStyle(
                    color = if (isFaceDown) EmeraldSuccess else CrimsonViolation,
                    fontWeight = FontWeight.SemiBold
                )
            ) {
                append("z=$zFormatted (${tiltDeg}°) ")
                append(if (isFaceDown) "✓" else "✗ need z<-6")
            }
            withStyle(SpanStyle(color = TextSecondary)) {
                append(" | ")
            }
            withStyle(
                SpanStyle(
                    color = if (holdSeconds > 0f) EmeraldSuccess else TextSecondary,
                    fontWeight = FontWeight.SemiBold
                )
            ) {
                append("Hold ${holdFormatted}s/1.0s")
            }
        }

        Text(
            text = annotated,
            style = MaterialTheme.typography.labelSmall,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp)
        )
    }
}

@Composable
private fun SensorDebugPanel(
    rawX: Float,
    rawY: Float,
    rawZ: Float,
    tiltDeg: Int,
    baselineZ: Float?,
    permissionState: String,
    hasAccelerometer: Boolean,
    recentErrors: List<String>
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = CardSurface.copy(alpha = 0.94f),
        border = BorderStroke(1.dp, CyanAccent.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("sensor_debug_panel")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.BugReport,
                    contentDescription = null,
                    tint = CyanAccent,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "SENSOR DEBUG PANEL (5 taps to toggle)",
                    style = MaterialTheme.typography.labelSmall,
                    color = CyanAccent
                )
            }
            HorizontalDivider(color = SurfaceStroke, modifier = Modifier.padding(vertical = 2.dp))

            val xyzText = String.format(
                Locale.US,
                "Raw x=%.2f  y=%.2f  z=%.2f m/s² | Tilt=%d°",
                rawX, rawY, rawZ, tiltDeg
            )
            Text(text = xyzText, style = MaterialTheme.typography.labelSmall, color = TextPrimary)

            val baseStr = baselineZ?.let { String.format(Locale.US, "%.2f", it) } ?: "Calibrating..."
            Text(
                text = "Face-up baseline z: $baseStr | Accelerometer: $hasAccelerometer",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
            Text(
                text = "Sensor state: $permissionState | In iframe: No (Native Android)",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
            if (recentErrors.isNotEmpty()) {
                HorizontalDivider(color = SurfaceStroke, modifier = Modifier.padding(vertical = 2.dp))
                Text(
                    text = "Last ${recentErrors.size} error(s):",
                    style = MaterialTheme.typography.labelSmall,
                    color = CrimsonViolation
                )
                recentErrors.forEach { err ->
                    Text(
                        text = "• $err",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextPrimary
                    )
                }
            } else {
                Text(
                    text = "Errors caught: 0",
                    style = MaterialTheme.typography.labelSmall,
                    color = EmeraldSuccess
                )
            }
        }
    }
}

@Composable
private fun CameraFeedBackground(
    onCameraError: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    DisposableEffect(lifecycleOwner) {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        val mainExecutor = ContextCompat.getMainExecutor(context)

        cameraProviderFuture.addListener({
            try {
                val cameraProvider = cameraProviderFuture.get()
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }

                val selector = when {
                    cameraProvider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) ->
                        CameraSelector.DEFAULT_BACK_CAMERA
                    cameraProvider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) ->
                        CameraSelector.DEFAULT_FRONT_CAMERA
                    else -> null
                }

                if (selector == null) {
                    onCameraError("No hardware camera found on device.")
                } else {
                    cameraProvider.unbindAll()
                    cameraProvider.bindToLifecycle(
                        lifecycleOwner,
                        selector,
                        preview
                    )
                }
            } catch (t: Throwable) {
                onCameraError("Camera bind error: ${t.message ?: t.javaClass.simpleName}")
            }
        }, mainExecutor)

        onDispose {
            try {
                cameraProviderFuture.get().unbindAll()
            } catch (t: Throwable) {
                onCameraError("Camera stop error: ${t.message ?: t.javaClass.simpleName}")
            }
        }
    }

    AndroidView(
        factory = { previewView },
        modifier = modifier
    )
}

@Composable
private fun OpticalRadarFallbackBackground(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.background(
            Brush.radialGradient(
                colors = listOf(
                    Color(0xFF0E1F3D),
                    ObsidianBg,
                    ObsidianDeep
                )
            )
        )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val step = 72f
            var x = 0f
            while (x < size.width) {
                drawLine(
                    color = ElectricBlue.copy(alpha = 0.09f),
                    start = Offset(x, 0f),
                    end = Offset(x, size.height),
                    strokeWidth = 1f
                )
                x += step
            }
            var y = 0f
            while (y < size.height) {
                drawLine(
                    color = ElectricBlue.copy(alpha = 0.09f),
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1f
                )
                y += step
            }
        }
    }
}
