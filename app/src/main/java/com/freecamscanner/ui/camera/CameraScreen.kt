package com.freecamscanner.ui.camera

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FlashAuto
import androidx.compose.material.icons.outlined.FlashOff
import androidx.compose.material.icons.outlined.FlashOn
import androidx.compose.material.icons.outlined.Grid3x3
import androidx.compose.material.icons.outlined.GridOff
import androidx.compose.material.icons.outlined.NoPhotography
import androidx.compose.material.icons.outlined.Undo
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import coil.compose.AsyncImage
import com.freecamscanner.appContainer
import com.freecamscanner.ui.theme.LaserEmerald
import com.freecamscanner.vision.CropPoints
import com.freecamscanner.vision.DocumentEdgeDetector
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

@Composable
fun CameraScreen(
    existingDocumentId: Long?,
    onClose: () -> Unit,
    onSingleCaptured: (documentId: Long, pageId: Long) -> Unit,
    onBatchFinished: (documentId: Long) -> Unit,
) {
    val context = LocalContext.current
    val container = context.appContainer
    val vm: CameraViewModel = viewModel(
        factory = viewModelFactory { initializer { CameraViewModel(container.pipeline, existingDocumentId) } }
    )
    val state by vm.state.collectAsStateWithLifecycle()
    val event by vm.event.collectAsStateWithLifecycle()

    LaunchedEffect(event) {
        when (val e = event) {
            is CameraEvent.SingleDone -> { vm.consumeEvent(); onSingleCaptured(e.documentId, e.pageId) }
            is CameraEvent.BatchDone -> { vm.consumeEvent(); onBatchFinished(e.documentId) }
            null -> Unit
        }
    }

    var hasPermission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { hasPermission = it }
    LaunchedEffect(Unit) { if (!hasPermission) permissionLauncher.launch(Manifest.permission.CAMERA) }

    BackHandler(enabled = state.processing == null) { onClose() }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (hasPermission) {
            CameraContent(state = state, vm = vm, onClose = onClose)
        } else {
            PermissionRequest(onRequest = { permissionLauncher.launch(Manifest.permission.CAMERA) }, onClose = onClose)
        }

        state.processing?.let { (done, total) ->
            Box(Modifier.fillMaxSize().background(Color(0xCC0F172A)), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = LaserEmerald)
                    Spacer(Modifier.height(16.dp))
                    Text("Detectando bordas do documento…", color = Color.White, style = MaterialTheme.typography.titleSmall)
                    Text("${done.coerceAtMost(total)} de $total", color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
private fun CameraContent(state: CameraUiState, vm: CameraViewModel, onClose: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val detector = remember { DocumentEdgeDetector() }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val lastAnalysisMs = remember { AtomicLong(0L) }

    val controller = remember {
        LifecycleCameraController(context).apply {
            setEnabledUseCases(CameraController.IMAGE_CAPTURE or CameraController.IMAGE_ANALYSIS)
            imageCaptureMode = ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY
            imageAnalysisBackpressureStrategy = ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST
        }
    }

    DisposableEffect(controller) {
        val fallbackPoints = CropPoints.fallback()
        controller.setImageAnalysisAnalyzer(analysisExecutor) { imageProxy: ImageProxy ->
            try {
                val now = System.currentTimeMillis()
                if (now - lastAnalysisMs.get() >= 220L) {
                    lastAnalysisMs.set(now)
                    val upright = imageProxyToUprightBitmap(imageProxy)
                    if (upright != null) {
                        try {
                            val fw = upright.width
                            val fh = upright.height
                            val detected = detector.detect(upright)
                            val valid = detected.size == 4 && detected != fallbackPoints
                            vm.updateLiveQuad(if (valid) detected else null, fw, fh)
                        } finally {
                            upright.recycle()
                        }
                    }
                }
            } catch (_: Throwable) {
            } finally {
                imageProxy.close()
            }
        }
        onDispose {
            controller.clearImageAnalysisAnalyzer()
            analysisExecutor.shutdown()
        }
    }

    DisposableEffect(lifecycleOwner) {
        controller.bindToLifecycle(lifecycleOwner)
        onDispose { controller.unbind() }
    }

    LaunchedEffect(state.flash) {
        controller.imageCaptureFlashMode = when (state.flash) {
            FlashSetting.OFF -> ImageCapture.FLASH_MODE_OFF
            FlashSetting.AUTO -> ImageCapture.FLASH_MODE_AUTO
            FlashSetting.ON -> ImageCapture.FLASH_MODE_ON
        }
    }

    fun capture() {
        if (state.isCapturing || state.processing != null) return
        vm.setCapturing(true)
        val dir = File(context.cacheDir, "captures").apply { mkdirs() }
        val file = File(dir, "cap_${System.currentTimeMillis()}.jpg")
        val options = ImageCapture.OutputFileOptions.Builder(file).build()
        controller.takePicture(
            options,
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) = vm.onPhotoCaptured(file)
                override fun onError(exception: ImageCaptureException) = vm.setError("Erro na captura: ${exception.message}")
            },
        )
    }

    Box(Modifier.fillMaxSize()) {
        AndroidView(
            factory = { ctx ->
                PreviewView(ctx).apply {
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                    implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                    this.controller = controller
                }
            },
            modifier = Modifier.fillMaxSize(),
        )

        if (state.showGrid) AlignmentGrid()
        ScanFrameOverlay(liveOverlay = state.liveOverlay)

        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RoundIconButton(onClick = onClose) { Icon(Icons.Outlined.Close, "Fechar", tint = Color.White) }
            Spacer(Modifier.weight(1f))
            Surface(
                color = if (state.liveOverlay != null) LaserEmerald.copy(alpha = 0.92f) else Color(0x880F172A),
                contentColor = if (state.liveOverlay != null) Color(0xFF003731) else Color.White,
                shape = CircleShape,
            ) {
                Text(
                    if (state.liveOverlay != null) "Documento detectado" else "Aponte para o documento",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                )
            }
            Spacer(Modifier.weight(1f))
            RoundIconButton(onClick = vm::toggleGrid) {
                Icon(if (state.showGrid) Icons.Outlined.Grid3x3 else Icons.Outlined.GridOff, "Grade de alinhamento", tint = Color.White)
            }
            Spacer(Modifier.size(8.dp))
            RoundIconButton(onClick = vm::cycleFlash) {
                val (icon, tint) = when (state.flash) {
                    FlashSetting.OFF -> Icons.Outlined.FlashOff to Color.White
                    FlashSetting.AUTO -> Icons.Outlined.FlashAuto to LaserEmerald
                    FlashSetting.ON -> Icons.Outlined.FlashOn to Color(0xFFFFD54F)
                }
                Icon(icon, "Flash", tint = tint)
            }
        }

        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Color(0x990F172A))
                .navigationBarsPadding()
                .padding(top = 14.dp, bottom = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ModeToggle(mode = state.mode, onModeChange = vm::setMode, enabled = state.captured.isEmpty())
            Spacer(Modifier.height(18.dp))
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 28.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Box(Modifier.size(60.dp)) {
                    val last = state.captured.lastOrNull()
                    if (last != null) {
                        AsyncImage(
                            model = last.file,
                            contentDescription = "Última captura",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .border(2.dp, Color.White, RoundedCornerShape(12.dp))
                                .clickable { vm.removeLast() },
                        )
                        Surface(
                            color = LaserEmerald, contentColor = Color(0xFF003731), shape = CircleShape,
                            modifier = Modifier.align(Alignment.TopEnd).offset(x = 6.dp, y = (-6).dp),
                        ) {
                            Text("${state.captured.size}", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp))
                        }
                    }
                }

                ShutterButton(busy = state.isCapturing, onClick = ::capture)

                Box(Modifier.size(60.dp), contentAlignment = Alignment.Center) {
                    if (state.mode == CaptureMode.BATCH && state.captured.isNotEmpty()) {
                        Surface(
                            onClick = { vm.finish() }, shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary, contentColor = Color.White,
                            modifier = Modifier.size(56.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Check, "Concluir lote") }
                        }
                    }
                }
            }
            if (state.mode == CaptureMode.BATCH && state.captured.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Undo, null, tint = Color.White.copy(alpha = 0.6f), modifier = Modifier.size(14.dp))
                    Spacer(Modifier.size(4.dp))
                    Text("Toque na miniatura para desfazer a última foto", color = Color.White.copy(alpha = 0.6f), style = MaterialTheme.typography.labelSmall)
                }
            }
            state.error?.let {
                Spacer(Modifier.height(6.dp))
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

private fun imageProxyToUprightBitmap(imageProxy: ImageProxy): Bitmap? {
    val raw = runCatching { imageProxy.toBitmap() }.getOrNull() ?: return null
    val rotation = imageProxy.imageInfo.rotationDegrees
    if (rotation == 0) return raw
    val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
    return try {
        val rotated = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
        if (rotated !== raw) raw.recycle()
        rotated
    } catch (_: Throwable) {
        raw
    }
}

@Composable
private fun ModeToggle(mode: CaptureMode, onModeChange: (CaptureMode) -> Unit, enabled: Boolean) {
    Row(
        Modifier
            .clip(CircleShape)
            .background(Color(0x66000000))
            .padding(4.dp)
    ) {
        CaptureMode.entries.forEach { m ->
            val selected = m == mode
            Box(
                Modifier
                    .clip(CircleShape)
                    .background(if (selected) Color.White else Color.Transparent)
                    .clickable(enabled = enabled || selected) { onModeChange(m) }
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text(
                    m.label,
                    color = if (selected) Color(0xFF0F172A) else Color.White,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
private fun ShutterButton(busy: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(80.dp)
            .border(4.dp, Color.White, CircleShape)
            .padding(8.dp)
            .clip(CircleShape)
            .background(if (busy) LaserEmerald else Color.White)
            .clickable(enabled = !busy, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (busy) CircularProgressIndicator(color = Color.White, strokeWidth = 3.dp, modifier = Modifier.size(28.dp))
    }
}

@Composable
private fun RoundIconButton(onClick: () -> Unit, content: @Composable () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.clip(CircleShape).background(Color(0x66000000))) { content() }
}

@Composable
private fun AlignmentGrid() {
    Canvas(Modifier.fillMaxSize()) {
        val c = Color.White.copy(alpha = 0.28f)
        for (i in 1..2) {
            val x = size.width * i / 3f
            val y = size.height * i / 3f
            drawLine(c, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1.dp.toPx())
            drawLine(c, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
        }
    }
}

@Composable
private fun ScanFrameOverlay(liveOverlay: LiveQuadOverlay?) {
    val transition = rememberInfiniteTransition(label = "laser")
    val progress by transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2200), RepeatMode.Reverse), label = "laserY",
    )
    Canvas(Modifier.fillMaxSize()) {
        if (liveOverlay != null && liveOverlay.points.size == 4) {
            val projected = CropPoints.projectFillCenter(
                points = liveOverlay.points,
                frameW = liveOverlay.frameWidth,
                frameH = liveOverlay.frameHeight,
                viewW = size.width,
                viewH = size.height,
            )
            val pts = projected.map { Offset(it.x * size.width, it.y * size.height) }
            val path = Path().apply {
                moveTo(pts[0].x, pts[0].y)
                lineTo(pts[1].x, pts[1].y)
                lineTo(pts[2].x, pts[2].y)
                lineTo(pts[3].x, pts[3].y)
                close()
            }
            drawPath(path, color = LaserEmerald.copy(alpha = 0.18f))
            drawPath(
                path,
                color = LaserEmerald,
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
            pts.forEach { cornerPt ->
                drawCircle(color = Color.White, radius = 7.dp.toPx(), center = cornerPt)
                drawCircle(color = LaserEmerald, radius = 4.5.dp.toPx(), center = cornerPt)
            }
        } else {
            val marginX = size.width * 0.08f
            val top = size.height * 0.14f
            val bottom = size.height * 0.74f
            val left = marginX
            val right = size.width - marginX
            val arm = 28.dp.toPx()
            val stroke = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
            val color = Color.White.copy(alpha = 0.9f)
            fun corner(p: Offset, dx: Float, dy: Float) {
                drawLine(color, p, Offset(p.x + dx, p.y), stroke.width, StrokeCap.Round)
                drawLine(color, p, Offset(p.x, p.y + dy), stroke.width, StrokeCap.Round)
            }
            corner(Offset(left, top), arm, arm)
            corner(Offset(right, top), -arm, arm)
            corner(Offset(right, bottom), -arm, -arm)
            corner(Offset(left, bottom), arm, -arm)
            val y = top + (bottom - top) * progress
            drawLine(LaserEmerald.copy(alpha = 0.25f), Offset(left + 8f, y), Offset(right - 8f, y), 10.dp.toPx())
            drawLine(LaserEmerald, Offset(left + 8f, y), Offset(right - 8f, y), 2.dp.toPx())
        }
    }
}

@Composable
private fun PermissionRequest(onRequest: () -> Unit, onClose: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Outlined.NoPhotography, null, tint = Color.White, modifier = Modifier.size(64.dp))
        Spacer(Modifier.height(16.dp))
        Text("Permissão da câmera necessária", color = Color.White, style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(8.dp))
        Text(
            "A câmera é usada apenas para digitalizar documentos. Nada sai do seu aparelho.",
            color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.bodyMedium,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = onRequest) { Text("Permitir câmera") }
        Spacer(Modifier.height(8.dp))
        androidx.compose.material3.TextButton(onClick = onClose) { Text("Voltar", color = Color.White) }
    }
}
