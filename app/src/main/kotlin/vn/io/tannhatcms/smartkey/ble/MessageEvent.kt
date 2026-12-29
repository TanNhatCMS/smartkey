package vn.io.tannhatcms.smartkey.ble

class MessageEvent(eventType: EventType, messageInfo: ByteArray?) {
    var bytesInfo: ByteArray? = messageInfo
    var eventType: EventType = eventType
}
