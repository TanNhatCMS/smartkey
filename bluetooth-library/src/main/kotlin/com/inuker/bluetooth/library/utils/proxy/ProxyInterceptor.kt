package com.inuker.bluetooth.library.utils.proxy

import java.lang.reflect.Method

/**
 * Created by dingjikerbo on 2016/9/18.
 */
interface ProxyInterceptor {
    fun onIntercept(`object`: Any, method: Method, args: Array<Any?>): Boolean
}
