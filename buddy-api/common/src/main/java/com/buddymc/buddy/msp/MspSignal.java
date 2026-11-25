package com.buddymc.buddy.msp;

import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.Map;

/**
 * MSP 的唯一信封。发送时恒输出 8 个顶层字段（缺省为 null），接收时未知顶层键收进 extras。
 */
public record MspSignal(String type, String source, String pattern, String target,
                        String path, String reqid, JsonObject payload, double timestamp,
                        JsonObject extras) {

    public static final String HELLO = "hello";
    public static final String ACK = "ack";
    public static final String SIGNAL = "signal";
    public static final String TOOL_CALL = "tool_call";
    public static final String TOOL_RESULT = "tool_result";
    public static final String MANIFEST_UPDATE = "manifest_update";
    public static final String PING = "ping";
    public static final String PONG = "pong";
    public static final String ERROR = "error";

    public static MspSignal make(String type, String source) {
        return new MspSignal(type, source, null, null, null, null,
                new JsonObject(), System.currentTimeMillis() / 1000.0, new JsonObject());
    }

    public MspSignal withTarget(String target) {
        return new MspSignal(type, source, pattern, target, path, reqid, payload, timestamp, extras);
    }

    public MspSignal withPath(String path) {
        return new MspSignal(type, source, pattern, target, path, reqid, payload, timestamp, extras);
    }

    public MspSignal withReqid(String reqid) {
        return new MspSignal(type, source, pattern, target, path, reqid, payload, timestamp, extras);
    }

    public MspSignal withPayload(JsonObject payload) {
        return new MspSignal(type, source, pattern, target, path, reqid,
                payload == null ? new JsonObject() : payload, timestamp, extras);
    }

    public JsonObject toJson() {
        JsonObject o = new JsonObject();
        o.addProperty("type", type);
        o.addProperty("source", source);
        putString(o, "pattern", pattern);
        putString(o, "target", target);
        putString(o, "path", path);
        putString(o, "reqid", reqid);
        o.add("payload", payload == null ? new JsonObject() : payload);
        o.addProperty("timestamp", timestamp);
        if (extras != null) {
            for (Map.Entry<String, JsonElement> e : extras.entrySet()) {
                if (!o.has(e.getKey())) o.add(e.getKey(), e.getValue());
            }
        }
        return o;
    }

    private static void putString(JsonObject o, String key, String value) {
        if (value == null) o.add(key, JsonNull.INSTANCE);
        else o.addProperty(key, value);
    }

    public static MspSignal fromJson(JsonObject o) {
        JsonElement type = o.get("type");
        JsonElement source = o.get("source");
        if (type == null || !type.isJsonPrimitive() || !type.getAsJsonPrimitive().isString()
                || source == null || !source.isJsonPrimitive() || !source.getAsJsonPrimitive().isString()) {
            throw new MspProtocolException("signal needs string 'type' and 'source'");
        }
        JsonObject payload = new JsonObject();
        JsonElement p = o.get("payload");
        if (p != null && p.isJsonObject()) payload = p.getAsJsonObject();
        double ts = System.currentTimeMillis() / 1000.0;
        JsonElement t = o.get("timestamp");
        if (t != null && t.isJsonPrimitive() && t.getAsJsonPrimitive().isNumber()) ts = t.getAsDouble();
        JsonObject extras = new JsonObject();
        for (Map.Entry<String, JsonElement> e : o.entrySet()) {
            switch (e.getKey()) {
                case "type", "source", "pattern", "target", "path", "reqid", "payload", "timestamp" -> {
                }
                default -> extras.add(e.getKey(), e.getValue());
            }
        }
        return new MspSignal(type.getAsString(), source.getAsString(),
                str(o, "pattern"), str(o, "target"), str(o, "path"), str(o, "reqid"),
                payload, ts, extras);
    }

    private static String str(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isString() ? e.getAsString() : null;
    }

    public static JsonObject parseObject(String json) {
        try {
            JsonElement e = JsonParser.parseString(json);
            return e != null && e.isJsonObject() ? e.getAsJsonObject() : new JsonObject();
        } catch (RuntimeException bad) {
            throw new MspProtocolException("not a JSON object: " + bad.getMessage());
        }
    }
}
