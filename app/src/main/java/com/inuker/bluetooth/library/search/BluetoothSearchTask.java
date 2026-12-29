package com.inuker.bluetooth.library.search;

import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import androidx.core.os.EnvironmentCompat;
import com.inuker.bluetooth.library.search.response.BluetoothSearchResponse;

/* JADX INFO: loaded from: classes2.dex */
public class BluetoothSearchTask implements Handler.Callback {
    private static final int MSG_SEARCH_TIMEOUT = 34;
    private BluetoothSearcher mBluetoothSearcher;
    private Handler mHandler;
    private int searchDuration;
    private int searchType;

    public BluetoothSearchTask(SearchTask task) {
        setSearchType(task.getSearchType());
        setSearchDuration(task.getSearchDuration());
        this.mHandler = new Handler(Looper.myLooper(), this);
    }

    public void setSearchType(int searchType) {
        this.searchType = searchType;
    }

    public void setSearchDuration(int searchDuration) {
        this.searchDuration = searchDuration;
    }

    public boolean isBluetoothLeSearch() {
        return this.searchType == 2;
    }

    public boolean isBluetoothClassicSearch() {
        return this.searchType == 1;
    }

    private BluetoothSearcher getBluetoothSearcher() {
        if (this.mBluetoothSearcher == null) {
            this.mBluetoothSearcher = BluetoothSearcher.newInstance(this.searchType);
        }
        return this.mBluetoothSearcher;
    }

    public void start(BluetoothSearchResponse response) {
        getBluetoothSearcher().startScanBluetooth(response);
        this.mHandler.sendEmptyMessageDelayed(34, this.searchDuration);
    }

    public void cancel() {
        this.mHandler.removeCallbacksAndMessages(null);
        getBluetoothSearcher().cancelScanBluetooth();
    }

    public String toString() {
        String type;
        if (isBluetoothLeSearch()) {
            type = "Ble";
        } else if (isBluetoothClassicSearch()) {
            type = "classic";
        } else {
            type = EnvironmentCompat.MEDIA_UNKNOWN;
        }
        return this.searchDuration >= 1000 ? String.format("%s search (%ds)", type, Integer.valueOf(this.searchDuration / 1000)) : String.format("%s search (%.1fs)", type, Double.valueOf((((double) this.searchDuration) * 1.0d) / 1000.0d));
    }

    @Override // android.os.Handler.Callback
    public boolean handleMessage(Message msg) {
        switch (msg.what) {
            case 34:
                getBluetoothSearcher().stopScanBluetooth();
                break;
        }
        return true;
    }
}
