package vn.io.tannhatcms.smartkey

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.IBinder
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import vn.io.tannhatcms.smartkey.R
import com.inuker.bluetooth.library.connect.response.BleReadRssiResponse
import vn.io.tannhatcms.smartkey.ble.BleSession
import vn.io.tannhatcms.smartkey.ble.EventType
import vn.io.tannhatcms.smartkey.ble.MessageEvent
import vn.io.tannhatcms.smartkey.ble.MyApplication
import vn.io.tannhatcms.smartkey.ble.AccPowerPolicy
import vn.io.tannhatcms.smartkey.ble.ConfirmedSwitchState
import vn.io.tannhatcms.smartkey.log.AppLog
import org.greenrobot.eventbus.EventBus
import org.greenrobot.eventbus.Subscribe
import org.greenrobot.eventbus.ThreadMode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Long-lived service: keeps the shake gesture listener of the original app,
 * and now also runs the BLE foreground notification with quick actions,
 * walk-away auto lock, park-location capture and the floating control bubble.
 */
class AppService : Service() {
    private var lastUpdateTime: Long = 0
    private var sensorManager: SensorManager? = null
    private var shaking = false
    private var shakeListening = false
    private val handler = Handler(Looper.getMainLooper())
    private val walkAwayPoll = WalkAwayPollState(WALKAWAY_RSSI_THRESHOLD, WALKAWAY_MISS_LIMIT)
    private val accAwayReminder = AccAwayReminderState()
    private val autoLockTrend = AccAwayReminderState(ConfirmedSwitchState.OFF)
    private var calibrationWasActive = false
    private var autoLockWasEligible = false
    private var autoLockEpoch = 0L
    private var foregroundStarted = false
    private var eventBusRegistered = false
    private val serviceStartTimeMs = System.currentTimeMillis()
    private var lastNotifSignature: String? = null


