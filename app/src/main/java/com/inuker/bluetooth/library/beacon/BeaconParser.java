package com.inuker.bluetooth.library.beacon;

import com.inuker.bluetooth.library.utils.ByteUtils;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;
import kotlin.UByte;
import kotlin.UShort;

/* JADX INFO: loaded from: classes2.dex */
public class BeaconParser {
    private byte[] bytes;
    private ByteBuffer mByteBuffer;

    public BeaconParser(BeaconItem item) {
        this(item.bytes);
    }

    public BeaconParser(byte[] bytes) {
        this.bytes = bytes;
        this.mByteBuffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
    }

    public void setPosition(int position) {
        this.mByteBuffer.position(position);
    }

    public int readByte() {
        return this.mByteBuffer.get() & UByte.MAX_VALUE;
    }

    public int readShort() {
        return this.mByteBuffer.getShort() & UShort.MAX_VALUE;
    }

    public boolean getBit(int n, int index) {
        return ((1 << index) & n) != 0;
    }

    public static List<BeaconItem> parseBeacon(byte[] bytes) {
        BeaconItem item;
        ArrayList<BeaconItem> items = new ArrayList<>();
        int i = 0;
        while (i < bytes.length && (item = parse(bytes, i)) != null) {
            items.add(item);
            i += item.len + 1;
        }
        return items;
    }

    private static BeaconItem parse(byte[] bytes, int startIndex) {
        byte length;
        BeaconItem item = null;
        if (bytes.length - startIndex >= 2 && (length = bytes[startIndex]) > 0) {
            byte type = bytes[startIndex + 1];
            int firstIndex = startIndex + 2;
            if (firstIndex < bytes.length) {
                item = new BeaconItem();
                int endIndex = (firstIndex + length) - 2;
                if (endIndex >= bytes.length) {
                    endIndex = bytes.length - 1;
                }
                item.type = type & UByte.MAX_VALUE;
                item.len = length;
                item.bytes = ByteUtils.getBytes(bytes, firstIndex, endIndex);
            }
        }
        return item;
    }
}
