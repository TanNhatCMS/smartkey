package com.inuker.bluetooth.library.search;

import android.bluetooth.BluetoothDevice;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import com.inuker.bluetooth.library.search.response.BluetoothSearchResponse;
import com.inuker.bluetooth.library.utils.BluetoothLog;
import com.inuker.bluetooth.library.utils.BluetoothUtils;
import java.util.ArrayList;
import java.util.List;

/* JADX INFO: loaded from: classes2.dex */
public class BluetoothSearchRequest implements Handler.Callback {
    private static final int MSG_DEVICE_FOUND = 18;
    private static final int MSG_START_SEARCH = 17;
    private static final int SCAN_INTERVAL = 100;
    private BluetoothSearchTask mCurrentTask;
    private Handler mHandler;
    private BluetoothSearchResponse mSearchResponse;
    private List<BluetoothSearchTask> mSearchTaskList = new ArrayList();

    public BluetoothSearchRequest(SearchRequest request) {
        List<SearchTask> tasks = request.getTasks();
        for (SearchTask task : tasks) {
            this.mSearchTaskList.add(new BluetoothSearchTask(task));
        }
        this.mHandler = new Handler(Looper.myLooper(), this);
    }

    public void setSearchResponse(BluetoothSearchResponse response) {
        this.mSearchResponse = response;
    }

    public void start() {
        if (this.mSearchResponse != null) {
            this.mSearchResponse.onSearchStarted();
        }
        notifyConnectedBluetoothDevices();
        this.mHandler.sendEmptyMessageDelayed(17, 100L);
    }

    @Override // android.os.Handler.Callback
    public boolean handleMessage(Message msg) {
        switch (msg.what) {
            case 17:
                scheduleNewSearchTask();
                break;
            case 18:
                SearchResult device = (SearchResult) msg.obj;
                if (this.mSearchResponse != null) {
                    this.mSearchResponse.onDeviceFounded(device);
                }
                break;
        }
        return true;
    }

    private void scheduleNewSearchTask() {
        if (this.mSearchTaskList.size() > 0) {
            this.mCurrentTask = this.mSearchTaskList.remove(0);
            this.mCurrentTask.start(new BluetoothSearchTaskResponse(this.mCurrentTask));
        } else {
            this.mCurrentTask = null;
            if (this.mSearchResponse != null) {
                this.mSearchResponse.onSearchStopped();
            }
        }
    }

    public void cancel() {
        if (this.mCurrentTask != null) {
            this.mCurrentTask.cancel();
            this.mCurrentTask = null;
        }
        this.mSearchTaskList.clear();
        if (this.mSearchResponse != null) {
            this.mSearchResponse.onSearchCanceled();
        }
        this.mSearchResponse = null;
    }

    private void notifyConnectedBluetoothDevices() {
        boolean hasBleTask = false;
        boolean hasBscTask = false;
        for (BluetoothSearchTask task : this.mSearchTaskList) {
            if (task.isBluetoothLeSearch()) {
                hasBleTask = true;
            } else if (task.isBluetoothClassicSearch()) {
                hasBscTask = true;
            } else {
                throw new IllegalArgumentException("unknown search task type!");
            }
        }
        if (hasBleTask) {
            notifyConnectedBluetoothLeDevices();
        }
        if (hasBscTask) {
            notifyBondedBluetoothClassicDevices();
        }
    }

    private void notifyConnectedBluetoothLeDevices() {
        List<BluetoothDevice> devices = BluetoothUtils.getConnectedBluetoothLeDevices();
        for (BluetoothDevice device : devices) {
            notifyDeviceFounded(new SearchResult(device));
        }
    }

    private void notifyBondedBluetoothClassicDevices() {
        List<BluetoothDevice> devices = BluetoothUtils.getBondedBluetoothClassicDevices();
        for (BluetoothDevice device : devices) {
            notifyDeviceFounded(new SearchResult(device));
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void notifyDeviceFounded(SearchResult device) {
        this.mHandler.obtainMessage(18, device).sendToTarget();
    }

    private class BluetoothSearchTaskResponse implements BluetoothSearchResponse {
        BluetoothSearchTask task;

        BluetoothSearchTaskResponse(BluetoothSearchTask task) {
            this.task = task;
        }

        @Override // com.inuker.bluetooth.library.search.response.BluetoothSearchResponse
        public void onSearchStarted() {
            BluetoothLog.v(String.format("%s onSearchStarted", this.task));
        }

        @Override // com.inuker.bluetooth.library.search.response.BluetoothSearchResponse
        public void onDeviceFounded(SearchResult device) {
            BluetoothLog.v(String.format("onDeviceFounded %s", device));
            BluetoothSearchRequest.this.notifyDeviceFounded(device);
        }

        @Override // com.inuker.bluetooth.library.search.response.BluetoothSearchResponse
        public void onSearchStopped() {
            BluetoothLog.v(String.format("%s onSearchStopped", this.task));
            BluetoothSearchRequest.this.mHandler.sendEmptyMessageDelayed(17, 100L);
        }

        @Override // com.inuker.bluetooth.library.search.response.BluetoothSearchResponse
        public void onSearchCanceled() {
            BluetoothLog.v(String.format("%s onSearchCanceled", this.task));
        }
    }

    public String toString() {
        StringBuilder sb = new StringBuilder();
        for (BluetoothSearchTask task : this.mSearchTaskList) {
            sb.append(task.toString() + ", ");
        }
        return sb.toString();
    }
}
