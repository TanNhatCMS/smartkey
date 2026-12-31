package com.inuker.bluetooth.library.channel.packet

import com.inuker.bluetooth.library.utils.BluetoothLog

import java.lang.reflect.Field
import java.lang.reflect.Modifier
import java.nio.ByteBuffer

/**
 * Created by dingjikerbo on 17/4/16.
 */

class ACKPacket(private var status: Int, private var seq: Int) : Packet() {

    constructor(status: Int) : this(status, 0)

    override fun getName(): String {
        return Packet.ACK
    }

    fun getStatus(): Int {
        return status
    }

    fun getSeq(): Int {
        return seq
    }

    override fun toBytes(): ByteArray {
        val buffer = ByteBuffer.wrap(Packet.BUFFER)
        buffer.putShort(Packet.SN_CTR.toShort())
        buffer.put(Packet.TYPE_ACK.toByte())
        buffer.put(0.toByte()) // ack包command设为空
        buffer.putShort(status.toShort())
        buffer.putShort(seq.toShort())
        return buffer.array()
    }

    override fun toString(): String {
        return "ACKPacket{" +
                "status=" + getStatusDesc(status) +
                ", seq=" + seq +
                "}"
    }

    private fun getStatusDesc(status: Int): String {
        for (field in javaClass.declaredFields) {
            if ((field.modifiers and (Modifier.STATIC or Modifier.FINAL)) > 0) {
                try {
                    if (field.get(null) == Integer.valueOf(status)) {
                        return field.name
                    }
                } catch (e: IllegalAccessException) {
                    BluetoothLog.e(e)
                }
            }
        }
        return status.toString()
    }

    companion object {

        /**
         * 数据同步成功
         */
        const val SUCCESS = 0

        /**
         * 设备就绪
         */
        const val READY = 1

        /**
         * 设备繁忙
         */
        const val BUSY = 2

        /**
         * 同步超时
         */
        const val TIMEOUT = 3

        /**
         * 取消同步
         */
        const val CANCEL = 4

        /**
         * 同步丢包
         */
        const val SYNC = 5
    }
}
