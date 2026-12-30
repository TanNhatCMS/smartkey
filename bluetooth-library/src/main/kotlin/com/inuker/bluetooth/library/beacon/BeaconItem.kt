package com.inuker.bluetooth.library.beacon

import com.inuker.bluetooth.library.utils.ByteUtils

/**
 * Created by dingjikerbo on 2016/9/5.
 */
class BeaconItem {

    /**
     * 广播中声明的长度
     */
    @JvmField
    var len: Int = 0

    /**
     * 广播中声明的type
     */
    @JvmField
    var type: Int = 0

    /**
     * 广播中的数据部分
     */
    @JvmField
    var bytes: ByteArray? = null

    override fun toString(): String {
        var format = ""

        val sb = StringBuilder()

//        sb.append(String.format("len: %02d", len))
        sb.append(String.format("@Len = %02X, @Type = 0x%02X", len, type))

        when (type) {
            8, 9 -> format = "%c"
            else -> format = "%02X "
        }

        sb.append(" -> ")

        val sbSub = StringBuilder()
        try {
            for (b in bytes!!) {
                sbSub.append(String.format(format, b.toInt() and 0xff))
            }
            sb.append(sbSub)
        } catch (e: Exception) {
            sb.append(ByteUtils.byteToString(bytes))
        }

        return sb.toString()
    }
}
