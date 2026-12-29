package com.inuker.bluetooth.library.channel.packet

/**
 * Created by dingjikerbo on 17/4/16.
 */

class InvalidPacket : Packet() {

    override fun toString(): String {
        return "InvalidPacket{}"
    }

    override fun getName(): String {
        return "invalid"
    }

    override fun toBytes(): ByteArray {
        return ByteArray(0)
    }
}
