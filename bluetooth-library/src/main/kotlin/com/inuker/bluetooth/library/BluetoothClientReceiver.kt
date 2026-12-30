package com.inuker.bluetooth.library

import com.inuker.bluetooth.library.connect.listener.BleConnectStatusListener
import com.inuker.bluetooth.library.connect.listener.BluetoothStateListener
import com.inuker.bluetooth.library.connect.response.BleNotifyResponse
import com.inuker.bluetooth.library.receiver.listener.BluetoothBondListener
import java.util.HashMap

/**
 * Created by liwentian on 2017/1/13.
 */
class BluetoothClientReceiver {

    private var mNotifyResponses: HashMap<String, HashMap<String, List<BleNotifyResponse>>>? = null
    private var mConnectStatusListeners: HashMap<String, List<BleConnectStatusListener>>? = null
    private var mBluetoothStateListeners: List<BluetoothStateListener>? = null
    private var mBluetoothBondListeners: List<BluetoothBondListener>? = null
}
