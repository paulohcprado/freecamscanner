package com.pcestari.freecamscanner.ui.export

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.pcestari.freecamscanner.domain.export.ExportFormat
import com.pcestari.freecamscanner.domain.export.ExportSizeEstimator
import com.pcestari.freecamscanner.domain.export.QualityPreset
import com.pcestari.freecamscanner.ui.studio.ExportUiState
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ExportBottomSheet(
    state: ExportUiState,
    pageCount: Int,
    onDismiss: () -> Unit,
    onFormatChange: (ExportFormat) -> Unit,
    onPresetChange: (QualityPreset) -> Unit,
    onFileNameChange: (String) -> Unit,
    onExport: (saveToDevice: Boolean) -> Unit,
    onResultConsumed: () -> Unit,
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var pendingPdf by remember { mutableStateOf<File?>(null) }

    val saveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri: Uri? ->
        val src = pendingPdf
        if (uri != null && src != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out -> src.inputStream().use { it.copyTo(out) } }
            }.onSuccess { Toast.makeText(context, "PDF salvo com sucesso", Toast.LENGTH_SHORT).show() }
                .onFailure { Toast.makeText(context, "Falha ao salvar: ${it.message}", Toast.LENGTH_LONG).show() }
        }
        pendingPdf = null
    }

    LaunchedEffect(state.result) {
        val result = state.result ?: return@LaunchedEffect
        onResultConsumed()
        if (result.files.isEmpty()) return@LaunchedEffect
        if (result.saveToDevice && result.format == ExportFormat.PDF) {
            pendingPdf = result.files.first()
            saveLauncher.launch(result.files.first().name)
        } else {
            shareFiles(context, result.files, result.format)
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = MaterialTheme.colorScheme.surface) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("Exportar documento", style = MaterialTheme.typography.titleLarge)
            Text("$pageCount página(s) · processamento 100% offline", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                ExportFormat.entries.forEachIndexed { index, format ->
                    SegmentedButton(
                        selected = state.format == format,
                        onClick = { onFormatChange(format) },
                        shape = SegmentedButtonDefaults.itemShape(index, ExportFormat.entries.size),
                        icon = {
                            Icon(
                                if (format == ExportFormat.PDF) Icons.Outlined.PictureAsPdf else Icons.Outlined.Image,
                                null, modifier = Modifier.size(18.dp),
                            )
                        },
                    ) { Text(format.label) }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Qualidade", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                if (!state.estimatesMeasured) {
                    CircularProgressIndicator(Modifier.size(12.dp), strokeWidth = 1.5.dp)
                    Spacer(Modifier.size(6.dp))
                    Text("calculando…", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                QualityPreset.entries.forEach { preset ->
                    val bytes = state.estimates[preset]
                    FilterChip(
                        selected = state.preset == preset,
                        onClick = { onPresetChange(preset) },
                        label = {
                            Column(Modifier.padding(vertical = 6.dp)) {
                                Text(preset.label, fontWeight = FontWeight.SemiBold)
                                Text(
                                    if (bytes != null) "≈ ${ExportSizeEstimator.formatSize(bytes)}" else "—",
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    )
                }
            }

            OutlinedTextField(
                value = state.fileName,
                onValueChange = onFileNameChange,
                label = { Text("Nome do arquivo") },
                suffix = { Text(if (state.format == ExportFormat.PDF) ".pdf" else "_NN.jpg") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(2.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (state.format == ExportFormat.PDF) {
                    OutlinedButton(
                        onClick = { onExport(true) },
                        enabled = !state.isExporting && pageCount > 0,
                        modifier = Modifier.weight(1f).height(52.dp),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(Icons.Outlined.Download, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Salvar")
                    }
                }
                Button(
                    onClick = { onExport(false) },
                    enabled = !state.isExporting && pageCount > 0,
                    modifier = Modifier.weight(1f).height(52.dp),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    if (state.isExporting) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                    } else {
                        Icon(Icons.Outlined.Share, null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.size(6.dp))
                    Text("Compartilhar")
                }
            }
        }
    }
}

private fun shareFiles(context: Context, files: List<File>, format: ExportFormat) {
    val authority = "${context.packageName}.fileprovider"
    val uris = files.map { FileProvider.getUriForFile(context, authority, it) }
    val mime = if (format == ExportFormat.PDF) "application/pdf" else "image/jpeg"
    val intent = if (uris.size == 1) {
        Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uris.first())
        }
    } else {
        Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = mime
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
        }
    }
    intent.clipData = ClipData.newRawUri(files.first().name, uris.first()).apply {
        uris.drop(1).forEach { addItem(ClipData.Item(it)) }
    }
    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    val total = ExportSizeEstimator.formatSize(files.sumOf { it.length() })
    context.startActivity(Intent.createChooser(intent, "Compartilhar (${files.size} arquivo(s), $total)"))
}
