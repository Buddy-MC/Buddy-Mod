package com.buddymc.buddy.msp;

import com.google.gson.JsonParser;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

/** MSP 分帧：4 字节大端长度 + UTF-8 JSON。 */
public final class MspCodec {
    private MspCodec() {
    }

    public static byte[] body(MspSignal signal) {
        return signal.toJson().toString().getBytes(StandardCharsets.UTF_8);
    }

    public static byte[] frame(MspSignal signal) {
        byte[] body = body(signal);
        byte[] out = new byte[4 + body.length];
        out[0] = (byte) (body.length >>> 24);
        out[1] = (byte) (body.length >>> 16);
        out[2] = (byte) (body.length >>> 8);
        out[3] = (byte) body.length;
        System.arraycopy(body, 0, out, 4, body.length);
        return out;
    }

    /** 读一帧；干净 EOF 返回 null。长度非法/超限抛 IOException（连接应关闭）。 */
    public static MspSignal read(InputStream raw, int maxFrame) throws IOException {
        DataInputStream in = raw instanceof DataInputStream d ? d : new DataInputStream(raw);
        int len;
        try {
            len = in.readInt();
        } catch (EOFException eof) {
            return null;
        }
        if (len < 0 || len > maxFrame) {
            throw new IOException("MSP frame length out of bounds: " + len);
        }
        byte[] body = new byte[len];
        in.readFully(body);
        try {
            return MspSignal.fromJson(JsonParser.parseString(new String(body, StandardCharsets.UTF_8)).getAsJsonObject());
        } catch (MspProtocolException | IllegalStateException bad) {
            throw new IOException("unreadable MSP signal: " + bad.getMessage(), bad);
        }
    }

    public static void write(OutputStream raw, byte[] frame) throws IOException {
        DataOutputStream out = raw instanceof DataOutputStream d ? d : new DataOutputStream(raw);
        out.write(frame);
        out.flush();
    }
}
