# OMNIKIT — Your Everyday Offline Toolbox

OMNIKIT is a 100% offline native Android utility suite built with **Kotlin**, **Jetpack Compose**, **Material 3**, **Room**, **DataStore**, and **Android Storage Access Framework (SAF)**.
It requests **zero `INTERNET` permission** and performs all file, PDF, image, scan, archive, QR, text, math, signature, and personal-organizer tasks on-device.

## Application Identity

- **Application ID**: `com.aistudio.omnikit.xqvkzm`
- **Namespace**: `com.example`
- **Min SDK**: 26 (Android 8.0)
- **Target SDK**: 36

## Included Utility Modules

1. **PDF Quick Tools & Signatures**: Compress (Low / Balanced / High), Merge, Split, Images to PDF, PDF to JPG, Rotate, PDF Reader (zoom, thumbnails, selectable text search), Visual PDF Signature (Draw / Type / Saved), and **Signature Maker** (transparent `ARGB_8888` PNG export & reusable local library; visual signatures only, not PKI certificates).
2. **Image Tools**: Target KB compression (`20 KB` to `1 MB` / custom), Quality compression, Resize, Crop, Passport crop, Rotate/Flip, Format conversions (PNG/JPG/WebP), and EXIF/GPS metadata removal.
3. **Document Scanner**: CameraX capture, perspective/crop correction, enhancement filters, and multi-page PDF/JPG export.
4. **File Manager & Native Viewers**: SAF folder browser and viewers for PDF, images, TXT, CSV, audio, and video.
5. **ZIP Archive Tools**: Zip-Slip-safe archive extraction and ZIP creation.
6. **QR Code Studio**: Offline QR generation (Text, URL, Wi-Fi, Contact, Email) and Camera/Image QR scanning.
7. **Text Lab**: Grapheme-safe counters, case transformations, whitespace/duplicate cleanup, sorting, and Find & Replace (supports Malayalam, English, Unicode & emojis).
8. **Calculator & Converter**: Standard calculator, **Scientific Calculator** (`DEG`/`RAD`, trig, inverse trig, hyperbolic, `log10`, `ln`, `sqrt`, `cbrt`, powers, factorial, `%`, `mod`, `π`, `e`, scientific notation, memory bank `MC/MR/M+/M-/MS`, history & copy), Unit Converter, and Date Calculator.
9. **Notes & Personal Organizer**:
   - **Rich Notes**: True per-range rich-text editor (Bold, Italic, Underline, Strikethrough, H1/H2/H3/Paragraph, Bullet & Numbered lists, Indentation, Alignment, Font Size, Sans/Serif/Mono font family, Line spacing, Text & Highlight colors + custom color picker, Clear formatting, Undo/Redo), auto-save, folders, pin/unpin, duplicate, search, private document attachments, Share, and TXT / HTML / PDF export.
   - **To-Do Lists**: Multiple custom lists, priority levels, due dates, progress bar, sorting, and drag-free Up/Down reordering.
   - **Shopping Lists**: Multiple lists, quantity & unit presets, purchased/pending separation, and Clear Purchased.
   - **Offline Reminders**: Local date/time scheduling via `AlarmManager.setAndAllowWhileIdle` (no `SCHEDULE_EXACT_ALARM`), `POST_NOTIFICATIONS` permission flow on Android 13+, and automatic restoration after reboot/time changes.

---

## Local Build & Testing

Requires JDK 21 and Android SDK (API 36):

```bash
./gradlew clean testDebugUnitTest assembleDebug
```

Generated debug APK location:

```text
app/build/outputs/apk/debug/app-debug.apk
```

---

## Automated GitHub Actions CI & Release Pipelines

### 1. Continuous Integration (`.github/workflows/android-ci.yml`)

- **Triggers**: Push to any branch, Pull Requests, and manual `workflow_dispatch`.
- **Steps**: Checks out code -> JDK 21 -> Android SDK -> Gradle cache -> decodes `DEBUG_KEYSTORE_BASE64` (or `debug.keystore.base64` / fallback generation) -> runs `./gradlew clean testDebugUnitTest assembleDebug --stacktrace` -> uploads the APK via `actions/upload-artifact@v4` with 30-day retention.

### 2. Release APK Workflow (`.github/workflows/release-apk.yml`)

- **Triggers**: Pushing a version tag (`v*`, e.g. `git tag v1.1.0 && git push origin v1.1.0`) or manual `workflow_dispatch`.
- **Strict Release Signing**: Production releases require `RELEASE_KEYSTORE_BASE64`, `STORE_PASSWORD`, and `KEY_PASSWORD` secrets and will **never** silently substitute a debug APK.

---

## Configuring GitHub Secrets for Consistent Upgrades & Releases

Open **GitHub Repository -> Settings -> Secrets and variables -> Actions -> New repository secret**.

### Consistent Debug APK Upgrades (`DEBUG_KEYSTORE_BASE64`)

Using a consistent debug keystore prevents Android from blocking APK updates due to signature mismatch across CI builds:

1. Generate (or locate your existing) debug keystore:
   ```bash
   keytool -genkeypair -v -keystore debug.keystore \
     -storepass android -alias androiddebugkey -keypass android \
     -keyalg RSA -keysize 2048 -validity 10000 \
     -dname "CN=Android Debug,O=Android,C=US"
   ```
2. Base64-encode it into a single line:
   - **Linux**: `base64 -w 0 debug.keystore`
   - **macOS**: `base64 -i debug.keystore | tr -d '\n'`
3. Add GitHub secret **`DEBUG_KEYSTORE_BASE64`** with the encoded string.

### Signed Release APKs (`RELEASE_KEYSTORE_BASE64`, `STORE_PASSWORD`, `KEY_PASSWORD`)

`app/build.gradle.kts` reads `KEYSTORE_PATH`, `STORE_PASSWORD`, and `KEY_PASSWORD` with `keyAlias = "upload"`:

1. Generate your upload/release keystore (alias **must** be `upload`):
   ```bash
   keytool -genkeypair -v -keystore my-upload-key.jks \
     -keyalg RSA -keysize 2048 -validity 10000 \
     -alias upload
   ```
2. Base64-encode `my-upload-key.jks`:
   - **Linux**: `base64 -w 0 my-upload-key.jks`
   - **macOS**: `base64 -i my-upload-key.jks | tr -d '\n'`
3. Add these three GitHub Actions secrets:
   - **`RELEASE_KEYSTORE_BASE64`**: Single-line Base64 contents of `my-upload-key.jks`
   - **`STORE_PASSWORD`**: Your keystore password
   - **`KEY_PASSWORD`**: Your key password for alias `upload`

### Google Play App Signing Note

When publishing to Google Play:
- Opt into **Play App Signing** in Google Play Console.
- Keep `my-upload-key.jks` (with alias `upload`) safe — you sign your release `.aab`/`.apk` with this **upload key**, and Google Play re-signs the final distributed artifact with your Play App Signing key.
- Never commit `.jks` keystore files or plaintext passwords to Git.
