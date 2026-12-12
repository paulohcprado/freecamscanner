package com.pcestari.freecamscanner.ui.help

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.BurstMode
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.CropFree
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pcestari.freecamscanner.ui.theme.LaserEmerald

private data class HelpTopic(
    val icon: ImageVector,
    val title: String,
    val body: String,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HelpScreen(onBack: () -> Unit) {
    val topics = listOf(
        HelpTopic(
            icon = Icons.Outlined.CropFree,
            title = "1. Captura Inteligente & Enquadramento",
            body = "Posicione o documento sobre uma superfície contrastante e bem iluminada. O motor OpenCV detecta automaticamente os quatro cantos em tempo real e exibe o contorno verde antes mesmo do disparo.",
        ),
        HelpTopic(
            icon = Icons.Outlined.BurstMode,
            title = "2. Modo Lote (Múltiplas Páginas)",
            body = "Alterne para o modo Lote na barra inferior da câmera para digitalizar várias páginas seguidas. Se errar uma página, toque na miniatura no canto inferior esquerdo para desfazer e toque no botão de confirmação para concluir.",
        ),
        HelpTopic(
            icon = Icons.Outlined.AutoFixHigh,
            title = "3. Ajuste Fino & Estúdio Mágico",
            body = "Arraste os quatro vértices para corrigir a perspectiva com precisão. Na revisão, rotacione páginas e alterne entre Documento Mágico, Preto e Branco, Escala de Cinza ou Original de forma não destrutiva.",
        ),
        HelpTopic(
            icon = Icons.Outlined.PictureAsPdf,
            title = "4. Exportação PDF & Compartilhamento",
            body = "Gere arquivos PDF multipágina otimizados diretamente no aparelho e compartilhe via FileProvider seguro com qualquer aplicativo de e-mail, mensageiro ou armazenamento.",
        ),
        HelpTopic(
            icon = Icons.Outlined.Shield,
            title = "5. Privacidade & Security by Design",
            body = "Todo o processamento de imagem (OpenCV nativo) e o banco local (Room) operam 100% offline no dispositivo. Nenhuma foto é enviada para servidores externos, não há rastreamento e apenas a permissão de câmera é solicitada.",
        ),
        HelpTopic(
            icon = Icons.Outlined.Code,
            title = "6. Sobre o Projeto & Licença MIT",
            body = "Desenvolvido por Paulo Henrique Cestari Prado (pcestari.tech) sob licença open-source MIT. Código-fonte e documentação disponíveis em github.com/paulohcprado/freecamscanner.",
        ),
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Guia de Ajuda", fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Voltar")
                    }
                },
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(topics) { topic ->
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = LaserEmerald.copy(alpha = 0.16f),
                                modifier = Modifier.size(36.dp),
                            ) {
                                Icon(
                                    imageVector = topic.icon,
                                    contentDescription = null,
                                    tint = LaserEmerald,
                                    modifier = Modifier.padding(8.dp),
                                )
                            }
                            Spacer(Modifier.size(12.dp))
                            Text(
                                text = topic.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = topic.body,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}