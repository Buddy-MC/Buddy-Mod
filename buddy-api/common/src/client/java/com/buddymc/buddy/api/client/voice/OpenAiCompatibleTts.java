package com.buddymc.buddy.api.client.voice;

import com.google.gson.JsonObject;

import java.io.IOException;
import java.io.InputStream;
import java.io.PushbackInputStream;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;

/**
 * OpenAI 兼容语音合成：{@code POST {base}/v1/audio/speech}，
 * body {@code {"model","voice","input","response_format":"wav"}}，Bearer 鉴权。
 * OpenAI 官方、硅基流动（CosyVoice 系列）等一批服务都是这套协议。
 *
 * <p>URL 组装与 LLM 侧同一套宽容规则：填站点根（https://api.siliconflow.cn）、
 * 填到 /v1、或直接填完整 /v1/audio/speech 都行。
 */
public final class OpenAiCompatibleTts implements TtsBackend, StreamingTtsBackend {

    private static final String SPEECH_SUFFIX = "/audio/speech";

    private final String url;
    private final String apiKey;
    private final String model;
    private final String voice;

    public OpenAiCompatibleTts(String baseUrl, String apiKey, String model, String voice) {
        this.url = composeUrl(baseUrl);
        this.apiKey = apiKey == null ? "" : apiKey;
        this.model = model == null ? "" : model;
        this.voice = voice == null ? "" : voice;
    }

    /** 缺省端点(硅基流动,国内直连、有免费 TTS 模型)——"OpenAI 兼容"没有唯一官方,
     *  这里选一个开箱能用的;接别家(OpenAI 本尊等)手动改 URL 即可。 */
    public static final String DEFAULT_BASE = "https://api.siliconflow.cn";

    /** 宽容拼 URL：留空用缺省端点；补默认 scheme；去尾斜杠；已带 /audio/speech 直接用；带 /v1 只补后半;否则补 /v1/audio/speech。 */
    static String composeUrl(String base) {
        String b = VoiceHttp.ensureScheme(base);
        if (b.isEmpty()) b = DEFAULT_BASE;
        if (b.endsWith("/")) b = b.substring(0, b.length() - 1);
        if (b.endsWith(SPEECH_SUFFIX)) return b;
        if (b.endsWith("/v1")) return b + SPEECH_SUFFIX;
        return b + "/v1" + SPEECH_SUFFIX;
    }

    @Override
    public CompletableFuture<byte[]> synthesize(String text) {
        JsonObject body = new JsonObject();
        body.addProperty("model", model);
        body.addProperty("input", text);
        body.addProperty("voice", voice);
        body.addProperty("response_format", "wav");

        HttpRequest request;
        try {
            HttpRequest.Builder rb = HttpRequest.newBuilder()
                    .uri(VoiceHttp.uriOf(url))
                    .timeout(VoiceHttp.REQUEST_TIMEOUT)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8));
            if (apiKey != null && !apiKey.isBlank()) {   // 自建端点常无鉴权:空钥不带 Authorization
                rb.header("Authorization", "Bearer " + apiKey);
            }
            request = rb.build();
        } catch (RuntimeException e) {
            return CompletableFuture.failedFuture(e);   // 坏配置走异步失败通道,绝不同步炸
        }

        return VoiceHttp.CLIENT.sendAsync(request, HttpResponse.BodyHandlers.ofByteArray())
                .thenApply(resp -> {
                    if (resp.statusCode() / 100 != 2) {
                        throw VoiceHttp.httpError("TTS",
                                resp.statusCode(), new String(resp.body(), StandardCharsets.UTF_8));
                    }
                    return resp.body();
                });
    }

    /**
     * 流式合成：SiliconFlow 的 {@code stream=true, response_format=pcm} 会按
     * HTTP chunk 直接推 24k/16-bit/单声道 PCM；这里逐块交给播放层。
     *
     * <p>别家 OpenAI 兼容服务若不认这两个参数，可能仍回一整段 WAV；检测到
     * RIFF 头就解码后一次性交给 {@link Sink}，至少不把 WAV 头当 PCM 播。
     */
    @Override
    public void synthesizeStreaming(String text, StreamingTtsBackend.Sink sink) {
        JsonObject body = new JsonObject();
        body.addProperty("model", model);
        body.addProperty("input", text);
        body.addProperty("voice", voice);
        body.addProperty("response_format", "pcm");
        body.addProperty("sample_rate", 24_000);
        body.addProperty("stream", true);

        HttpRequest request;
        try {
            HttpRequest.Builder rb = HttpRequest.newBuilder()
                    .uri(VoiceHttp.uriOf(url))
                    .timeout(VoiceHttp.REQUEST_TIMEOUT)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8));
            if (apiKey != null && !apiKey.isBlank()) {
                rb.header("Authorization", "Bearer " + apiKey);
            }
            request = rb.build();
        } catch (RuntimeException e) {
            sink.onError(e);
            return;
        }

        VoiceHttp.CLIENT.sendAsync(request, HttpResponse.BodyHandlers.ofInputStream())
                .thenAccept(resp -> pump(resp, sink))
                .exceptionally(t -> {
                    sink.onError(t);
                    return null;
                });
    }

    private static void pump(HttpResponse<InputStream> resp, StreamingTtsBackend.Sink sink) {
        try (InputStream raw = resp.body()) {
            if (resp.statusCode() / 100 != 2) {
                byte[] err = raw.readNBytes(600);
                sink.onError(VoiceError.http("TTS", resp.statusCode(),
                        new String(err, StandardCharsets.UTF_8)));
                return;
            }
            PushbackInputStream in = new PushbackInputStream(raw, 4);
            byte[] head = in.readNBytes(4);
            if (head.length == 4 && head[0] == 'R' && head[1] == 'I' && head[2] == 'F' && head[3] == 'F') {
                in.unread(head);
                PcmAudio audio = WavCodec.decode(in.readAllBytes());
                if (!sink.cancelled()) {
                    sink.onChunk(audio.data(), audio.sampleRate());
                    sink.onDone();
                }
                return;
            }
            if (head.length > 0) {
                in.unread(head);
            }
            byte[] buf = new byte[4096];
            int n;
            while (!sink.cancelled() && (n = in.read(buf)) > 0) {
                byte[] chunk = new byte[n];
                System.arraycopy(buf, 0, chunk, 0, n);
                sink.onChunk(chunk, 24_000);
            }
            if (!sink.cancelled()) {
                sink.onDone();
            }
        } catch (IOException | RuntimeException e) {
            sink.onError(e);
        }
    }

    @Override
    public String describe() {
        return "openai-compatible(" + url + ", model=" + model + ", voice=" + voice + ")";
    }
}
