package vn.io.tannhatcms.smartkey.ble

import android.app.Application
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.widget.Toast
import vn.io.tannhatcms.smartkey.R
import androidx.appcompat.app.AppCompatDelegate
import com.inuker.bluetooth.library.BluetoothClient
import com.inuker.bluetooth.library.connect.listener.BleConnectStatusListener
import com.inuker.bluetooth.library.connect.listener.BluetoothStateListener
import com.inuker.bluetooth.library.connect.options.BleConnectOptions
import com.inuker.bluetooth.library.connect.response.BleConnectResponse
import com.inuker.bluetooth.library.connect.response.BleNotifyResponse
import com.inuker.bluetooth.library.connect.response.BleReadResponse
import com.inuker.bluetooth.library.connect.response.BleWriteResponse
import com.inuker.bluetooth.library.model.BleGattProfile
import com.inuker.bluetooth.library.receiver.listener.BluetoothBondListener
import com.inuker.bluetooth.library.search.SearchRequest
import vn.io.tannhatcms.smartkey.BuildConfig
import vn.io.tannhatcms.smartkey.log.AppLog
import com.inuker.bluetooth.library.search.SearchResult
import com.inuker.bluetooth.library.search.response.SearchResponse
import vn.io.tannhatcms.smartkey.AppSetting
import vn.io.tannhatcms.smartkey.ScreenReceiver
import org.greenrobot.eventbus.EventBus
import java.util.LinkedList
import java.util.LinkedHashMap
import java.util.UUID

class MyApplication : Application() {

    var bluetoothClient: BluetoothClient? = null
    lateinit var lenzeSwitch: LenzeSwitch
    var connectScanResult: SearchResult? = null
    var isScanning = false

    @JvmField
    var bleDeviceHashMap: LinkedHashMap<String, SearchResult> = LinkedHashMap()

    private var batteryReading = BatteryReading()
    val batteryLevel: Int? get() = batteryReading.level
    val batteryV: String get() = batteryReading.voltage.orEmpty()
    val hasBattery: Boolean get() = batteryReading.hasReading
    private val batteryPoll = BatteryPollState()
    private var standardBatteryReadInFlight = false
    private var standardBatteryReadPending = false
    private var batterySettingGeneration = 0L
    var isShowPwdTip = false
    var newPwdString = ""
    var oldPwdString = ""
    var passwordSaved = ""
    var delayTime = 150
    var pwdDefaultWarned = false
    private var decryptErrorCount = 0
    private var pwdErrorNotified = false

    private data class PendingWrite(val session: BleSession.Token, val data: ByteArray)
    private data class PendingPowerAction(val session: BleSession.Token, val command: Int, var awaitingState: Boolean = true)

    // Device reports, not debug/UI values, authorize ACC changes.
    @Volatile private var reportedAcc = ConfirmedSwitchState.UNKNOWN
    @Volatile private var reportedEngine = ConfirmedSwitchState.UNKNOWN
    private var pendingPowerAction: PendingPowerAction? = null
    private var lastPowerRefreshMs = 0L

    private val sessions = BleSession()
    private var connectStatusListener: BleConnectStatusListener? = null
    private val enList = LinkedList<PendingWrite>()
    private val handler = Handler(Looper.getMainLooper())
    private val handlerTimer = Handler(Looper.getMainLooper())
    private val sessionHandler = Handler(Looper.getMainLooper())
    private val commandHandler = Handler(Looper.getMainLooper())
    @Volatile
    var hasDeviceState = false
        private set

    // RX path health: BLE is only "connected" for our purposes once the
    // FFE1 notification subscription actually succeeded. Without it the GATT
    // stays up and TX works, but every reply from the lock is dropped by the
    // library (it only stores notify listeners on onResponse(0)).
    @Volatile
    var notifyReady = false
    @Volatile
    private var notifySubscribing = false
    @Volatile
    private var connectingInFlight = false
    private var notifyRetryCount = 0
    @Volatile
    private var connectPermWarned = false
    private val notifyRetryHandler = Handler(Looper.getMainLooper())

    val options = BleConnectOptions.Builder()
        .setConnectTimeout(30000)
        .setServiceDiscoverRetry(3)
        .setServiceDiscoverTimeout(20000)
        .build()

    private val mBluetoothBondListener = object : BluetoothBondListener() {
        override fun onBondStateChanged(mac: String, bondState: Int) {
            if (mac != AppSetting.getInstance().bindMac) return
            AppLog.i("BLE", "active device bond state changed")
            checkBluetooth()
        }
    }

    private val mBluetoothStateListener = object : BluetoothStateListener() {
        override fun onBluetoothStateChanged(openOrClosed: Boolean) {
            if (!openOrClosed) {
                val wasConnected = notifyReady
                resetSession(disconnect = true)
                if (wasConnected) {
                    EventBus.getDefault().post(MessageEvent(EventType.BT_DISCONNECTED, null))
                }
                EventBus.getDefault().post(MessageEvent(EventType.BT_UI_CHANGED, null))
            } else {
                checkBluetooth()
            }
        }
    }

    /**
     * All BLE callbacks and delayed work must belong to the currently selected
     * connection generation, including when the same MAC reconnects.
     */
    private fun isCurrentSession(token: BleSession.Token): Boolean =
        sessions.isCurrent(token, AppSetting.getInstance().bindMac)

    fun activeConnectionToken(): BleSession.Token? {
        val token = sessions.current ?: return null
        if (!isCurrentSession(token) || !notifyReady) return null
        if (!vn.io.tannhatcms.smartkey.BlePermissionHelper(this).isConnectPermission) return null
        return try {
            if (bluetoothClient?.getConnectStatus(token.mac) == 2) token else null
        } catch (_: SecurityException) {
            null
        }
    }

    fun isCurrentConnection(token: BleSession.Token): Boolean = activeConnectionToken() == token

