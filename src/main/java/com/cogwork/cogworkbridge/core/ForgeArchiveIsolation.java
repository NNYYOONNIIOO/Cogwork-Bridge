package com.cogwork.cogworkbridge.core;

import net.minecraft.launchwrapper.Launch;
import net.minecraftforge.fml.relauncher.CoreModManager;
import net.minecraftforge.fml.relauncher.libraries.Artifact;
import net.minecraftforge.fml.relauncher.libraries.LibraryManager;
import net.minecraftforge.fml.relauncher.libraries.Repository;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.jar.Attributes;
import java.util.jar.JarFile;
import java.util.jar.Manifest;

/** Excludes a passive, modern Create archive from stock Forge 2864's ordinary mod scan. */
final class ForgeArchiveIsolation {
    private static final Logger LOGGER = LogManager.getLogger("CogworkBridgeCore");
    // LibraryManager.setup and CoreModManager.discoverCoreMods run before injectData.
    // They do not act on MixinConfigs or NeoForge JarJar metadata. They do act on these keys.
    private static final String[] EARLY_FORGE_KEYS = {
            "ContainedDeps", "Maven-Artifact", "FMLAT", "TweakClass", "FMLCorePlugin"
    };

    private ForgeArchiveIsolation() {}

    static void exclude(File gameDirectory, List<File> archives) throws IOException {
        Set<File> dataFiles = new HashSet<>();
        Set<String> ignoredNames = new LinkedHashSet<>();
        for (File archive : archives) {
            try (JarFile jar = new JarFile(archive, false)) {
                checkManifest(archive, jar.getManifest());
            }
            checkSidecar(archive);
            dataFiles.add(archive.getCanonicalFile());
            ignoredNames.add(archive.getName());
        }
        verifyNotOnLaunchClasspath(dataFiles);

        // Use the same candidate sources as Loader.identifyMods. Its skip list is keyed by
        // basename, not path: check aliases and refuse to accidentally hide another mod.
        List<File> candidates = LibraryManager.gatherLegacyCanidates(gameDirectory);
        for (Artifact artifact : LibraryManager.flattenLists(gameDirectory)) {
            Artifact resolved = Repository.resolveAll(artifact);
            if (resolved != null) candidates.add(resolved.getFile());
        }
        for (File candidate : candidates) {
            if (dataFiles.contains(candidate.getCanonicalFile())) {
                checkSidecar(candidate);
                ignoredNames.add(candidate.getName());
            }
        }
        for (File candidate : candidates) {
            if (ignoredNames.contains(candidate.getName()) && !dataFiles.contains(candidate.getCanonicalFile())) {
                throw new IOException("an unrelated Forge candidate has the same filename at " + candidate
                        + "; rename the Create file so its basename is unique");
            }
        }
        List<String> ignored = CoreModManager.getIgnoredMods();
        for (String name : ignoredNames) {
            if (!ignored.contains(name)) ignored.add(name);
        }
        LOGGER.info("Excluded Create from Forge mod and library discovery: {}", archives);
    }

    private static void checkSidecar(File archive) throws IOException {
        if (LibraryManager.DISABLE_EXTERNAL_MANIFEST) return;
        File sidecar = new File(archive.getAbsolutePath() + ".meta");
        Path path = sidecar.toPath();
        if (Files.notExists(path)) return;
        try (InputStream in = Files.newInputStream(path)) {
            checkManifest(sidecar, new Manifest(in));
        }
    }

    private static void checkManifest(File source, Manifest manifest) throws IOException {
        if (manifest == null) return;
        Attributes attributes = manifest.getMainAttributes();
        for (String key : EARLY_FORGE_KEYS) {
            if (attributes.getValue(key) != null) {
                throw new IOException(source + " declares the legacy startup attribute " + key
                        + " (Forge reads it before Cogwork Bridge starts)");
            }
        }
    }

    private static void verifyNotOnLaunchClasspath(Set<File> dataFiles) throws IOException {
        if (Launch.classLoader == null) return;
        for (URL url : Launch.classLoader.getSources()) {
            if (!"file".equals(url.getProtocol())) continue;
            try {
                if (dataFiles.contains(new File(url.toURI()).getCanonicalFile())) {
                    throw new IOException("Create is already on the LaunchWrapper classpath: " + url);
                }
            } catch (URISyntaxException | IllegalArgumentException failure) {
                throw new IOException("Unrecognized LaunchWrapper classpath entry: " + url, failure);
            }
        }
    }
}
