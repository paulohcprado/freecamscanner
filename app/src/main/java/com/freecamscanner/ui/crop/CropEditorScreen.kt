package com.freecamscanner.ui.crop

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.CropFree
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.freecamscanner.appContainer
import com.freecamscanner.ui.theme.LaserEmerald
import com.freecamscanner.vision.NormPoint
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt

private const val MAGNIFIER_ZOOM = 2.5f

@Composable
fun CropEditorScreen(
    pageId: Long,
    isNewDraft: Boolean = false,
    onBack: () -> Unit,
    onDone: (documentId: Long) -> Unit,
) {
    val container = LocalContext.current.appContainer
    val vm: CropViewModel = viewModel(
        key = "crop_$pageId",
        factory = viewModelFactory { initializer { CropViewModel(pageId, container.repository, container.pipeline) } },
    )
    val state by vm.state.collectAsStateWithLifecycle()

    LaunchedEffect(state.savedDocumentId) { state.savedDocumentId?.let(onDone) }

    val handleBack = {
        if (isNewDraft) vm.discardDraft(onBack) else onBack()
    }
    BackHandler(enabled = !state.isSaving) { handleBack() }

    Column(Modifier.fillMaxSize().background(Color(0xFF0F172A))) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = handleBack, enabled = !state.isSaving) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Voltar", tint = Color.White) }
            Column(Modifier.weight(1f)) {
                Text("Ajustar recorte", color = Color.White, style = MaterialTheme.typography.titleMedium)
                Text("Arraste os vÃ©rtices ou as arestas", color = Color.White.copy(alpha = 0.6f), style = MaterialTheme.typography.labelSmall)
            }
        }

        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            val bmp = state.bitmap
            if (bmp == null) {
                CircularProgressIndicator(color = LaserEmerald)
            } else {
                val image = remember(bmp) { bmp.asImageBitmap() }
                CropCanvas(image = image, points = state.points, onPointsChange = vm::updatePoints)
            }
            if (state.isDetecting) CircularProgressIndicator(color = LaserEmerald)
        }

        Row(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton(onClick = vm::autoDetect, enabled = state.page != null, contentPadding = ButtonDefaults.ButtonWithIconContentPadding) {
                Icon(Icons.Outlined.AutoFixHigh, null, tint = LaserEmerald, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(6.dp))
                Text("Auto", color = Color.White)
            }
            OutlinedButton(onClick = vm::selectAll, enabled = state.page != null, contentPadding = ButtonDefaults.ButtonWithIconContentPadding) {
                Icon(Icons.Outlined.CropFree, null, tint = Color.White, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(6.dp))
                Text("Tudo", color = Color.White)
            }
            Spacer(Modifier.weight(1f))
            Button(
                onClick = vm::save,
                enabled = state.page != null && !state.isSaving,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
            ) {
                if (state.isSaving) {
                    CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Rounded.Check, null)
                }
                Spacer(Modifier.size(6.dp))
                Text("Confirmar")
            }
        }
    }
}

@Composable
private fun CropCanvas(
    image: ImageBitmap,
    points: List<NormPoint>,
    onPointsChange: (List<NormPoint>) -> Unit,
) {
    val currentPoints by rememberUpdatedState(points)
    var activeHandle by remember { mutableStateOf<Int?>(null) }
    var touch by remember { mutableStateOf<Offset?>(null) }

    Canvas(
        Modifier
            .fillMaxSize()
            .pointerInput(image) {
                val hitRadius = 44.dp.toPx()
                detectDragGestures(
                    onDragStart = { start ->
                        val rect = fitRect(Size(size.width.toFloat(), size.height.toFloat()), image, 24.dp.toPx())
                        val handles = handlePositions(currentPoints, rect)
                        // vÃ©rtices tÃªm prioridade sobre pontos mÃ©dios
                        val corner = (0..3).minByOrNull { (handles[it] - start).getDistance() }
                            ?.takeIf { (handles[it] - start).getDistance() <= hitRadius }
                        val mid = (4..7).minByOrNull { (handles[it] - start).getDistance() }
                            ?.takeIf { (handles[it] - start).getDistance() <= hitRadius }
                        activeHandle = corner ?: mid
                        touch = activeHandle?.let { handles[it] }
                    },
                    onDrag = { change, drag ->
                        val handle = activeHandle ?: return@detectDragGestures
                        change.consume()
                        val rect = fitRect(Size(size.width.toFloat(), size.height.toFloat()), image, 24.dp.toPx())
                        val newTouch = (touch ?: change.position) + drag
                        touch = newTouch
                        val pts = currentPoints.toMutableList()
                        if (handle < 4) {
                            pts[handle] = toNorm(newTouch, rect)
                        } else {
                            val i = handle - 4
                            val j = (i + 1) % 4
                            val dx = drag.x / rect.width
                            val dy = drag.y / rect.height
                            pts[i] = NormPoint(pts[i].x + dx, pts[i].y + dy).clamped()
                            pts[j] = NormPoint(pts[j].x + dx, pts[j].y + dy).clamped()
                        }
                        onPointsChange(pts)
                    },
                    onDragEnd = { activeHandle = null; touch = null },
                    onDragCancel = { activeHandle = null; touch = null },
                )
            }
    ) {
        val rect = fitRect(size, image, 24.dp.toPx())
        drawImage(
            image = image,
            srcOffset = IntOffset.Zero,
            srcSize = IntSize(image.width, image.height),
            dstOffset = IntOffset(rect.left.roundToInt(), rect.top.roundToInt()),
            dstSize = IntSize(rect.width.roundToInt(), rect.height.roundToInt()),
        )
        val handles = handlePositions(points, rect)
        val quad = Path().apply {
            moveTo(handles[0].x, handles[0].y)
            for (k in 1..3) lineTo(handles[k].x, handles[k].y)
            close()
        }
        // Escurece fora do recorte
        val mask = Path().apply {
            fillType = PathFillType.EvenOdd
            addRect(rect)
            addPath(quad)
        }
        drawPath(mask, Color.Black.copy(alpha = 0.5f))
        drawPath(quad, LaserEmerald, style = Stroke(width = 2.5.dp.toPx()))

        handles.forEachIndexed { idx, p ->
            val active = idx == activeHandle
            if (idx < 4) {
                drawCircle(Color.White, radius = (if (active) 14 else 11).dp.toPx(), center = p)
                drawCircle(LaserEmerald, radius = (if (active) 14 else 11).dp.toPx(), center = p, style = Stroke(3.dp.toPx()))
            } else {
                drawRoundedPill(p, active)
            }
        }

        val handle = activeHandle
        val t = touch
        if (handle != null && t != null) {
            drawMagnifier(image, rect, handles, handles[handle], t)
        }
    }
}

