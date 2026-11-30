package com.buddymc.buddy.api.platform;

import com.buddymc.buddy.api.client.voice.EntityVoiceSound;
import com.buddymc.buddy.api.client.voice.NeoEntityVoiceSound;
import com.buddymc.buddy.api.client.voice.NeoVoicePreviewSound;
import com.buddymc.buddy.api.client.voice.PcmAudio;
import com.buddymc.buddy.api.client.voice.VoicePreviewSound;
import com.buddymc.buddy.api.platform.services.IVoiceSoundFactory;
import net.minecraft.client.player.AbstractClientPlayer;

import java.util.UUID;

/**
 * NeoForge 侧的语音声音工厂:返回覆写了 NeoForge 补丁版
 * {@code SoundInstance.getStream} 官方钩子的子类,零 mixin
 * (vanilla 形状的取数 INVOKE 在 NeoForge 运行时不存在,Fabric 的
 * mixin 在这侧扫不到目标——分家的原因)。
 */
public class NeoForgeVoiceSoundFactory implements IVoiceSoundFactory {

    @Override
    public EntityVoiceSound entityVoice(UUID entityUuid, AbstractClientPlayer body,
                                        PcmAudio audio, float volume) {
        return new NeoEntityVoiceSound(entityUuid, body, audio, volume);
    }

    @Override
    public EntityVoiceSound entityVoice(UUID entityUuid, AbstractClientPlayer body,
                                        java.util.function.Supplier<net.minecraft.client.sounds.AudioStream> stream,
                                        float volume) {
        return new NeoEntityVoiceSound(entityUuid, body, stream, volume);
    }

    @Override
    public VoicePreviewSound previewVoice(PcmAudio audio, float volume) {
        return new NeoVoicePreviewSound(audio, volume);
    }
}
