package com.buddymc.buddy.api.client.voice;

import com.buddymc.buddy.api.Constants;
import com.buddymc.buddy.api.client.agent.ClientBuddyLookup;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;

import java.util.ArrayDeque;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * 每同伴一条的流式语音管线：LLM 的 SSE content delta →
 * {@link SentenceDivider} 分句 → {@link VoiceTextSanitizer} 清洗 →
 * 段队列 → 并发预取合成（{@link TtsBackend}）→ <b>按序</b>从同伴身体位置播放。
 *
 * <p>对支持 {@link StreamingTtsBackend} 的后端（SiliconFlow 的
 * {@code stream=true, response_format=pcm}），一句话的 PCM 分片到达就开始播，
 * 不再等整句 WAV 合成完；分片进 {@link PcmQueueAudioStream}，声音引擎按实时
 * 节奏取数。不支持流式的后端仍走整段 WAV 解码。
 *
 * <h2>代际失效（generation）</h2>
 * 每次 {@link #beginTurn} / {@link #interrupt} 递增 {@link #generation}；
 * 开轮时捕获的 gen 随着增量去处、合成完成回调一路携带，落地时对不上号
 * 即整体丢弃。主人夺话的新 turn、主人打断（Stop）、同伴死亡立即停播清队；
 * 事件触发的新 turn 只清未播段，正在播的句子说完再接（句界衔接）。
 * 同伴不在世（客户端解析不到实体）时只清不播。
 *
 * <h2>预取</h2>
 * 队首 {@value #PREFETCH} 段并发合成——下一段在上一段还在播时就开始请求。
 * 流式后端的首包通常远早于整句，预取让句间尽量无缝。
 */
public final class VoicePipeline {

    /** 同时在途的合成请求上限（含正在播的下一段）。 */
    private static final int PREFETCH = 2;
    /** 开播前先攒这么多音频，网络抖动时不至于一小段一断。 */
    private static final long PREBUFFER_MS = 400;

    /** 一段文本的三态：待合成 → 音频就绪 / 失败。 */
    private static final class Segment {
        final String text;
        boolean synthStarted;
        boolean streaming;
        /** 流式后端的分片队列；首包到后才建。 */
        PcmQueueAudioStream stream;
        boolean started;
        boolean synthDone;
        /** 非流式后端的整段音频。 */
        PcmAudio audio;
        boolean failed;

        Segment(String text) {
            this.text = text;
        }
    }

    private final UUID entityUuid;
    private final SentenceDivider divider = new SentenceDivider();
    private final ArrayDeque<Segment> queue = new ArrayDeque<>();

    private TtsBackend backend;
    private float volume = 1.0f;
    private volatile int generation;
    private EntityVoiceSound playing;
    /** 正在播的那一段；非夺话的新回合清队列时要留下它的流，让这句说完。 */
    private Segment playingSegment;
    private long playingStartedAt;

    public VoicePipeline(UUID entityUuid) {
        this.entityUuid = entityUuid;
    }

    /**
     * 一次 LLM 分发开始,按触发者分两档(语音 agent 的通行做法):主人夺话
     * ({@code bargeIn})立即硬停上一轮——人开口了还把句子说完,体感是"没理我";
     * 她自己接自己的话(事件/任务触发)则句界衔接——正在播的这句说完,旧轮未播段
     * 丢弃,不拦腰、不叠播、不积压陈话。按当前绑定的声线重建后端,返回本轮代际号。
     * 主线程调用。
     */
    public int beginTurn(SpokenVoice cfg, boolean bargeIn) {
        generation++;
        if (bargeIn) {
            stopAndClear();
        } else {
            clearQueue();
            divider.reset();
        }
        this.backend = cfg.createBackend();
        this.volume = cfg.volume();
        return generation;
    }

    /**
     * 这一轮正文增量的去处——思考、工具调用增量不进语音。主线程调用;轮次已被打断或换掉的增量直接丢。
     */
    public Consumer<String> deltaSink(int gen) {
        return delta -> {
            if (gen != generation || delta.isEmpty()) return;
            enqueue(divider.feed(delta));
        };
    }

    /**
     * 整段开说(外接大脑的 say):整段就地分句、排到播放队尾——不动代际、不清存量、
     * 不碰流式那只 divider,连续调用自然连播。声线按传入配置现取(与 {@link #beginTurn}
     * 同一来源);{@link #interrupt}(主人打断/死亡)照样一刀切停它。主线程调用。
     */
    public void sayAppend(SpokenVoice cfg, String text) {
        if (text == null || text.isBlank()) return;
        this.backend = cfg.createBackend();
        this.volume = cfg.volume();
        SentenceDivider whole = new SentenceDivider();
        List<String> segments = new java.util.ArrayList<>(whole.feed(text));
        segments.addAll(whole.flush());
        enqueue(segments);
    }

    /** 流结束（正常或出错都调）：flush 分句器余量。任意线程可调。 */
    public void endTurn(int gen) {
        Minecraft.getInstance().execute(() -> {
            if (gen != generation) return;
            enqueue(divider.flush());
        });
    }

    /** 停播 + 清队列 + 作废一切在途回调。主线程调用（abort / 死亡 / 收尾）。 */
    public void interrupt() {
        generation++;
        stopAndClear();
    }

    /** 每客户端 tick 驱动一次：推进播放接续。主线程调用。 */
    public void tick() {
        if (playing == null && queue.isEmpty()) return;
        pumpPlayback();
    }

    /** 有段在播或还有段没播完（调试/状态用）。 */
    public boolean isSpeaking() {
        return playing != null || !queue.isEmpty();
    }

    // ---- internals（全部主线程） ----

    private void enqueue(List<String> rawSegments) {
        for (String raw : rawSegments) {
            String clean = VoiceTextSanitizer.clean(raw);
            if (clean.isEmpty()) continue;   // 纯记号/纯标点段:跳过,不浪费请求
            queue.add(new Segment(clean));
        }
        pumpSynthesis();
        pumpPlayback();
    }

    /** 给队首至多 {@link #PREFETCH} 个未启动的段发起合成。 */
    private void pumpSynthesis() {
        if (backend == null) return;
        final int gen = generation;
        int inWindow = 0;
        for (Segment seg : queue) {
            if (inWindow >= PREFETCH) break;
            if (seg.failed) continue;
            inWindow++;
            if (seg.synthStarted) continue;
            seg.synthStarted = true;
            final Segment target = seg;
            // 流式分片到达极不均匀，实际听感是断断续续；按用户要求回到
            // 「整句合成完再播」。StreamingTtsBackend 代码保留，供以后有稳定
            // 分片源时再启用。
            startBatch(target, gen);
        }
    }

    /** SiliconFlow 这类：PCM 分片一到就进队列，首片到达即可开播。 */
    private void startStreaming(StreamingTtsBackend backend, Segment target, int gen) {
        target.streaming = true;
        final long t0 = System.nanoTime();
        backend.synthesizeStreaming(target.text, new StreamingTtsBackend.Sink() {
            @Override
            public void onChunk(byte[] pcm, int sampleRate) {
                Minecraft.getInstance().execute(() -> {
                    if (gen != generation || target.failed) return;
                    if (target.stream == null) {
                        target.stream = new PcmQueueAudioStream(sampleRate, volume);
                        Constants.LOG.info("[buddy-voice#{}] first PCM chunk after {}ms, {} bytes",
                                entityUuid, (System.nanoTime() - t0) / 1_000_000, pcm.length);
                    }
                    target.stream.push(pcm);
                    pumpPlayback();
                });
            }

            @Override
            public void onDone() {
                Minecraft.getInstance().execute(() -> {
                    if (gen != generation) return;
                    target.synthDone = true;
                    if (target.stream == null || !target.stream.hasData()) {
                        target.failed = true;
                        Constants.LOG.warn("[buddy-voice#{}] streaming TTS returned no audio ({} chars)",
                                entityUuid, target.text.length());
                    } else {
                        target.stream.finish();
                        Constants.LOG.info("[buddy-voice#{}] stream complete in {}ms, {} chars",
                                entityUuid, (System.nanoTime() - t0) / 1_000_000, target.text.length());
                    }
                    pumpSynthesis();
                    pumpPlayback();
                });
            }

            @Override
            public void onError(Throwable error) {
                Minecraft.getInstance().execute(() -> {
                    if (gen != generation) return;
                    if (target.stream == null || !target.stream.hasData()) {
                        target.failed = true;
                    } else {
                        target.stream.finish();   // 已到的分片照常播完
                    }
                    target.synthDone = true;
                    Constants.LOG.warn("[buddy-voice#{}] streaming synthesis failed ({}): {}",
                            entityUuid, backend.describe(), unwrap(error));
                    pumpSynthesis();
                    pumpPlayback();
                });
            }

            @Override
            public boolean cancelled() {
                return gen != generation;
            }
        });
    }

    /** 老后端：整段 WAV 合成完再解码（保留作兼容路径）。 */
    private void startBatch(Segment target, int gen) {
        final long t0 = System.nanoTime();
        backend.synthesize(target.text).whenComplete((wav, err) -> {
            PcmAudio decoded = null;
            Throwable failure = err;
            if (err == null) {
                try {
                    if (wav == null || wav.length == 0) {
                        throw VoiceError.of(VoiceError.EMPTY_AUDIO);
                    }
                    decoded = WavCodec.decode(wav).amplified(volume);
                } catch (Exception ex) {
                    failure = ex;
                }
            }
            final PcmAudio audio = decoded;
            final Throwable fail = failure;
            Minecraft.getInstance().execute(() -> {
                if (gen != generation) return;
                if (fail != null) {
                    target.failed = true;
                    Constants.LOG.warn("[buddy-voice#{}] synthesis failed ({}), skipping this sentence ({} chars): {}",
                            entityUuid, backend.describe(), target.text.length(), unwrap(fail));
                } else {
                    target.audio = audio;
                    Constants.LOG.info("[buddy-voice#{}] synthesized in {}ms, {}ms of audio, {} chars",
                            entityUuid, (System.nanoTime() - t0) / 1_000_000,
                            audio.durationMs(), target.text.length());
                }
                pumpSynthesis();
                pumpPlayback();
            });
        });
    }

    /** 上一段播完且队首音频就绪 → 从同伴当前位置接着播。 */
    private void pumpPlayback() {
        Minecraft mc = Minecraft.getInstance();
        if (playing != null) {
            if (mc.getSoundManager().isActive(playing)) {
                // 兜底：某些声音引擎实现遇到空 buffer 不把流判停。分片已经
                // 全部到齐、超过它应有的时长还在 active 时，主动收掉，别堵住下一句。
                PcmQueueAudioStream stream = playingSegment == null ? null : playingSegment.stream;
                if (stream != null && stream.isFinished()
                        && System.currentTimeMillis() - playingStartedAt > stream.receivedDurationMs() + 500) {
                    Constants.LOG.warn("[buddy-voice#{}] sound stayed active after its stream ended; stopping it",
                            entityUuid);
                    mc.getSoundManager().stop(playing);
                } else {
                    return;   // 还在播
                }
            }
            playing = null;
            playingSegment = null;
        }
        while (!queue.isEmpty() && queue.peek().failed) {
            Segment dead = queue.poll();
            closeStream(dead);
            pumpSynthesis();
        }
        Segment head = queue.peek();
        if (head == null) return;

        if (head.streaming) {
            if (head.started) {
                // 声音已经结束；正常情况是 stream 也 finish 了，队列可以前进。
                if (head.synthDone) {
                    queue.poll();
                    closeStream(head);
                    pumpPlayback();
                } else {
                    // 声音意外停了而网络还没结束：放弃这一段，免得卡住整条队列。
                    head.failed = true;
                    queue.poll();
                    closeStream(head);
                    pumpSynthesis();
                    pumpPlayback();
                }
                return;
            }
            if (head.stream == null || (!head.stream.hasData() && !head.synthDone)) {
                return;   // 还在等首包
            }
            if (!head.synthDone && head.stream.bufferedDurationMs() < PREBUFFER_MS) {
                return;   // 先攒 400ms，别让网络抖动变成断音
            }
            if (!head.stream.hasData() && head.synthDone) {
                head.failed = true;
                queue.poll();
                closeStream(head);
                pumpPlayback();
                return;
            }
            startStreamingPlayback(mc, head);
            return;
        }

        if (head.audio == null) return;   // 空了,或还在合成
        startBatchPlayback(mc, head);
    }

    private void startStreamingPlayback(Minecraft mc, Segment head) {
        AbstractClientPlayer body = ClientBuddyLookup.resolve(entityUuid);
        if (body == null) {
            Constants.LOG.info("[buddy-voice#{}] the entity is not here; dropped {} queued voice clip(s)",
                    entityUuid, queue.size());
            stopAndClear();
            return;
        }
        final PcmQueueAudioStream stream = head.stream;
        head.started = true;
        playingSegment = head;
        playingStartedAt = System.currentTimeMillis();
        playing = com.buddymc.buddy.api.client.platform.ClientServices.VOICE
                .entityVoice(entityUuid, body, () -> stream, 1.0f);
        mc.getSoundManager().play(playing);
        Constants.LOG.info("[buddy-voice#{}] streaming playback started, {} chars", entityUuid, head.text.length());
    }

    private void startBatchPlayback(Minecraft mc, Segment head) {
        AbstractClientPlayer body = ClientBuddyLookup.resolve(entityUuid);
        if (body == null) {
            Constants.LOG.info("[buddy-voice#{}] the entity is not here; dropped {} queued voice clip(s)",
                    entityUuid, queue.size());
            stopAndClear();
            return;
        }
        queue.poll();
        PcmAudio audio = head.audio;
        playing = com.buddymc.buddy.api.client.platform.ClientServices.VOICE
                .entityVoice(entityUuid, body, audio, 1.0f);
        mc.getSoundManager().play(playing);
        Constants.LOG.info("[buddy-voice#{}] playing {}ms, {} chars",
                entityUuid, audio.durationMs(), head.text.length());
        pumpSynthesis();
    }

    private void clearQueue() {
        for (Segment seg : queue) {
            if (seg != playingSegment) {
                closeStream(seg);
            }
        }
        queue.clear();
    }

    private static void closeStream(Segment seg) {
        if (seg.stream != null) {
            seg.stream.finish();
            seg.stream.close();
        }
    }

    private void stopAndClear() {
        if (playing != null) {
            Minecraft.getInstance().getSoundManager().stop(playing);
            playing = null;
        }
        playingSegment = null;
        clearQueue();
        divider.reset();
    }

    private static String unwrap(Throwable t) {
        Throwable cur = t;
        while (cur.getCause() != null && cur != cur.getCause()) cur = cur.getCause();
        return cur.getClass().getSimpleName() + ": " + cur.getMessage();
    }
}
