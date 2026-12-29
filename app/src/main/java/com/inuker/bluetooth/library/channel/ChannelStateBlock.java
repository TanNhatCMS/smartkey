package com.inuker.bluetooth.library.channel;

/* JADX INFO: loaded from: classes2.dex */
public class ChannelStateBlock {
    public ChannelEvent event;
    public IChannelStateHandler handler;
    public ChannelState state;

    public ChannelStateBlock(ChannelState state, ChannelEvent event, IChannelStateHandler handler) {
        this.state = state;
        this.event = event;
        this.handler = handler;
    }
}
