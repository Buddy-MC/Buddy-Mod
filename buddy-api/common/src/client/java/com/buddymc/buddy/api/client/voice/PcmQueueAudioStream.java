package com.buddymc.buddy.api.client.voice;

import net.minecraft.client.sounds.AudioStream;

import javax.sound.sampled.AudioFormat;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * 边收边播的 PCM 流：TTS 的 HTTP 分片从网络线程 {@link #push} 进来，声音
 * 引擎的取数线程 {@link #read} 按实时节奏取。分片还没到时返回一小段静音，
 * 让 OpenAL 的 streaming source 保持活着，而不是把空 buffer 当成 EOF。
 *
 * <p>格式固定由构造参数给（SiliconFlow 的 {@code response_format=pcm} 是
 * 16-bit LE 单声道）；调用方按首包拿到采样率后再建。
 */
public final class PcmQueueAudioStream implements AudioStream {

    /** 网络断流后最多等这么久就当作结束，免得声音源永远喂静音。 */
    private static final long IDLE_LIMIT_MS = 8_000;
    private static final byte[] EMPTY = new byte[0];

    private final AudioFormat format;
    private final int sampleRate;
    private final float gain;
    private final BlockingQueue<byte[]> chunks = new LinkedBlockingQueue<>();
    private volatile boolean finished;
    private volatile boolean closed;
    private volatile long lastPushAt = System.currentTimeMillis();

    private byte[] current = EMPTY;
    private int pos;
    /** 网络分片可能停在半个 16-bit 采样上；留住这半个字节，和下片拼成偶数。 */
    private byte[] carry = EMPTY;
    private long pushedBytes;
    private long consumedBytes;

    public PcmQueueAudioStream(int sampleRate, float gain) {
        if (sampleRate < 8_000 || sampleRate > 48_000) {
            throw new IllegalArgumentException("sample rate " + sampleRate);
        }
        this.sampleRate = sampleRate;
        this.format = new AudioFormat(sampleRate, 16, 1, true, false);
        this.gain = Math.max(0f, Math.min(2f, gain));
    }

    /** 网络线程调用。 */
    public synchronized void push(byte[] pcm) {
        if (pcm == null || pcm.length == 0 || closed) {
            return;
        }
        byte[] joined;
        if (carry.length > 0) {
            joined = new byte[carry.length + pcm.length];
            System.arraycopy(carry, 0, joined, 0, carry.length);
            System.arraycopy(pcm, 0, joined, carry.length, pcm.length);
        } else {
            joined = pcm.clone();
        }
        int usable = joined.length & ~1;   // 只交整采样
        if (usable > 0) {
            byte[] copy = new byte[usable];
            System.arraycopy(joined, 0, copy, 0, usable);
            if (gain != 1.0f) {
                for (int i = 0; i + 1 < copy.length; i += 2) {
                    int s = (short) ((copy[i] & 0xFF) | (copy[i + 1] << 8));
                    int v = Math.max(-32768, Math.min(32767, Math.round(s * gain)));
                    copy[i] = (byte) v;
                    copy[i + 1] = (byte) (v >> 8);
                }
            }
            lastPushAt = System.currentTimeMillis();
            pushedBytes += copy.length;
            chunks.offer(copy);
        }
        carry = usable < joined.length
                ? new byte[]{joined[joined.length - 1]}
                : EMPTY;
    }

    /** 合成结束（正常或失败）：队列排空后读流返回 EOF。 */
    public void finish() {
        finished = true;
    }

    public boolean isFinished() {
        return finished;
    }

    public boolean hasData() {
        return !chunks.isEmpty() || (current != null && pos < current.length);
    }

    /** 已经收到的 PCM 对应多长音频；给播放层做「声音源没停」的兜底判据。 */
    public long receivedDurationMs() {
        return pushedBytes / 2 * 1000L / sampleRate;
    }

    /** 还没被声音线程取走的音频有多长；播放前先攒一点，防网络抖动造成断音。 */
    public long bufferedDurationMs() {
        return Math.max(0, pushedBytes - consumedBytes) / 2 * 1000L / sampleRate;
    }

    @Override
    public AudioFormat getFormat() {
        return format;
    }

    @Override
    public ByteBuffer read(int size) {
        int capacity = Math.max(2, size & ~1);   // 16-bit 采样,永远交偶数个字节
        ByteBuffer out = ByteBuffer.allocateDirect(capacity).order(ByteOrder.nativeOrder());
        if (closed || size <= 0) {
            return out;
        }
        while (out.position() < out.capacity()) {
            if (current == null || pos >= current.length) {
                byte[] next = take();
                if (next == null) {
                    break;   // 已结束且排空;或断流超时
                }
                current = next;
                pos = 0;
            }
            int n = Math.min(out.capacity() - out.position(), current.length - pos);
            out.put(current, pos, n);
            pos += n;
            consumedBytes += n;
        }
        if (!finished && out.position() < out.capacity()) {
            // 网络暂时没追上播放：补静音，别让空 buffer 把声音源判成 EOF。
            out.position(out.capacity());
        }
        out.flip();
        return out;
    }

    /**
     * 取下一片。没数据时最多等 20ms；还没到就返回 {@code null}，由 {@link #read}
     * 交出一段静音——声音继续，网络恢复后下一片自然接上。
     */
    private byte[] take() {
        if (finished && chunks.isEmpty()) {
            return null;
        }
        try {
            byte[] next = chunks.poll(20, TimeUnit.MILLISECONDS);
            if (next != null) {
                return next;
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        }
        if (System.currentTimeMillis() - lastPushAt > IDLE_LIMIT_MS) {
            finished = true;
            return null;
        }
        return null;   // read 会用零填充剩余部分
    }

    @Override
    public void close() {
        closed = true;
        chunks.clear();
    }
}
