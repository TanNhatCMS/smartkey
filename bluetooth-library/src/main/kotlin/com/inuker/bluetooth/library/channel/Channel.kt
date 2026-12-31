package com.inuker.bluetooth.library.channel

/**
 * Created by dingjikerbo on 17/4/14.
 */

import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.util.SparseArray

import com.inuker.bluetooth.library.BluetoothContext
import com.inuker.bluetooth.library.channel.packet.ACKPacket
import com.inuker.bluetooth.library.channel.packet.CTRPacket
import com.inuker.bluetooth.library.channel.packet.DataPacket
import com.inuker.bluetooth.library.channel.packet.Packet
import com.inuker.bluetooth.library.utils.BluetoothLog
import com.inuker.bluetooth.library.utils.ByteUtils
import com.inuker.bluetooth.library.utils.proxy.ProxyBulk
import com.inuker.bluetooth.library.utils.proxy.ProxyInterceptor
import com.inuker.bluetooth.library.utils.proxy.ProxyUtils

import java.lang.reflect.Method
import java.nio.ByteBuffer
import java.util.Arrays
import java.util.concurrent.TimeoutException

/**
 * 要保证所有操作都在同一个线程
 */
abstract class Channel : IChannel, ProxyInterceptor {

    companion object {

        private const val TIMEOUT: Long = 5000
        private const val MSG_WRITE_CALLBACK = 1
        private const val TIMER_EXCEPTION = "exception"
    }

    private var mCurrentState: ChannelState = ChannelState.IDLE

    private var mBytesToWrite: ByteArray? = null

    /**
     * 收到的包
     */
    private var mPacketRecv: SparseArray<Packet>
    private var mCurrentSync = 0

    /**
     * 发端要记录总字节数
     */
    private var mTotalBytes = 0

    /**
     * 收端要记录总帧数
     */
    private var mFrameCount = 0

    private var mChannelCallback: ChannelCallback? = null

    private var mWorkerHandler: Handler

    private var mChannel: IChannel

    private var mLastSync = 0

    override fun onRead(bytes: ByteArray) {
        mChannel.onRead(bytes)
    }

    override fun send(value: ByteArray, callback: ChannelCallback) {
        BluetoothLog.e(String.format(">>> send %d bytes", value.size))
        mChannel.send(value, callback)
    }

    private val mSyncPacketHandler: IChannelStateHandler = object : IChannelStateHandler {

        override fun handleState(vararg args: Any?) {
            assertRuntime(false)

            val dataPacket = args[0] as DataPacket

            if (dataPacket.getSeq() != mCurrentSync) {
                BluetoothLog.w("sync packet not matched!!")
                return
            }

            if (onDataPacketRecvd(dataPacket)) {
                BluetoothLog.w("sync packet repeated!!")
                return
            }

            mLastSync = mCurrentSync
            mCurrentSync = 0

            startSyncPacket()
        }
    }

    /**
     * 收到数据包的回调
     */
    private val mRecvDataHandler: IChannelStateHandler = object : IChannelStateHandler {

        override fun handleState(vararg args: Any?) {
            assertRuntime(false)

            val dataPacket = args[0] as DataPacket

            if (onDataPacketRecvd(dataPacket)) {
                BluetoothLog.w("dataPacket repeated!!")
                return
            }

            if (dataPacket.getSeq() == mFrameCount) {
                // 如果最后一帧收到了，说明对端发送完毕了
                startSyncPacket()
            } else {
                startTimer(TIMEOUT, object : Timer.TimerCallback("WaitData") {
                    override fun onTimerCallback() {
                        startSyncPacket()
                    }
                })
            }
        }
    }

    /**
     * 收到流控包的回调
     */
    private val mRecvCTRHandler: IChannelStateHandler = object : IChannelStateHandler {

        override fun handleState(vararg args: Any?) {
            assertRuntime(false)

            val ctrPacket = args[0] as CTRPacket
            mFrameCount = ctrPacket.getFrameCount()
            val ackPacket = ACKPacket(ACKPacket.READY)

            setCurrentState(ChannelState.READY)

            performWrite(ackPacket, object : ChannelCallback {
                override fun onCallback(code: Int) {
                    assertRuntime(false)
                    if (code == Code.SUCCESS) {
                        setCurrentState(ChannelState.READING)
                        startTimer()
                    } else {
                        resetChannelStatus()
                    }
                }
            })
        }
    }

    private val mWaitStartACKHandler: IChannelStateHandler = object : IChannelStateHandler {
        override fun handleState(vararg args: Any?) {
            assertRuntime(false)
            setCurrentState(ChannelState.WAIT_START_ACK)
            startTimer()
        }
    }

