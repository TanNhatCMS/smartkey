# Smart Key

Ứng dụng Android điều khiển khóa xe qua BLE — package `vn.io.tannhatcms.smartkey`.

## Module

- `:app` — app chính (Kotlin, `app/src/main/kotlin/vn/io/tannhatcms/smartkey/`).
- `:bluetooth-library` — BLE client/serial (`bluetooth-library/src/main/kotlin/com/inuker/bluetooth/library/`).

## Build

Yêu cầu: JDK 17, Android SDK (`compileSdk 37`, `minSdk 24`, `targetSdk 35`).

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

## Giao thức BLE & Bảng mã lệnh

Nguồn logic: `ble/MyApplication.kt`, `ble/BleAesUtils.kt`, `ble/BleLogStore.kt`, `ui/home/HomeFragment.kt`, `ui/dashboard/DashboardFragment.kt`.

### Kênh GATT & Mã hóa
- **Service**: `0000FFE0-0000-1000-8000-00805F9B34FB`
  - **TX (Write / WriteNoRsp)**: `0000FFE2-0000-1000-8000-00805F9B34FB`
  - **RX (Notify)**: `0000FFE1-0000-1000-8000-00805F9B34FB`
- **Battery Service (chuẩn BLE)**: `0000180F-...` / `00002A19-...`
- **Mã hóa**: `AES/ECB/NoPadding`, khung 16 byte (đệm `0x00`):
  - **TX (`KEY`)**: `"Lenzeapp"` + 4 byte mật khẩu (mặc định `123456` = `00 01 E2 40`) + `00 00 00 00`
  - **RX (`KEY2`)**: `"Lenzedev"` + 4 byte mật khẩu + `00 00 00 00`

### Gói không mã hóa AES

| Byte `[0]` | Signed | Chiều | Cấu trúc & Ý nghĩa |
|---|---|---|---|
| `0xFF` (8 byte) | `-1` | RX | Khóa yêu cầu app đồng bộ mật khẩu → app gọi `getPwd()` |
| `0xB0` | `-80` | TX / RX | **TX** `B0 00 00`: hỏi mật khẩu (`getPwd()`).<br>**RX** `B0 04 <4B pwd>`: khóa trả về 4 byte mật khẩu để cập nhật `KEY`/`KEY2` |
| `0xB1` | `-79` | TX / RX | **TX** `B1 00 00`: hỏi điện áp/pin (`getBatteryV()`).<br>**RX** `B1 03 <int1> <int2> <level>`: điện áp (`int1.int2` V) & mức pin (`%`) |

### Gói mã hóa AES (16 byte)

| Byte `[0]` | Signed | Chiều | Cấu trúc & Ý nghĩa |
|---|---|---|---|
| `0xA1` | `-95` | TX / RX | **Đổi mật khẩu**: **TX** `[A1, 08, <4B cũ>, <4B mới>, sum%256]` • **RX** `byte[2] == 01` thành công |
| `0xA2` | `-94` | TX / RX | **Đổi tên thiết bị**: **TX** `[A2, len, <tên ASCII>, sum%256]` • **RX** `byte[2] == 01` thành công |
| `0xA3` | `-93` | TX | **Bật/tắt tự động khóa (PKE)**: `[A3, 01, 01, 01]` (bật) / `[A3, 01, 00, 00]` (tắt) |
| `0xA4` | `-92` | TX | **Cài khoảng cách PKE**: `[A4, 02, openDist, closeDist, (open+close)%256]` |
| `0xA5` | `-91` | TX / RX | **Điều khiển nút**: `[A5, 01, cmd, cmd]`<br>`0x01`/`0x11`: Mở khóa (press/release) • `0x02`/`0x12`: Khóa xe • `0x03`/`0x13`: Tắt tiếng • `0x04`/`0x14`: Tìm xe • `0x05`: Mở nguồn (app gửi 2 lần tap `0x06`+`0x16`) • `0x06`/`0x16`: Nổ máy • `0x07`/`0x17`: Học mã khóa.<br>*(RX: `byte[2] == 01` mở khóa, `02` khóa)* |
| `0xA6` | `-90` | TX / RX | **Trạng thái đầy đủ**: **TX** `[A6, 00, ...]` (`getDeviceState()`).<br>**RX**: `byte[2]` Khóa (`01` mở/`02` khóa), `byte[3]` ACC (`01` tắt/`02` bật), `byte[4]` Không dùng trên xe máy (giữ offset giao thức), `byte[5]` Chống trộm (`01` tắt/`02` bật), `byte[6]` Máy (`01` tắt/`02` nổ/`03` học mã OK), `byte[7]` PKE (`01` bật/`02` tắt), `byte[8..9]` Khoảng cách mở/khóa |
| `0xA8` | `-88` | RX | Cảnh báo sai mật khẩu |
| `0xA9` | `-87` | RX | Gói nhịp tim / keep-alive định kỳ 3 giây (`[A9, 01, seq, seq, ...]`) |

> **Lưu ý khi đọc Nhật ký BLE (`BleLogActivity`)**: Nếu gói `RX` 16 byte hiển thị các giá trị ngẫu nhiên hoặc báo `nghi sai key AES / chưa đồng bộ MK`, nguyên nhân thường là `KEY2` trên app chưa khớp với mật khẩu thực tế của khóa (chưa nhận được gói `0xB0 0x04`).

Chi tiết quy ước code xem `AGENTS.md`.
