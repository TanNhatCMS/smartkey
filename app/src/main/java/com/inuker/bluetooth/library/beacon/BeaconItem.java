package com.inuker.bluetooth.library.beacon;

import com.inuker.bluetooth.library.utils.ByteUtils;
import kotlin.UByte;

/* JADX INFO: loaded from: classes2.dex */
public class BeaconItem {
    public byte[] bytes;
    public int len;
    public int type;

    public String toString() {
        String format;
        StringBuilder sb = new StringBuilder();
        sb.append(String.format("@Len = %02X, @Type = 0x%02X", Integer.valueOf(this.len), Integer.valueOf(this.type)));
        switch (this.type) {
            case 8:
            case 9:
                format = "%c";
                break;
            default:
                format = "%02X ";
                break;
        }
        sb.append(" -> ");
        StringBuilder sbSub = new StringBuilder();
        try {
            for (byte b : this.bytes) {
                sbSub.append(String.format(format, Integer.valueOf(b & UByte.MAX_VALUE)));
            }
            sb.append(sbSub.toString());
        } catch (Exception e) {
            sb.append(ByteUtils.byteToString(this.bytes));
        }
        return sb.toString();
    }
}
