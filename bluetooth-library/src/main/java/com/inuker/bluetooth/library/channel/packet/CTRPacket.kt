package com.inuker.bluetooth.library.channel.packet

import java.nio.ByteBuffer

/**
 * Created by dingjikerbo on 17/4/15.
 */

class CTRPacket(private val frameCount: Int) : Packet() {

    fun getFrameCount(): Int {
        return frameCount
    }

    override fun getName(): String {
        return Packet.CTR
    }

    override fun toBytes(): ByteArray {
        val buffer = ByteBuffer.wrap(Packet.BUFFER)
        buffer.putShort(Packet.SN_CTR.toShort())
        buffer.put(Packet.TYPE_CMD.toByte())
        buffer.put(0.toByte()) // ctr包command暂设为空
        buffer.putShort(frameCount.toShort())
        return buffer.array()
    }

    override fun toString(): String {
        return "FlowPacket{" +
                "frameCount=" + frameCount +
                "}"
    }
}