    private val sensorEventListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            if (!foregroundStarted) return
            val currentUpdateTime = System.currentTimeMillis()
            val timeInterval = currentUpdateTime - lastUpdateTime
            if (timeInterval > 800) {
                lastUpdateTime = currentUpdateTime
                if (event.sensor.type == 1) {
                    val x = event.values[0]
                    val y = event.values[1]
                    val z = event.values[2]
                    if ((Math.abs(x) > 17.0f || Math.abs(y) > 17.0f || Math.abs(z) > 17.0f) && !shaking) {
                        shaking = true
                        val app = MyApplication.getInstance()
                        if (AppSetting.getInstance().isShakeOn && app.hasDeviceState && MyApplication.isConnected()) {
                            vibrateShort()
                            app.onShakeClick()
                        }
                        shaking = false
                    }
                }
            }
        }

        override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {}
    }

    private val walkAwayRunnable = object : Runnable {
        override fun run() {
            val token = eligibleWalkAwayConnection()
            if (token == null || !walkAwayPoll.isPolling(token)) {
                reconcileWalkAwayPoll()
                return
            }
            val request = walkAwayPoll.beginRead(token, SystemClock.elapsedRealtime())
            if (request != null) {
                val reminderGeneration = accAwayReminder.generation
                val autoLockGeneration = autoLockTrend.generation
                val calibrationGeneration = AccAwayCalibration.generation
                val calibrationAtRead = AccAwayCalibration.isActive()
                val lockEpoch = autoLockEpoch
                val lockAtRead = autoLockWasEligible
                val app = MyApplication.getInstance()
                val client = app.bluetoothClient
                if (client != null) {
                    client.readRssi(token.mac, object : BleReadRssiResponse {
                        override fun onResponse(code: Int, data: Int?) {
                            // Late callbacks (including a quick off/on or reconnect)
                            // cannot contribute signal samples or trigger a command.
                            if (eligibleWalkAwayConnection() != token) return
                            if (!walkAwayPoll.isCurrentRead(request)) return
                            val rssi = if (code == 0) data?.takeIf { it in -120..-1 } else null
                            AppLog.d("WalkAway", "RSSI sample available=${rssi != null} value=$rssi")
                            // One shared RSSI read; separate passive reminder and existing lock policy.
                            val allowLock = lockAtRead && lockEpoch == autoLockEpoch && canAutoLock()
                            walkAwayPoll.completeRead(request, rssi, false)
                            val lockResult = if (allowLock)
                                autoLockTrend.onSample(token, autoLockGeneration, rssi, SystemClock.elapsedRealtime())
                            else AccAwayReminderState.SampleResult.NONE
                            val setting = AppSetting.getInstance()
                            if (calibrationAtRead) AccAwayCalibration.onSample(token, calibrationGeneration, rssi, SystemClock.elapsedRealtime())
                            if (!calibrationAtRead && !AccAwayCalibration.isActive() && setting.isAccAwayReminderOn &&
                                app.confirmedAccState() == ConfirmedSwitchState.ON &&
                                bluetoothTransportAvailable()
                            ) {
                                when (accAwayReminder.onSample(token, reminderGeneration, rssi, SystemClock.elapsedRealtime())) {
                                    AccAwayReminderState.SampleResult.ALERT -> showAccAwayReminder()
                                    AccAwayReminderState.SampleResult.RETURNED_NEAR -> cancelAccAwayReminder()
                                    AccAwayReminderState.SampleResult.NONE -> Unit
                                }
                            }
                            if (canAutoLock() && app.hasDeviceState &&
                                AccAwayReminderState.shouldRequestAutoLock(lockResult,
                                    app.lenzeSwitch.isLocked, app.isCurrentConnection(token),
                                    app.confirmedAccState(), app.confirmedEngineState())
                            ) {
                                AppLog.i("WalkAway", "lock requested; awaiting device state")
                                app.sendQuickCommand(MyApplication.CMD_LOCK)
                            }
                        }
                    })
                } else {
                    walkAwayPoll.completeRead(request, null, false)
                    if (calibrationAtRead) AccAwayCalibration.onSample(token, calibrationGeneration, null, SystemClock.elapsedRealtime())
                    else {
                        accAwayReminder.onSample(token, reminderGeneration, null, SystemClock.elapsedRealtime())
                        autoLockTrend.onSample(token, autoLockGeneration, null, SystemClock.elapsedRealtime())
                    }
                }
            }
            handler.postDelayed(this, if (AccAwayCalibration.isActive()) 2000L else WALKAWAY_POLL_MS)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        AppLog.i("Service", "AppService onCreate (walkAway=${AppSetting.getInstance().isWalkAwayLockOn})")
        if (!startForegroundWithNotification()) {
            stopSelf()
            return
        }
        foregroundStarted = true
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        registSensorIfNeed()
        EventBus.getDefault().register(this)
        eventBusRegistered = true
        reconcileWalkAwayPoll()
        scheduleWatchdog()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!foregroundStarted || !BlePermissionHelper(this).isConnectPermission) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        if (intent == null) {
            AppLog.w("Service", "onStartCommand with null intent (system restarted service)")
        }
        reconcileWalkAwayPoll()
        scheduleWatchdog()
        return START_STICKY
    }

    // Keep lifecycle fail-safe if the system signals a foreground timeout.
    override fun onTimeout(startId: Int, fgsType: Int) {
        AppLog.w("Service", "foreground service timed out type=$fgsType")
        stopWalkAwayPoll()
        foregroundStarted = false
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        AccAwayCalibration.end()
        AccAwayNoticeActions.invalidate()
        AppLog.i("Service", "AppService onDestroy")
        foregroundStarted = false
        if (eventBusRegistered) {
            EventBus.getDefault().unregister(this)
            eventBusRegistered = false
        }
        stopWalkAwayPoll()
        sensorManager?.unregisterListener(sensorEventListener)
        shakeListening = false
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    /** Rung ngắn: VibrationEffect từ API 26, Vibrator lấy qua getSystemService(Vibrator). */
    private fun vibrateShort() {
        val vibrator = getSystemService(Vibrator::class.java) ?: return
        if (Build.VERSION.SDK_INT >= 26) {
            vibrator.vibrate(VibrationEffect.createOneShot(800, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(800L)
        }
    }

    private fun registSensorIfNeed() {
        if (!shakeListening && sensorManager != null) {
            shakeListening = true
            sensorManager!!.registerListener(
                sensorEventListener,
                sensorManager!!.getDefaultSensor(Sensor.TYPE_ACCELEROMETER),
                SensorManager.SENSOR_DELAY_GAME
            )
        }
    }

    private fun startForegroundWithNotification(): Boolean {
        if (!BlePermissionHelper(this).isConnectPermission) return false
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notif_channel_name),
                // IMPORTANCE_HIGH để notification nằm nhóm trên cùng của khay;
                // tắt sound/vibration để không bật heads-up mỗi lần refresh.
                NotificationManager.IMPORTANCE_HIGH
            )
            channel.setShowBadge(false)
            channel.setSound(null, null)
            channel.enableVibration(false)
            channel.lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            nm.createNotificationChannel(channel)
            OLD_CHANNEL_IDS.forEach { nm.deleteNotificationChannel(it) }
        }
        val notif = buildNotification()
        lastNotifSignature = currentNotifSignature()
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
            } else {
                startForeground(NOTIF_ID, notif)
            }
            return true
        } catch (e: Exception) {
            // Do not pretend a persistent BLE service is a bounded dataSync
            // job. Stop, and retry when the user/app has the runtime permission.
            AppLog.w("Service", "connectedDevice foreground start unavailable: ${e.javaClass.simpleName}")
            return false
        }
    }

    private fun notificationText(): String {
        val device = AppSetting.getInstance().bindDeviceName
        val bound = AppSetting.getInstance().bindMac.isNotEmpty()
        return when {
            MyApplication.isConnected() -> getString(R.string.notif_connected, device)
            !bound -> getString(R.string.notif_unbound)
            else -> getString(R.string.notif_waiting, device)
        }
    }

    private fun notificationSmallIconRes(): Int = if (AppSetting.getInstance().isBikeWave()) {
        R.drawable.ic_wave_notif
    } else {
        R.drawable.ic_notif_bike
    }

    private fun bikeImageMode(): String =
        getSharedPreferences("save", 0).getString("bikeImage", "default") ?: "default"

    private fun currentNotifSignature(): String {
        val mode = bikeImageMode()
        val customStamp = if (mode == "custom") {
            val f = getFileStreamPath("bike_custom.jpg")
            if (f.exists()) f.lastModified() else 0L
        } else 0L
        return "${notificationText()}|${notificationSmallIconRes()}|$mode|$customStamp|${powerCommandForNotification()}"
    }

    private fun powerCommandForNotification(): Int? =
        if (MyApplication.isCreated) MyApplication.getInstance().powerCommandForDisplay() else null

    @Suppress("DEPRECATION")
    private fun buildNotification(): Notification {
        val text = notificationText()
        val powerCommand = powerCommandForNotification()
        val powerIntent = if (powerCommand != null) {
            actionIntent(powerCommand, if (powerCommand == MyApplication.CMD_POWER_OFF) 5 else 4)
        } else {
            PendingIntent.getActivity(
                this, 1006, Intent(this, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        // Small icon: Wave selected -> the bike PNG (Samsung OneUI renders the
        // colored bike; stock Android renders its alpha as a white silhouette).
        val smallIconRes = notificationSmallIconRes()

        // YouTube-Music-style: 3 icon-only control buttons via MediaStyle.
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(smallIconRes)
            .setLargeIcon(bikeIconBitmap())
            .setContentTitle(getString(R.string.notif_title))
            .setContentText(text)
            .setWhen(serviceStartTimeMs)
            .setShowWhen(false)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            // API 31+: hiện ngay khi startForeground, không hoãn 10s
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(
                PendingIntent.getActivity(
                    this, 0,
                    Intent(this, MainActivity::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
            .addAction(R.drawable.ic_act_unlock, getString(R.string.shortcut_unlock), actionIntent(MyApplication.CMD_UNLOCK, 2))
            .addAction(R.drawable.ic_act_lock, getString(R.string.shortcut_lock), actionIntent(MyApplication.CMD_LOCK, 1))
            .addAction(R.drawable.ic_act_power, getString(AccPowerPolicy.labelRes(powerCommand)), powerIntent)
            .addAction(R.drawable.ic_act_find, getString(R.string.widget_find), actionIntent(MyApplication.CMD_FIND, 3))
            // MediaStyle để 3 nút thao tác hiện thành icon ở hàng nút nhanh.
            // androidx.media deprecated nhưng chưa có bản thay thế nào không cần MediaSession (media3).
            .setStyle(
                androidx.media.app.NotificationCompat.MediaStyle()
                    .setShowActionsInCompactView(0, 1, 2)
            )
        return builder.build()
    }

    private fun bikeIconBitmap(): android.graphics.Bitmap {
        if (bikeImageMode() == "custom") {
            val f = getFileStreamPath("bike_custom.jpg")
            if (f.exists()) {
                android.graphics.BitmapFactory.decodeFile(f.absolutePath)?.let { return it }
            }
        }
        return android.graphics.BitmapFactory.decodeResource(resources, bikeIconRes())
    }

    private fun bikeIconRes(): Int =
        if (AppSetting.getInstance().isBikeWave()) R.drawable.ic_wave_launcher
        else R.drawable.ic_lancher

    @Subscribe(threadMode = ThreadMode.MAIN)
    fun onMessageEvent(event: MessageEvent) {
        val type = event.eventType
        if (type == EventType.BT_CONNECTED || type == EventType.BT_DISCONNECTED ||
            type == EventType.BT_UI_CHANGED || type == EventType.BT_LOCK_CHANGE
        ) {
            refreshNotification()
        }
        reconcileWalkAwayPoll()
        if (type == EventType.BT_DISCONNECTED) {
            saveParkLocation()
        }
        vn.io.tannhatcms.smartkey.widget.CarWidgetProvider.updateAll(this)
    }

    private fun refreshNotification() {
        if (!foregroundStarted) return
        val signature = currentNotifSignature()
        if (signature == lastNotifSignature) return
        lastNotifSignature = signature
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIF_ID, buildNotification())
    }

    private fun scheduleWatchdog() {
        try {
            val am = getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val i = Intent(this, WatchdogReceiver::class.java)
            i.action = "vn.io.tannhatcms.smartkey.WATCHDOG"
            val pi = PendingIntent.getBroadcast(
                this, 0, i,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val interval = 15 * 60 * 1000L
            am.setInexactRepeating(
                AlarmManager.ELAPSED_REALTIME_WAKEUP,
                SystemClock.elapsedRealtime() + interval, interval, pi
            )
        } catch (e: Exception) {
            AppLog.w("AppService", "watchdog schedule failed: $e")
        }
    }

    private fun bluetoothTransportAvailable(): Boolean =
        try {
            val helper = BlePermissionHelper(this)
            helper.isConnectPermission && helper.isEnableBluetooth
        } catch (_: SecurityException) {
            false
        }

    private fun canAutoLock(): Boolean =
        AccAwayReminderState.autoLockEligible(
            AppSetting.getInstance().isWalkAwayLockOn && !AccAwayCalibration.isActive(),
            MyApplication.getInstance().confirmedAccState()
        ) && MyApplication.getInstance().confirmedEngineState() != ConfirmedSwitchState.ON

    private fun eligibleWalkAwayConnection(): BleSession.Token? {
        if (!foregroundStarted || !bluetoothTransportAvailable()) return null
        val app = MyApplication.getInstance()
        val reminderEligible = AppSetting.getInstance().isAccAwayReminderOn &&
            app.confirmedAccState() == ConfirmedSwitchState.ON
        val token = app.activeConnectionToken() ?: return null
        if (!app.hasDeviceState) return null
        if (AccAwayCalibration.session == token) return token
        if (!canAutoLock() && !reminderEligible) return null
        return token
    }

    private fun reconcileWalkAwayPoll() {
        val app = MyApplication.getInstance()
        val settings = AppSetting.getInstance()
        // No action on disconnection: loss of radio alone isn't proof of leaving.
        if (accAwayReminder.observe(
                settings.bindMac, app.activeConnectionToken(), app.confirmedAccState(),
                settings.isAccAwayReminderOn && !AccAwayCalibration.isActive(), foregroundStarted && bluetoothTransportAvailable(),
                settings.accAwayDistance, settings.calibrationForProfile()?.thresholds()
            )
        ) cancelAccAwayReminder()

        autoLockTrend.observe(
            settings.bindMac, app.activeConnectionToken(), app.confirmedAccState(),
            settings.isWalkAwayLockOn && !AccAwayCalibration.isActive() &&
                app.confirmedEngineState() != ConfirmedSwitchState.ON,
            foregroundStarted && bluetoothTransportAvailable(),
            settings.distanceFor(AccAwayCalibrationTarget.AUTO_LOCK),
            settings.calibrationForProfile(AccAwayCalibrationTarget.AUTO_LOCK)?.thresholds()
        )
        val calibrationChanged = calibrationWasActive != AccAwayCalibration.isActive()
        calibrationWasActive = AccAwayCalibration.isActive()
        val autoLockEligible = canAutoLock()
        if (autoLockWasEligible != autoLockEligible) {
            autoLockWasEligible = autoLockEligible
            autoLockEpoch++
            walkAwayPoll.resetExcursion()
        }
        val token = eligibleWalkAwayConnection()
        if (token == null) {
            stopWalkAwayPoll()
            return
        }
        if (walkAwayPoll.isPolling(token)) {
            if (calibrationChanged) {
                handler.removeCallbacks(walkAwayRunnable)
                handler.postDelayed(walkAwayRunnable, if (calibrationWasActive) 0L else WALKAWAY_POLL_MS)
            }
            return
        }
        stopWalkAwayPoll()
        walkAwayPoll.start(token)
        handler.postDelayed(walkAwayRunnable, if (calibrationWasActive) 0L else WALKAWAY_POLL_MS)
    }

    private fun stopWalkAwayPoll() {
        walkAwayPoll.stop()
        handler.removeCallbacks(walkAwayRunnable)
    }

    private fun cancelAccAwayReminder() {
        AccAwayNoticeActions.invalidate()
        (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
            .cancel(ACC_AWAY_NOTIF_ID)
    }

    private fun showAccAwayReminder() {
        if (!foregroundStarted || !AppSetting.getInstance().isAccAwayReminderOn ||
            MyApplication.getInstance().confirmedAccState() != ConfirmedSwitchState.ON ||
            !bluetoothTransportAvailable()
        ) return
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(
                this, Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) return
        if (!NotificationManagerCompat.from(this).areNotificationsEnabled()) return
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(NotificationChannel(
                ACC_AWAY_CHANNEL_ID, getString(R.string.acc_away_channel),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = getString(R.string.acc_away_channel_description)
                enableVibration(true)
                lockscreenVisibility = Notification.VISIBILITY_PRIVATE
            })
            if (nm.getNotificationChannel(ACC_AWAY_CHANNEL_ID)?.importance == NotificationManager.IMPORTANCE_NONE) return
        }
        val token = MyApplication.getInstance().activeConnectionToken() ?: return
        val notice = AccAwayNoticeActions.issue(token, SystemClock.elapsedRealtime())
        val body = getString(R.string.acc_away_notification_body)
        val openApp = PendingIntent.getActivity(
            this, ACC_AWAY_NOTIF_ID,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, ACC_AWAY_CHANNEL_ID)
            .setSmallIcon(notificationSmallIconRes())
            .setContentTitle(getString(R.string.acc_away_notification_title))
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setAutoCancel(true)
            .setOnlyAlertOnce(false)
            .setContentIntent(openApp)
            .addAction(R.drawable.ic_act_power, getString(R.string.acc_away_action_off),
                AccAwayReminderActionActivity.pendingIntent(this, notice, false))
            .addAction(R.drawable.ic_act_lock, getString(R.string.acc_away_action_off_lock),
                AccAwayReminderActionActivity.pendingIntent(this, notice, true))
            .build()
        try {
            nm.notify(ACC_AWAY_NOTIF_ID, notification)
            AppLog.i("AccAway", "Reminder posted for confirmed ACC and sustained weakening")
        } catch (_: SecurityException) {
            AccAwayNoticeActions.invalidate()
            // Permission may have changed since the eligibility checks.
        }
    }

    private fun saveParkLocation() {
        Thread {
            captureParkLocationInternal(applicationContext)
        }.start()
    }

    private fun actionIntent(cmd: Int, requestCode: Int): PendingIntent =
        SystemQuickActionActivity.pendingIntent(this, cmd, requestCode + 1000)

    companion object {
        private const val CHANNEL_ID = "bdb_ble_service_v3"

        /** Kênh cũ (importance DEFAULT) — xoá khi nâng cấp để không trùng trong Cài đặt. */
        private val OLD_CHANNEL_IDS = arrayOf("bdb_ble_service", "bdb_ble_service_v2")
        private const val NOTIF_ID = 1001
        private const val ACC_AWAY_NOTIF_ID = 1002
        private const val ACC_AWAY_CHANNEL_ID = "smartkey_acc_away_reminder"
        private const val WALKAWAY_RSSI_THRESHOLD = -80
        private const val WALKAWAY_MISS_LIMIT = 3
        private const val WALKAWAY_POLL_MS = 10000L

        /** Start the actual connected-device foreground service only with its runtime permission. */
        fun startIfPermitted(context: Context): Boolean {
            if (!BlePermissionHelper(context).isConnectPermission) return false
            return try {
                ContextCompat.startForegroundService(context, Intent(context, AppService::class.java))
                true
            } catch (e: Exception) {
                AppLog.w("Service", "foreground start skipped: ${e.javaClass.simpleName}")
                false
            }
        }

        /** Capture the parked-bike location now (UI-safe; runs on a worker thread). */
        @JvmStatic
        fun captureParkLocationNow() {
            if (!MyApplication.isCreated) {
                return
            }
            Thread { captureParkLocationInternal(MyApplication.getInstance().applicationContext) }.start()
        }
        private fun captureParkLocationInternal(context: Context) {
        if (!AppSetting.getInstance().isParkLocationOn) {
            return
        }
        try {
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            var best: Location? = null
            for (provider in lm.getProviders(true)) {
                val loc = lm.getLastKnownLocation(provider)
                if (loc != null && (best == null || loc.time > best.time)) {
                    best = loc
                }
            }
            if (best == null) {
                // no last-known fix: request a single active update (up to 8s)
                val latch = java.util.concurrent.CountDownLatch(1)
                val listener = object : android.location.LocationListener {
                    override fun onLocationChanged(loc: Location) {
                        if (best == null) best = loc
                        latch.countDown()
                    }
                    override fun onProviderDisabled(p: String) {}
                    override fun onProviderEnabled(p: String) {}
                    @Deprecated("Deprecated in Java")
                    override fun onStatusChanged(p: String, s: Int, e: android.os.Bundle?) {}
                }
                for (provider in lm.getProviders(true)) {
                    try {
                        lm.requestLocationUpdates(provider, 0L, 0f, listener, Looper.getMainLooper())
                    } catch (ignored: Exception) {
                    }
                }
                latch.await(8, java.util.concurrent.TimeUnit.SECONDS)
                try {
                    lm.removeUpdates(listener)
                } catch (ignored: Exception) {
                }
            }
            val found = best
            if (found != null) {
                AppSetting.getInstance().setParkLocation(
                    found.latitude.toFloat(), found.longitude.toFloat(),
                    System.currentTimeMillis()
                )
                AppLog.i("ParkLocation", "saved ${found.latitude},${found.longitude}")
            } else {
                AppLog.w("ParkLocation", "no location available")
            }
        } catch (e: SecurityException) {
            AppLog.w("ParkLocation", "no location permission")
        }
    }
    }
}
