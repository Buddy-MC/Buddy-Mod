package com.buddymc.buddy.api.platform.services;

import com.buddymc.buddy.api.client.voice.EntityVoiceSound;
import com.buddymc.buddy.api.client.voice.PcmAudio;
import com.buddymc.buddy.api.client.voice.VoicePreviewSound;
import net.minecraft.client.player.AbstractClientPlayer;

import java.util.UUID;

/**
 * 语音声音实例的平台工厂。语音的 PCM 取数在两个 loader 上走不同机制,
 * 所以实例创建必须分家:
 * <ul>
 *   <li><b>NeoForge</b> — 1.21.1 的 NeoForge 补丁已提前引入后续 MC 版本的
 *       {@code SoundInstance.getStream(SoundBufferLibrary, Sound, boolean)}
 *       官方钩子(vanilla 1.21.1 没有),其 {@code SoundEngine.play} 直接调它。
 *       该侧返回覆写了这个钩子的子类
 *       ({@code NeoEntityVoiceSound} / {@code NeoVoicePreviewSound}),零 mixin;</li>
 *   <li><b>Fabric</b> — 运行 vanilla 字节码,取数仍是
 *       {@code SoundBufferLibrary.getStream(ResourceLocation, boolean)} 调用,
 *       由 fabric 侧的 {@code MixinSoundEngine} 包住,换成
 *       {@code VoicePcmSource.openStream()}。该侧直接返回 common 原类。</li>
 * </ul>
 * 客户端专用(声音引擎只存在于客户端);服务端永远不该调这两个方法。
 */
public interface IVoiceSoundFactory {

    /** 挂在同伴身上的一句 3D 空间语音(跟随实体、距离衰减)。 */
    EntityVoiceSound entityVoice(UUID entityUuid, AbstractClientPlayer body, PcmAudio audio, float volume);

    /**
     * 流式语音:音频分片还在路上时就把声音源挂上去,引擎每帧从队列取数。
     * 默认实现走 common 原类;NeoForge 必须覆写以走它补丁后的官方取数钩子。
     */
    default EntityVoiceSound entityVoice(UUID entityUuid, AbstractClientPlayer body,
                                         java.util.function.Supplier<net.minecraft.client.sounds.AudioStream> stream,
                                         float volume) {
        return new EntityVoiceSound(entityUuid, body, stream, volume);
    }

    /** 设置界面试听的一句 2D 就地播放(不挂实体、无衰减)。 */
    VoicePreviewSound previewVoice(PcmAudio audio, float volume);
}
