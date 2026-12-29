package com.inuker.bluetooth.library.connect.listener

import com.inuker.bluetooth.library.model.BleGattProfile

/**
 * Created by dingjikerbo on 2016/8/25.
 */
interface ServiceDiscoverListener : GattResponseListener {
    // profile is null when service discovery fails before BleConnectWorker builds it
    fun onServicesDiscovered(status: Int, profile: BleGattProfile?)
}
