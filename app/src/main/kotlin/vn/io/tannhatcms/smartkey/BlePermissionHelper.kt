package vn.io.tannhatcms.smartkey

import android.Manifest
import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.Intent
import android.location.LocationManager
import android.os.Build
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import vn.io.tannhatcms.smartkey.log.AppLog

class BlePermissionHelper {

    private val TAG = "BlePermissionHelper"
    private val locationManager: LocationManager
    private var mActivity: Activity?
    private val mContext: Context
    private val gpsPermissions = arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION)
    private val blPermissions = arrayOf("android.permission.BLUETOOTH_SCAN", "android.permission.BLUETOOTH_CONNECT")
    private val bluetoothAdapter: BluetoothAdapter?
        get() = mContext.getSystemService(android.bluetooth.BluetoothManager::class.java)?.adapter

    constructor(mActivity: Activity) {
        this.mActivity = mActivity
        this.mContext = mActivity
        this.locationManager = mContext.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    }

    constructor(context: Context) {
        this.mActivity = null
        this.mContext = context
        this.locationManager = mContext.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    }

    /** Đã có đủ quyền để quét BLE chưa (12+ chỉ cần BLUETOOTH_SCAN, bản cũ cần vị trí). */
    val hasScanPermissions: Boolean
        get() = ContextCompat.checkSelfPermission(
            mContext,
            if (Build.VERSION.SDK_INT >= 31) "android.permission.BLUETOOTH_SCAN"
            else Manifest.permission.ACCESS_FINE_LOCATION
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED

    /** MainActivity needs both scanning and connection permission. */
    val hasRequiredPermissions: Boolean
        get() = hasScanPermissions && isConnectPermission

    /** Quyền cần xin để quét/thiết lập GATT theo từng phiên Android. */
    val scanPermissions: Array<String>
        get() = if (Build.VERSION.SDK_INT >= 31) {
            arrayOf("android.permission.BLUETOOTH_SCAN", "android.permission.BLUETOOTH_CONNECT")
        } else {
            gpsPermissions
        }

    /**
     * Gọi trong callback của RequestMultiplePermissions. Trả về true khi người
     * dùng chọn "Không hỏi lại" -> không còn cách nào ngoài mở Cài đặt ứng dụng.
     */
    fun onScanPermissionResult(grantedAll: Boolean): Boolean {
        val activity = mActivity ?: return false
        if (grantedAll) {
            mContext.getSharedPreferences("perm", 0).edit()
                .putBoolean("scanPermDeniedForever", false).apply()
            return false
        }
        val deniedForever = scanPermissions.any {
            ContextCompat.checkSelfPermission(activity, it) != 0 &&
                !ActivityCompat.shouldShowRequestPermissionRationale(activity, it)
        }
        mContext.getSharedPreferences("perm", 0).edit()
            .putBoolean("scanPermDeniedForever", deniedForever).apply()
        return deniedForever
    }

    val isScanPermissionPermanentlyDenied: Boolean
        get() = !hasRequiredPermissions && mContext.getSharedPreferences("perm", 0)
            .getBoolean("scanPermDeniedForever", false)

    fun requestGpsPermissions() {
        if (!isLocationPermission) {
            AppLog.i(TAG, "requesting GPS permission")
            ActivityCompat.requestPermissions(mActivity!!, gpsPermissions, 2)
        }
    }

    fun requestBlePermissions() {
        if (Build.VERSION.SDK_INT >= 31 && !isBlPermission) {
            AppLog.i(TAG, "requesting BLUETOOTH_SCAN/CONNECT permission")
            ActivityCompat.requestPermissions(mActivity!!, blPermissions, 3)
        }
    }

    fun checkNOpenGps(): Boolean {
        if (!isLocationPermission) {
            requestGpsPermissions()
            return false
        }
        if (!isEnableGps) {
            mActivity!!.startActivity(Intent("android.settings.LOCATION_SOURCE_SETTINGS"))
            return false
        }
        return true
    }

    fun checkNOpenBl(): Boolean {
        if (!isBlPermission) {
            requestBlePermissions()
            return false
        }
        return if (isEnableBluetooth) {
            true
        } else {
            val activity = mActivity ?: return false
            try {
                activity.startActivityForResult(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE), 1)
            } catch (_: Exception) {
                AppLog.w(TAG, "Unable to open Bluetooth consent UI")
            }
            false
        }
    }

    fun isSupportBLE(): Boolean {
        return mContext.packageManager.hasSystemFeature("android.hardware.bluetooth_le")
    }

    /**
     * Gate for starting a BLE scan: on Android 12+ only Bluetooth must be on and
     * BLUETOOTH_SCAN granted (neverForLocation makes location unnecessary);
     * older releases also need GPS enabled and the location permission.
     */
    fun checkNOpenScan(): Boolean {
        val bluetoothOk = checkNOpenBl()
        return if (Build.VERSION.SDK_INT >= 31) {
            bluetoothOk
        } else {
            bluetoothOk && checkNOpenGps()
        }
    }

    val isEnableBluetooth: Boolean
        get() {
            if (!isSupportBLE()) {
                return false
            }
            return bluetoothAdapter?.isEnabled == true
        }

    val isEnableGps: Boolean
        get() = locationManager.isProviderEnabled("gps") || locationManager.isProviderEnabled("network")

    val isLocationPermission: Boolean
        get() = ContextCompat.checkSelfPermission(mContext, Manifest.permission.ACCESS_COARSE_LOCATION) == 0 ||
                ContextCompat.checkSelfPermission(mContext, Manifest.permission.ACCESS_FINE_LOCATION) == 0

    val isBlPermission: Boolean
        get() {
            if (Build.VERSION.SDK_INT >= 31) {
                return ContextCompat.checkSelfPermission(mContext, "android.permission.BLUETOOTH_CONNECT") == 0 &&
                        ContextCompat.checkSelfPermission(mContext, "android.permission.BLUETOOTH_SCAN") == 0
            }
            return true
        }

    /**
     * Permission needed to start a BLE scan. Android 12+ with
     * `neverForLocation` declared only needs BLUETOOTH_SCAN; older releases
     * still need location.
     */
    val isScanPermission: Boolean
        get() = if (Build.VERSION.SDK_INT >= 31) {
            ContextCompat.checkSelfPermission(mContext, "android.permission.BLUETOOTH_SCAN") == 0
        } else {
            isLocationPermission
        }

    /** Permission needed to connect/bond a device (BLUETOOTH_CONNECT on Android 12+). */
    val isConnectPermission: Boolean
        get() = if (Build.VERSION.SDK_INT >= 31) {
            ContextCompat.checkSelfPermission(mContext, "android.permission.BLUETOOTH_CONNECT") == 0
        } else {
            true
        }

    fun showSetPermissionDialogIfDeny(requestCode: Int) {
        val permissions: Array<String> = if (requestCode == 2) {
            if (isLocationPermission) {
                requestBlePermissions()
                return
            }
            gpsPermissions
        } else {
            blPermissions
        }
        for (permission in permissions) {
            if (ActivityCompat.checkSelfPermission(mActivity ?: mContext, permission) != 0 &&
                !ActivityCompat.shouldShowRequestPermissionRationale(mActivity!!, permission)
            ) {
                AppLog.w(TAG, "permission permanently denied: $permission")
                return
            }
        }
    }

    fun requestPermission(permission: String, requestCode: Int) {
        if (ContextCompat.checkSelfPermission(mContext, permission) != 0) {
            ActivityCompat.requestPermissions(mActivity!!, arrayOf(permission), requestCode)
        }
    }
}