    private val mTimeoutHandler: Timer.TimerCallback = object : Timer.TimerCallback(javaClass.simpleName) {

        override fun onTimerCallback() {
            assertRuntime(false)
            onSendCallback(Code.TIMEOUT)
            resetChannelStatus()
        }
    }

    /**
     * 收到ACK包的回调
     */
    private val mRecvACKHandler: IChannelStateHandler = object : IChannelStateHandler {

        override fun handleState(vararg args: Any?) {
            assertRuntime(false)

            val ackPacket = args[0] as ACKPacket

            when (ackPacket.getStatus()) {
                ACKPacket.READY -> {
                    stopTimer()
                    setCurrentState(ChannelState.WRITING)
                    sendDataPacket(0, true)
                }

                ACKPacket.SYNC -> {
                    val index = ackPacket.getSeq()
                    if (index >= 1 && index <= mFrameCount) {
                        sendDataPacket(index - 1, false)
                        startTimer()
                    }
                }

                ACKPacket.SUCCESS -> {
                    onSendCallback(Code.SUCCESS)
                    resetChannelStatus()
                }

                else -> {
                    onSendCallback(Code.FAIL)
                    resetChannelStatus()
                }
            }
        }
    }

    private val STATE_MACHINE: Array<ChannelStateBlock> = arrayOf(
        ChannelStateBlock(ChannelState.READY, ChannelEvent.SEND_CTR, mWaitStartACKHandler),
        ChannelStateBlock(ChannelState.WAIT_START_ACK, ChannelEvent.RECV_ACK, mRecvACKHandler),
        ChannelStateBlock(ChannelState.SYNC, ChannelEvent.RECV_ACK, mRecvACKHandler),
        ChannelStateBlock(ChannelState.IDLE, ChannelEvent.RECV_CTR, mRecvCTRHandler),
        ChannelStateBlock(ChannelState.READING, ChannelEvent.RECV_DATA, mRecvDataHandler),
        ChannelStateBlock(ChannelState.SYNC_ACK, ChannelEvent.RECV_DATA, mSyncPacketHandler),
    )

    /**
     * 这个函数主要是为了记录写出去的所有包
     * 执行写要放在UI线程
     */
    private fun performWrite(packet: Packet, callback: ChannelCallback?) {
        assertRuntime(false)

        if (callback == null) {
            throw NullPointerException("callback can't be null")
        }

        // 此处为防止底层写没回调，故抛异常提示
        if (!isTimerOn()) {
            startExceptionTimer()
        }

        val bytes = packet.toBytes()
        BluetoothLog.w(String.format("%s: packet %s", getLogTag(), packet.getName()))

        BluetoothContext.post(object : Runnable {
            override fun run() {
                write(bytes, WriteCallback(callback))
            }
        })
    }

    private inner class WriteCallback(var callback: ChannelCallback) : ChannelCallback {

        override fun onCallback(code: Int) {
            if (isExceptionTimerOn()) {
                stopTimer()
            }

            mWorkerHandler.obtainMessage(MSG_WRITE_CALLBACK, code, 0, callback).sendToTarget()
        }
    }

    private fun sendStartFlowPacket() {
        assertRuntime(false)

        val flowPacket = CTRPacket(mFrameCount)

        performWrite(flowPacket, object : ChannelCallback {
            override fun onCallback(code: Int) {
                assertRuntime(false)

                if (code == Code.SUCCESS) {
                    onPostState(ChannelEvent.SEND_CTR)
                } else {
                    onSendCallback(Code.FAIL)
                    resetChannelStatus()
                }
            }
        })
    }

    private fun onSendCallback(code: Int) {
        assertRuntime(false)

        BluetoothLog.v(String.format("%s: code = %d", getLogTag(), code))

        if (mChannelCallback != null) {
            mChannelCallback!!.onCallback(code)
        }
    }

    private fun onDataPacketRecvd(packet: DataPacket): Boolean {
        assertRuntime(false)

        // 如果对端包发重复了，则直接忽略
        if (mPacketRecv.get(packet.getSeq()) != null) {
            return true
        }

        if (packet.getSeq() == mFrameCount) {
            packet.setLastFrame()
        }

        mPacketRecv.put(packet.getSeq(), packet)
        mTotalBytes += packet.getDataLength()
        stopTimer()

        return false
    }

