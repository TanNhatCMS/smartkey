# Smart Key

Ứng dụng Android điều khiển khóa xe qua BLE — package `vn.io.tannhatcms.smartkey`.

## Module

- `:app` — app chính (Kotlin, `app/src/main/kotlin/vn/io/tannhatcms/smartkey/`).
- `:bluetooth-library` — BLE client/serial (`bluetooth-library/src/main/java/com/inuker/bluetooth/library/`).

## Build

Yêu cầu: JDK 17, Android SDK (`compileSdk 36`, `minSdk 24`, `targetSdk 35`).

```bash
./gradlew assembleDebug                  # APK debug
./gradlew assembleRelease                # APK release (cần keystore.properties để ký)
./gradlew connectedDebugAndroidTest      # instrumented tests (cần device/emulator)
```

Trên Windows Git Bash dùng `./gradlew`; PowerShell/cmd dùng `gradlew.bat`.

## Version

- Nguồn duy nhất: `version.properties` (`versionCode`, `versionName`).
- Không hardcode version trong code/XML; sửa `version.properties` khi cần.

## Phát hành (CI)

- `.github/workflows/apk.yml` chạy thủ công (`gh workflow run apk.yml`): build debug + release, tạo GitHub Release với tag = `versionName`, rồi bump patch cho bản kế tiếp.
- `.github/workflows/test.yml` chạy `connectedDebugAndroidTest` trên emulator API 34 khi push/PR lên `main`.
- APK: `smartkey-<versionName>-<buildType>.apk`.
- OTA dùng GitHub Release mới nhất qua `update/AppUpdater.kt`.

Chi tiết quy ước code/xem `AGENTS.md`.