    private fun cancelPendingWrites() {
        handlerTimer.removeCallbacksAndMessages(null)
        commandHandler.removeCallbacksAndMessages(null)
        pendingPowerAction = null
        lastPowerRefreshMs = 0L
        reportedAcc = ConfirmedSwitchState.UNKNOWN
        reportedEngine = ConfirmedSwitchState.UNKNOWN
        enList.clear()
    }

    /** Retire the old generation before any external callbacks can arrive. */
    private fun resetSession(disconnect: Boolean = false) {
        val old = sessions.current
        sessions.invalidate()
        notifyReady = false
        notifySubscribing = false
        connectingInFlight = false
        notifyRetryCount = 0
        notifyRetryHandler.removeCallbacksAndMessages(null)
        sessionHandler.removeCallbacksAndMessages(null)
        cancelPendingWrites()
        hasDeviceState = false
        batteryReading = BatteryReading()
        batteryPoll.reset()
        standardBatteryReadInFlight = false
        standardBatteryReadPending = false
        batterySettingGeneration++
        lenzeSwitch = LenzeSwitch()
        pwdDefaultWarned = false
        pwdErrorNotified = false
        decryptErrorCount = 0
        isShowPwdTip = false
        newPwdString = ""
        oldPwdString = ""
        passwordSaved = ""
        // Discard any transient key synchronized in the retired session.
        val localPassword = AppSetting.getInstance().password
        if (localPassword.length == 6 && localPassword.all { it in '0'..'9' }) {
            BleAesUtils.setNewKey(localPassword)
        }
        val oldListener = connectStatusListener
        connectStatusListener = null
        if (old != null) {
            oldListener?.let { bluetoothClient?.unregisterConnectStatusListener(old.mac, it) }
            if (disconnect) bluetoothClient?.disconnect(old.mac)
        }
    }

    private fun postForConnection(token: BleSession.Token, delay: Long, action: () -> Unit) {
        sessionHandler.postDelayed({ if (isCurrentConnection(token)) action() }, delay)
    }

    private fun postCommandForConnection(token: BleSession.Token, delay: Long, action: () -> Unit) {
        commandHandler.postDelayed({
            if (isCurrentConnection(token) && hasDeviceState) action()
        }, delay)
    }

    /** Subscribe notifications with a listener tied to one connection only. */
    private fun requestNotify(token: BleSession.Token) {
        if (!isCurrentSession(token) || notifyReady || notifySubscribing) return
        notifySubscribing = true
        bluetoothClient!!.notify(
            token.mac,
            UUID.fromString("0000ffe0-0000-1000-8000-00805f9b34fb"),
            UUID.fromString("0000ffe1-0000-1000-8000-00805f9b34fb"),
            object : BleNotifyResponse {
                override fun onNotify(service: UUID, character: UUID, value: ByteArray) {
                    if (isCurrentConnection(token)) bleNotifyResponse.onNotify(service, character, value)
                }

                override fun onResponse(code: Int) {
                    if (!isCurrentSession(token)) return
                    bleNotifyResponse.onResponse(code)
                    if (code == 0 && isCurrentConnection(token)) {
                        val batteryEnabled = AppSetting.getInstance().isBatteryCheckOn
                        batteryPoll.startSession(SystemClock.elapsedRealtime(), batteryEnabled)
                        standardBatteryReadPending = batteryEnabled
                        pollBatteryIfDue()
                        postForConnection(token, 200L) { getDeviceState() }
                        postForConnection(token, 1200L) { getPwd(); getDeviceState() }
                        postForConnection(token, 2000L) { getPwd() }
                        postForConnection(token, 3500L) { getDeviceState() }
                    }
                }
            }
        )
    }

    private fun newConnectStatusListener(token: BleSession.Token) = object : BleConnectStatusListener() {
        override fun onConnectStatusChanged(mac: String, status: Int) {
            if (mac != token.mac || !isCurrentSession(token)) return
            if (status == 32) {
                val wasConnected = notifyReady
                // Status events are asynchronous. No previous-generation state or
                // work may be reused when a disconnected device reconnects.
                resetSession(disconnect = true)
                if (wasConnected) {
                    EventBus.getDefault().post(MessageEvent(EventType.BT_DISCONNECTED, null))
                }
                EventBus.getDefault().post(MessageEvent(EventType.BT_UI_CHANGED, null))
            }
            // Subscription starts from the generation-bound connect response,
            // not from a connection broadcast that may be delayed.
        }
    }

    val searchResponse = object : SearchResponse {
        override fun onSearchStarted() {
            AppLog.i("BLE", "scan started")
            isScanning = true
            bleDeviceHashMap.clear()
            EventBus.getDefault().post(MessageEvent(EventType.BT_START_SCAN, null))
        }

        override fun onDeviceFounded(device: SearchResult) {
            isScanning = true
            val record = device.scanRecord
            if (!isLockAdvertisement(record)) {
                AppLog.d("BLE", "skip non-lock advertisement record=${record?.size ?: 0}")
                return
            }
            bleDeviceHashMap[device.getAddress()] = device
            EventBus.getDefault().post(MessageEvent(EventType.BT_UPDATE_SCAN, null))
        }

        override fun onSearchStopped() {
            AppLog.i("BLE", "scan stopped")
            isScanning = false
            EventBus.getDefault().post(MessageEvent(EventType.BT_END_SCAN, null))
        }

        override fun onSearchCanceled() {
            isScanning = false
        }
    }

