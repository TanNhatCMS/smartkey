# AGENTS.md — Smart Key (Android)

Hướng dẫn cho AI agent làm việc trong repo này. Đọc trước khi sửa code.

## Tổng quan

- Ứng dụng Android điều khiển khóa xe qua BLE — package `vn.io.tannhatcms.smartkey`.
- Ngôn ngữ: 100% Kotlin — app `app/src/main/kotlin/vn/io/tannhatcms/smartkey/`, thư viện `bluetooth-library/src/main/java/com/inuker/bluetooth/library/` (Kotlin đặt trong thư mục `java/` cho khớp nguồn vendored; có AIDL trong `src/main/aidl`).
- Module: `:app` (app chính) và `:bluetooth-library` (BLE client/serial).
- Build: Gradle wrapper 9.9.4, AGP 9.5.3, `compileSdk 37`, `minSdk 24`, `targetSdk 35`.
- Kotlin: dùng built-in Kotlin của AGP 9 — không khai báo `org.jetbrains.kotlin.android` ở root lẫn module, KGP do AGP cấp (2.2.10); `jvmTarget` lấy theo `compileOptions.targetCompatibility`, không dùng `kotlinOptions`.
- Java toolchain: JDK 17 (AGP 9 yêu cầu tối thiểu JDK 17).

## Lệnh thường dùng

```bash
./gradlew assembleDebug                # build APK debug
./gradlew assembleRelease              # build APK release (cần keystore.properties để ký release)
./gradlew connectedDebugAndroidTest    # instrumented tests (cần emulator/device)
```

Trên Windows (Git Bash) dùng `./gradlew`; PowerShell/cmd dùng `gradlew.bat`.

## Version

- Nguồn duy nhất: `version.properties` ở gốc repo (`versionCode`, `versionName`).
- `app/build.gradle` đọc file này cho `versionCode`, `versionName`, `APP_VERSION_SHOW`.
- Không hardcode version trong code/XML; muốn đổi version thì sửa `version.properties`.
- `versionName` theo semver (`3.1.0`); `versionCode` là số nguyên tăng đơn điệu.
- `APP_VERSION_SHOW` là `BuildConfig` field hiển thị trong app (`AppVerTextView`, log `MyApplication`).

## Keystore & ký release

- Keystore lưu ở repo private `TanNhatCMS/android-keystores`, thư mục `smartkey-android/` (`smartkey-release.jks` + `keystore.properties`).
- Local: copy 2 file vào gốc project (`keystore.properties` + `keystore/smartkey-release.jks`). Thiếu thì release fallback debug signing.
- CI lấy keystore bằng `actions/checkout` repo private, cần secret `KEYSTORE_REPO_TOKEN` (PAT quyền đọc repo keystore).
- `keystore.properties`, `keystore/`, `*.jks`, `*.keystore` đều gitignored — không commit.

## CI / Phát hành

- `.github/workflows/apk.yml` — **chỉ chạy thủ công** (`workflow_dispatch` hoặc AI: `gh workflow run apk.yml`). Quy trình: (chốt version nếu có `inputs.version`) → build debug + release → upload artifact → GitHub Release với tag = `versionName` mà APK mang → bump patch + commit `[skip ci]` + push main cho bản kế tiếp. Nếu release của version đó đã tồn tại thì bỏ qua tạo mới và không bump.
- Bất biến cho OTA: tag release == `versionName` trong APK (`AppUpdater` so tag với `BuildConfig.VERSION_NAME`); `version.properties` trên main luôn là version **kế tiếp chưa phát hành**. Muốn phát hành version cụ thể: truyền `inputs.version` (workflow commit trước khi build) hoặc sửa `version.properties` trong commit trước rồi chạy workflow.
- OTA: `app/src/main/kotlin/vn/io/tannhatcms/smartkey/update/AppUpdater.kt` đọc release mới nhất của chính repo qua GitHub API; row "Cập nhật ứng dụng" trong Cài đặt; tag/release không prefix `v`.
- `.github/workflows/test.yml` — chạy `connectedDebugAndroidTest` trên emulator API 34, auto theo push/PR lên `main`.

## Quy tắc đặt tên APK

- Định dạng: `smartkey-<versionName>-<buildType>.apk` (vd `smartkey-3.1.0-release.apk`, `smartkey-3.1.0-debug.apk`).
- Chữ thường toàn bộ, không thêm `v`, không ngày giờ, không versionCode.
- Tag/release = `versionName` (vd `3.1.1`, không prefix `v`).
- Đổi tên thực hiện trong `app/build.gradle`: `androidComponents.onVariants { }` gắn `doLast` cho `packageDebug`/`packageRelease` để rename file APK (AGP 9 bỏ `applicationVariants`/`outputFileName`) và cập nhật `output-metadata.json` theo tên mới.

## Quy tắc code

- Code app mới đặt trong `app/src/main/kotlin/vn/io/tannhatcms/smartkey/<feature>/` (`ble`, `log`, `ui/<màn hình>`, `widget`); module `bluetooth-library` dùng `bluetooth-library/src/main/java/com/inuker/bluetooth/library/`.
- Tên file Kotlin/Java `UpperCamelCase` = tên class; hậu tố vai trò (`Activity`, `Fragment`, `Dialog`, `Service`, `Receiver`, `Adapter`, `Util`, `Store`); prefix domain khi có ≥2 file (`Ble*`, `Pwd*`).
- Layout đặt theo class dùng nó (`pwd_dialog.xml` ↔ `PwdDialog.kt`, `fragment_home.xml` ↔ `HomeFragment.kt`); id view `snake_case` có prefix loại (`tv_`, `btn_`, `iv_`, `rv_`, `et_`); resource file `snake_case` lowercase.
- Không rename file legacy khi đang sửa tính năng khác (giữ diff gọn).
- Không copy tài nguyên của thư viện (`abc_*`, `mtrl_*`, `design_*`, `material_*`, style/theme Material/AppCompat) vào `app/src/main/res`: chúng đè bản của AAR, gây crash inflate dialog (`materialAlertDialogButtonSpacerVisibility` không resolve) hoặc lỗi lint `ResourceCycle`/`MissingTranslation`. Thư mục `values-<locale>` và `plurals.xml` chỉ chứa string của thư viện đã bị xoá; bản dịch app giữ ở `values-vi`, `values-ar`, `values-es`, `values-in`, `values-pl`, `values-ru`, `values-zh*`.
- `app/build.gradle` tắt lint `MissingTranslation` vì bản dịch chỉ phủ một phần chuỗi.
- Quyền runtime: dùng `ContextCompat.checkSelfPermission` + `ActivityCompat.requestPermissions` (không dùng AndPermission — đã gỡ vì broadcast cũ gây `SecurityException` trên Android 14+).
- Line ending: LF toàn repo (`.gitattributes`); `gradlew.bat` CRLF.
- Không đặt `android:extractNativeLibs` trong `AndroidManifest.xml` — AGP 9 fail ở bước `package*`; muốn giữ hành vi cũ thì dùng `packaging { jniLibs { useLegacyPackaging = true } }`.

## Quy ước khác

- Không sửa `keystore.properties`, không in/commit mật khẩu keystore.
- Trả lời user bằng tiếng Việt; giữ nguyên tên symbol/file/lệnh.
