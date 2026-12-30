package com.inuker.bluetooth.library.model

import com.inuker.bluetooth.library.utils.ParcelCompat
import android.bluetooth.BluetoothGattCharacteristic
import android.os.Parcel
import android.os.ParcelUuid
import android.os.Parcelable

import java.util.UUID

/**
 * Created by dingjikerbo on 2016/9/5.
 */

class BleGattService : Parcelable, Comparable<Any?> {

    private var uuid: ParcelUuid? = null

    private var characters: MutableList<BleGattCharacter>? = null

    constructor(uuid: UUID, characters: Map<UUID, BluetoothGattCharacteristic>) {
        this.uuid = ParcelUuid(uuid)

        for (characteristic in characters.values) {
            getCharacters().add(BleGattCharacter(characteristic))
        }
    }

    protected constructor(`in`: Parcel) {
        uuid = ParcelCompat.read(`in`, ParcelUuid::class.java.classLoader, ParcelUuid::class.java)
        characters = `in`.createTypedArrayList(BleGattCharacter.CREATOR)
    }

    fun getUUID(): UUID {
        return uuid!!.getUuid()
    }

    fun getCharacters(): MutableList<BleGattCharacter> {
        if (characters == null) {
            characters = ArrayList()
        }
        return characters!!
    }

    override fun toString(): String {
        val sb = StringBuilder()
        sb.append(String.format("Service: %s\n", uuid))

        val characters = getCharacters()
        val size = characters.size
        for (i in 0 until size) {
            sb.append(String.format(">>> Character: %s", characters[i]))
            if (i != size - 1) {
                sb.append("\n")
            }
        }
        return sb.toString()
    }

    override fun compareTo(other: Any?): Int {
        if (other == null) {
            return 1
        }

        val anotherService = other as BleGattService
        return getUUID().compareTo(anotherService.getUUID())
    }

    override fun describeContents(): Int {
        return 0
    }

    override fun writeToParcel(dest: Parcel, flags: Int) {
        dest.writeParcelable(uuid, flags)
        dest.writeTypedList(characters)
    }

    companion object {

        @JvmField
        val CREATOR: Parcelable.Creator<BleGattService> = object : Parcelable.Creator<BleGattService> {
            override fun createFromParcel(source: Parcel): BleGattService {
                return BleGattService(source)
            }

            override fun newArray(size: Int): Array<BleGattService?> {
                return arrayOfNulls(size)
            }
        }
    }
}
