package com.inuker.bluetooth.library.utils

import java.util.Random

/**
 * Created by dingjikerbo on 2016/1/13.
 */
class RandomUtils {

    companion object {

        private var mRandom: Random? = null

        @JvmStatic
        fun randFloat(): Double {
            if (mRandom == null) {
                mRandom = Random()
                mRandom!!.setSeed(System.currentTimeMillis())
            }
            return mRandom!!.nextDouble()
        }
    }
}
