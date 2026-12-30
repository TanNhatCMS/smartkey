package com.inuker.bluetooth.library.model

import com.inuker.bluetooth.library.utils.ParcelCompat
import android.bluetooth.BluetoothGattCharacteristic
import android.os.Parcel
import android.os.ParcelUuid
import android.os.Parcelable

import java.util.UUID

/**
 * Created by dingjikerbo on 2016-11-17.
 */

class BleGattCharacter : Parcelable {

    private var uuid: ParcelUuid? = null

    private var property: Int = 0

    private var permissions: Int = 0

    private var descriptors: MutableList<BleGattDescriptor>? = null

    protected constructor(`in`: Parcel) {
        uuid = ParcelCompat.read(`in`, ParcelUuid::class.java.classLoader, ParcelUuid::class.java)
        property = `in`.readInt()
        permissions = `in`.readInt()
        descriptors = `in`.createTypedArrayList(BleGattDescriptor.CREATOR)
    }

    constructor(characteristic: BluetoothGattCharacteristic) {
        this.uuid = ParcelUuid(characteristic.getUuid())
        this.property = characteristic.getProperties()
        this.permissions = characteristic.getPermissions()

        for (descriptor in characteristic.getDescriptors()) {
            getDescriptors().add(BleGattDescriptor(descriptor))
        }
    }

    override fun describeContents(): Int {
        return 0
    }

    override fun writeToParcel(dest: Parcel, flags: Int) {
        dest.writeParcelable(uuid, flags)
        dest.writeInt(property)
        dest.writeInt(permissions)
        dest.writeTypedList(descriptors)
    }

    fun getUuid(): UUID {
        return uuid!!.getUuid()
    }

    fun setUuid(uuid: ParcelUuid?) {
        this.uuid = uuid
    }

    fun getProperty(): Int {
        return property
    }

    fun setProperty(property: Int) {
        this.property = property
    }

    fun getPermissions(): Int {
        return permissions
    }

    fun setPermissions(permissions: Int) {
        this.permissions = permissions
    }

    fun getDescriptors(): MutableList<BleGattDescriptor> {
        if (descriptors == null) {
            descriptors = ArrayList()
        }
        return descriptors!!
    }

    fun setDescriptors(descriptors: MutableList<BleGattDescriptor>?) {
        this.descriptors = descriptors
    }

    override fun toString(): String {
        return "BleGattCharacter{" +
                "uuid=" + uuid +
                ", property=" + property +
                ", permissions=" + permissions +
                ", descriptors=" + descriptors +
                '}'
    }

    companion object {

        @JvmField
        val CREATOR: Parcelable.Creator<BleGattCharacter> = object : Parcelable.Creator<BleGattCharacter> {
            override fun createFromParcel(source: Parcel): BleGattCharacter {
                return BleGattCharacter(source)
            }

            override fun newArray(size: Int): Array<BleGattCharacter?> {
                return arrayOfNulls(size)
            }
        }
    }
}
