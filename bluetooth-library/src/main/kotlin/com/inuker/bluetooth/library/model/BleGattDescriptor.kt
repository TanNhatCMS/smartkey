package com.inuker.bluetooth.library.model

import com.inuker.bluetooth.library.utils.ParcelCompat
import android.bluetooth.BluetoothGattDescriptor
import android.os.Parcel
import android.os.ParcelUuid
import android.os.Parcelable

import java.util.Arrays

/**
 * Created by liwentian on 2017/3/24.
 */

class BleGattDescriptor : Parcelable {

    private var mUuid: ParcelUuid? = null

    private var mPermissions: Int = 0

    private var mValue: ByteArray? = null

    protected constructor(`in`: Parcel) {
        mUuid = ParcelCompat.read(`in`, ParcelUuid::class.java.classLoader, ParcelUuid::class.java)
        mPermissions = `in`.readInt()
        mValue = `in`.createByteArray()
    }

        @Suppress("DEPRECATION")
    constructor(descriptor: BluetoothGattDescriptor) {
        this.mUuid = ParcelUuid(descriptor.getUuid())
        this.mPermissions = descriptor.getPermissions()
        this.mValue = descriptor.value
    }

    override fun describeContents(): Int {
        return 0
    }

    override fun writeToParcel(dest: Parcel, flags: Int) {
        dest.writeParcelable(mUuid, flags)
        dest.writeInt(mPermissions)
        dest.writeByteArray(mValue)
    }

    fun getmUuid(): ParcelUuid? {
        return mUuid
    }

    fun setmUuid(mUuid: ParcelUuid?) {
        this.mUuid = mUuid
    }

    fun getmPermissions(): Int {
        return mPermissions
    }

    fun setmPermissions(mPermissions: Int) {
        this.mPermissions = mPermissions
    }

    fun getmValue(): ByteArray? {
        return mValue
    }

    fun setmValue(mValue: ByteArray?) {
        this.mValue = mValue
    }

    override fun toString(): String {
        return "BleGattDescriptor{" +
                "mUuid=" + mUuid +
                ", mPermissions=" + mPermissions +
                ", mValue=" + Arrays.toString(mValue) +
                '}'
    }

    companion object {

        @JvmField
        val CREATOR: Parcelable.Creator<BleGattDescriptor> = object : Parcelable.Creator<BleGattDescriptor> {
            override fun createFromParcel(source: Parcel): BleGattDescriptor {
                return BleGattDescriptor(source)
            }

            override fun newArray(size: Int): Array<BleGattDescriptor?> {
                return arrayOfNulls(size)
            }
        }
    }
}
