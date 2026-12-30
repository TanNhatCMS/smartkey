package com.inuker.bluetooth.library.connect.options

import android.os.Parcel
import android.os.Parcelable

/**
 * Created by dingjikerbo on 16/9/28.
 */
class BleConnectOptions : Parcelable {

    private var connectRetry = 0

    private var serviceDiscoverRetry = 0

    private var connectTimeout = 0

    private var serviceDiscoverTimeout = 0

    class Builder {

        companion object {
            private const val DEFAULT_CONNECT_RETRY = 0
            private const val DEFAULT_SERVICE_DISCOVER_RETRY = 0
            private const val DEFAULT_CONNECT_TIMEOUT = 30000
            private const val DEFAULT_SERVICE_DISCOVER_TIMEOUT = 30000
        }

        // Kotlin has no Java-style nested-class private access; internal keeps these
        // invisible outside the module while letting BleConnectOptions read them.
        internal var connectRetry = DEFAULT_CONNECT_RETRY

        internal var serviceDiscoverRetry = DEFAULT_SERVICE_DISCOVER_RETRY

        internal var connectTimeout = DEFAULT_CONNECT_TIMEOUT

        internal var serviceDiscoverTimeout = DEFAULT_SERVICE_DISCOVER_TIMEOUT

        fun setConnectRetry(retry: Int): Builder {
            connectRetry = retry
            return this
        }

        fun setServiceDiscoverRetry(retry: Int): Builder {
            serviceDiscoverRetry = retry
            return this
        }

        fun setConnectTimeout(timeout: Int): Builder {
            connectTimeout = timeout
            return this
        }

        fun setServiceDiscoverTimeout(timeout: Int): Builder {
            serviceDiscoverTimeout = timeout
            return this
        }

        fun build(): BleConnectOptions {
            return BleConnectOptions(this)
        }
    }

    constructor(builder: Builder) {
        this.connectRetry = builder.connectRetry
        this.serviceDiscoverRetry = builder.serviceDiscoverRetry
        this.connectTimeout = builder.connectTimeout
        this.serviceDiscoverTimeout = builder.serviceDiscoverTimeout
    }

    protected constructor(parcel: Parcel) {
        connectRetry = parcel.readInt()
        serviceDiscoverRetry = parcel.readInt()
        connectTimeout = parcel.readInt()
        serviceDiscoverTimeout = parcel.readInt()
    }

    override fun describeContents(): Int {
        return 0
    }

    override fun writeToParcel(dest: Parcel, flags: Int) {
        dest.writeInt(connectRetry)
        dest.writeInt(serviceDiscoverRetry)
        dest.writeInt(connectTimeout)
        dest.writeInt(serviceDiscoverTimeout)
    }

    fun getConnectRetry(): Int {
        return connectRetry
    }

    fun setConnectRetry(connectRetry: Int) {
        this.connectRetry = connectRetry
    }

    fun getServiceDiscoverRetry(): Int {
        return serviceDiscoverRetry
    }

    fun setServiceDiscoverRetry(serviceDiscoverRetry: Int) {
        this.serviceDiscoverRetry = serviceDiscoverRetry
    }

    fun getConnectTimeout(): Int {
        return connectTimeout
    }

    fun setConnectTimeout(connectTimeout: Int) {
        this.connectTimeout = connectTimeout
    }

    fun getServiceDiscoverTimeout(): Int {
        return serviceDiscoverTimeout
    }

    fun setServiceDiscoverTimeout(serviceDiscoverTimeout: Int) {
        this.serviceDiscoverTimeout = serviceDiscoverTimeout
    }

    override fun toString(): String {
        return "BleConnectOptions{" +
                "connectRetry=" + connectRetry +
                ", serviceDiscoverRetry=" + serviceDiscoverRetry +
                ", connectTimeout=" + connectTimeout +
                ", serviceDiscoverTimeout=" + serviceDiscoverTimeout +
                '}'
    }

    companion object {
        @JvmField
        val CREATOR: Parcelable.Creator<BleConnectOptions> = object : Parcelable.Creator<BleConnectOptions> {
            override fun createFromParcel(parcel: Parcel): BleConnectOptions {
                return BleConnectOptions(parcel)
            }

            override fun newArray(size: Int): Array<BleConnectOptions?> {
                return arrayOfNulls(size)
            }
        }
    }
}
