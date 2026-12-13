# FreeCamScanner

[![Platform](https://img.shields.io/badge/Platform-Android%20(API%2026%E2%80%9335)-3DDC84?logo=android&logoColor=white)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.0.21%20%7C%20Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![OpenCV](https://img.shields.io/badge/OpenCV-4.12.0%20(16%20KB%20Aligned)-5C3EE8?logo=opencv&logoColor=white)](https://opencv.org)
[![Offline First](https://img.shields.io/badge/Privacy-100%25%20Offline%20%7C%20Zero%20Ads-0E9384)](SECURITY.md)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)

**FreeCamScanner** (`com.freecamscanner`) é um aplicativo Android nativo e open-source de digitalização de documentos — processando tudo **100% offline** no dispositivo com **CameraX** e **OpenCV 4.12.0**, **sem anúncios, sem assinaturas e sem marca d'água**.

**FreeCamScanner** is a native, open-source, offline-first Android document scanner powered by **Kotlin**, **Jetpack Compose**, **CameraX**, and **OpenCV 4.12.0** — delivering real-time edge detection, perspective correction, and clean multi-page PDF/JPG export with **zero ads, zero paywalls, and zero watermarks**.

---

## Como Surgiu o Projeto / Why FreeCamScanner Was Created

**PT-BR:** O CamScanner original popularizou a digitalização pelo celular, mas acabou se tornando um aplicativo **pago por assinatura** para liberar recursos básicos, enquanto a **versão gratuita ficou lotada de propagandas invasivas, pop-ups e marca d'água obrigatória** nos documentos exportados — além de incentivar o envio de arquivos sensíveis (contratos, documentos pessoais, recibos e exames) para servidores na nuvem.

O **FreeCamScanner** nasceu como uma alternativa prática, limpa, gratuita e auditável para Android: apontar a câmera, visualizar o recorte automático em tempo real, ajustar com lupa de precisão, aplicar filtros legíveis no Estúdio Mágico e exportar PDFs ou JPGs limpos direto do celular, com **zero anúncios, zero marca d'água e zero conexão com a internet**.

**EN:** While the original CamScanner became increasingly locked behind recurring paywalls—and its free tier grew bloated with intrusive ads, pop-ups, and forced watermarks on exported files—**FreeCamScanner** was built to bring back a fast, clean, strictly local Android scanner: zero ads, zero watermarks, zero cloud uploads, and full ownership of your documents.

---

## Funcionalidades / Key Features

- **Detecção de Bordas Multi-Estratégia em Tempo Real (`CameraScreen` + `DocumentEdgeDetector`):**
  - Combina **Multi-Canny + `RETR_LIST`**, **segmentação de papel claro via canal L (LAB) + Otsu + morfologia** (capaz de detectar folhas com espiral ou sobre mesas/notebooks) e **limiar adaptativo**, usando `convexHull` + múltiplos epsilons de `approxPolyDP` e pontuação geométrica (`CropPoints.scoreQuad`).
  - Projeção exata `FILL_CENTER` do frame `ImageAnalysis` para a tela do preview + suavização temporal anti-trepidação.
- **Captura Única e em Lote (Múltiplas Páginas):**
  - **Documento Único:** captura rápida direto para o editor de recorte sem duplicar processamento pesado antes da confirmação.
  - **Múltiplas Páginas (Lote):** fotografe dezenas de páginas seguidas com contador, miniatura para desfazer a última foto, controle de flash e grade de alinhamento.
- **Editor de Recorte com Lupa 2.5x (`CropEditorScreen`):**
  - 4 vértices + 4 pontos médios das arestas arrastáveis, máscara escura externa, **lupa ampliada 2.5x** no canto oposto ao toque e atalhos **Auto** e **Tudo**.
- **Navegação Multipágina Explícita & Reordenação (`StudioReviewScreen`):**
  - Carrossel horizontal (`HorizontalPager`) com prévia lateral da próxima/anterior página e efeito de profundidade.
  - **Contador fixo `Página X de Y`** com setas de navegação (`<` / `>`).
  - **Roleta horizontal de miniaturas** sincronizada bidirecionalmente com o carrossel para documentos com 2+ páginas.
  - Grade de reordenação (pressione e arraste para mudar a ordem ou toque para abrir a página).
- **Estúdio Mágico (Edição Não Destrutiva):**
  - Preserva o arquivo original (`raw_x.jpg`) separado do processado (`proc_x.jpg`), permitindo re-recortar, girar em 90° e alternar entre **Cor Mágica** (LAB + CLAHE + realce de saturação), **Doc Limpo** (`Core.divide` para remover sombras), **P&B Nítido** (`adaptiveThreshold` Gaussiano), **Tons de Cinza** e **Original**, com opção de **Aplicar filtro a todas as páginas**.
- **Exportação PDF Multipágina & Imagens JPG (`ExportBottomSheet`):**
  - Geração nativa com `android.graphics.pdf.PdfDocument`, escolha de qualidade (**Original 100%**, **Alta 80%**, **Média 50%**, **Baixa 25%**) com estimativa dinâmica em KB/MB, salvamento via seletor do sistema (`CreateDocument`) ou compartilhamento via `FileProvider`.
- **Importação da Galeria & Guia de Ajuda Integrado:**
  - Importação múltipla via **Photo Picker** nativo (`PickMultipleVisualMedia`) sem permissões de armazenamento, mais tela dedicada **Como usar o Free CamScanner** (`HelpScreen`).

---

## Stack Tecnológica / Tech Stack

| Camada | Tecnologia / Biblioteca | Versão |
| :--- | :--- | :--- |
| **Linguagem & Concorrência** | Kotlin + Coroutines + StateFlow | `2.0.21` / `1.9.0` |
| **UI & Design System** | Jetpack Compose + Material 3 + Navigation Compose + SplashScreen | BOM `2024.12.01` / Nav `2.8.5` |
| **Câmera** | AndroidX CameraX (`core`, `camera2`, `lifecycle`, `view`) | `1.4.1` |
| **Visão Computacional** | OpenCV Android SDK (`org.opencv:opencv`, `arm64-v8a`) | `4.12.0` |
| **Persistência Local** | Room Database (`room-runtime`, `room-ktx`, KSP) + armazenamento interno | `2.6.1` |
| **Imagens & UI Helpers** | Coil (`coil-compose`) + Material Icons Extended | `2.7.0` / `1.7.6` |
| **Exportação** | `android.graphics.pdf.PdfDocument` + `FileProvider` | Nativo Android |
| **Build & Testes** | Gradle Kotlin DSL + Version Catalog (`libs.versions.toml`), AGP, JUnit, `kotlinx-coroutines-test` | AGP `8.6.1` / JUnit `4.13.2` |

---

## Arquitetura do Projeto (MVVM + Clean Architecture)

```text
app/src/main/java/com/freecamscanner/
├── FreeCamScannerApp.kt          # Inicialização do OpenCV e AppContainer manual
├── MainActivity.kt               # SplashScreen + Edge-to-Edge + Tema Claro/Escuro
├── data/
│   ├── local/                    # Room (AppDatabase, DocumentDao, Entities) & FileStorageManager
│   └── repository/               # DocumentRepository (CRUD reativo, reordenação, limpeza de arquivos)
├── domain/
│   ├── export/                   # DocumentExporter (PDF/JPG) & ExportSizeEstimator
│   ├── model/                    # FilterType (modos do Estúdio Mágico)
│   └── scan/                     # ScanPipeline (ingestão, recorte e processamento em lote)
├── vision/
│   ├── OpenCvInitializer.kt      # Carregamento nativo com fallback seguro
│   ├── BitmapLoader.kt           # Downsampling seguro (inSampleSize, max 2400px) e EXIF
│   ├── CropPoints.kt             # Ordenação TL/TR/BR/BL, validação/pontuação de quads, projeção FILL_CENTER
│   ├── DocumentEdgeDetector.kt   # Detector multi-estratégia (Multi-Canny + LAB/Otsu + Adaptativo + ConvexHull)
│   └── ImageProcessor.kt         # Homografia (warpPerspective), rotação e filtros do Estúdio Mágico
└── ui/
    ├── theme/                    # Color.kt, Type.kt, Theme.kt ("Digital Paper & Precision Scan")
    ├── navigation/               # AppNavHost.kt
    ├── home/                     # HomeScreen & HomeViewModel
    ├── camera/                   # CameraScreen & CameraViewModel
    ├── crop/                     # CropEditorScreen & CropViewModel (lupa 2.5x)
    ├── studio/                   # StudioReviewScreen & StudioViewModel (carrossel, roleta, reordenação)
    ├── export/                   # ExportBottomSheet
    └── help/                     # HelpScreen (guia passo a passo)
```

---

## Privacidade, Segurança & Android 15+ (16 KB)

- **Zero Rede & Zero Telemetria:** Não declara `INTERNET`, não possui SDKs de anúncios ou analytics.
- **Princípio do Menor Privilégio:** Declara **apenas** `android.permission.CAMERA` (`required="false"`). Sem `READ_EXTERNAL_STORAGE`, `WRITE_EXTERNAL_STORAGE` ou `MANAGE_EXTERNAL_STORAGE`.
- **Proteção contra Backup/Extração:** `android:allowBackup="false"` e `android:fullBackupContent="false"`.
- **Alinhamento de 16 KB (Android 15+):** `abiFilters += listOf("arm64-v8a")` e `packaging { jniLibs { useLegacyPackaging = false } }`.
- Consulte [`SECURITY.md`](SECURITY.md) para detalhes técnicos completos.

---

## Como Compilar, Testar e Instalar via ADB

### Pré-requisitos
- JDK 17+
- Android SDK 35 (`minSdk = 26`, `targetSdk = 35`, `compileSdk = 35`)

### Comandos

```bash
# Rodar todos os testes unitários
./gradlew testDebugUnitTest

# Compilar o APK de depuração
./gradlew assembleDebug

# Instalar e abrir no dispositivo Android conectado via ADB
adb devices
adb install -r -t app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n com.freecamscanner/.MainActivity
```

---

## Licença & Autor / License & Author

Distribuído sob a licença **MIT**. Veja [`LICENSE`](LICENSE) para mais detalhes.

Desenvolvido por **Paulo Henrique Cestari Prado** — [pcestari.tech](https://pcestari.tech) · [@paulohcprado](https://github.com/paulohcprado)
