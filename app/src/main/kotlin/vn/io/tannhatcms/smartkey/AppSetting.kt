package vn.io.tannhatcms.smartkey

import org.json.JSONArray
import org.json.JSONObject
import vn.io.tannhatcms.smartkey.ble.BleAesUtils
import vn.io.tannhatcms.smartkey.ble.MyApplication
import vn.io.tannhatcms.smartkey.log.AppLog
import vn.io.tannhatcms.smartkey.security.CredentialStorage

/** A paired bike profile (one lock device). */
data class BleProfile(val mac: String, val name: String)

class AppSetting private constructor() {
    @JvmField
    var shakeLevel: Int = 1
    @JvmField
    var isShakeOn: Boolean = false
    @JvmField
    var password: String = "123456"
    val hasUsableCredential: Boolean get() = password.toIntOrNull() != null
    @JvmField
    var logoString: String = ""
    @JvmField
    var bindDeviceName: String = "BDB"
    @JvmField
    var bindMac: String = ""
    @JvmField
    var isOpenSound: Boolean = false
    @JvmField
    var isBiometricOn: Boolean = false
    @JvmField
    var isWalkAwayLockOn: Boolean = false
    @JvmField
    var isBatteryCheckOn: Boolean = true
    @JvmField
    var isAccAwayReminderOn: Boolean = true
    internal var accAwayDistance: AccAwayDistance = AccAwayDistance.MEDIUM
        private set
    internal var autoLockAwayDistance: AccAwayDistance = AccAwayDistance.MEDIUM
        private set
    @JvmField
    var isDeviceControlsOn: Boolean = false
    @JvmField
    var isParkLocationOn: Boolean = false
    @JvmField
    var isBubbleOn: Boolean = false
    @JvmField
    var parkLat: Float = 0.0f
    @JvmField
    var parkLng: Float = 0.0f
    @JvmField
    var parkTime: Long = 0L
    var pairedProfiles: MutableList<BleProfile> = mutableListOf()

