Set-Location "C:\Scanner"
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8

$etapas = @(
    @{
        Titulo = "Etapa 2B - Conectar CameraScreen.kt ao DocumentEdgeDetector"
        ArquivoAlvo = "app/src/main/java/com/pcestari/freecamscanner/ui/CameraScreen.kt"
        Prompt = 'Edite APENAS o arquivo @app/src/main/java/com/pcestari/freecamscanner/ui/CameraScreen.kt usando replace_in_file (nao leia outros arquivos): conecte o ImageAnalysis do CameraX (intervalo de ~250ms) ao DocumentEdgeDetector para desenhar o poligono em tempo real sobre o documento na pre-visualizacao e enviar os pontos detectados para o CropEditorScreen ao capturar. Rode ./gradlew assembleDebug para validar.'
    },
    @{
        Titulo = "Etapa 2C - Refino OpenCV (bilateralFilter + MORPH_CLOSE + Canny duplo)"
        ArquivoAlvo = "app/src/main/java/com/pcestari/freecamscanner/vision/DocumentEdgeDetector.kt"
        Prompt = 'Edite APENAS o arquivo @app/src/main/java/com/pcestari/freecamscanner/vision/DocumentEdgeDetector.kt usando replace_in_file (nao leia outros arquivos): na funcao detectInternal, adicione apos o GaussianBlur: bilateralFilter + morphologyEx (MORPH_CLOSE com kernel 5x5) e teste multiplos thresholds no Canny (50/150 e 75/200) com dilatacao, mantendo a faixa de area entre 10% e 95% e liberando todos os Mat com .release(). Rode ./gradlew assembleDebug para validar.'
    },
    @{
        Titulo = "Etapa 3 - Correcao de Alinhamento de 16 KB (Gradle / NDK / OpenCV)"
        ArquivoAlvo = "app/build.gradle.kts"
        Prompt = 'Leia APENAS @gradle/libs.versions.toml e @app/build.gradle.kts e corrija a compatibilidade de paginas de 16 KB (Android 15+): atualize AGP para 8.7.3+ (ou versao 8.7+ compativel no cache), NDK para r27+ (ndkVersion = "27.2.12479018" ou superior local), CameraX para 1.4.1+, androidx.graphics:graphics-path para 1.0.1+ e OpenCV para org.opencv:opencv:4.11.0 (ou 4.12.0). Garanta packaging { jniLibs { useLegacyPackaging = false } } e ndk { abiFilters += listOf("arm64-v8a") }. Rode ./gradlew assembleDebug para validar.'
    },
    @{
        Titulo = "Etapa 4A - Roleta de Miniaturas e Contador Pagina X de Y"
        ArquivoAlvo = "app/src/main/java/com/pcestari/freecamscanner/ui/StudioReviewScreen.kt"
        Prompt = 'Edite APENAS o arquivo @app/src/main/java/com/pcestari/freecamscanner/ui/StudioReviewScreen.kt usando replace_in_file (nao leia outros arquivos): adicione um indicador fixo no formato "Pagina X de Y" sincronizado com o pager da imagem e, na parte inferior (acima dos botoes de filtro), uma roleta horizontal de miniaturas clicaveis (LazyRow) com todas as paginas, numero da pagina, borda destacada na pagina atual e navegacao sincronizada. Rode ./gradlew assembleDebug para validar.'
    },
    @{
        Titulo = "Etapa 4B - Botao de Ajuda (?) e Guia Passo a Passo"
        ArquivoAlvo = "app/src/main/java/com/pcestari/freecamscanner/ui/HomeScreen.kt"
        Prompt = 'Edite APENAS @app/src/main/java/com/pcestari/freecamscanner/ui/HomeScreen.kt (criando HelpBottomSheet.kt na mesma pasta ui/ se necessario): adicione um botao de Ajuda (?) no cabecalho que abre um ModalBottomSheet com guia passo a passo ilustrado (1. Capturar documento unico/lote ou importar da galeria; 2. Ajustar cantos com a lupa; 3. Aplicar filtros do Estudio Magico em lote; 4. Reordenar e exportar em PDF ou JPG). Rode ./gradlew assembleDebug para validar.'
    },
    @{
        Titulo = "Etapa 5 - Atualizar Documentacao Interna e README.md"
        ArquivoAlvo = "README.md"
        Prompt = 'Leia apenas @freecamscanner-documentacao-completa.txt: 1. Atualize @freecamscanner-documentacao-completa.txt usando replace_in_file marcando todo o backlog como concluido. 2. Crie @README.md na raiz C:\Scanner\README.md para o GitHub (apresentacao do Free CamScanner com.pcestari.freecamscanner, 100% offline, funcionalidades, arquitetura MVVM + Clean Architecture, compatibilidade 16 KB Android 15+ e guia de build/ADB). /no_think'
    }
)

foreach ($etapa in $etapas) {
    $aprovado = $false
    while (-not $aprovado) {
        Write-Host "`n==========================================================" -ForegroundColor Cyan
        Write-Host " $($etapa.Titulo)" -ForegroundColor Yellow
        Write-Host " Alvo esperado: $($etapa.ArquivoAlvo)" -ForegroundColor Gray
        Write-Host "==========================================================" -ForegroundColor Cyan

        Set-Clipboard -Value $etapa.Prompt
        Write-Host "[OK] Prompt copiado para o Ctrl+V!" -ForegroundColor Green
        Write-Host "1. No Cline, clique em '+' (New Task) para zerar os 12.3k tokens."
        Write-Host "2. Cole (Ctrl+V), envie e aguarde o Cline concluir.`n"

        $acao = Read-Host "Pressione ENTER apos o Cline terminar para validar (ou 'P' para pular)"
        if ($acao -eq 'P' -or $acao -eq 'p') { $aprovado = $true; continue }

        Write-Host "`n--- Verificando Git e Build ---" -ForegroundColor Cyan
        $alterado = git status --short $etapa.ArquivoAlvo
        if (-not $alterado) {
            Write-Host "[AVISO] Nenhuma modificacao detectada em $($etapa.ArquivoAlvo)." -ForegroundColor Red
            $retry = Read-Host "Repetir esta etapa (R) ou forcar avanco (A)?"
            if ($retry -eq 'A' -or $retry -eq 'a') { $aprovado = $true }
            continue
        }

        Write-Host "[OK] Arquivo modificado: $alterado" -ForegroundColor Green
        & .\gradlew.bat assembleDebug
        if ($LASTEXITCODE -eq 0) {
            Write-Host "`n[SUCESSO] Compilacao limpa! Avancando..." -ForegroundColor Green
            $aprovado = $true
        } else {
            Write-Host "`n[ERRO] Falha no build! Peca ao Cline para corrigir antes de avancar." -ForegroundColor Red
            Read-Host "Pressione ENTER para revalidar"
        }
    }
}
Write-Host "`nConcluido! APK pronto em app\build\outputs\apk\debug\app-debug.apk" -ForegroundColor Green