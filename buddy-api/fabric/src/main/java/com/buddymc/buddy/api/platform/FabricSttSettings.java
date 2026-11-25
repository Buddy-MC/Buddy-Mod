package com.buddymc.buddy.api.platform;

import com.buddymc.buddy.api.platform.FabricBuddyConfig.ConfigData;
import com.buddymc.buddy.api.platform.services.ISttSettings;

/**
 * Fabric implementation of {@link ISttSettings}: the voice-input fields live in the same {@code config/buddy.json} as the
 * server configuration and share its in-memory data ({@link FabricBuddyConfig#data()}).
 */
public final class FabricSttSettings implements ISttSettings {

    /** Default constructor used by {@code ServiceLoader}. */
    public FabricSttSettings() {}

    @Override
    public String getSttProvider() {
        ConfigData d = FabricBuddyConfig.data();
        return d.sttProvider == null || d.sttProvider.isBlank() ? "siliconflow" : d.sttProvider;
    }

    @Override
    public String getSttBaseUrl() {
        String v = FabricBuddyConfig.data().sttBaseUrl;
        return v == null ? "" : v;
    }

    @Override
    public String getSttModel() {
        String v = FabricBuddyConfig.data().sttModel;
        return v == null ? "" : v;
    }

    @Override
    public String getSttMicrophone() {
        String v = FabricBuddyConfig.data().sttMicrophone;
        return v == null ? "" : v;
    }

    @Override
    public void setSttProvider(String value) {
        FabricBuddyConfig.data().sttProvider = value == null || value.isBlank() ? "siliconflow" : value;
    }

    @Override
    public void setSttBaseUrl(String value) {
        FabricBuddyConfig.data().sttBaseUrl = value == null ? "" : value;
    }

    @Override
    public void setSttModel(String value) {
        FabricBuddyConfig.data().sttModel = value == null ? "" : value;
    }

    @Override
    public void setSttMicrophone(String value) {
        FabricBuddyConfig.data().sttMicrophone = value == null ? "" : value;
    }

    @Override
    public void save() {
        FabricBuddyConfig.saveFile();
    }
}
