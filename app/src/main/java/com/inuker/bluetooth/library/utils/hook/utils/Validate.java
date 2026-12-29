package com.inuker.bluetooth.library.utils.hook.utils;

/* JADX INFO: loaded from: classes2.dex */
public class Validate {
    public static void isTrue(boolean expression, String message, Object... values) {
        if (!expression) {
            throw new IllegalArgumentException(String.format(message, values));
        }
    }
}
