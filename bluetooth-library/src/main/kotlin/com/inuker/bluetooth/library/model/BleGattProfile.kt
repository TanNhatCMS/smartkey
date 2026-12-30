package com.inuker.bluetooth.library.model

import android.bluetooth.BluetoothGattCharacteristic
import android.os.Parcel
import android.os.Parcelable

import com.inuker.bluetooth.library.utils.ListUtils

import java.util.Collections
import java.util.UUID

/**
 * Created by dingjikerbo on 2016/9/5.
 */

class BleGattProfile : Parcelable {

    private var services: MutableList<BleGattService>? = null

    constructor(map: Map<UUID, Map<UUID, BluetoothGattCharacteristic>>) {
        val itor = map.entries.iterator()

        val serviceList = ArrayList<BleGattService>()

        while (itor.hasNext()) {
            val entry = itor.next()
            val serviceUUID = entry.key
            val characters = entry.value

            val service = BleGattService(serviceUUID, characters)
            if (!serviceList.contains(service)) {
                serviceList.add(service)
            }
        }

        addServices(serviceList)
    }

    constructor(`in`: Parcel) {
        `in`.readTypedList(getServices(), BleGattService.CREATOR)
    }

    fun addServices(services: MutableList<BleGattService>) {
        Collections.sort(services)
        getServices().addAll(services)
    }

    fun getServices(): MutableList<BleGattService> {
        if (services == null) {
            services = ArrayList()
        }
        return services!!
    }

    fun getService(serviceId: UUID?): BleGattService? {
        if (serviceId == null) {
            return null
        }

        val services = getServices()
        for (service in services) {
            if (service.getUUID() == serviceId) {
                return service
            }
        }

        return null
    }

    fun containsCharacter(serviceId: UUID?, characterId: UUID?): Boolean {
        if (serviceId == null || characterId == null) {
            return false
        }

        val service = getService(serviceId)
        if (service != null) {
            val characters = service.getCharacters()
            if (ListUtils.isEmpty(characters)) {
                for (character in characters) {
                    if (characterId == character.getUuid()) {
                        return true
                    }
                }
            }
        }

        return false
    }

    override fun writeToParcel(dest: Parcel, flags: Int) {
        dest.writeTypedList(getServices())
    }

    override fun describeContents(): Int {
        return 0
    }

    override fun toString(): String {
        val sb = StringBuilder()
        for (service in services!!) {
            sb.append(service).append("\n")
        }
        return sb.toString()
    }

    companion object {

        @JvmField
        val CREATOR: Parcelable.Creator<BleGattProfile> = object : Parcelable.Creator<BleGattProfile> {
            override fun createFromParcel(source: Parcel): BleGattProfile {
                return BleGattProfile(source)
            }

            override fun newArray(size: Int): Array<BleGattProfile?> {
                return arrayOfNulls(size)
            }
        }
    }
}