    private val bleNotifyResponse = object : BleNotifyResponse {
        override fun onNotify(service: UUID, character: UUID, value: ByteArray) {
            if (!AppSetting.getInstance().hasUsableCredential) return
            if (!BleFrameValidation.isValidNotification(value)) {
                AppLog.w("BLE", "RX dropped: invalid frame length=${value.size}")
                return
            }
            if (value.size == 8 && value[0] == (-1).toByte() && value[1] == (-1).toByte() &&
                value[2] == (-1).toByte() && value[3] == (-1).toByte() && value[4] == (-1).toByte() &&
                value[5] == (-1).toByte() && value[6] == (-1).toByte() && value[7] == (-1).toByte()
            ) {
                BleLogStore.add(BleLogStore.DIR_RX, value, BleLogStore.describe(value, BleLogStore.DIR_RX))
                getPwd()
                return
            }
            if (value[0] != (-80).toByte() || value[1] != 4.toByte()) {
                if (value[0] == (-79).toByte() && value[1] == 3.toByte()) {
                    val sample = BatteryReading.fromProprietary(value)
                    val batteryDesc = BleLogStore.describe(value, BleLogStore.DIR_RX)
                    AppLog.i("BLE", "pin nhận: $batteryDesc | size=${value.size}")
                    BleLogStore.add(BleLogStore.DIR_RX, value, batteryDesc)
                    if (AppSetting.getInstance().isBatteryCheckOn) {
                        batteryPoll.onNotification(SystemClock.elapsedRealtime(), sample != null)
                        sample?.let { updateBattery(it) }
                    }
                    return
                }
                if (value[0] == (-79).toByte()) {
                    val batteryDesc = BleLogStore.describe(value, BleLogStore.DIR_RX)
                    AppLog.i("BLE", "pin B1 nhận: $batteryDesc | size=${value.size}")
                    BleLogStore.add(BleLogStore.DIR_RX, value, batteryDesc)
                    return
                }
                val decode = BleAesUtils.decryptAES(value) ?: run {
                    AppLog.w("BLE", "RX decrypt failed size=${value.size}")
                    return
                }
                val desc = BleLogStore.describe(decode, BleLogStore.DIR_RX)
                BleLogStore.add(BleLogStore.DIR_RX, decode, desc)
                // Periodic heartbeat remains in the separate BLE trace without flooding app logs.
                if (!BleLogStore.isHeartbeat(decode, BleLogStore.DIR_RX)) {
                    AppLog.d("BLE", "RX size=${decode.size} ($desc)")
                }
                if (desc.contains("nghi sai key AES")) {
                    AppLog.w("BLE", "RX frame suspicious, size=${value.size}")
                }
                dealDeviceMessage(decode, desc.contains("nghi sai key AES"))
                return
            }
            val syncDesc = BleLogStore.describe(value, BleLogStore.DIR_RX)
            BleLogStore.add(BleLogStore.DIR_RX, value, syncDesc)
            val previousKey = BleAesUtils.KEY.copyOf()
            BleAesUtils.setNewKeyBytes(value[2], value[3], value[4], value[5])
            if (!previousKey.contentEquals(BleAesUtils.KEY)) {
                hasDeviceState = false
                cancelPendingWrites()
                EventBus.getDefault().post(MessageEvent(EventType.BT_UI_CHANGED, null))
                activeConnectionToken()?.let { token ->
                    postForConnection(token, 200L) { getDeviceState() }
                }
            }
            decryptErrorCount = 0
            pwdErrorNotified = false
            AppLog.i("BLE", "Password sync received, size=${value.size}")
            if ((value[2].toInt() and 0xFF) == 0 && (value[3].toInt() and 0xFF) == 1 &&
                (value[4].toInt() and 0xFF) == 226 && (value[5].toInt() and 0xFF) == 64
            ) {
                if (!isShowPwdTip) {
                    Toast.makeText(applicationContext, getString(R.string.chang_pwd_tip), Toast.LENGTH_LONG).show()
                }
                isShowPwdTip = true
            }
        }

        override fun onResponse(code: Int) {
            notifySubscribing = false
            AppLog.d("BLE", "notify onResponse code=$code")
            if (code == 0) {
                // Library stored our listener: replies will now reach onNotify.
                notifyRetryCount = 0
                notifyReady = true
                lenzeSwitch.bleConnected = true
                AppLog.i("BLE", "notify subscribed OK — RX path live")
                EventBus.getDefault().post(MessageEvent(EventType.BT_CONNECTED, null))
                EventBus.getDefault().post(MessageEvent(EventType.BT_UI_CHANGED, null))
                return
            }
            // Subscribe failed: TX may still work but RX is deaf, so do not
            // pretend to be connected. Retry, then force a fresh connection.
            notifyReady = false
            lenzeSwitch.bleConnected = false
            EventBus.getDefault().post(MessageEvent(EventType.BT_UI_CHANGED, null))
            if (notifyRetryCount < NOTIFY_MAX_RETRY) {
                notifyRetryCount++
                val delay = NOTIFY_RETRY_DELAY_MS * notifyRetryCount
                AppLog.w("BLE", "notify failed code=$code, retry #$notifyRetryCount in ${delay}ms")
                val token = sessions.current ?: return
                notifyRetryHandler.removeCallbacksAndMessages(null)
                notifyRetryHandler.postDelayed({
                    if (isCurrentSession(token)) requestNotify(token)
                }, delay)
            } else {
                AppLog.e("BLE", "notify failed code=$code after $NOTIFY_MAX_RETRY retries, forcing reconnect")
                notifyRetryCount = 0
                resetSession(disconnect = true)
                EventBus.getDefault().post(MessageEvent(EventType.BT_UI_CHANGED, null))
            }
        }
    }

    private val runnable222 = object : Runnable {
        override fun run() {
            checkBluetooth()
            pollBatteryIfDue()
            handler.postDelayed(this, 2000L)
        }
    }

