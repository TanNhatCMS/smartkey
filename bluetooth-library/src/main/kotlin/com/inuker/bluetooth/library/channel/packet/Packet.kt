package com.inuker.bluetooth.library.channel.packet

import java.nio.ByteBuffer

/**
 * Created by dingjikerbo on 17/4/14.
 */

/**
 * 包分流控包和数据包，流控包又包括指令包和ACK包
 */
abstract class Packet {

    private class Header {
        var sn = 0
        var type = 0
        var command = 0
        var parameter = 0
        var value: ByteArray? = null
    }

    internal class Bytes internal constructor(
        @JvmField var value: ByteArray,

        // [start, end)
        @JvmField var start: Int,
        @JvmField var end: Int
    ) {

        internal constructor(value: ByteArray, start: Int) : this(value, start, value.size)

        internal fun getSize(): Int {
            return end - start
        }
    }

    companion object {

        internal const val BUFFER_SIZE = 20

        @JvmField
        internal val BUFFER = ByteArray(BUFFER_SIZE)

        /**
         * 流控包，非零都表示数据包
         */
        internal const val SN_CTR = 0

        /**
         * 指令包
         */
        const val TYPE_CMD = 0x00

        /**
         * ACK包
         */
        const val TYPE_ACK = 0x01

        const val ACK = "ack"
        const val DATA = "data"
        const val CTR = "ctr"

        @JvmStatic
        private fun parse(bytes: ByteArray): Header {
            val header = Header()
            val buffer = ByteBuffer.wrap(bytes)
            header.sn = buffer.getShort().toInt()
            header.value = bytes

            if (header.sn == SN_CTR) {
                header.type = buffer.get().toInt()
                header.command = buffer.get().toInt()
                header.parameter = buffer.getInt()
            }

            return header
        }

        @JvmStatic
        fun getPacket(bytes: ByteArray): Packet {
            val header = parse(bytes)

            if (header.sn == 0) {
                return getFlowPacket(header)
            }
            return getDataPacket(header)
        }

        /**
         * 流控包分两种，流控和ACK
         */
        @JvmStatic
        private fun getFlowPacket(header: Header): Packet {
            val parameter = header.parameter

            when (header.type) {
                0 -> {
                    val frames = parameter shr 16
                    return CTRPacket(frames)
                }

                1 -> {
                    val status = parameter shr 16
                    val seq = parameter and 0xffff
                    return ACKPacket(status, seq)
                }

                else -> return InvalidPacket()
            }
        }

        @JvmStatic
        private fun getDataPacket(header: Header): Packet {
            return DataPacket(header.sn, Bytes(header.value!!, 2))
        }
    }

    abstract fun getName(): String

    abstract fun toBytes(): ByteArray
}
