package com.freecamscanner.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.request.ImageRequest
import com.freecamscanner.R
import java.io.File

@Composable
fun AppLogo(modifier: Modifier = Modifier, markSize: Dp = 40.dp, showTagline: Boolean = true) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Image(
            painter = painterResource(R.drawable.ic_brand_logo),
            contentDescription = "Logotipo Free CamScanner",
            modifier = Modifier.size(markSize),
        )
        Column {
            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(color = MaterialTheme.colorScheme.secondary, fontWeight = FontWeight.Bold)) { append("Free ") }
                    withStyle(SpanStyle(color = MaterialTheme.colorScheme.onBackground, fontWeight = FontWeight.Bold)) { append("CamScanner") }
                },
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (showTagline) {
                Text(
                    text = "DIGITAL PAPER · PRECISION SCAN",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** ImageRequest para arquivos locais com chave de cache atrelada à data de modificação. */
@Composable
fun fileImageRequest(path: String?, sizePx: Int? = null): ImageRequest? {
    if (path == null) return null
    val context = LocalContext.current
    val file = File(path)
    val key = "$path#${file.lastModified()}"
    return ImageRequest.Builder(context)
        .data(file)
        .memoryCacheKey(key)
        .apply { if (sizePx != null) size(sizePx) }
        .crossfade(true)
        .build()
}