    private val runnable = object : Runnable {
        override fun run() {
            AppLog.d("BLE", "tx pump tick")
            val pending = enList.pollFirst()
            if (pending != null && isCurrentConnection(pending.session) && hasDeviceState) {
                bluetoothClient!!.writeNoRsp(
                    pending.session.mac,
                    UUID.fromString("0000FFE0-0000-1000-8000-00805f9b34fb"),
                    UUID.fromString("0000FFE2-0000-1000-8000-00805f9b34fb"),
                    pending.data,
                    object : BleWriteResponse {
                        override fun onResponse(code: Int) {
                            if (!isCurrentConnection(pending.session)) return
                            if (code == 0) {
                                AppLog.d("BLE", "writeNoRsp ok")
                            } else {
                                AppLog.w("BLE", "writeNoRsp failed code=$code")
                            }
                        }
                    }
                )
                if (!enList.isEmpty()) {
                    handlerTimer.postDelayed(this, delayTime.toLong())
                } else {
                    stopPress()
                }
            } else {
                enList.clear()
                stopPress()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        appInstance = this
        AppLog.init(this)
        AppLog.i(
            "App",
            "onCreate version=${BuildConfig.APP_VERSION_SHOW} sdk=${android.os.Build.VERSION.SDK_INT}"
        )
        val savedMode = getSharedPreferences("save", 0)
            .getInt("themeMode", AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
        AppCompatDelegate.setDefaultNightMode(savedMode)
        if (bluetoothClient == null) {
            bluetoothClient = BluetoothClient(this)
            lenzeSwitch = LenzeSwitch()
            bluetoothClient!!.registerBluetoothBondListener(mBluetoothBondListener)
        }
        AppSetting.getInstance().initValue()
        vn.io.tannhatcms.smartkey.VoiceShortcuts.publish(this)
        AppLog.i("BLE", "AES initialized")
        bluetoothClient!!.registerBluetoothStateListener(mBluetoothStateListener)
        handler.postDelayed(runnable222, 2000L)
        val filter = IntentFilter()
        filter.addAction(Intent.ACTION_SCREEN_OFF)
        filter.addAction(Intent.ACTION_SCREEN_ON)
        registerReceiver(ScreenReceiver(), filter)
    }

    fun checkBluetooth() {
        val mac = AppSetting.getInstance().bindMac
        if (!vn.io.tannhatcms.smartkey.BlePermissionHelper(this).isConnectPermission) {
            if (sessions.current != null) {
                resetSession(disconnect = true)
                EventBus.getDefault().post(MessageEvent(EventType.BT_UI_CHANGED, null))
            }
            return
        }
        if (sessions.current?.mac != null && sessions.current?.mac != mac) {
            resetSession(disconnect = true)
        }
        if (mac.isNotEmpty()) {
            if (!AppSetting.getInstance().hasUsableCredential) {
                // Wait for the user to re-enter a credential locally; do not reconnect with an unusable key.
                if (sessions.current != null) resetSession(disconnect = true)
                return
            }
            val client = bluetoothClient!!
            if (!client.isBluetoothOpened()) return
            if (notifyReady && client.getConnectStatus(mac) != 2) {
                resetSession(disconnect = true)
                EventBus.getDefault().post(MessageEvent(EventType.BT_DISCONNECTED, null))
            }
            if (client.getBondState(mac) == 12 && sessions.current == null && !connectingInFlight) {
                connectDevice(mac)
            }
            EventBus.getDefault().post(MessageEvent(EventType.BT_UI_CHANGED, null))
        }
    }

    /** Setting changes run on the main looper, as do BLE callbacks and polling. */
    internal fun onBatteryCheckChanged(enabled: Boolean) {
        batterySettingGeneration++
        batteryPoll.setEnabled(SystemClock.elapsedRealtime(), enabled)
        standardBatteryReadPending = enabled
        batteryReading = BatteryReading()
        EventBus.getDefault().post(MessageEvent(EventType.BT_BATTERY_GET, null))
        if (enabled) pollBatteryIfDue()
    }

    private fun updateBattery(sample: BatteryReading) {
        val updated = batteryReading.merge(sample)
        if (updated == batteryReading) return
        batteryReading = updated
        EventBus.getDefault().post(MessageEvent(EventType.BT_BATTERY_GET, null))
    }

    /** Debug simulator only; no BLE read/write is performed. */
    internal fun simulateBattery(level: Int, voltage: String) {
        if (AppSetting.getInstance().isBatteryCheckOn) {
            batteryReading = batteryReading.merge(BatteryReading(voltage, level.takeIf { it in 0..100 }))
        }
    }

    private fun getDeviceBattery(token: BleSession.Token) {
        if (!AppSetting.getInstance().isBatteryCheckOn ||
            !isCurrentConnection(token) || standardBatteryReadInFlight) return
        standardBatteryReadInFlight = true
        val generation = batterySettingGeneration
        AppLog.d("BLE", "battery 2A19 read submitted")
        try {
            bluetoothClient!!.read(
                token.mac,
                UUID.fromString("0000180F-0000-1000-8000-00805f9b34fb"),
                UUID.fromString("00002a19-0000-1000-8000-00805f9b34fb"),
                object : BleReadResponse {
                    override fun onResponse(code: Int, data: ByteArray?) {
                        if (!isCurrentConnection(token)) return
                        standardBatteryReadInFlight = false
                        if (generation != batterySettingGeneration || !AppSetting.getInstance().isBatteryCheckOn) return
                        val sample = if (code == 0) BatteryReading.fromStandard(data) else null
                        if (sample == null) {
                            AppLog.d("BLE", "battery 2A19 unavailable code=$code size=${data?.size ?: 0}")
                            return
                        }
                        AppLog.i("BLE", "battery 2A19 reported level=${sample.level}")
                        updateBattery(sample)
                    }
                }
            )
        } catch (e: RuntimeException) {
            standardBatteryReadInFlight = false
            AppLog.w("BLE", "battery 2A19 read could not be submitted: ${e.javaClass.simpleName}")
        }
    }

    /** Reconnect heartbeat remains frequent, but battery writes do not. */
    private fun pollBatteryIfDue() {
        if (!AppSetting.getInstance().isBatteryCheckOn) return
        val token = activeConnectionToken() ?: return
        if (standardBatteryReadPending) {
            if (!standardBatteryReadInFlight && !batteryPoll.isBusy && enList.isEmpty()) {
                standardBatteryReadPending = false
                getDeviceBattery(token)
            }
            return
        }
        val requestId = batteryPoll.beginIfDue(
            SystemClock.elapsedRealtime(),
            busy = standardBatteryReadInFlight || enList.isNotEmpty()
        ) ?: return
        val ctrData = byteArrayOf(-79, 0, 0)
        try {
            bluetoothClient!!.write(
                token.mac,
                UUID.fromString("0000FFE0-0000-1000-8000-00805f9b34fb"),
                UUID.fromString("0000FFE2-0000-1000-8000-00805f9b34fb"),
                ctrData,
                object : BleWriteResponse {
                    override fun onResponse(code: Int) {
                        if (!isCurrentConnection(token)) return
                        batteryPoll.onWriteResult(requestId, SystemClock.elapsedRealtime(), code == 0)
                        if (code == 0) {
                            AppLog.d("BLE", "write ok: battery query")
                        } else {
                            AppLog.w("BLE", "write failed: battery query code=$code")
                        }
                    }
                }
            )
            // Record the actual submitted query rather than displaying RX alone.
            BleLogStore.add(BleLogStore.DIR_TX, ctrData, BleLogStore.describe(ctrData, BleLogStore.DIR_TX))
            AppLog.d("BLE", "battery query submitted")
        } catch (e: RuntimeException) {
            batteryPoll.onWriteResult(requestId, SystemClock.elapsedRealtime(), false)
            AppLog.w("BLE", "battery query could not be submitted: ${e.javaClass.simpleName}")
        }
    }

    /**
     * Quảng cáo của khóa có cặp byte 0x66 0x01 (102, 1). Bản gốc kiểm tra cố định
     * ở offset 30/31 — sai ngay khi độ dài gói adv đổi (tên dài/ngắn khác nhau).
     * Dò cặp byte trên toàn bộ record để không lọc nhầm mất thiết bị.
     */
    private fun isLockAdvertisement(record: ByteArray?): Boolean {
        // Thiết bị đã kết nối sẵn (BluetoothUtils.getConnectedBluetoothLeDevices)
        // đi vào SearchResult không có scanRecord — nhận luôn để không bị lọc mất.
        if (record == null || record.isEmpty()) return true
        if (record.size < 2) return false
        for (i in 0 until record.size - 1) {
            if (record[i] == 102.toByte() && record[i + 1] == 1.toByte()) return true
        }
        return false
    }

    fun startScan(activity: android.app.Activity) {
        val blePermissionHelper = vn.io.tannhatcms.smartkey.BlePermissionHelper(activity)
        // API 31+ + neverForLocation: BLUETOOTH_SCAN is enough, location is not
        // required for BLE scan. Pre-31 still needs location.
        if (!blePermissionHelper.isBlPermission || !blePermissionHelper.isScanPermission) {
            AppLog.w("BLE", "startScan skipped: scan permission not granted")
            return
        }
        bleDeviceHashMap.clear()
        EventBus.getDefault().post(MessageEvent(EventType.BT_UI_CHANGED, null))
        val request = SearchRequest.Builder().searchBluetoothLeDevice(3500, 1).build()
        if (!isScanning) {
            bluetoothClient!!.search(request, searchResponse)
        }
    }

    fun stopScan() {
        bluetoothClient!!.stopSearch()
    }

    fun bindDevice(deviceMac: String, deviceName: String? = null) {
        val scanResult = bleDeviceHashMap[deviceMac]
        val rawName = scanResult?.getName() ?: deviceName
        val name = if (rawName.isNullOrBlank() || rawName == "NULL") "" else rawName
        AppSetting.getInstance().addOrUpdateProfile(deviceMac, name)
        switchActiveProfile(deviceMac, name)
    }

    fun switchActiveProfile(deviceMac: String, deviceName: String) {
        val setting = AppSetting.getInstance()
        if (setting.bindMac != deviceMac) {
            val previousMac = setting.bindMac
            val previousSessionMac = sessions.current?.mac
            resetSession(disconnect = true)
            // Remove any previous GATT even if the local session had not started.
            if (previousMac.isNotEmpty() && previousMac != previousSessionMac) {
                bluetoothClient?.disconnect(previousMac)
            }
            setting.setBindMac(deviceMac)
            setting.setBindDeviceName(deviceName)
        } else if (deviceName.isNotEmpty()) {
            setting.setBindDeviceName(deviceName)
        }
        EventBus.getDefault().post(MessageEvent(EventType.BT_UI_CHANGED, null))
        checkBluetooth()
    }

    fun connectDevice(deviceMac: String) {
        if (deviceMac.isEmpty() || deviceMac != AppSetting.getInstance().bindMac) return
        if (!AppSetting.getInstance().hasUsableCredential) return
        if (!vn.io.tannhatcms.smartkey.BlePermissionHelper(this).isConnectPermission) {
            if (!connectPermWarned) {
                connectPermWarned = true
                AppLog.w("BLE", "connect skipped: BLUETOOTH_CONNECT not granted")
            }
            return
        }
        connectPermWarned = false
        if (connectingInFlight || sessions.current != null) return
        val token = sessions.begin(deviceMac)
        connectingInFlight = true
        bluetoothClient!!.stopSearch()
        val listener = newConnectStatusListener(token)
        connectStatusListener = listener
        bluetoothClient!!.registerConnectStatusListener(deviceMac, listener)
        AppLog.i("BLE", "connecting active device")
        bluetoothClient!!.connect(
            deviceMac,
            options,
            object : BleConnectResponse {
                override fun onResponse(code: Int, data: BleGattProfile?) {
                    if (!isCurrentSession(token)) return
                    connectingInFlight = false
                    AppLog.i("BLE", "connect result code=$code")
                    if (code == 0) {
                        lenzeSwitch.deviceMac = deviceMac
                        requestNotify(token)
                    } else {
                        resetSession(disconnect = true)
                        EventBus.getDefault().post(MessageEvent(EventType.BT_UI_CHANGED, null))
                    }
                }
            }
        )
    }

    fun onShakeClick() {
        if (activeConnectionToken() == null || !hasDeviceState) return
        if (lenzeSwitch.isLocked) {
            AppLog.i("BLE", "shake -> unlock")
            sendDataToBle(byteArrayOf(-91, 1, 1, 1))
            return
        }
        AppLog.i("BLE", "shake -> lock")
        sendDataToBle(byteArrayOf(-91, 1, 2, 2))
    }

    fun setPassword(passwordStrNew: String, pwdOldString: String, passwordSaved: String) {
        if (activeConnectionToken() == null || !hasDeviceState) return
        if (passwordStrNew == "" || pwdOldString == "") {
            return
        }
        this.passwordSaved = passwordSaved
        newPwdString = passwordStrNew
        oldPwdString = pwdOldString
        val pwdIntNew = passwordStrNew.toInt()
        val ppwdIntOld = pwdOldString.toInt()
        val oldArr = intToByteArray1(ppwdIntOld)
        val newArr = intToByteArray1(pwdIntNew)
        val value = byteArrayOf(
            (-95).toByte(), 8, oldArr[0], oldArr[1], oldArr[2], oldArr[3],
            newArr[0], newArr[1], newArr[2], newArr[3], 1
        )
        val crc = (oldArr[0] + oldArr[1] + oldArr[2] + oldArr[3] + newArr[0] + newArr[1] + newArr[2] + newArr[3]) % 256
        value[10] = crc.toByte()
        sendDataToBle(value)
    }

    fun setDeviceNewName(newName: String) {
        AppLog.i("BLE", "setDeviceNewName length=${newName.length}")
        val rawData = ByteArray(newName.length + 3)
        rawData[0] = (-94).toByte()
        rawData[1] = newName.length.toByte()
        var crcValue = 0
        for (i in newName.indices) {
            rawData[i + 2] = newName.toByteArray()[i]
            crcValue += newName.toByteArray()[i].toInt()
        }
        rawData[newName.length + 2] = (crcValue % 256).toByte()
        sendDataToBle(rawData)
    }

    fun getDeviceState() {
        val token = activeConnectionToken() ?: return
        AppLog.d("BLE", "getDeviceState")
        val ctrData = ByteArray(16)
        ctrData[0] = (-90).toByte()
        BleLogStore.add(BleLogStore.DIR_TX, ctrData, BleLogStore.describe(ctrData, BleLogStore.DIR_TX))
        val enData = BleAesUtils.encryptAES(ctrData)
        bluetoothClient!!.write(
            token.mac,
            UUID.fromString("0000FFE0-0000-1000-8000-00805f9b34fb"),
            UUID.fromString("0000FFE2-0000-1000-8000-00805f9b34fb"),
            enData,
            object : BleWriteResponse {
                override fun onResponse(code: Int) {
                    if (!isCurrentConnection(token)) return
                    if (code == 0) AppLog.d("BLE", "write ok: getDeviceState")
                }
            }
        )
    }

    fun getPwd() {
        val token = activeConnectionToken() ?: return
        AppLog.d("BLE", "getPwd")
        val ctrData = byteArrayOf((-80).toByte(), 0, 0)
        BleLogStore.add(BleLogStore.DIR_TX, ctrData, BleLogStore.describe(ctrData, BleLogStore.DIR_TX))
        bluetoothClient!!.write(
            token.mac,
            UUID.fromString("0000FFE0-0000-1000-8000-00805f9b34fb"),
            UUID.fromString("0000FFE2-0000-1000-8000-00805f9b34fb"),
            ctrData,
            object : BleWriteResponse {
                override fun onResponse(code: Int) {
                    if (!isCurrentConnection(token)) return
                    if (code == 0) AppLog.d("BLE", "write ok: getPwd")
                }
            }
        )
    }

    fun startSend() {
        handlerTimer.postDelayed(runnable, delayTime.toLong())
    }

    fun stopPress() {
        handlerTimer.removeCallbacks(runnable)
    }

    fun sendDataToBle(values: ByteArray) {
        if (!AppSetting.getInstance().hasUsableCredential) return
        if (values.isEmpty() || values.size > 16) {
            AppLog.w("BLE", "TX dropped: invalid frame length=${values.size}")
            return
        }
        // getConnectStatus() returns the BluetoothProfile state (2 == connected),
        // never the library's 32/16 codes, and a GATT whose FFE1 subscription
        // failed is deaf — require notifyReady as well.
        val token = activeConnectionToken()
        if (token == null || !hasDeviceState) {
            AppLog.w("BLE", "TX dropped: active device state not confirmed")
            return
        }
        val ctrData = ByteArray(16)
        ctrData[0] = (-91).toByte()
        for (i in values.indices) {
            ctrData[i] = values[i]
        }
        val txDesc = BleLogStore.describe(values, BleLogStore.DIR_TX)
        BleLogStore.add(BleLogStore.DIR_TX, values, txDesc)
        val enData = BleAesUtils.encryptAES(ctrData)
        AppLog.d("BLE", "TX size=${values.size} ($txDesc)")
        if (enList.isEmpty()) {
            enData?.let { enList.add(PendingWrite(token, it)) }
            startSend()
        } else {
            enData?.let { enList.add(PendingWrite(token, it)) }
        }
    }

    fun confirmedAccState(): ConfirmedSwitchState =
        if (hasDeviceState && activeConnectionToken() != null) reportedAcc
        else ConfirmedSwitchState.UNKNOWN

    fun confirmedEngineState(): ConfirmedSwitchState =
        if (hasDeviceState && activeConnectionToken() != null) reportedEngine
        else ConfirmedSwitchState.UNKNOWN

    fun powerCommandForDisplay(): Int? = AccPowerPolicy.displayedCommand(confirmedAccState())

    fun canDispatchQuickCommand(cmd: Int): Boolean {
        if (!isQuickCommand(cmd) || !AppSetting.getInstance().hasUsableCredential ||
            !hasDeviceState || activeConnectionToken() == null
        ) return false
        return !AccPowerPolicy.isPowerCommand(cmd) ||
            (pendingPowerAction == null && AccPowerPolicy.canDispatch(cmd, reportedAcc, reportedEngine))
    }

    fun sendQuickCommand(cmd: Int): Boolean {
        val token = activeConnectionToken() ?: return false
        if (!canDispatchQuickCommand(cmd) || !isCurrentConnection(token)) return false
        if (!AccPowerPolicy.isPowerCommand(cmd)) {
            sendButtonTap(token, cmd)
            return true
        }
        val request = PendingPowerAction(token, cmd)
        pendingPowerAction = request
        // Read current state before a power mutation; a stale tap must never
        // be reinterpreted as the opposite direction.
        getDeviceState()
        postForConnection(token, 2200L) {
            if (pendingPowerAction === request && request.awaitingState) {
                pendingPowerAction = null
                reportedAcc = ConfirmedSwitchState.UNKNOWN
                AppLog.w("BLE", "Power request cancelled: no fresh status")
                EventBus.getDefault().post(MessageEvent(EventType.BT_UI_CHANGED, null))
            }
        }
        return true
    }

    /** Read only, shared by manual refresh and the unknown-ACC power button. */
    fun requestPowerStateRefresh(): Boolean {
        if (activeConnectionToken() == null || !AppSetting.getInstance().hasUsableCredential ||
            pendingPowerAction != null
        ) return false
        val now = android.os.SystemClock.elapsedRealtime()
        if (lastPowerRefreshMs != 0L && now - lastPowerRefreshMs < 2000L) return false
        lastPowerRefreshMs = now
        return try {
            getDeviceState()
            true
        } catch (e: RuntimeException) {
            AppLog.w("BLE", "Manual status refresh could not be submitted")
            false
        }
    }

    private fun dispatchVerifiedPower(request: PendingPowerAction) {
        val token = request.session
        val cmd = request.command
        if (pendingPowerAction !== request || !isCurrentConnection(token) || !hasDeviceState ||
            !AccPowerPolicy.canDispatch(cmd, reportedAcc, reportedEngine)
        ) {
            pendingPowerAction = null
            AppLog.w("BLE", "Power request cancelled: state changed or unavailable")
            return
        }
        request.awaitingState = false
        if (cmd == CMD_POWER) {
            sendEngineTap(token)
            postCommandForConnection(token, 450L) {
                if (pendingPowerAction === request &&
                    AccPowerPolicy.canDispatch(cmd, reportedAcc, reportedEngine)
                ) sendEngineTap(token)
            }
        } else {
            val wireCommand = AccPowerPolicy.powerOffWireCommand(reportedAcc, reportedEngine)
                ?: run { pendingPowerAction = null; return }
            sendButtonTap(token, wireCommand)
        }
        // Only one bounded status refresh; never automatically repeat a mutation.
        postForConnection(token, 1200L) {
            if (pendingPowerAction === request) getDeviceState()
        }
        postForConnection(token, 4000L) {
            if (pendingPowerAction === request) {
                pendingPowerAction = null
                reportedAcc = ConfirmedSwitchState.UNKNOWN
                EventBus.getDefault().post(MessageEvent(EventType.BT_UI_CHANGED, null))
            }
        }
    }

    private fun sendButtonTap(token: BleSession.Token, cmd: Int) {
        if (!isCurrentConnection(token) || !hasDeviceState) return
        sendDataToBle(byteArrayOf(-91, 1, cmd.toByte(), cmd.toByte()))
        postCommandForConnection(token, 250L) {
            val release = (cmd + 16).toByte()
            sendDataToBle(byteArrayOf(-91, 1, release, release))
        }
    }

    private fun sendEngineTap(token: BleSession.Token) {
        if (!isCurrentConnection(token) || !hasDeviceState) return
        sendDataToBle(byteArrayOf(-91, 1, 6, 6))
        postCommandForConnection(token, 200L) { sendDataToBle(byteArrayOf(-91, 1, 22, 22)) }
    }

    fun syncLocalPassword(pwd: String) {
        if (pwd.toIntOrNull() == null) return
        hasDeviceState = false
        cancelPendingWrites()
        AppSetting.getInstance().setPassword(pwd)
        BleAesUtils.setNewKey(pwd)
        decryptErrorCount = 0
        pwdErrorNotified = false
        AppLog.i("BLE", "Local password synced")
        if (isConnected()) {
            getDeviceState()
        } else {
            checkBluetooth()
        }
    }

    fun dealDeviceMessage(deviceMessages: ByteArray, suspectWrongKey: Boolean = false) {
        if (!BleFrameValidation.hasRequiredDecodedFields(deviceMessages)) {
            AppLog.w("BLE", "Decoded frame dropped: invalid length=${deviceMessages.size}")
            return
        }
        if (suspectWrongKey) {
            handleWrongPasswordSignal()
            return
        }
        when (deviceMessages[0]) {
            (-95).toByte() -> {
                decryptErrorCount = 0
                pwdErrorNotified = false
                if (deviceMessages[2] == 1.toByte()) {
                    Toast.makeText(
                        applicationContext,
                        resources.getString(R.string.set_pw_s_tips) + newPwdString,
                        Toast.LENGTH_LONG
                    ).show()
                    AppSetting.getInstance().setPassword(newPwdString)
                    BleAesUtils.setNewKey(newPwdString)
                    EventBus.getDefault().post(MessageEvent(EventType.JUMP_BT_SETTING, null))
                } else {
                    Toast.makeText(applicationContext, resources.getString(R.string.set_pw_l_tips), Toast.LENGTH_LONG).show()
                    AppSetting.getInstance().setPassword(passwordSaved)
                    BleAesUtils.setNewKey(passwordSaved)
                    getPwd()
                }
            }
            (-94).toByte() -> {
                decryptErrorCount = 0
                pwdErrorNotified = false
                if (deviceMessages[2] == 1.toByte()) {
                    Toast.makeText(applicationContext, resources.getString(R.string.name_modify_s_tips), Toast.LENGTH_LONG).show()
                } else {
                    Toast.makeText(applicationContext, resources.getString(R.string.name_modify_l_tips), Toast.LENGTH_LONG).show()
                }
            }
            (-91).toByte() -> {
                decryptErrorCount = 0
                pwdErrorNotified = false
                if (deviceMessages[2] == 2.toByte()) {
                    lenzeSwitch.isLocked = true
                    EventBus.getDefault().post(MessageEvent(EventType.BT_LOCK_CHANGE, null))
                }
                if (deviceMessages[2] == 1.toByte()) {
                    lenzeSwitch.isLocked = false
                    EventBus.getDefault().post(MessageEvent(EventType.BT_LOCK_CHANGE, null))
                }
            }
            (-90).toByte() -> {
                decryptErrorCount = 0
                pwdErrorNotified = false
                lenzeSwitch.bleConnected = true
                if (deviceMessages[2] == 2.toByte()) {
                    lenzeSwitch.isLocked = true
                } else if (deviceMessages[2] == 1.toByte()) {
                    lenzeSwitch.isLocked = false
                }
                reportedAcc = ConfirmedSwitchState.fromStatus(deviceMessages[3])
                if (reportedAcc != ConfirmedSwitchState.UNKNOWN) {
                    lenzeSwitch.isAccIsOn = reportedAcc == ConfirmedSwitchState.ON
                }
                // Byte 4 is reserved and byte 5 has no verified motorcycle
                // meaning. Do not infer doors or an anti-theft state from them.
                reportedEngine = ConfirmedSwitchState.fromStatus(deviceMessages[6])
                if (deviceMessages[6] == 2.toByte()) {
                    lenzeSwitch.isCarWoring = true
                } else if (deviceMessages[6] != 1.toByte()) {
                    if (deviceMessages[6] == 3.toByte()) {
                        EventBus.getDefault().post(MessageEvent(EventType.STUDY_SUCCEED, null))
                    }
                } else {
                    lenzeSwitch.isCarWoring = false
                }
                if (deviceMessages[7] == 2.toByte()) {
                    lenzeSwitch.isAutoOpenAndClose = false
                } else if (deviceMessages[7] == 1.toByte()) {
                    lenzeSwitch.isAutoOpenAndClose = true
                }
                lenzeSwitch.autoOpenDistance = deviceMessages[8].toInt()
                lenzeSwitch.autoCloseDistance = deviceMessages[9].toInt()
                if (!pwdDefaultWarned && "123456" == AppSetting.getInstance().password) {
                    pwdDefaultWarned = true
                    EventBus.getDefault().post(MessageEvent(EventType.BT_PWD_DEFAULT, null))
                }
                hasDeviceState = deviceMessages[2] == 1.toByte() || deviceMessages[2] == 2.toByte()
                val pending = pendingPowerAction
                if (pending != null) {
                    if (pending.awaitingState) {
                        dispatchVerifiedPower(pending)
                    } else if (hasDeviceState && isCurrentConnection(pending.session) &&
                        AccPowerPolicy.targetReached(pending.command, reportedAcc)
                    ) pendingPowerAction = null
                }
                EventBus.getDefault().post(MessageEvent(EventType.BT_UI_CHANGED, null))
                EventBus.getDefault().post(MessageEvent(EventType.BT_LOCK_CHANGE, null))
            }
            (-88).toByte() -> {
                hasDeviceState = false
                cancelPendingWrites()
                if (!pwdErrorNotified) {
                    pwdErrorNotified = true
                    AppLog.w("BLE", "device reported wrong password (0xA8)")
                    EventBus.getDefault().post(MessageEvent(EventType.BT_PWD_ERROR, null))
                }
            }
            (-87).toByte() -> {
                // Gói nhịp tim / keep-alive định kỳ 3s từ khóa (A9 01 <seq> <seq> ...).
                decryptErrorCount = 0
                pwdErrorNotified = false
            }
            else -> {
                handleWrongPasswordSignal()
            }
        }
    }

    private fun handleWrongPasswordSignal() {
        hasDeviceState = false
        cancelPendingWrites()
        if (oldPwdString.isNotEmpty()) {
            AppSetting.getInstance().setPassword(oldPwdString)
            BleAesUtils.setNewKey(oldPwdString)
        }
        decryptErrorCount++
        if (decryptErrorCount == 1) {
            getPwd()
            return
        }
        if (!pwdErrorNotified) {
            pwdErrorNotified = true
            AppLog.w(
                "BLE",
                "AES key mismatch (count=$decryptErrorCount), notifying user"
            )
            EventBus.getDefault().post(MessageEvent(EventType.BT_PWD_ERROR, null))
        }
    }

    companion object {
        private const val NOTIFY_MAX_RETRY = 3
        private const val NOTIFY_RETRY_DELAY_MS = 400L
        const val CMD_UNLOCK = 1
        const val CMD_LOCK = 2
        const val CMD_MUTE = 3
        const val CMD_FIND = 4
        const val CMD_POWER = 5
        const val CMD_ENGINE = 6
        // Logical UI command; never serialized as a protocol byte.
        const val CMD_POWER_OFF = 100
        fun isQuickCommand(cmd: Int): Boolean = cmd in CMD_UNLOCK..CMD_ENGINE || cmd == CMD_POWER_OFF

        private var appInstance: MyApplication? = null

        val isCreated: Boolean
            get() = appInstance != null

        @JvmStatic
        fun getInstance(): MyApplication = appInstance
            ?: throw IllegalStateException("MyApplication not created yet")

        @JvmStatic
        fun getConnectState(): Int {
            val app = appInstance ?: return 0
            val token = app.sessions.current ?: return 0
            if (!app.isCurrentSession(token)) return 0
            return try {
                if (vn.io.tannhatcms.smartkey.BlePermissionHelper(app).isConnectPermission) {
                    app.bluetoothClient?.getConnectStatus(token.mac) ?: 0
                } else 0
            } catch (_: SecurityException) {
                0
            }
        }

        @JvmStatic
        fun isConnected(): Boolean {
            val app = appInstance ?: return false
            return app.activeConnectionToken() != null
        }

        @JvmStatic
        fun intToByteArray1(i: Int): ByteArray {
            return byteArrayOf(
                ((i shr 24) and 255).toByte(),
                ((i shr 16) and 255).toByte(),
                ((i shr 8) and 255).toByte(),
                (i and 255).toByte()
            )
        }
    }
}
