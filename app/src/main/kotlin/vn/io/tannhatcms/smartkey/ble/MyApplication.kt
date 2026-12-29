package vn.io.tannhatcms.smartkey.ble

import android.app.Application
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.util.Log
import android.widget.Toast
import vn.io.tannhatcms.smartkey.R
import androidx.appcompat.app.AppCompatDelegate
import com.inuker.bluetooth.library.BluetoothClient
import com.inuker.bluetooth.library.connect.listener.BleConnectStatusListener
import com.inuker.bluetooth.library.connect.listener.BluetoothStateListener
import com.inuker.bluetooth.library.connect.options.BleConnectOptions
import com.inuker.bluetooth.library.connect.response.BleNotifyResponse
import com.inuker.bluetooth.library.connect.response.BleWriteResponse
import com.inuker.bluetooth.library.receiver.listener.BluetoothBondListener
import com.inuker.bluetooth.library.search.SearchRequest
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

    var batteryLevel = 0
    var hasBattery = false
    var batteryV = ""
    var isShowPwdTip = false
    var newPwdString = ""
    var oldPwdString = ""
    var passwordSaved = ""
    var delayTime = 150
    var pwdDefaultWarned = false

    private val enList = LinkedList<ByteArray>()
    private val handler = Handler()
    private val handlerTimer = Handler()

    val options = BleConnectOptions.Builder()
        .setConnectTimeout(30000)
        .setServiceDiscoverRetry(3)
        .setServiceDiscoverTimeout(20000)
        .build()

    private val mBluetoothBondListener = object : BluetoothBondListener() {
        override fun onBondStateChanged(mac: String, bondState: Int) {
            Log.e("bond state changed $mac", "value:")
            getPwd()
            checkBluetooth()
        }
    }

    private val mBluetoothStateListener = object : BluetoothStateListener() {
        override fun onBluetoothStateChanged(openOrClosed: Boolean) {
            if (!openOrClosed) {
                lenzeSwitch.bleConnected = false
                EventBus.getDefault().post(MessageEvent(EventType.BT_UI_CHANGED, null))
            }
        }
    }

    private val mBleConnectStatusListener = object : BleConnectStatusListener() {
        override fun onConnectStatusChanged(mac: String, status: Int) {
            Log.e("connect status", "device $mac status $status")
            if (status == 16) {
                lenzeSwitch.bleConnected = true
                lenzeSwitch.deviceMac = mac
                bluetoothClient!!.clearRequest(AppSetting.getInstance().bindMac, 6)
                bluetoothClient!!.refreshCache(AppSetting.getInstance().bindMac)
                bluetoothClient!!.notify(
                    mac,
                    UUID.fromString("0000ffe0-0000-1000-8000-00805f9b34fb"),
                    UUID.fromString("0000ffe1-0000-1000-8000-00805f9b34fb"),
                    bleNotifyResponse
                )
                bluetoothClient!!.read(
                    mac,
                    UUID.fromString("0000180F-0000-1000-8000-00805f9b34fb"),
                    UUID.fromString("00002a19-0000-1000-8000-00805f9b34fb")
                ) { code, data ->
                    Log.e("", "device battery $mac ${data[0]}")
                    batteryLevel = data[0].toInt()
                    if (batteryLevel > 0) {
                        hasBattery = true
                        EventBus.getDefault().post(MessageEvent(EventType.BT_BATTERY_GET, null))
                    }
                }
                Handler().postDelayed({ getDeviceState() }, 200L)
                Handler().postDelayed({ getPwd(); getDeviceState() }, 1200L)
                Handler().postDelayed({ getPwd() }, 2000L)
                Handler().postDelayed({ getDeviceState() }, 3500L)
            } else if (status == 32) {
                Log.e("connect status", "device $mac disconnected")
                pwdDefaultWarned = false
                lenzeSwitch.bleConnected = false
                lenzeSwitch.deviceMac = mac
                EventBus.getDefault().post(MessageEvent(EventType.BT_DISCONNECTED, null))
                checkBluetooth()
            }
            EventBus.getDefault().post(MessageEvent(EventType.BT_UI_CHANGED, null))
        }
    }

    val searchResponse = object : SearchResponse {
        override fun onSearchStarted() {
            Log.e("开始扫描", "扫描开始")
            isScanning = true
            bleDeviceHashMap.clear()
            EventBus.getDefault().post(MessageEvent(EventType.BT_START_SCAN, null))
        }

        override fun onDeviceFounded(device: SearchResult) {
            isScanning = true
            if (device.name.isEmpty() || device.name.endsWith("NULL") ||
                device.scanRecord[30] != 102.toByte() || device.scanRecord[31] != 1.toByte()
            ) {
                return
            }
            bleDeviceHashMap[device.address] = device
            EventBus.getDefault().post(MessageEvent(EventType.BT_UPDATE_SCAN, null))
        }

        override fun onSearchStopped() {
            Log.e("开始扫描", "扫描结束")
            isScanning = false
            EventBus.getDefault().post(MessageEvent(EventType.BT_END_SCAN, null))
        }

        override fun onSearchCanceled() {
            isScanning = false
        }
    }

    val bleNotifyResponse = object : BleNotifyResponse {
        override fun onNotify(service: UUID, character: UUID, value: ByteArray) {
            if (value.size == 8 && value[0] == (-1).toByte() && value[1] == (-1).toByte() &&
                value[2] == (-1).toByte() && value[3] == (-1).toByte() && value[4] == (-1).toByte() &&
                value[5] == (-1).toByte() && value[6] == (-1).toByte() && value[7] == (-1).toByte()
            ) {
                getPwd()
            }
            if (value[0] != (-80).toByte() || value[1] != 4.toByte()) {
                if (value[0] == (-79).toByte() && value[1] == 3.toByte()) {
                    batteryLevel = value[4].toInt()
                    val batteryInt1 = value[2].toInt() and 0xFF
                    val batteryInt2 = value[3].toInt() and 0xFF
                    if (batteryInt1 > 0 || batteryInt2 > 0 || batteryLevel > 0) {
                        hasBattery = true
                        batteryV = "$batteryInt1.$batteryInt2"
                        Log.e("电量消息", "获取成功")
                        EventBus.getDefault().post(MessageEvent(EventType.BT_BATTERY_GET, null))
                    }
                    return
                }
                val decode = BleAesUtils.decryptAES(value) ?: return
                BleLogStore.add("RX", decode, BleLogStore.describe(decode))
                for (i in decode.indices) {
                    Log.e("设备通知消息:$i:", BleAesUtils.byteToHex(decode[i].toInt()) + ":" + decode[i])
                }
                dealDeviceMessage(decode)
                return
            }
            BleAesUtils.setNewKeyBytes(value[2], value[3], value[4], value[5])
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
            Log.e("设备通知消息-2", "$code-")
        }
    }

    private val runnable222 = object : Runnable {
        override fun run() {
            checkBluetooth()
            getBatteryV()
            handler.postDelayed(this, 2000L)
        }
    }

    private val runnable = object : Runnable {
        override fun run() {
            Log.e("执行", "我执行")
            if (!enList.isEmpty()) {
                bluetoothClient!!.writeNoRsp(
                    AppSetting.getInstance().bindMac,
                    UUID.fromString("0000FFE0-0000-1000-8000-00805f9b34fb"),
                    UUID.fromString("0000FFE2-0000-1000-8000-00805f9b34fb"),
                    enList.first,
                    object : BleWriteResponse {
                        override fun onResponse(code: Int) {
                            if (code == 0) Log.e("写成功4", "XIE1 ")
                        }
                    }
                )
                enList.removeFirst()
                if (!enList.isEmpty()) {
                    handlerTimer.postDelayed(this, delayTime.toLong())
                } else {
                    stopPress()
                }
            } else {
                stopPress()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        appInstance = this
        val savedMode = getSharedPreferences("save", 0)
            .getInt("themeMode", AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
        AppCompatDelegate.setDefaultNightMode(savedMode)
        if (bluetoothClient == null) {
            bluetoothClient = BluetoothClient(this)
            lenzeSwitch = LenzeSwitch()
            bluetoothClient!!.registerBluetoothBondListener(mBluetoothBondListener)
        }
        AppSetting.getInstance().initValue()
        bluetoothClient!!.registerBluetoothStateListener(mBluetoothStateListener)
        handler.postDelayed(runnable222, 2000L)
        val filter = IntentFilter()
        filter.addAction(Intent.ACTION_SCREEN_OFF)
        filter.addAction(Intent.ACTION_SCREEN_ON)
        registerReceiver(ScreenReceiver(), filter)
    }

    fun checkBluetooth() {
        if (AppSetting.getInstance().bindMac != "") {
            val client = bluetoothClient!!
            if (client.getBondState(AppSetting.getInstance().bindMac) == 12) {
                val st = client.getConnectStatus(AppSetting.getInstance().bindMac)
                if (st == 16 || st == 2) {
                    lenzeSwitch.bleConnected = true
                    connectDevice(AppSetting.getInstance().bindMac)
                } else {
                    connectDevice(AppSetting.getInstance().bindMac)
                }
            }
            EventBus.getDefault().post(MessageEvent(EventType.BT_UI_CHANGED, null))
        }
    }

    fun getDeviceBattery() {
        bluetoothClient!!.read(
            AppSetting.getInstance().bindMac,
            UUID.fromString("0000180F-0000-1000-8000-00805f9b34fb"),
            UUID.fromString("00002a19-0000-1000-8000-00805f9b34fb")
        ) { code, data ->
            Log.e("", "device battery ${AppSetting.getInstance().bindMac} ${data[0]}")
            batteryLevel = data[0].toInt()
            if (batteryLevel > 0) {
                hasBattery = true
                EventBus.getDefault().post(MessageEvent(EventType.BT_BATTERY_GET, null))
            }
        }
    }

    fun getBatteryV() {
        val ctrData = byteArrayOf(-79, 0, 0)
        bluetoothClient!!.write(
            AppSetting.getInstance().bindMac,
            UUID.fromString("0000FFE0-0000-1000-8000-00805f9b34fb"),
            UUID.fromString("0000FFE2-0000-1000-8000-00805f9b34fb"),
            ctrData
        ) { code ->
            if (code == 0) Log.e("写成功4", "XIE getBatteryV ")
        }
    }

    fun startScan(activity: android.app.Activity) {
        val blePermissionHelper = vn.io.tannhatcms.smartkey.BlePermissionHelper(activity)
        if (!blePermissionHelper.isBlPermission || !blePermissionHelper.isLocationPermission) {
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
        AppSetting.getInstance().setBindMac(deviceMac)
        val scanResult = bleDeviceHashMap[deviceMac]
        val rawName = scanResult?.name ?: deviceName
        val name = if (rawName.isNullOrBlank() || rawName == "NULL") null else rawName
        if (name != null) {
            AppSetting.getInstance().setBindDeviceName(name)
        }
        AppSetting.getInstance().addOrUpdateProfile(deviceMac, name ?: "")
    }

    fun connectDevice(deviceMac: String) {
        bluetoothClient!!.stopSearch()
        bluetoothClient!!.registerConnectStatusListener(deviceMac, mBleConnectStatusListener)
        Log.e("蓝牙", "开始连接到设备$deviceMac")
        bluetoothClient!!.connect(deviceMac, options) { code, data ->
            Log.e("$deviceMac 蓝牙Code:$code", "结果1:$data")
            if (code == 0) {
                EventBus.getDefault().post(MessageEvent(EventType.BT_CONNECTED, null))
            }
        }
    }

    fun onShakeClick() {
        if (lenzeSwitch.isLocked) {
            Log.e("服务", "震动开锁")
            lenzeSwitch.isLocked = false
            sendDataToBle(byteArrayOf(-91, 1, 1, 1))
            return
        }
        Log.e("服务", "震动关锁")
        lenzeSwitch.isLocked = true
        sendDataToBle(byteArrayOf(-91, 1, 2, 2))
    }

    fun setPassword(passwordStrNew: String, pwdOldString: String, passwordSaved: String) {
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
        Log.e("设备名", "长度" + newName.length)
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
        Log.e("设备消息", "获取设备消息")
        val ctrData = ByteArray(16)
        ctrData[0] = (-90).toByte()
        val enData = BleAesUtils.encryptAES(ctrData)
        bluetoothClient!!.write(
            AppSetting.getInstance().bindMac,
            UUID.fromString("0000FFE0-0000-1000-8000-00805f9b34fb"),
            UUID.fromString("0000FFE2-0000-1000-8000-00805f9b34fb"),
            enData
        ) { code ->
            if (code == 0) Log.e("写成功4", "XIE getDeviceState ")
        }
    }

    fun getPwd() {
        Log.e("设备消息", "获取设备密码")
        val ctrData = byteArrayOf((-80).toByte(), 0, 0)
        bluetoothClient!!.write(
            AppSetting.getInstance().bindMac,
            UUID.fromString("0000FFE0-0000-1000-8000-00805f9b34fb"),
            UUID.fromString("0000FFE2-0000-1000-8000-00805f9b34fb"),
            ctrData
        ) { code ->
            if (code == 0) Log.e("写成功4", "XIE getPwd ")
        }
    }

    fun startSend() {
        handlerTimer.postDelayed(runnable, delayTime.toLong())
    }

    fun stopPress() {
        handlerTimer.removeCallbacks(runnable)
    }

    fun sendDataToBle(values: ByteArray) {
        if (bluetoothClient!!.getConnectStatus(AppSetting.getInstance().bindMac) == 32) {
            return
        }
        val ctrData = ByteArray(16)
        ctrData[0] = (-91).toByte()
        for (i in values.indices) {
            ctrData[i] = values[i]
        }
        BleLogStore.add("TX", values, BleLogStore.describe(values))
        val enData = BleAesUtils.encryptAES(ctrData)
        for (i in ctrData.indices) {
            Log.e("发送数据:$i", "" + Integer.toHexString(ctrData[i].toInt()))
        }
        if (enList.isEmpty()) {
            enData?.let { enList.add(it) }
            startSend()
        } else {
            enData?.let { enList.add(it) }
        }
    }

    fun sendQuickCommand(cmd: Int) {
        if (cmd == CMD_POWER) {
            // Power on (ACC) = press ENGINE START twice on the device:
            // two full tap cycles (press 0x06 + release 0x16 each).
            sendEngineTap()
            handler.postDelayed({ sendEngineTap() }, 450L)
            return
        }
        sendDataToBle(byteArrayOf(-91, 1, cmd.toByte(), cmd.toByte()))
        handler.postDelayed({
            val release = (cmd + 16).toByte()
            sendDataToBle(byteArrayOf(-91, 1, release, release))
        }, 250L)
    }

    private fun sendEngineTap() {
        sendDataToBle(byteArrayOf(-91, 1, 6, 6))
        handler.postDelayed({ sendDataToBle(byteArrayOf(-91, 1, 22, 22)) }, 200L)
    }

    fun dealDeviceMessage(deviceMessages: ByteArray) {
        when (deviceMessages[0]) {
            (-95).toByte() -> {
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
                if (deviceMessages[2] == 1.toByte()) {
                    Toast.makeText(applicationContext, resources.getString(R.string.name_modify_s_tips), Toast.LENGTH_LONG).show()
                } else {
                    Toast.makeText(applicationContext, resources.getString(R.string.name_modify_l_tips), Toast.LENGTH_LONG).show()
                }
            }
            (-91).toByte() -> {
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
                lenzeSwitch.bleConnected = true
                if (deviceMessages[2] == 2.toByte()) {
                    lenzeSwitch.isLocked = true
                } else if (deviceMessages[2] == 1.toByte()) {
                    lenzeSwitch.isLocked = false
                }
                if (deviceMessages[3] == 2.toByte()) {
                    lenzeSwitch.isAccIsOn = true
                } else if (deviceMessages[3] == 1.toByte()) {
                    lenzeSwitch.isAccIsOn = false
                }
                if (deviceMessages[4] == 2.toByte()) {
                    lenzeSwitch.isCarDoorIsopen = true
                } else if (deviceMessages[4] == 1.toByte()) {
                    lenzeSwitch.isCarDoorIsopen = false
                }
                if (deviceMessages[5] == 2.toByte()) {
                    lenzeSwitch.isShefang = true
                } else if (deviceMessages[5] == 1.toByte()) {
                    lenzeSwitch.isShefang = false
                }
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
                EventBus.getDefault().post(MessageEvent(EventType.BT_UI_CHANGED, null))
                EventBus.getDefault().post(MessageEvent(EventType.BT_LOCK_CHANGE, null))
            }
            else -> {
                if (oldPwdString.isNotEmpty()) {
                    AppSetting.getInstance().setPassword(oldPwdString)
                    BleAesUtils.setNewKey(oldPwdString)
                }
                getPwd()
            }
        }
    }

    companion object {
        const val CMD_UNLOCK = 1
        const val CMD_LOCK = 2
        const val CMD_MUTE = 3
        const val CMD_FIND = 4
        const val CMD_POWER = 5
        const val CMD_ENGINE = 6

        private var appInstance: MyApplication? = null

        val isCreated: Boolean
            get() = appInstance != null

        @JvmStatic
        fun getInstance(): MyApplication = appInstance
            ?: throw IllegalStateException("MyApplication not created yet")

        @JvmStatic
        fun getConnectState(): Int {
            val app = appInstance ?: return 0
            if (AppSetting.getInstance().bindMac == "") {
                return 0
            }
            return app.bluetoothClient!!.getConnectStatus(AppSetting.getInstance().bindMac)
        }

        @JvmStatic
        fun isConnected(): Boolean {
            val state = getConnectState()
            return state != 0 && state != 32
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