    /**
     * 认为对端发送完毕了，可以开始同步了
     */
    private fun startSyncPacket() {
        assertRuntime(false)

        BluetoothLog.v(getLogTag())

        startTimer()
        setCurrentState(ChannelState.SYNC)

        if (!syncLostPacket()) {
            // 所有包都同步完了

            val bytes = getTotalRecvdBytes()

            if (!ByteUtils.isEmpty(bytes)) {
                val ackPacket = ACKPacket(ACKPacket.SUCCESS)
                performWrite(ackPacket, object : ChannelCallback {
                    override fun onCallback(code: Int) {
                        assertRuntime(false)
                        resetChannelStatus()

                        if (code == Code.SUCCESS) {
                            dispatchOnReceive(bytes)
                        }
                    }
                })
            } else {
                resetChannelStatus()
            }
        } else {
            // 什么都不做
        }
    }

    private fun dispatchOnReceive(bytes: ByteArray) {
        BluetoothLog.e(String.format(">>> receive: %d bytes", bytes.size))
        BluetoothContext.post(RecvCallback(bytes))
    }

    private inner class RecvCallback(private var bytes: ByteArray) : Runnable {

        override fun run() {
            onRecv(bytes)
        }
    }

    private fun getTotalRecvdBytes(): ByteArray {
        assertRuntime(false)

        if (mPacketRecv.size() != mFrameCount) {
            throw IllegalStateException()
        }

        BluetoothLog.v(String.format("%s: totalBytes = %d", getLogTag(), mTotalBytes))

        val buffer = ByteBuffer.allocate(mTotalBytes)

        for (i in 1..mFrameCount) {
            val packet = mPacketRecv.get(i) as DataPacket

            packet.fillByteBuffer(buffer)

            if (i == mFrameCount) {
                if (!checkCRC(buffer.array(), packet.getCrc()!!)) {
                    BluetoothLog.e("check crc failed!!")
                    return ByteUtils.EMPTY_BYTES
                }
            }
        }

        return buffer.array()
    }

    private fun syncLostPacket(): Boolean {
        assertRuntime(false)

        BluetoothLog.v(getLogTag())

        var i = mLastSync + 1

        while (i <= mFrameCount) {
            if (mPacketRecv.get(i) == null) {
                break
            }
            i++
        }

        if (i <= mFrameCount) {
            mCurrentSync = i

            val ackPacket = ACKPacket(ACKPacket.SYNC, i)
            performWrite(ackPacket, object : ChannelCallback {
                override fun onCallback(code: Int) {
                    assertRuntime(false)
                    if (code == Code.SUCCESS) {
                        setCurrentState(ChannelState.SYNC_ACK)
                        startTimer()
                    } else {
                        resetChannelStatus()
                    }
                }
            })

            return true
        }

        return false
    }

    private fun resetChannelStatus() {
        assertRuntime(false)

        BluetoothLog.v(getLogTag())

        stopTimer()
        setCurrentState(ChannelState.IDLE)
        mBytesToWrite = null
        mFrameCount = 0
        mChannelCallback = null
        mPacketRecv.clear()
        mCurrentSync = 0
        mLastSync = 0
        mTotalBytes = 0
    }

    /**
     * @param index  包的索引，从0开始
     * @param looped 是否要循环发送下一个包
     */
    private fun sendDataPacket(index: Int, looped: Boolean) {
        assertRuntime(false)

        if (index >= mFrameCount) {
            BluetoothLog.v(String.format("%s: all packets sended!!", getLogTag()))
            setCurrentState(ChannelState.SYNC)
            startTimer(TIMEOUT * 3)
            return
        }

        BluetoothLog.v(String.format("%s: index = %d, looped = %b", getLogTag(), index + 1, looped))

        val start = index * 18
        val end = Math.min(mBytesToWrite!!.size, (index + 1) * 18) // 开区间

        val dataPacket = DataPacket(index + 1, mBytesToWrite!!, start, end)

        performWrite(dataPacket, object : ChannelCallback {
            override fun onCallback(code: Int) {
                assertRuntime(false)
                if (code != Code.SUCCESS) {
                    BluetoothLog.w(String.format(">>> packet %d write failed", index))
                }
                if (looped) {
                    sendDataPacket(index + 1, looped)
                }
            }
        })
    }

    private fun setCurrentState(state: ChannelState) {
        assertRuntime(false)
        BluetoothLog.v(String.format("%s: state = %s", getLogTag(), state))
        mCurrentState = state
    }

    private fun onPostState(event: ChannelEvent, vararg args: Any?) {
        assertRuntime(false)

        BluetoothLog.v(String.format("%s: state = %s, event = %s",
                getLogTag(), mCurrentState, event))

        for (block in STATE_MACHINE) {
            if (block.state == mCurrentState && block.event == event) {
                block.handler.handleState(*args)
                break
            }
        }
    }

