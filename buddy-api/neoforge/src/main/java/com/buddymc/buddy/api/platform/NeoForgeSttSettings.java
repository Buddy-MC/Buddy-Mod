package com.buddymc.buddy.api.platform;

import com.buddymc.buddy.api.platform.services.ISttSettings;

/**
 * NeoForge implementation of {@link ISttSettings}: the voice-input entries live in the same TOML spec as the server
 * configuration ({@link NeoForgeBuddyConfig#SPEC}), so saving one saves the file.
 */
public final class NeoForgeSttSettings implements ISttSettings {

    /** Default constructor used by {@code ServiceLoader}. */
    public NeoForgeSttSettings() {}

    @Override
    public String getSttProvider() {
        String s = NeoForgeBuddyConfig.safe(NeoForgeBuddyConfig.STT_PROVIDER);
        return s.isEmpty() ? "siliconflow" : s;
    }

    @Override
    public String getSttBaseUrl() {
        return NeoForgeBuddyConfig.safe(NeoForgeBuddyConfig.STT_BASE_URL);
    }

    @Override
    public String getSttModel() {
        return NeoForgeBuddyConfig.safe(NeoForgeBuddyConfig.STT_MODEL);
    }

    @Override
    public String getSttMicrophone() {
        return NeoForgeBuddyConfig.safe(NeoForgeBuddyConfig.STT_MICROPHONE);
    }

    @Override
    public void setSttProvider(String value) {
        NeoForgeBuddyConfig.STT_PROVIDER.set(value == null || value.isBlank() ? "siliconflow" : value);
    }

    @Override
    public void setSttBaseUrl(String value) {
        NeoForgeBuddyConfig.STT_BASE_URL.set(value == null ? "" : value);
    }

    @Override
    public void setSttModel(String value) {
        NeoForgeBuddyConfig.STT_MODEL.set(value == null ? "" : value);
    }

    @Override
    public void setSttMicrophone(String value) {
        NeoForgeBuddyConfig.STT_MICROPHONE.set(value == null ? "" : value);
    }

    /** 同服务端配置共用一份 TOML:写它就是写这个文件。 */
    @Override
    public void save() {
        if (NeoForgeBuddyConfig.SPEC.isLoaded()) {
            NeoForgeBuddyConfig.SPEC.save();
        }
        com.buddymc.buddy.api.Constants.LOG.info("[buddy-config] saved");
    }
}
