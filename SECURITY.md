# Security & Privacy Policy / Política de Segurança e Privacidade

## Security & Privacy by Design

**FreeCamScanner** (`com.pcestari.freecamscanner`) was engineered from the ground up with an offline-first, zero-telemetry architecture so sensitive documents (contracts, IDs, receipts, medical records) never leave your Android device unless you explicitly share them.

### Core Architectural Controls

1. **100% Local Processing (Zero Cloud / Zero Telemetry)**
   - All computer vision operations (real-time edge detection, perspective warp, adaptive thresholding, and image filters) run natively on-device via **OpenCV 4.12.0 (`arm64-v8a`)**.
   - The application does not declare `android.permission.INTERNET` and embeds zero third-party analytics, crash-reporting, or ad SDKs.

2. **Principle of Least Privilege (Minimal Permissions)**
   - **Only `android.permission.CAMERA`** is requested at runtime (`required="false"`).
   - **Zero External Storage Permissions:** No `READ_EXTERNAL_STORAGE`, `WRITE_EXTERNAL_STORAGE`, or `MANAGE_EXTERNAL_STORAGE` permissions are declared. Gallery imports rely on Android's system **Photo Picker**, and PDF/image exports use a scoped `androidx.core.content.FileProvider` (`${applicationId}.fileprovider`) with temporary URI grants.

3. **Backup & Data Extraction Hardening**
   - `android:allowBackup="false"` and `android:fullBackupContent="false"` prevent unencrypted cloud or ADB backups of scanned documents stored in the app's private internal directory and Room SQLite database.

4. **Android 15/16 Native 16 KB Memory Page Compliance**
   - Packaged with `useLegacyPackaging = false` and native `arm64-v8a` shared libraries aligned to `16,384 bytes` (`PT_LOAD p_align = 0x4000` and uncompressed ZIP data offset `mod 16384 = 0`).

---

## Reporting a Vulnerability / Reportando Vulnerabilidades

If you discover a security issue in FreeCamScanner, please do **not** open a public issue with exploit details. Instead, report it privately via GitHub Security Advisories at `https://github.com/paulohcprado/freecamscanner/security/advisories` or contact the maintainer directly through [pcestari.tech](https://pcestari.tech).