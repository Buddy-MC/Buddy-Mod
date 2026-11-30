package com.buddymc.buddy.api.client.voice;

/**
 * 边合成边播的后端：一句话的 PCM 分片陆续到，播放层不用等整句。
 *
 * <p>与 {@link TtsBackend#synthesize} 返回整段 WAV 不同，这里的回调在 HTTP
 * 线程上到达；实现方不得阻塞客户端主线程。{@link VoicePipeline} 会把分片
 * 放进 {@link PcmQueueAudioStream}，由声音引擎按实时节奏取。
 */
public interface StreamingTtsBackend {

    /** 一句文本的分片出口。 */
    interface Sink {
        /**
         * @param pcm        16-bit LE 单声道分片（字节数应为偶数）
         * @param sampleRate 这段分片的采样率
         */
        void onChunk(byte[] pcm, int sampleRate);

        /** 合成正常结束。 */
        void onDone();

        /** 合成失败；已经发过的分片仍可播完。 */
        void onError(Throwable error);

        /** 本轮已被主人打断或换掉：实现方应尽快停止读网络。 */
        boolean cancelled();
    }

    /** 开始一句话的流式合成。分片按到达顺序回调。 */
    void synthesizeStreaming(String text, Sink sink);

    /** 面向日志的一句话描述（不含 apiKey）。 */
    String describe();
}
