package com.akshi.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.util.Size as CameraSize
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.akshi.app.R
import com.akshi.app.container
import com.akshi.app.scan.Cue
import com.akshi.app.scan.Framing
import com.akshi.app.scan.ScannerViewModel
import com.akshi.app.ui.theme.Akshi
import java.util.concurrent.Executors

/**
 * Home = full-screen scanner. Voice only: no text and no buttons on screen.
 * Gestures: tap = repeat, double tap = more details, long press = voice menu.
 * TalkBack gets the same as custom actions.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ScannerScreen(vm: ScannerViewModel, onMenu: () -> Unit, onNeedPermission: () -> Unit) {
    val context = LocalContext.current
    val c = context.container
    val ui by vm.ui.collectAsState()

    val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    if (!granted) {
        LaunchedEffect(Unit) { onNeedPermission() }
        return
    }

    // Voice answers need the microphone. Ask again here if it was skipped or denied in onboarding.
    val micLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { }
    LaunchedEffect(Unit) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            micLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
    LaunchedEffect(vm) { vm.openMenu.collect { onMenu() } }
    LifecycleResumeEffect(vm) {
        vm.onShown()
        onPauseOrDispose { vm.onHidden() }
    }

    val repeatLabel = stringResource(R.string.action_repeat)
    val detailsLabel = stringResource(R.string.action_details)
    val menuLabel = stringResource(R.string.action_menu)
    val description = stringResource(R.string.scanner_description)

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .semantics {
                contentDescription = description
                customActions = listOf(
                    CustomAccessibilityAction(repeatLabel) { vm.repeat(); true },
                    CustomAccessibilityAction(detailsLabel) { vm.details(); true },
                    CustomAccessibilityAction(menuLabel) { vm.openMenu(); true },
                )
            }
            .combinedClickable(
                onClickLabel = repeatLabel,
                onLongClickLabel = detailsLabel,
                // Reem: double tap opens the menu; press and hold reads more details.
                onDoubleClick = { vm.openMenuGesture() },
                onLongClick = { vm.details() },
                onClick = { vm.repeat() },
            ),
    ) {
        CameraPreview(vm, torch = ui.torch)
        CueOverlay(ui.cue, ui.framing)
    }
}

@Composable
private fun CameraPreview(vm: ScannerViewModel, torch: Boolean) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val executor = remember { Executors.newSingleThreadExecutor() }
    val camera = remember { mutableStateOf<Camera?>(null) }

    LaunchedEffect(torch, camera.value) {
        camera.value?.let { cam -> if (cam.cameraInfo.hasFlashUnit()) cam.cameraControl.enableTorch(torch) }
    }
    DisposableEffect(Unit) {
        onDispose {
            runCatching { ProcessCameraProvider.getInstance(context).get().unbindAll() }
            executor.shutdown()
        }
    }

    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            val view = PreviewView(ctx).apply {
                scaleType = PreviewView.ScaleType.FILL_CENTER
                importantForAccessibility = android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
            val providerFuture = ProcessCameraProvider.getInstance(ctx)
            providerFuture.addListener({
                val provider = providerFuture.get()
                val preview = Preview.Builder().build().also { it.setSurfaceProvider(view.surfaceProvider) }
                val selector = ResolutionSelector.Builder()
                    .setResolutionStrategy(
                        ResolutionStrategy(CameraSize(1280, 720), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)
                    ).build()
                val analysis = ImageAnalysis.Builder()
                    .setResolutionSelector(selector)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                    .also { it.setAnalyzer(executor, vm.analyzer) }
                runCatching {
                    provider.unbindAll()
                    camera.value = provider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
                }
            }, ContextCompat.getMainExecutor(ctx))
            view
        },
    )
}

/** Non-text cues from the design: corner colour, guidance chevrons, coloured edge glow. */
@Composable
private fun CueOverlay(cue: Cue, framing: Framing) {
    val c = Akshi.colors
    val target = when (cue) {
        Cue.SEARCHING -> Color.White
        Cue.GUIDING -> c.caution
        Cue.READING, Cue.NO_ALLERGEN, Cue.SAVED -> c.safe
        Cue.ALLERGEN -> c.allergen
        Cue.MAY_CONTAIN -> c.caution
        Cue.UNCLEAR, Cue.NOT_IDENTIFIED -> Color(0xFFBDBDBD)
        Cue.ASK_BACK_LABEL, Cue.LABEL_CAPTURE, Cue.ASK_FAVOURITE -> c.action
    }
    val color by animateColorAsState(target, tween(250), label = "cue")
    val t = rememberInfiniteTransition(label = "cue")
    val pulse by t.animateFloat(0.35f, 0.9f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "pulse")
    val scan by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1800), RepeatMode.Reverse), label = "scan")

    Canvas(Modifier.fillMaxSize()) {
        val fw = size.width * 0.78f
        val fh = fw * 1.1f
        val left = (size.width - fw) / 2f
        val top = (size.height - fh) / 2f
        val dashed = cue == Cue.NOT_IDENTIFIED

        // Edge glow for alerts.
        if (cue == Cue.ALLERGEN || cue == Cue.MAY_CONTAIN) {
            val edge = size.minDimension * 0.18f
            val glow = color.copy(alpha = pulse)
            drawRect(Brush.verticalGradient(listOf(glow, Color.Transparent), 0f, edge), size = Size(size.width, edge))
            drawRect(
                Brush.verticalGradient(listOf(Color.Transparent, glow), size.height - edge, size.height),
                topLeft = Offset(0f, size.height - edge), size = Size(size.width, edge),
            )
            drawRect(Brush.horizontalGradient(listOf(glow, Color.Transparent), 0f, edge), size = Size(edge, size.height))
            drawRect(
                Brush.horizontalGradient(listOf(Color.Transparent, glow), size.width - edge, size.width),
                topLeft = Offset(size.width - edge, 0f), size = Size(edge, size.height),
            )
        }

        corners(left, top, fw, fh, color, dashed)

        // Scan line while reading the back label.
        if (cue == Cue.LABEL_CAPTURE) {
            val y = top + fh * scan
            drawLine(color, Offset(left + 12f, y), Offset(left + fw - 12f, y), strokeWidth = 6f, cap = StrokeCap.Round)
        }

        // Chevrons point the way to move the phone.
        if (cue == Cue.GUIDING) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val d = fw * 0.5f + 36f
            when (framing) {
                Framing.MOVE_LEFT -> chevron(Offset(left - 4f + 40f, cy), 180f, color)
                Framing.MOVE_RIGHT -> chevron(Offset(left + fw - 40f, cy), 0f, color)
                Framing.MOVE_UP -> chevron(Offset(cx, top + 40f), 270f, color)
                Framing.MOVE_DOWN -> chevron(Offset(cx, top + fh - 40f), 90f, color)
                Framing.CLOSER -> {
                    chevron(Offset(cx - d / 2f, cy), 0f, color); chevron(Offset(cx + d / 2f, cy), 180f, color)
                }
                Framing.FARTHER, Framing.PARTIAL -> {
                    chevron(Offset(cx - d / 3f, cy), 180f, color); chevron(Offset(cx + d / 3f, cy), 0f, color)
                }
                else -> {}
            }
        }
    }
}

