package com.freecamscanner.ui.studio

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AddAPhoto
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.DragIndicator
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material.icons.outlined.RotateRight
import androidx.compose.material.icons.outlined.Swipe
import androidx.compose.material.icons.outlined.ViewCarousel
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import coil.compose.AsyncImage
import com.freecamscanner.appContainer
import com.freecamscanner.data.local.PageEntity
import com.freecamscanner.domain.model.FilterType
import com.freecamscanner.ui.components.fileImageRequest
import com.freecamscanner.ui.export.ExportBottomSheet
import com.freecamscanner.ui.theme.LaserEmerald
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue

@Composable
fun StudioReviewScreen(
    documentId: Long,
    onBack: () -> Unit,
    onEditCrop: (pageId: Long) -> Unit,
    onAddFromCamera: () -> Unit,
) {
    val container = LocalContext.current.appContainer
    val vm: StudioViewModel = viewModel(
        key = "studio_$documentId",
        factory = viewModelFactory {
            initializer {
                StudioViewModel(documentId, container.repository, container.pipeline, container.exporter, container.storage)
            }
        },
    )
    val document by vm.document.collectAsStateWithLifecycle()
    val pages by vm.pages.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val previews by vm.previews.collectAsStateWithLifecycle()
    val exportState by vm.export.collectAsStateWithLifecycle()

    var reorderMode by remember { mutableStateOf(false) }
    var showExport by remember { mutableStateOf(false) }
    var showRename by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf<PageEntity?>(null) }

    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(pageCount = { pages.size })
    val rouletteState = rememberLazyListState()
    val activeIndex = pagerState.currentPage.coerceIn(0, (pages.size - 1).coerceAtLeast(0))
    val current = pages.getOrNull(activeIndex)

    LaunchedEffect(current?.id, current?.cropPointsJson, current?.rotationDegrees) {
        current?.let(vm::loadPreviews)
    }

    // Sincroniza a roleta de miniaturas quando o usuário desliza o pager
    LaunchedEffect(activeIndex, pages.size) {
        if (pages.size > 1 && activeIndex in pages.indices) {
            rouletteState.animateScrollToItem(activeIndex)
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(maxItems = 50)
    ) { uris -> vm.importFromGallery(uris) }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        // ---------- Top bar ----------
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Voltar") }
            Column(Modifier.weight(1f).clickable { showRename = true }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        document?.title ?: "Documento",
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(4.dp))
                    Icon(Icons.Outlined.Edit, "Renomear", modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(
                    if (pages.isEmpty()) "Sem páginas" else "Página ${activeIndex + 1} de ${pages.size}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = { reorderMode = !reorderMode }) {
                Icon(if (reorderMode) Icons.Outlined.ViewCarousel else Icons.Outlined.GridView, "Reordenar páginas")
            }
            Button(
                onClick = { vm.openExport(); showExport = true },
                enabled = pages.isNotEmpty(),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 14.dp),
                modifier = Modifier.padding(end = 8.dp),
            ) {
                Icon(Icons.Outlined.IosShare, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Exportar")
            }
        }

        busy?.let { b ->
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
                Text(
                    if (b.total > 0) "${b.message} ${b.done.coerceAtMost(b.total)}/${b.total}" else b.message,
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary,
                )
                Spacer(Modifier.height(4.dp))
                if (b.total > 0) {
                    LinearProgressIndicator(progress = { b.done / b.total.toFloat() }, modifier = Modifier.fillMaxWidth().clip(CircleShape), color = MaterialTheme.colorScheme.secondary)
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth().clip(CircleShape), color = MaterialTheme.colorScheme.secondary)
                }
            }
        }

        if (reorderMode) {
            ReorderGrid(
                pages = pages,
                modifier = Modifier.weight(1f),
                onCommit = vm::reorder,
                onDelete = { confirmDelete = it },
                onSelectPage = { index ->
                    reorderMode = false
                    scope.launch { pagerState.scrollToPage(index) }
                },
            )
        } else {
            // ---------- Carrossel de páginas com rolagem explícita ----------
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (pages.isEmpty()) {
                    Text("Adicione páginas pela câmera ou galeria", modifier = Modifier.align(Alignment.Center), color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    HorizontalPager(
                        state = pagerState,
                        contentPadding = PaddingValues(horizontal = if (pages.size > 1) 42.dp else 24.dp, vertical = 8.dp),
                        pageSpacing = 12.dp,
                        modifier = Modifier.fillMaxSize(),
                        key = { idx -> pages.getOrNull(idx)?.id ?: idx },
                    ) { index ->
                        val page = pages.getOrNull(index) ?: return@HorizontalPager
                        val pageOffset = ((pagerState.currentPage - index) + pagerState.currentPageOffsetFraction).absoluteValue
                        val scale = lerp(0.92f, 1f, 1f - pageOffset.coerceIn(0f, 1f))
                        val alpha = lerp(0.68f, 1f, 1f - pageOffset.coerceIn(0f, 1f))
                        Box(
                            Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = scale
                                    scaleY = scale
                                    this.alpha = alpha
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            AsyncImage(
                                model = fileImageRequest(page.processedImagePath, sizePx = 1600),
                                contentDescription = "Página ${index + 1}",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .shadow(10.dp, RoundedCornerShape(8.dp))
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color.White),
                            )
                        }
                    }

                    // Contador fixo visível "Página X de Y" + setas de navegação explícitas
                    PageNavigationPill(
                        currentIndex = activeIndex,
                        totalPages = pages.size,
                        onPrev = {
                            if (activeIndex > 0) scope.launch { pagerState.animateScrollToPage(activeIndex - 1) }
                        },
                        onNext = {
                            if (activeIndex < pages.lastIndex) scope.launch { pagerState.animateScrollToPage(activeIndex + 1) }
                        },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 12.dp),
                    )
                }
            }

            // ---------- Roleta explícita de miniaturas (visível quando há 2+ páginas) ----------
            if (pages.size > 1) {
                ThumbnailRoulette(
                    pages = pages,
                    activeIndex = activeIndex,
                    listState = rouletteState,
                    onSelectPage = { index ->
                        scope.launch { pagerState.animateScrollToPage(index) }
                    },
                )
            }

            // ---------- Ações da página ----------
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                ToolAction(Icons.Outlined.Crop, "Recortar", enabled = current != null && busy == null) { current?.let { onEditCrop(it.id) } }
                ToolAction(Icons.Outlined.RotateRight, "Girar 90°", enabled = current != null && busy == null) { current?.let(vm::rotate) }
                ToolAction(Icons.Outlined.AddAPhoto, "Câmera", enabled = busy == null, onClick = onAddFromCamera)
                ToolAction(Icons.Outlined.AddPhotoAlternate, "Galeria", enabled = busy == null) {
                    galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
                ToolAction(Icons.Outlined.Delete, "Excluir", enabled = current != null && busy == null) { confirmDelete = current }
            }
        }

        // ---------- Estúdio Mágico ----------
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
        ) {
            Column(Modifier.navigationBarsPadding().padding(top = 12.dp, bottom = 12.dp)) {
                Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("ESTÚDIO MÁGICO", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary, modifier = Modifier.weight(1f))
                    FilledTonalButton(
                        onClick = { current?.let { vm.applyFilterToAll(FilterType.fromName(it.filterType)) } },
                        enabled = current != null && busy == null && pages.size > 1,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.height(34.dp),
                    ) {
                        Icon(Icons.Outlined.DoneAll, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Aplicar filtro a todas as páginas", style = MaterialTheme.typography.labelMedium)
                    }
                }
                Spacer(Modifier.height(10.dp))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(FilterType.entries) { filter ->
                        val selected = current?.filterType == filter.name
                        FilterThumb(
                            filter = filter,
                            preview = previews[filter],
                            selected = selected,
                            enabled = current != null && busy == null,
                            onClick = { current?.let { if (!selected) vm.applyFilter(it, filter) } },
                        )
                    }
                }
            }
        }
    }

    if (showExport) {
        ExportBottomSheet(
            state = exportState,
            pageCount = pages.size,
            onDismiss = { showExport = false },
            onFormatChange = vm::setFormat,
            onPresetChange = vm::setPreset,
            onFileNameChange = vm::setFileName,
            onExport = vm::runExport,
            onResultConsumed = vm::consumeExportResult,
        )
    }

    if (showRename) {
        var text by remember { mutableStateOf(document?.title ?: "") }
        AlertDialog(
            onDismissRequest = { showRename = false },
            title = { Text("Renomear documento") },
            text = { OutlinedTextField(value = text, onValueChange = { text = it }, singleLine = true) },
            confirmButton = { TextButton(enabled = text.isNotBlank(), onClick = { vm.rename(text); showRename = false }) { Text("Salvar") } },
            dismissButton = { TextButton(onClick = { showRename = false }) { Text("Cancelar") } },
        )
    }

    confirmDelete?.let { page ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Excluir página ${page.pageIndex + 1}?") },
            text = { Text("A imagem original e a processada serão removidas.") },
            confirmButton = {
                TextButton(onClick = { vm.deletePage(page); confirmDelete = null }) { Text("Excluir", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Cancelar") } },
        )
    }
}

@Composable
private fun PageNavigationPill(
    currentIndex: Int,
    totalPages: Int,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = Color(0xD90F172A),
        contentColor = Color.White,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
        shadowElevation = 6.dp,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = if (totalPages > 1) 4.dp else 14.dp, vertical = 2.dp),
        ) {
            if (totalPages > 1) {
                IconButton(
                    onClick = onPrev,
                    enabled = currentIndex > 0,
                    modifier = Modifier.size(30.dp),
                ) {
                    Icon(
                        Icons.Outlined.ChevronLeft,
                        contentDescription = "Página anterior",
                        tint = if (currentIndex > 0) Color.White else Color.White.copy(alpha = 0.3f),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Text(
                text = "Página ${currentIndex + 1} de $totalPages",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
            )
            if (totalPages > 1) {
                IconButton(
                    onClick = onNext,
                    enabled = currentIndex < totalPages - 1,
                    modifier = Modifier.size(30.dp),
                ) {
                    Icon(
                        Icons.Outlined.ChevronRight,
                        contentDescription = "Próxima página",
                        tint = if (currentIndex < totalPages - 1) Color.White else Color.White.copy(alpha = 0.3f),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ThumbnailRoulette(
    pages: List<PageEntity>,
    activeIndex: Int,
    listState: androidx.compose.foundation.lazy.LazyListState,
    onSelectPage: (Int) -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 2.dp, bottom = 4.dp),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Outlined.Swipe,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(14.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                "Deslize ou toque na miniatura (${pages.size} páginas)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        LazyRow(
            state = listState,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(pages, key = { _, p -> p.id }) { index, page ->
                val selected = index == activeIndex
                Box(
                    Modifier
                        .size(width = 48.dp, height = 64.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .border(
                            width = if (selected) 2.5.dp else 1.dp,
                            color = if (selected) LaserEmerald else MaterialTheme.colorScheme.outlineVariant,
                            shape = RoundedCornerShape(8.dp),
                        )
                        .background(Color.White)
                        .clickable { onSelectPage(index) },
                ) {
                    AsyncImage(
                        model = fileImageRequest(page.processedImagePath, sizePx = 200),
                        contentDescription = "Miniatura página ${index + 1}",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Surface(
                        color = if (selected) LaserEmerald else Color(0xB30F172A),
                        contentColor = if (selected) Color(0xFF003731) else Color.White,
                        shape = RoundedCornerShape(topStart = 6.dp),
                        modifier = Modifier.align(Alignment.BottomEnd),
                    ) {
                        Text(
                            text = "${index + 1}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolAction(icon: ImageVector, label: String, enabled: Boolean = true, onClick: () -> Unit) {
    Column(
        Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val tint = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
        Icon(icon, label, tint = tint)
        Spacer(Modifier.height(2.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = tint)
    }
}

@Composable
private fun FilterThumb(
    filter: FilterType,
    preview: android.graphics.Bitmap?,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val borderColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    Column(
        Modifier
            .width(76.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(width = 72.dp, height = 88.dp)
                .clip(RoundedCornerShape(12.dp))
                .border(if (selected) 2.5.dp else 1.dp, borderColor, RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            if (preview != null) {
                val img = remember(preview) { preview.asImageBitmap() }
                Image(img, filter.label, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            filter.label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Grade de reordenação: pressione e segure uma página e arraste para a nova posição, ou toque para abrir. */
@Composable
private fun ReorderGrid(
    pages: List<PageEntity>,
    modifier: Modifier,
    onCommit: (List<Long>) -> Unit,
    onDelete: (PageEntity) -> Unit,
    onSelectPage: (Int) -> Unit,
) {
    val items = remember { mutableStateListOf<PageEntity>() }
    var draggingId by remember { mutableStateOf<Long?>(null) }
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    val gridState = rememberLazyGridState()

    LaunchedEffect(pages) {
        if (draggingId == null) {
            items.clear(); items.addAll(pages)
        }
    }

    Column(modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.DragIndicator, null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Pressione e arraste para reordenar · toque para abrir", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Adaptive(104.dp),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = { pos ->
                            gridState.layoutInfo.visibleItemsInfo.firstOrNull { info ->
                                pos.x.toInt() in info.offset.x..(info.offset.x + info.size.width) &&
                                    pos.y.toInt() in info.offset.y..(info.offset.y + info.size.height)
                            }?.let { info ->
                                draggingId = items.getOrNull(info.index)?.id
                                dragOffset = Offset.Zero
                            }
                        },
                        onDrag = { change, amount ->
                            val id = draggingId ?: return@detectDragGesturesAfterLongPress
                            change.consume()
                            dragOffset += amount
                            val fromIndex = items.indexOfFirst { it.id == id }
                            val fromInfo = gridState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == fromIndex } ?: return@detectDragGesturesAfterLongPress
                            val center = Offset(
                                fromInfo.offset.x + fromInfo.size.width / 2f + dragOffset.x,
                                fromInfo.offset.y + fromInfo.size.height / 2f + dragOffset.y,
                            )
                            val target = gridState.layoutInfo.visibleItemsInfo.firstOrNull { info ->
                                center.x.toInt() in info.offset.x..(info.offset.x + info.size.width) &&
                                    center.y.toInt() in info.offset.y..(info.offset.y + info.size.height)
                            }
                            if (target != null && target.index != fromIndex && target.index in items.indices) {
                                val moved = items.removeAt(fromIndex)
                                items.add(target.index, moved)
                                // compensa o deslocamento para o item continuar sob o dedo
                                dragOffset += Offset(
                                    (fromInfo.offset.x - target.offset.x).toFloat(),
                                    (fromInfo.offset.y - target.offset.y).toFloat(),
                                )
                            }
                        },
                        onDragEnd = {
                            draggingId = null; dragOffset = Offset.Zero
                            onCommit(items.map { it.id })
                        },
                        onDragCancel = { draggingId = null; dragOffset = Offset.Zero },
                    )
                },
        ) {
            itemsIndexed(items, key = { _, p -> p.id }) { index, page ->
                val dragging = page.id == draggingId
                Box(
                    Modifier
                        .then(if (dragging) Modifier.zIndex(1f) else Modifier.animateItem())
                        .graphicsLayer {
                            if (dragging) {
                                translationX = dragOffset.x
                                translationY = dragOffset.y
                                scaleX = 1.06f; scaleY = 1.06f
                                shadowElevation = 16f
                            }
                        }
                ) {
                    Column {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .aspectRatio(0.72f)
                                .clip(RoundedCornerShape(10.dp))
                                .border(
                                    if (dragging) 2.dp else 1.dp,
                                    if (dragging) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outlineVariant,
                                    RoundedCornerShape(10.dp),
                                )
                                .background(Color.White)
                                .clickable(enabled = draggingId == null) { onSelectPage(index) }
                        ) {
                            AsyncImage(
                                model = fileImageRequest(page.processedImagePath, sizePx = 360),
                                contentDescription = "Página ${index + 1}",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                            Surface(
                                color = MaterialTheme.colorScheme.primary, contentColor = Color.White,
                                shape = RoundedCornerShape(bottomEnd = 10.dp),
                                modifier = Modifier.align(Alignment.TopStart),
                            ) {
                                Text("${index + 1}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                            }
                            Surface(
                                onClick = { onDelete(page) },
                                color = Color(0xAA0F172A), contentColor = Color.White, shape = CircleShape,
                                modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(28.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Delete, "Excluir", modifier = Modifier.size(16.dp)) }
                            }
                        }
                    }
                }
            }
        }
    }
}
