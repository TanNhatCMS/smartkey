package com.bigkoo.alertview;

import vn.io.tannhatcms.smartkey.R;
/* JADX INFO: loaded from: classes.dex */
public class AlertAnimateUtil {
    private static final int INVALID = -1;

    static int getAnimationResource(int gravity, boolean isInAnimation) {
        switch (gravity) {
            case 17:
                return isInAnimation ? R.anim.fade_in_center : R.anim.fade_out_center;
            case 80:
                return isInAnimation ? R.anim.slide_in_bottom : R.anim.slide_out_bottom;
            default:
                return -1;
        }
    }
}
