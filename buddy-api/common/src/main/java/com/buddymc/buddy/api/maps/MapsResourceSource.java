package com.buddymc.buddy.api.maps;

import java.nio.file.Path;

/** How the host maps a mod-relative resource path to a readable file. */
@FunctionalInterface
public interface MapsResourceSource {
    Path resource(String modId, String path);
}
