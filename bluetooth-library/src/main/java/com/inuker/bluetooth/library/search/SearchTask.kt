package com.inuker.bluetooth.library.search

import android.os.Parcel
import android.os.Parcelable

/**
 * Created by dingjikenbo on 2016/8/28.
 */
class SearchTask : Parcelable {

    private var searchType: Int = 0
    private var searchDuration: Int = 0

    constructor() {
    }

    override fun describeContents(): Int {
        return 0
    }

    override fun writeToParcel(dest: Parcel, flags: Int) {
        dest.writeInt(this.searchType)
        dest.writeInt(this.searchDuration)
    }

    fun getSearchType(): Int {
        return searchType
    }

    fun setSearchType(searchType: Int) {
        this.searchType = searchType
    }

    fun getSearchDuration(): Int {
        return searchDuration
    }

    fun setSearchDuration(searchDuration: Int) {
        this.searchDuration = searchDuration
    }

    protected constructor(`in`: Parcel) {
        this.searchType = `in`.readInt()
        this.searchDuration = `in`.readInt()
    }

    companion object {
        @JvmField
        val CREATOR: Parcelable.Creator<SearchTask> = object : Parcelable.Creator<SearchTask> {
            override fun createFromParcel(source: Parcel): SearchTask {
                return SearchTask(source)
            }

            override fun newArray(size: Int): Array<SearchTask?> {
                return arrayOfNulls(size)
            }
        }
    }
}