private fun DrawScope.drawRoundedPill(center: Offset, active: Boolean) {
    val r = (if (active) 9 else 7).dp.toPx()
    drawCircle(Color.White.copy(alpha = 0.95f), radius = r, center = center)
    drawCircle(LaserEmerald, radius = r, center = center, style = Stroke(2.dp.toPx()))
}

/** Lupa ampliada (2.5x) desenhada no canto superior oposto ao toque. */
private fun DrawScope.drawMagnifier(
    image: ImageBitmap,
    rect: Rect,
    handles: List<Offset>,
    focus: Offset,
    touch: Offset,
) {
    val radius = 62.dp.toPx()
    val margin = 16.dp.toPx()
    val onLeft = touch.x < size.width / 2f
    val center = Offset(
        x = if (onLeft) size.width - margin - radius else margin + radius,
        y = margin + radius,
    )
    val scale = rect.width / image.width
    val srcSidePx = (2 * radius / MAGNIFIER_ZOOM / scale)
    val ix = (focus.x - rect.left) / scale
    val iy = (focus.y - rect.top) / scale
    val desiredLeft = ix - srcSidePx / 2f
    val desiredTop = iy - srcSidePx / 2f
    val srcW = min(srcSidePx, image.width.toFloat())
    val srcH = min(srcSidePx, image.height.toFloat())
    val left = desiredLeft.coerceIn(0f, image.width - srcW)
    val top = desiredTop.coerceIn(0f, image.height - srcH)
    val dstScale = 2 * radius / srcSidePx
    val dstLeft = center.x - radius + (left - desiredLeft) * dstScale
    val dstTop = center.y - radius + (top - desiredTop) * dstScale

    val circle = Path().apply { addOval(Rect(center, radius)) }
    drawCircle(Color.Black.copy(alpha = 0.35f), radius + 4.dp.toPx(), center + Offset(0f, 3.dp.toPx()))
    clipPath(circle) {
        drawRect(Color(0xFF0F172A), topLeft = center - Offset(radius, radius), size = Size(2 * radius, 2 * radius))
        drawImage(
            image = image,
            srcOffset = IntOffset(left.roundToInt(), top.roundToInt()),
            srcSize = IntSize(srcW.roundToInt().coerceAtLeast(1), srcH.roundToInt().coerceAtLeast(1)),
            dstOffset = IntOffset(dstLeft.roundToInt(), dstTop.roundToInt()),
            dstSize = IntSize((srcW * dstScale).roundToInt(), (srcH * dstScale).roundToInt()),
        )
        // Arestas do recorte ampliadas
        fun map(p: Offset) = center + (p - focus) * MAGNIFIER_ZOOM
        for (k in 0..3) {
            drawLine(LaserEmerald, map(handles[k]), map(handles[(k + 1) % 4]), 2.dp.toPx(), StrokeCap.Round)
        }
        // Mira
        val cross = 10.dp.toPx()
        drawLine(Color.White, center - Offset(cross, 0f), center + Offset(cross, 0f), 1.5.dp.toPx())
        drawLine(Color.White, center - Offset(0f, cross), center + Offset(0f, cross), 1.5.dp.toPx())
    }
    drawCircle(Color.White, radius, center, style = Stroke(3.dp.toPx()))
}

private fun fitRect(container: Size, image: ImageBitmap, padding: Float): Rect {
    val availW = container.width - 2 * padding
    val availH = container.height - 2 * padding
    val scale = min(availW / image.width, availH / image.height)
    val w = image.width * scale
    val h = image.height * scale
    val left = (container.width - w) / 2f
    val top = (container.height - h) / 2f
    return Rect(left, top, left + w, top + h)
}

/** Ãndices 0..3 = vÃ©rtices (TL, TR, BR, BL); 4..7 = pontos mÃ©dios das arestas. */
private fun handlePositions(points: List<NormPoint>, rect: Rect): List<Offset> {
    val corners = points.map { Offset(rect.left + it.x * rect.width, rect.top + it.y * rect.height) }
    val mids = (0..3).map { i -> (corners[i] + corners[(i + 1) % 4]) / 2f }
    return corners + mids
}

private fun toNorm(p: Offset, rect: Rect): NormPoint =
    NormPoint((p.x - rect.left) / rect.width, (p.y - rect.top) / rect.height).clamped()

@Suppress("unused")
private fun Offset.distanceTo(o: Offset) = hypot(x - o.x, y - o.y)
