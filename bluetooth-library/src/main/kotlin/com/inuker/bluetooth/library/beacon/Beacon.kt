package com.inuker.bluetooth.library.beacon

import com.inuker.bluetooth.library.utils.ByteUtils

import java.util.LinkedList

/**
 * Created by dingjikerbo on 2016/9/5.
 */
class Beacon(scanRecord: ByteArray?) {

    @JvmField
    var mBytes: ByteArray? = null

    @JvmField
    var mItems: MutableList<BeaconItem> = LinkedList()

    init {
        if (!ByteUtils.isEmpty(scanRecord)) {
            mBytes = ByteUtils.trimLast(scanRecord!!)
            mItems.addAll(BeaconParser.parseBeacon(mBytes))
        }
    }

    override fun toString(): String {
        // TODO Auto-generated method stub
        val sb = StringBuilder()

        sb.append(String.format("preParse: %s\npostParse:\n", ByteUtils.byteToString(mBytes)))

        for (i in 0 until mItems.size) {
            sb.append(mItems[i].toString())
            if (i != mItems.size - 1) {
                sb.append("\n")
            }
        }

        return sb.toString()
    }
}
