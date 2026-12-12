# FreeCamScanner

[![Platform](https://img.shields.io/badge/Platform-Android%20(API%2026%E2%80%9335)-3DDC84?logo=android&logoColor=white)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.0%20%7C%20Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![OpenCV](https://img.shields.io/badge/OpenCV-4.12.0%20(16%20KB%20Aligned)-5C3EE8?logo=opencv&logoColor=white)](https://opencv.org)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)
[![Offline First](https://img.shields.io/badge/Privacy-Offline%20First%20%7C%20Zero%20Ads-00C853)](SECURITY.md)

**FreeCamScanner** é um aplicativo nativo para Android de digitalização de documentos, focado em privacidade, desempenho e código aberto — processando tudo localmente no dispositivo com **OpenCV 4.12.0** e **Jetpack Compose**, sem anúncios, sem marcas d'água e sem envio de arquivos para a nuvem.

**FreeCamScanner** is a native, open-source, offline-first document scanner for Android built with **Kotlin**, **Jetpack Compose**, **CameraX**, and **OpenCV 4.12.0** — delivering real-time edge detection, perspective correction, and multi-page PDF export with zero ads, zero watermarks, and zero cloud uploads.

---

## A História por Trás do App / The Story Behind the App

**PT-BR:** Aplicativos tradicionais de scanner móvel tornaram-se gradualmente poluídos por anúncios invasivos, assinaturas recorrentes para remover marcas d'água e pela exigência de upload de documentos sensíveis (contratos, documentos pessoais, comprovantes e recibos) para servidores de terceiros. O **FreeCamScanner** nasceu da necessidade prática de ter uma ferramenta rápida, auditável e inteiramente local no Android: apontar a câmera, visualizar o recorte automático em tempo real, aplicar filtros legíveis e exportar um PDF limpo em segundos, mantendo controle total sobre os próprios dados.

**EN:** Mainstream mobile scanning apps have increasingly become bloated with intrusive ads, paywalls to remove watermarks, and mandatory cloud uploads of sensitive documents (contracts, IDs, receipts). **FreeCamScanner** was created to provide a fast, auditable, strictly local alternative on Android: point the camera, see real-time contour detection, apply crisp non-destructive filters, and export clean multi-page PDFs in seconds while keeping ownership of your files.
---

## Funcionalidades Principais / Key Features

- **Detecção Automática de Bordas em Tempo Real / Real-Time Edge Detection:** Análise contínua via CameraX (`ImageAnalysis`) + OpenCV 4.12.0 com sobreposição visual do polígono de recorte antes do disparo.
- **Modo Lote (Múltiplas Páginas) / Batch Scanning Mode:** Capture várias páginas em sequência, desfaça a última captura com um toque na miniatura e revise o lote completo.
- **Ajuste Fino & Estúdio Mágico / Fine Crop & Magic Studio:** Ajuste manual dos 4 vértices com correção de perspectiva (`getPerspectiveTransform` / `warpPerspective`), rotação e filtros não destrutivos (*Documento Mágico*, *Preto e Branco*, *Escala de Cinza* e *Original*).
- **Exportação PDF Multipágina / Multi-Page PDF Export:** Geração nativa de PDFs otimizados e compartilhamento seguro via `FileProvider`.
- **Importação da Galeria / System Photo Picker Import:** Importe imagens existentes sem conceder permissões amplas de armazenamento.
- **Guia de Ajuda Integrado / In-App Help Guide:** Tela nativa explicando fluxo de captura, modo lote, filtros e arquitetura de privacidade.

---

## Arquitetura & Stack Técnica / Architecture & Tech Stack

- **Linguagem & UI:** Kotlin, Jetpack Compose, Material 3, Navigation Compose
- **Câmera & Visão Computacional:** CameraX (`ImageCapture` + `ImageAnalysis`) + **OpenCV 4.12.0 (`arm64-v8a`)**
- **Persistência & Concorrência:** Room Database (SQLite local), Kotlin Coroutines & Flow, Arquitetura MVVM + `ScanPipeline`
- **Compatibilidade Android 15/16 (16 KB Page Size):** Bibliotecas nativas (`libopencv_java4.so`, `libc++_shared.so`, etc.) com segmentos ELF alinhados em `0x4000` (16.384 bytes) e empacotamento ZIP sem compressão (`useLegacyPackaging = false`) alinhado em múltiplos de 16 KB.

---

## Security & Privacy by Design

- **Zero Internet / Zero Telemetria:** Nenhuma permissão de rede e nenhum SDK de rastreamento ou anúncios.
- **Princípio do Menor Privilégio:** Apenas `android.permission.CAMERA` é utilizada; importação via **Photo Picker** e compartilhamento via **`FileProvider`**.
- **Proteção contra Extração:** `android:allowBackup="false"` e `android:fullBackupContent="false"`.
- Consulte todos os detalhes técnicos em [`SECURITY.md`](SECURITY.md).

---

## Como Compilar / Build Instructions

- **Pré-requisitos:** JDK 17+ e Android SDK 35 (`compileSdk = 35`, `minSdk = 26`, `targetSdk = 35`)
- **Testes unitários:** `./gradlew testDebugUnitTest`
- **APK de depuração:** `./gradlew assembleDebug`

---

## Licença & Autor / License & Author

Distribuído sob a licença **MIT**. Veja [`LICENSE`](LICENSE) para mais informações.

Desenvolvido por **Paulo Henrique Cestari Prado** — [pcestari.tech](https://pcestari.tech) · [@paulohcprado](https://github.com/paulohcprado)