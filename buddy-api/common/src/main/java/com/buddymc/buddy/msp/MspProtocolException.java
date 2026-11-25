package com.buddymc.buddy.msp;

/** MSP 线协议/分帧错误。 */
public final class MspProtocolException extends RuntimeException {
    public MspProtocolException(String message) {
        super(message);
    }

    public MspProtocolException(String message, Throwable cause) {
        super(message, cause);
    }
}
