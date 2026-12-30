package com.inuker.bluetooth.library.beacon

import com.inuker.bluetooth.library.utils.ByteUtils

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Created by dingjikerbo on 2016/11/16.
 */

class BeaconParser {

    private var bytes: ByteArray? = null

    private var mByteBuffer: ByteBuffer? = null

    constructor(item: BeaconItem) : this(item.bytes)

    constructor(bytes: ByteArray?) {
        this.bytes = bytes
        mByteBuffer = ByteBuffer.wrap(bytes ?: ByteArray(0)).order(
                ByteOrder.LITTLE_ENDIAN)
    }

    fun setPosition(position: Int) {
        mByteBuffer!!.position(position)
    }

    fun readByte(): Int {
        return mByteBuffer!!.get().toInt() and 0xff
    }

    fun readShort(): Int {
        return mByteBuffer!!.getShort().toInt() and 0xffff
    }

    fun getBit(n: Int, index: Int): Boolean {
        return (n and (1 shl index)) != 0
    }

    companion object {

        @JvmStatic
        fun parseBeacon(bytes: ByteArray?): List<BeaconItem> {
            val items = ArrayList<BeaconItem>()

            var i = 0
            while (i < bytes!!.size) {
                val item = parse(bytes, i)
                if (item != null) {
                    items.add(item)
                    i += item.len + 1
                } else {
                    break
                }
            }

            return items
        }

        private fun parse(bytes: ByteArray?, startIndex: Int): BeaconItem? {
            var item: BeaconItem? = null

            if (bytes!!.size - startIndex >= 2) {
                val length = bytes[startIndex]
                if (length > 0) {
                    val type = bytes[startIndex + 1]
                    val firstIndex = startIndex + 2

                    if (firstIndex < bytes.size) {
                        item = BeaconItem()

                        var endIndex = firstIndex + length - 2

                        if (endIndex >= bytes.size) {
                            endIndex = bytes.size - 1
                        }

                        item.type = type.toInt() and 0xff
                        item.len = length.toInt()

                        item.bytes = ByteUtils.getBytes(bytes, firstIndex, endIndex)
                    }
                }
            }

            return item
        }
    }
}
