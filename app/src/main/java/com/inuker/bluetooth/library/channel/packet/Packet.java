package com.inuker.bluetooth.library.channel.packet;

import java.nio.ByteBuffer;

/* JADX INFO: loaded from: classes2.dex */
public abstract class Packet {
    public static final String ACK = "ack";
    static final byte[] BUFFER = new byte[20];
    static final int BUFFER_SIZE = 20;
    public static final String CTR = "ctr";
    public static final String DATA = "data";
    static final int SN_CTR = 0;
    public static final int TYPE_ACK = 1;
    public static final int TYPE_CMD = 0;

    public abstract String getName();

    public abstract byte[] toBytes();

    private static class Header {
        int command;
        int parameter;
        int sn;
        int type;
        byte[] value;

        private Header() {
        }
    }

    static class Bytes {
        int end;
        int start;
        byte[] value;

        Bytes(byte[] value, int start) {
            this(value, start, value.length);
        }

        Bytes(byte[] value, int start, int end) {
            this.value = value;
            this.start = start;
            this.end = end;
        }

        int getSize() {
            return this.end - this.start;
        }
    }

    private static Header parse(byte[] bytes) {
        Header header = new Header();
        ByteBuffer buffer = ByteBuffer.wrap(bytes);
        header.sn = buffer.getShort();
        header.value = bytes;
        if (header.sn == 0) {
            header.type = buffer.get();
            header.command = buffer.get();
            header.parameter = buffer.getInt();
        }
        return header;
    }

    public static Packet getPacket(byte[] bytes) {
        Header header = parse(bytes);
        switch (header.sn) {
            case 0:
                return getFlowPacket(header);
            default:
                return getDataPacket(header);
        }
    }

    private static Packet getFlowPacket(Header header) {
        int parameter = header.parameter;
        switch (header.type) {
            case 0:
                int status = parameter >> 16;
                return new CTRPacket(status);
            case 1:
                int status2 = parameter >> 16;
                int seq = 65535 & parameter;
                return new ACKPacket(status2, seq);
            default:
                return new InvalidPacket();
        }
    }

    private static Packet getDataPacket(Header header) {
        return new DataPacket(header.sn, new Bytes(header.value, 2));
    }
}
