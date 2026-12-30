package com.inuker.bluetooth.library.channel.packet

import com.inuker.bluetooth.library.utils.ByteUtils

import java.nio.ByteBuffer
import java.util.Arrays

/**
 * Created by dingjikerbo on 17/4/16.
 */

class DataPacket internal constructor(private val seq: Int, private val bytes: Bytes) : Packet() {

    constructor(seq: Int, value: ByteArray, start: Int, end: Int) : this(seq, Bytes(value, start, end))

    // only last frame has crc
    private var crc: ByteArray? = null

    fun getSeq(): Int {
        return seq
    }

    fun getDataLength(): Int {
        return bytes.getSize()
    }

    override fun getName(): String {
        return Packet.DATA
    }

    fun setLastFrame() {
        bytes.end -= 2
        crc = ByteUtils.get(bytes.value, bytes.end, 2)
    }

    fun getCrc(): ByteArray? {
        return crc
    }

    override fun toBytes(): ByteArray {
        val buffer: ByteBuffer

        val packetSize = getDataLength() + 2

        if (packetSize == Packet.BUFFER_SIZE) {
            Arrays.fill(Packet.BUFFER, 0.toByte())
            buffer = ByteBuffer.wrap(Packet.BUFFER)
        } else {
            buffer = ByteBuffer.allocate(packetSize)
        }

        buffer.putShort(seq.toShort())
        fillByteBuffer(buffer)

        return buffer.array()
    }

    fun fillByteBuffer(buffer: ByteBuffer) {
        buffer.put(bytes.value, bytes.start, getDataLength())
    }

    override fun toString(): String {
        return "DataPacket{" +
                "seq=" + seq +
                ", size=" + bytes.getSize() +
//                ", value=0x" + ByteUtils.byteToString(value) +
                "}"
    }
}
