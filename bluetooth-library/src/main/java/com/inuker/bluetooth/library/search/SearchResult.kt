package com.inuker.bluetooth.library.search

import com.inuker.bluetooth.library.utils.ParcelCompat
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.os.Parcel
import android.os.Parcelable
import android.text.TextUtils

/**
 * Created by dingjikenbo on 2016/8/28.
 */
class SearchResult : Parcelable {

    @JvmField
    var device: BluetoothDevice? = null

    @JvmField
    var rssi: Int = 0

    @JvmField
    var scanRecord: ByteArray? = null

    constructor(device: BluetoothDevice?) : this(device, 0, null)

    constructor(device: BluetoothDevice?, rssi: Int, scanRecord: ByteArray?) {
        this.device = device
        this.rssi = rssi
        this.scanRecord = scanRecord
    }

    fun getName(): String {
        @SuppressLint("MissingPermission") val n: String? = device!!.name
        return if (TextUtils.isEmpty(n)) "NULL" else n!!
    }

    fun getAddress(): String {
        return device?.address ?: ""
    }

    override fun toString(): String {
        // TODO Auto-generated method stub
        return ", mac = " + device!!.address
    }

    override fun describeContents(): Int {
        return 0
    }

    override fun writeToParcel(dest: Parcel, flags: Int) {
        dest.writeParcelable(this.device, 0)
        dest.writeInt(this.rssi)
        dest.writeByteArray(this.scanRecord)
    }

    constructor(`in`: Parcel) {
        this.device = ParcelCompat.read(`in`, BluetoothDevice::class.java.classLoader, BluetoothDevice::class.java)
        this.rssi = `in`.readInt()
        this.scanRecord = `in`.createByteArray()
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other == null || javaClass != other.javaClass) return false

        val that = other as SearchResult

        return device!! == that.device
    }

    override fun hashCode(): Int {
        return device!!.hashCode()
    }

    companion object {
        @JvmField
        val CREATOR: Parcelable.Creator<SearchResult> = object : Parcelable.Creator<SearchResult> {
            override fun createFromParcel(source: Parcel): SearchResult {
                return SearchResult(source)
            }

            override fun newArray(size: Int): Array<SearchResult?> {
                return arrayOfNulls(size)
            }
        }
    }
}