    fun initValue() {
        val mSharedPreferences = MyApplication.getInstance().applicationContext
            .getSharedPreferences("save", 0)
        val level = mSharedPreferences.getInt("shakeLevel", 1)
        isShakeOn = mSharedPreferences.getBoolean("isShakeOn", false)
        isOpenSound = mSharedPreferences.getBoolean("isOpenSound", false)
        isBiometricOn = mSharedPreferences.getBoolean("isBiometricOn", false)
        isWalkAwayLockOn = mSharedPreferences.getBoolean("isWalkAwayLockOn", false)
        isBatteryCheckOn = mSharedPreferences.getBoolean("isBatteryCheckOn", true)
        isAccAwayReminderOn = mSharedPreferences.getBoolean("isAccAwayReminderOn", true)
        accAwayDistance = AccAwayDistance.fromPreference(mSharedPreferences.getString("accAwayDistance", null))
        autoLockAwayDistance = AccAwayDistance.fromPreference(mSharedPreferences.getString("autoLockAwayDistance", null))
        isParkLocationOn = mSharedPreferences.getBoolean("isParkLocationOn", false)
        isBubbleOn = mSharedPreferences.getBoolean("isBubbleOn", false)
        isDeviceControlsOn = mSharedPreferences.getBoolean("isDeviceControlsOn", false)
        parkLat = mSharedPreferences.getFloat("parkLat", 0.0f)
        parkLng = mSharedPreferences.getFloat("parkLng", 0.0f)
        parkTime = mSharedPreferences.getLong("parkTime", 0L)
        shakeLevel = level
        password = CredentialStorage.read(mSharedPreferences, "123456") ?: ""
        logoString = mSharedPreferences.getString("logoString", "") ?: ""
        bindMac = mSharedPreferences.getString("bindMac", "") ?: ""
        bindDeviceName = mSharedPreferences.getString("bindDeviceName", "BDB_DEFAULT") ?: "BDB_DEFAULT"
        pairedProfiles.clear()
        try {
            val arr = JSONArray(mSharedPreferences.getString("pairedProfiles", "[]") ?: "[]")
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val mac = o.optString("mac", "")
                if (mac.isNotEmpty()) {
                    pairedProfiles.add(BleProfile(mac, o.optString("name", "")))
                }
            }
        } catch (e: Exception) {
            AppLog.e("AppSetting", "profiles parse failed", e)
        }
        AppLog.d("AppSetting", "getShakeLevel=$shakeLevel")
        if (hasUsableCredential) BleAesUtils.setNewKey(password)
    }

    fun setBooleanPref(key: String, value: Boolean) {
        MyApplication.getInstance().applicationContext
            .getSharedPreferences("save", 0)
            .edit().putBoolean(key, value).commit()
        when (key) {
            "isBiometricOn" -> isBiometricOn = value
            "isWalkAwayLockOn" -> isWalkAwayLockOn = value
            "isBatteryCheckOn" -> {
                if (isBatteryCheckOn != value) {
                    isBatteryCheckOn = value
                    MyApplication.getInstance().onBatteryCheckChanged(value)
                }
            }
            "isAccAwayReminderOn" -> isAccAwayReminderOn = value
            "isParkLocationOn" -> isParkLocationOn = value
            "isBubbleOn" -> isBubbleOn = value
            "isDeviceControlsOn" -> isDeviceControlsOn = value
        }
    }

    internal fun calibrationForProfile(target: AccAwayCalibrationTarget = AccAwayCalibrationTarget.REMINDER): AccAwayCalibrationPoints? {
        if (bindMac.isBlank()) return null
        val prefs = MyApplication.getInstance().applicationContext.getSharedPreferences("save", 0)
        val near = prefs.getInt("${target.key}Near:$bindMac", 0)
        val far = prefs.getInt("${target.key}Far:$bindMac", 0)
        return AccAwayCalibrationPoints(near, far).takeIf { it.thresholds() != null }
    }

    internal fun saveCalibration(profile: String, points: AccAwayCalibrationPoints,
                                 target: AccAwayCalibrationTarget = AccAwayCalibrationTarget.REMINDER): Boolean {
        if (profile.isBlank() || profile != bindMac || points.thresholds() == null) return false
        return MyApplication.getInstance().applicationContext.getSharedPreferences("save", 0)
            .edit().putInt("${target.key}Near:$profile", points.near)
            .putInt("${target.key}Far:$profile", points.far).commit()
    }

    internal fun distanceFor(target: AccAwayCalibrationTarget): AccAwayDistance =
        if (target == AccAwayCalibrationTarget.AUTO_LOCK) autoLockAwayDistance else accAwayDistance

    internal fun setAccAwayDistance(value: AccAwayDistance,
                                     target: AccAwayCalibrationTarget = AccAwayCalibrationTarget.REMINDER) {
        if (target == AccAwayCalibrationTarget.AUTO_LOCK) autoLockAwayDistance = value else accAwayDistance = value
        MyApplication.getInstance().applicationContext
            .getSharedPreferences("save", 0).edit().putString("${target.key}Distance", value.name)
            .remove("accAwayNear:$bindMac").remove("accAwayFar:$bindMac").commit()
    }

    fun setOpenSound(open: Boolean) {
        isOpenSound = open
        MyApplication.getInstance().applicationContext
            .getSharedPreferences("save", 0)
            .edit().putBoolean("isOpenSound", open).commit()
    }

    fun setBindDeviceName(name: String) {
        bindDeviceName = name
        MyApplication.getInstance().applicationContext
            .getSharedPreferences("save", 0)
            .edit().putString("bindDeviceName", name).commit()
    }

    /** Add or update a paired-bike profile and persist it. */
    fun addOrUpdateProfile(mac: String, name: String) {
        if (mac.isEmpty()) {
            return
        }
        val existing = pairedProfiles.firstOrNull { it.mac == mac }
        if (existing != null) {
            if (name.isNotEmpty() && name != existing.name) {
                pairedProfiles[pairedProfiles.indexOf(existing)] = BleProfile(mac, name)
            }
        } else {
            pairedProfiles.add(BleProfile(mac, name))
        }
        saveProfiles()
    }

    fun removeProfile(mac: String) {
        pairedProfiles.removeAll { it.mac == mac }
        saveProfiles()
    }

    private fun saveProfiles() {
        val arr = JSONArray()
        for (pr in pairedProfiles) {
            arr.put(JSONObject().put("mac", pr.mac).put("name", pr.name))
        }
        MyApplication.getInstance().applicationContext
            .getSharedPreferences("save", 0)
            .edit().putString("pairedProfiles", arr.toString()).commit()
    }

    /** True when the user selected the Wave bike image (drives icon sync). */
    fun isBikeWave(): Boolean = MyApplication.getInstance().applicationContext
        .getSharedPreferences("save", 0).getString("bikeImage", "default") == "wave"

    fun setBindMac(newMac: String) {
        bindMac = newMac
        MyApplication.getInstance().applicationContext
            .getSharedPreferences("save", 0)
            .edit().putString("bindMac", bindMac).commit()
        AppLog.d("AppSetting", "setBindMac updated")
    }

    fun setShakeLevel(level: Int, shakeOn: Boolean) {
        if (level >= 0) {
            shakeLevel = level
        }
        isShakeOn = shakeOn
        val editor = MyApplication.getInstance().applicationContext
            .getSharedPreferences("save", 0).edit()
        if (level > 0) {
            editor.putInt("shakeLevel", level)
        }
        editor.putBoolean("isShakeOn", shakeOn).commit()
        AppLog.d("AppSetting", "setShakeLevel=$level shakeOn=$shakeOn")
    }

    fun setPassword(newPwd: String) {
        if (newPwd.toIntOrNull() == null) return
        password = newPwd
        val preferences = MyApplication.getInstance().applicationContext.getSharedPreferences("save", 0)
        if (!CredentialStorage.write(preferences, newPwd)) {
            AppLog.w("AppSetting", "Credential was not saved; available for this session only")
        }
        // Never log the password itself: AppLog is persisted to a file and can
        // be shared from the in-app viewer.
        AppLog.d("AppSetting", "setPassword length=${newPwd.length}")
    }

    fun setLogoString(logo: String) {
        logoString = logo
        MyApplication.getInstance().applicationContext
            .getSharedPreferences("save", 0)
            .edit().putString("logoString", logo).commit()
        AppLog.d("AppSetting", "setLogoString updated")
    }

    fun setParkLocation(lat: Float, lng: Float, time: Long) {
        parkLat = lat
        parkLng = lng
        parkTime = time
        MyApplication.getInstance().applicationContext
            .getSharedPreferences("save", 0)
            .edit().putFloat("parkLat", lat).putFloat("parkLng", lng)
            .putLong("parkTime", time).commit()
    }

    companion object {
        private val app = AppSetting()

        @JvmStatic
        fun getInstance(): AppSetting = app
    }
}
