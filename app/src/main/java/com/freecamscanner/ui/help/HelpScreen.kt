package com.freecamscanner.ui.help

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.CropFree
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.ViewCarousel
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
            title = "1. Captura ou Importação",
            body = "Toque em Digitalizar na tela inicial para abrir a câmera ou no botão da galeria para importar fotos já salvas. O motor OpenCV analisa o enquadramento em tempo real e destaca as 4 bordas do documento em verde.",
        ),
        HelpTopic(
            icon = Icons.Outlined.BurstMode,
            title = "2. Documento Único vs. Múltiplas Páginas (Lote)",
            body = "Em Documento Único, você fotografa uma folha e vai direto para o ajuste fino de recorte. Em Múltiplas Páginas, fotografe várias folhas em sequência, toque na miniatura no canto inferior esquerdo para desfazer a última foto se precisar, e toque no botão azul de confirmação (✓) para processar todo o lote.",
        ),
        HelpTopic(
            icon = Icons.Outlined.Crop,
            title = "3. Ajuste Fino com Lupa 2.5x",
            body = "Arraste os 4 vértices ou os pontos médios das arestas para alinhar exatamente às bordas do papel. Durante o arraste, uma lupa ampliada (2.5x) aparece no canto oposto ao dedo para precisão milimétrica. Use Auto para redetectar ou Tudo para selecionar a foto inteira.",
        ),
        HelpTopic(
            icon = Icons.Outlined.ViewCarousel,
            title = "4. Navegação Multipágina & Reordenação",
            body = "Quando o documento tiver mais de uma página, use o carrossel, as setas do contador \"Página X de Y\" ou a roleta de miniaturas na parte inferior para saltar entre páginas. Toque no ícone de grade no topo para abrir o modo de reordenação: pressione e arraste qualquer página para trocar a ordem.",
        ),
        HelpTopic(
            icon = Icons.Outlined.AutoFixHigh,
            title = "5. Estúdio Mágico (Filtros Não Destrutivos)",
            body = "Escolha entre Cor Mágica (remove sombras preservando assinaturas e carimbos), Doc Limpo (fundo branco uniforme), P&B Nítido (ideal para textos pequenos), Tons de Cinza ou Original. Você pode girar em 90° e aplicar o filtro escolhido a todas as páginas de uma só vez.",
        ),
        HelpTopic(
            icon = Icons.Outlined.PictureAsPdf,
            title = "6. Exportação PDF ou JPG sem Marca d'Água",
            body = "Toque em Exportar para escolher entre PDF Único ou Imagens (JPG) e selecionar a qualidade (Original, Alta, Média ou Baixa) com estimativa de tamanho em KB/MB antes de gerar. Salve diretamente no aparelho ou compartilhe via FileProvider.",
        ),
        HelpTopic(
            icon = Icons.Outlined.Shield,
            title = "7. 100% Offline, Sem Anúncios & Código Aberto",
            body = "O FreeCamScanner nasceu como alternativa livre, sem assinaturas, sem propagandas e sem marca d'água aos apps pagos. Todo processamento ocorre localmente no seu aparelho — sem permissão de internet nem acesso amplo aos arquivos. Código-fonte (MIT) em github.com/paulohcprado/freecamscanner.",
        ),
    )

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Como usar o Free CamScanner", fontWeight = FontWeight.SemiBold) },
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
                .padding(innerPadding)
                .navigationBarsPadding(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(topics) { topic ->
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                modifier = Modifier.size(36.dp),
                            ) {
                                Icon(
                                    imageVector = topic.icon,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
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
