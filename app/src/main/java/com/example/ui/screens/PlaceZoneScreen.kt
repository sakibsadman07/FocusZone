package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.TipsAndUpdates
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import com.example.ui.theme.CrimsonViolation
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElevatedSurface
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianDeep
import com.example.ui.theme.SurfaceStroke
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.roundToInt

@Composable
fun PlaceZoneScreen(
    zoneTransform: ZoneTransform,
    telemetry: SensorTelemetry,
    faceDownHoldSeconds: Float,
    showPlacementHint: Boolean,
    simulateFaceDown: Boolean,
    cameraAvailable: Boolean,
    onTransformGesture: (Float, Float, Float, Float) -> Unit,
    onResetZone: () -> Unit,
    onStartManually: () -> Unit,
    onCameraLuma: (Float) -> Unit,
    onCameraUnavailable: () -> Unit,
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
    val effectiveStill = simulateFaceDown || telemetry.isStill
    val effectiveTilt = if (simulateFaceDown) 180 else telemetry.tiltDeg.roundToInt()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianDeep)
    ) {
        if (hasCameraPermission && cameraAvailable) {
            CameraFeedBackground(
                onLumaMeasured = onCameraLuma,
                onCameraError = onCameraUnavailable,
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
                isFaceDownReady = effectiveFaceDown && effectiveStill,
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
                verticalArrangement = Arrangement.spacedBy(10.dp),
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
                        tiltDeg = effectiveTilt,
                        isFaceDown = effectiveFaceDown,
                        isStill = effectiveStill,
                        holdSeconds = faceDownHoldSeconds,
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

                AnimatedVisibility(
                    visible = showPlacementHint,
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
    tiltDeg: Int,
    isFaceDown: Boolean,
    isStill: Boolean,
    holdSeconds: Float,
    modifier: Modifier = Modifier
) {
    val allPassing = isFaceDown && isStill
    val borderColor = when {
        allPassing -> EmeraldSuccess
        isFaceDown || isStill -> AmberWarning.copy(alpha = 0.7f)
        else -> CrimsonViolation.copy(alpha = 0.8f)
    }

    Surface(
        shape = RoundedCornerShape(50),
        color = ObsidianBg.copy(alpha = 0.86f),
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier.testTag("sensor_debug_pill")
    ) {
        val holdFormatted = String.format(Locale.US, "%.1f", holdSeconds)
        val annotated = buildAnnotatedString {
            withStyle(SpanStyle(color = if (isFaceDown) EmeraldSuccess else CrimsonViolation, fontWeight = FontWeight.SemiBold)) {
                append("Tilt ${tiltDeg}° ")
                append(if (isFaceDown) "✓" else "✗ need 140°+")
            }
            withStyle(SpanStyle(color = TextSecondary)) {
                append(" | ")
            }
            withStyle(SpanStyle(color = if (isStill) EmeraldSuccess else CrimsonViolation, fontWeight = FontWeight.SemiBold)) {
                append("Still ")
                append(if (isStill) "✓" else "✗")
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
                append("Hold ${holdFormatted}s/1.5s")
            }
        }

        Text(
            text = annotated,
            style = MaterialTheme.typography.labelSmall,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 9.dp)
        )
    }
}

@Composable
private fun CameraFeedBackground(
    onLumaMeasured: (Float) -> Unit,
    onCameraError: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }

    DisposableEffect(lifecycleOwner) {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        val mainExecutor = ContextCompat.getMainExecutor(context)

        cameraProviderFuture.addListener({
            try {
                val cameraProvider = cameraProviderFuture.get()
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                val imageAnalysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                    .also { analysis ->
                        analysis.setAnalyzer(analysisExecutor) { imageProxy ->
                            try {
                                val buffer = imageProxy.planes.firstOrNull()?.buffer
                                if (buffer != null) {
                                    buffer.rewind()
                                    var sum = 0L
                                    var count = 0
                                    val step = 16
                                    var idx = 0
                                    val limit = buffer.remaining()
                                    while (idx < limit) {
                                        sum += (buffer.get(idx).toInt() and 0xFF)
                                        count++
                                        idx += step
                                    }
                                    if (count > 0) {
                                        onLumaMeasured(sum.toFloat() / count)
                                    }
                                }
                            } finally {
                                imageProxy.close()
                            }
                        }
                    }

                val selector = when {
                    cameraProvider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) ->
                        CameraSelector.DEFAULT_BACK_CAMERA
                    cameraProvider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) ->
                        CameraSelector.DEFAULT_FRONT_CAMERA
                    else -> null
                }

                if (selector == null) {
                    onCameraError()
                } else {
                    cameraProvider.unbindAll()
                    cameraProvider.bindToLifecycle(
                        lifecycleOwner,
                        selector,
                        preview,
                        imageAnalysis
                    )
                }
            } catch (_: Throwable) {
                onCameraError()
            }
        }, mainExecutor)

        onDispose {
            try {
                cameraProviderFuture.get().unbindAll()
            } catch (_: Throwable) {
            }
            analysisExecutor.shutdown()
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
        Text(
            text = "Camera feed off • Accelerometer active",
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(top = 74.dp)
        )
    }
}
