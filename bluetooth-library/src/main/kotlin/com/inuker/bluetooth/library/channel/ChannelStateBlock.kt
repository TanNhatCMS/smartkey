package com.inuker.bluetooth.library.channel

/**
 * Created by dingjikerbo on 17/4/15.
 */

class ChannelStateBlock(
    @JvmField var state: ChannelState,
    @JvmField var event: ChannelEvent,
    @JvmField var handler: IChannelStateHandler
)