    private fun assertRuntime(sync: Boolean) {
        val target = if (sync) Looper.getMainLooper() else mWorkerHandler.looper
        if (Looper.myLooper() != target) {
            throw RuntimeException()
        }
    }

    private fun performOnRead(bytes: ByteArray) {
        assertRuntime(false)

        val packet = Packet.getPacket(bytes)

        BluetoothLog.w(String.format("%s: packet %s", getLogTag(), packet.getName()))

        when (packet.getName()) {
            Packet.ACK -> onPostState(ChannelEvent.RECV_ACK, packet)

            Packet.DATA -> onPostState(ChannelEvent.RECV_DATA, packet)

            Packet.CTR -> onPostState(ChannelEvent.RECV_CTR, packet)

            else -> {
                // 非法的包直接忽略
            }
        }
    }

    private val mChannelImpl: IChannel = object : IChannel {

        override fun write(bytes: ByteArray, callback: ChannelCallback) {
            throw UnsupportedOperationException()
        }

        override fun onRead(bytes: ByteArray) {
            performOnRead(bytes)
        }

        override fun onRecv(bytes: ByteArray) {
            throw UnsupportedOperationException()
        }

        override fun send(value: ByteArray, callback: ChannelCallback) {
            performSend(value, callback)
        }
    }

    private fun performSend(value: ByteArray, callback: ChannelCallback) {
        assertRuntime(false)

        if (mCurrentState != ChannelState.IDLE) {
            callback.onCallback(Code.BUSY)
            return
        }

        mCurrentState = ChannelState.READY

        mChannelCallback = ProxyUtils.getUIProxy(callback)

        mTotalBytes = value.size
        mFrameCount = getFrameCount(mTotalBytes)

        BluetoothLog.v(String.format("%s: totalBytes = %d, frameCount = %d",
                getLogTag(), mTotalBytes, mFrameCount))

        mBytesToWrite = Arrays.copyOf(value, value.size + 2)

        val crc = CRC16.get(value)
        System.arraycopy(crc, 0, mBytesToWrite!!, value.size, 2)

        sendStartFlowPacket()
    }

    private fun checkCRC(bytes: ByteArray, crc0: ByteArray): Boolean {
        return ByteUtils.equals(crc0, CRC16.get(bytes))
    }

    override fun onIntercept(`object`: Any, method: Method, args: Array<Any?>): Boolean {
        mWorkerHandler.obtainMessage(0, ProxyBulk(`object`, method, args)).sendToTarget()
        return true
    }

    private val mCallback: Handler.Callback = Handler.Callback { msg ->
        if (msg.what == MSG_WRITE_CALLBACK) {
            val callback = msg.obj as ChannelCallback
            callback.onCallback(msg.arg1)
        } else {
            ProxyBulk.safeInvoke(msg.obj)
        }

        false
    }

    private fun getLogTag(): String {
        return String.format("%s.%s", javaClass.simpleName,
                BluetoothContext.getCurrentMethodName())
    }

    /**
     * 末尾追加两个字节的crc，每包发18个字节
     *
     * @return 分包数
     */
    private fun getFrameCount(totalBytes: Int): Int {
        val total = totalBytes + 2
        return 1 + (total - 1) / 18
    }

    private fun startTimer() {
        startTimer(TIMEOUT)
    }

    private fun startExceptionTimer() {
        startTimer(TIMEOUT, object : Timer.TimerCallback(TIMER_EXCEPTION) {
            override fun onTimerCallback() {
                throw TimeoutException()
            }
        })
    }

    private fun startTimer(duration: Long) {
        startTimer(duration, mTimeoutHandler)
    }

    private fun startTimer(duration: Long, callback: Timer.TimerCallback) {
        BluetoothLog.v(String.format("%s: duration = %d", getLogTag(), duration))
        Timer.start(callback, duration)
    }

    private fun stopTimer() {
        BluetoothLog.v(getLogTag())
        Timer.stop()
    }

    private fun isTimerOn(): Boolean {
        return Timer.isRunning()
    }

    private fun isExceptionTimerOn(): Boolean {
        return TIMER_EXCEPTION == Timer.getName()
    }

    init {
        mPacketRecv = SparseArray<Packet>()

        mChannel = ProxyUtils.getProxy(mChannelImpl, this)

        val thread = HandlerThread(javaClass.simpleName)
        thread.start()

        mWorkerHandler = Handler(thread.looper, mCallback)
    }
}