private fun DrawScope.corners(left: Float, top: Float, w: Float, h: Float, color: Color, dashed: Boolean) {
    val len = w * 0.16f
    val stroke = Stroke(
        width = 14f, cap = StrokeCap.Round, join = StrokeJoin.Round,
        pathEffect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(18f, 16f)) else null,
    )
    val right = left + w
    val bottom = top + h
    listOf(
        Triple(Offset(left, top + len), Offset(left, top), Offset(left + len, top)),
        Triple(Offset(right - len, top), Offset(right, top), Offset(right, top + len)),
        Triple(Offset(right, bottom - len), Offset(right, bottom), Offset(right - len, bottom)),
        Triple(Offset(left + len, bottom), Offset(left, bottom), Offset(left, bottom - len)),
    ).forEach { (a, b, d) ->
        val p = Path().apply { moveTo(a.x, a.y); lineTo(b.x, b.y); lineTo(d.x, d.y) }
        drawPath(p, Color.Black.copy(alpha = 0.35f), style = Stroke(width = 22f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(p, color, style = stroke)
    }
}

private fun DrawScope.chevron(center: Offset, angleDeg: Float, color: Color) {
    val s = 34f
    val rad = Math.toRadians(angleDeg.toDouble())
    fun rot(x: Float, y: Float) = Offset(
        center.x + (x * Math.cos(rad) - y * Math.sin(rad)).toFloat(),
        center.y + (x * Math.sin(rad) + y * Math.cos(rad)).toFloat(),
    )
    val p = Path().apply {
        val a = rot(-s / 2, -s); moveTo(a.x, a.y)
        val b = rot(s / 2, 0f); lineTo(b.x, b.y)
        val d = rot(-s / 2, s); lineTo(d.x, d.y)
    }
    drawPath(p, Color.Black.copy(alpha = 0.35f), style = Stroke(width = 22f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(p, color, style = Stroke(width = 14f, cap = StrokeCap.Round, join = StrokeJoin.Round))
}
