package com.inuker.bluetooth.library.utils;

import java.util.Random;

/* JADX INFO: loaded from: classes2.dex */
public class RandomUtils {
    private static Random mRandom;

    public static double randFloat() {
        if (mRandom == null) {
            mRandom = new Random();
            mRandom.setSeed(System.currentTimeMillis());
        }
        return mRandom.nextDouble();
    }
}
