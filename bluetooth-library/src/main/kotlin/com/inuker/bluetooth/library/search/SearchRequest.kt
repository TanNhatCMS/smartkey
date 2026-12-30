package com.inuker.bluetooth.library.search

import android.os.Parcel
import android.os.Parcelable

import com.inuker.bluetooth.library.Constants
import com.inuker.bluetooth.library.utils.BluetoothUtils

/**
 * Created by dingjikenbo on 2016/8/28.
 */
class SearchRequest : Parcelable {

    private var tasks: List<SearchTask>? = null

    constructor() {
    }

    override fun describeContents(): Int {
        return 0
    }

    override fun writeToParcel(dest: Parcel, flags: Int) {
        dest.writeTypedList(tasks)
    }

    protected constructor(`in`: Parcel) {
        val list = ArrayList<SearchTask>()
        `in`.readTypedList(list, SearchTask.CREATOR)
        this.tasks = list
    }

    fun getTasks(): List<SearchTask>? {
        return tasks
    }

    fun setTasks(tasks: List<SearchTask>?) {
        this.tasks = tasks
    }

    class Builder {
        private val tasks: MutableList<SearchTask> = ArrayList()

        fun searchBluetoothLeDevice(duration: Int): Builder {
            if (BluetoothUtils.isBleSupported()) {
                val search = SearchTask()
                search.setSearchType(Constants.SEARCH_TYPE_BLE)
                search.setSearchDuration(duration)
                tasks.add(search)
            }
            return this
        }

        fun searchBluetoothLeDevice(duration: Int, times: Int): Builder {
            for (i in 0 until times) {
                searchBluetoothLeDevice(duration)
            }
            return this
        }

        fun searchBluetoothClassicDevice(duration: Int): Builder {
            val search = SearchTask()
            search.setSearchType(Constants.SEARCH_TYPE_CLASSIC)
            search.setSearchDuration(duration)
            tasks.add(search)
            return this
        }

        fun searchBluetoothClassicDevice(duration: Int, times: Int): Builder {
            for (i in 0 until times) {
                searchBluetoothClassicDevice(duration)
            }
            return this
        }

        fun build(): SearchRequest {
            val group = SearchRequest()
            group.setTasks(tasks)
            return group
        }
    }

    companion object {
        @JvmField
        val CREATOR: Parcelable.Creator<SearchRequest> = object : Parcelable.Creator<SearchRequest> {
            override fun createFromParcel(source: Parcel): SearchRequest {
                return SearchRequest(source)
            }

            override fun newArray(size: Int): Array<SearchRequest?> {
                return arrayOfNulls(size)
            }
        }
    }
}
