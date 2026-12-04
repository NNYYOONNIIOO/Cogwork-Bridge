package com.cogwork.cogworkbridge.core;

import java.io.File;

/** An upstream Create archive opened only by the asset and recipe readers. */
public final class TargetJar {
    private final File file;
    private final String implementationVersion;

    TargetJar(File file, String implementationVersion) {
        this.file = file;
        this.implementationVersion = implementationVersion;
    }

    public File getFile() {
        return file;
    }

    public String getImplementationVersion() {
        return implementationVersion;
    }
}
