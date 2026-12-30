package com.inuker.bluetooth.library.utils

import android.os.Build
import android.os.Parcel
import android.os.Parcelable

/** Parcel.readParcelable(ClassLoader) deprecated từ API 33. */
object ParcelCompat {

    @JvmStatic
    fun <T : Parcelable> read(source: Parcel, loader: ClassLoader?, clazz: Class<T>): T? {
        return if (Build.VERSION.SDK_INT >= 33) {
            source.readParcelable(loader, clazz)
        } else {
            @Suppress("DEPRECATION")
            source.readParcelable(loader)
        }
    }
}
