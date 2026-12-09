package com.cogwork.cogworkbridge.core;

import net.minecraftforge.fml.common.versioning.DefaultArtifactVersion;
import net.minecraftforge.fml.common.versioning.InvalidVersionSpecificationException;
import net.minecraftforge.fml.common.versioning.VersionRange;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryIteratorException;
import java.nio.file.DirectoryStream;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.jar.Attributes;
import java.util.jar.Manifest;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Resolves the player-supplied Create archive as data, never as a mod or classpath entry. */
public final class TargetJarLocator {
    static final String RESOURCE_DIRECTORY = "cogworkbridge-resources";
    private static final String TARGET_MINECRAFT = "1.21.1";
    private static final String PROBE_TEXTURE = "assets/create/textures/block/andesite_casing.png";
    private static final String PROBE_BLOCKSTATE = "assets/create/blockstates/shaft.json";
    private static final int MAX_METADATA_BYTES = 256 * 1024;
    // Match the ordinary, line-oriented NeoForge/Forge metadata tables emitted by Create.
    private static final Pattern TABLE = Pattern.compile(
            "(?ms)^\\h*\\[\\[([^\\[\\]\\r\\n]+)\\]\\]\\h*(?:#[^\\r\\n]*)?\\R(.*?)(?=^\\h*\\[|\\z)");
    private static final Pattern CREATE_DEPENDENCY = Pattern.compile(
            "dependencies\\h*\\.\\h*(?:create|\"create\"|'create')");
    private static final Pattern MOD_ID = Pattern.compile("(?m)^\\h*modId\\h*=\\h*(['\"])([\\w-]+)\\1\\h*(?:#[^\\r\\n]*)?$");
    private static final Pattern VERSION_RANGE = Pattern.compile(
            "(?m)^\\h*versionRange\\h*=\\h*(['\"])([^'\"\\r\\n]+)\\1\\h*(?:#[^\\r\\n]*)?$");

    private TargetJarLocator() {}

    static TargetJar resolve(File gameDirectory) throws IOException {
        return resolve(gameDirectory, null);
    }

    static TargetJar resolve(File gameDirectory, CleanroomArchiveIsolation cleanroom) throws IOException {
        Path home = gameDirectory.toPath().toAbsolutePath().normalize();
        Path mods = home.resolve("mods");
        Path resources = home.resolve(RESOURCE_DIRECTORY);
        try {
            return resolveArchive(home.toRealPath(), cleanroom);
        } catch (IOException | SecurityException failure) {
            String message = "Cogwork Bridge requires the original Create JAR for Minecraft 1.21.1. "
                    + failure.getMessage() + "\n"
                    + "On both the client and dedicated server, put one unmodified Create 1.21.1 .jar in '"
                    + mods + "'. The separate data-only folder '" + resources + "' is also supported.\n"
                    + "齿轮桥接器：客户端和独立服务端都需要将一个未经修改的 Minecraft 1.21.1 版 Create 原版 .jar 放入 '"
                    + mods + "'，也可以放入备用资源目录 '" + resources + "'。";
            if (failure instanceof IsolationException) throw new IsolationException(message, failure);
            throw new IOException(message, failure);
        }
    }

    private static TargetJar resolveArchive(Path gameDirectory, CleanroomArchiveIsolation cleanroom) throws IOException {
        Path mods = gameDirectory.resolve("mods");
        List<File> inMods = new ArrayList<>();
        findModernCreate(mods.toFile(), inMods);
        findModernCreate(mods.resolve("1.12.2").toFile(), inMods);
        if (!inMods.isEmpty()) {
            inMods.sort(Comparator.comparing(File::getAbsolutePath));
            try {
                // Also exclude recognizable but wrong-version, incomplete or duplicate Create archives.
                // In those cases resolution fails, but FML must not add them as non-mod libraries.
                ForgeArchiveIsolation.exclude(gameDirectory.toFile(), inMods, cleanroom);
            } catch (IOException | SecurityException failure) {
                throw new IsolationException("Cannot safely keep Create out of "
                        + (cleanroom == null ? "Forge" : "Cleanroom") + " mod discovery: "
                        + failure.getMessage() + ". Remove it from the mod directory before trying the separate data folder.", failure);
            }
            if (inMods.size() != 1) {
                throw new IOException("Several Create archives were found in Forge mod folders: " + inMods + ". Keep only one.");
            }
            File archive = inMods.get(0);
            if (!hasSuffix(archive, ".jar")) throw new IOException("Expected a Create .jar file, not " + archive);
            return inspect(archive.getCanonicalFile());
        }

        Path directory = gameDirectory.resolve(RESOURCE_DIRECTORY);
        try {
            Files.createDirectory(directory);
        } catch (FileAlreadyExistsException ignored) {
            // Do not follow a symlink or junction at the fallback directory path.
        }
        if (!Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS) || !directory.equals(directory.toRealPath())) {
            throw new IOException("Resource directory must be a real directory, not a file, symlink or junction.");
        }

        List<Path> candidates = new ArrayList<>();
        try (DirectoryStream<Path> entries = Files.newDirectoryStream(directory, p -> hasSuffix(p.toFile(), ".jar"))) {
            for (Path file : entries) candidates.add(file);
        } catch (DirectoryIteratorException failure) {
            throw failure.getCause();
        }
        candidates.sort(Comparator.comparing(path -> path.getFileName().toString()));

        List<TargetJar> compatible = new ArrayList<>();
        List<String> rejected = new ArrayList<>();
        for (Path file : candidates) {
            try {
                if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS) || !file.equals(file.toRealPath())) {
                    throw new IOException("use a regular file, not a link or directory");
                }
                compatible.add(inspect(file.toFile()));
            } catch (IOException failure) {
                rejected.add(file.getFileName() + ": " + failure.getMessage());
            }
        }
        if (compatible.size() == 1) return compatible.get(0);
        if (compatible.isEmpty()) {
            throw new IOException(rejected.isEmpty() ? "No enabled Create .jar was found in the mod folders or the resource directory."
                    : "No compatible Create 1.21.1 JAR was found: " + rejected);
        }
        List<String> names = new ArrayList<>();
        for (TargetJar target : compatible) names.add(target.getFile().getName());
        throw new IOException("Several compatible Create JARs were found: " + names + ". Keep only one.");
    }

    private static void findModernCreate(File mods, List<File> matches) {
        File[] files = mods.listFiles(file -> file.isFile() && (hasSuffix(file, ".jar") || hasSuffix(file, ".zip")));
        if (files == null) return;
        for (File file : files) {
            try (ZipFile zip = new ZipFile(file)) {
                if (createTable(readMetadata(zip))) matches.add(file);
            } catch (IOException ignored) {
                // Forge handles bad files in its own directory. Do not mistake an unreadable, unrelated mod for Create.
            }
        }
    }

    /** Do not continue to Loader.identifyMods if we could not establish exclusion. */
    static final class IsolationException extends IOException {
        private static final long serialVersionUID = 1L;

        private IsolationException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    static TargetJar inspect(File file) throws IOException {
        try (ZipFile zip = new ZipFile(file)) {
            String metadata = readMetadata(zip);
            if (!createTable(metadata)) throw new IOException("missing modern Create mod metadata");
            if (!allowsMinecraft(minecraftRange(metadata))) {
                throw new IOException("Create metadata does not support Minecraft " + TARGET_MINECRAFT);
            }
            if (!hasFile(zip, PROBE_TEXTURE) && !hasFile(zip, PROBE_BLOCKSTATE)) {
                throw new IOException("missing expected assets/create/ entries");
            }
            if (zip.stream().noneMatch(entry -> !entry.isDirectory()
                    && entry.getName().startsWith("data/create/recipe/") && entry.getName().endsWith(".json"))) {
                throw new IOException("missing data/create/recipe/ entries");
            }
            byte[] manifest = readEntry(zip, "META-INF/MANIFEST.MF");
            Attributes attributes = manifest == null ? new Attributes()
                    : new Manifest(new ByteArrayInputStream(manifest)).getMainAttributes();
            // Manifest version fields are descriptive only. No activation attributes are read or acted on.
            String builtFor = attributes.getValue("Built-On-Minecraft");
            if (builtFor != null && !TARGET_MINECRAFT.equals(builtFor)) {
                throw new IOException("archive was built for Minecraft " + builtFor + ", not " + TARGET_MINECRAFT);
            }
            String version = attributes.getValue(Attributes.Name.IMPLEMENTATION_VERSION);
            return new TargetJar(file, version == null ? "unknown" : version);
        }
    }

    private static boolean hasFile(ZipFile zip, String path) {
        ZipEntry entry = zip.getEntry(path);
        return entry != null && !entry.isDirectory();
    }

    private static String readMetadata(ZipFile zip) throws IOException {
        byte[] metadata = readEntry(zip, "META-INF/neoforge.mods.toml");
        if (metadata == null) metadata = readEntry(zip, "META-INF/mods.toml");
        return metadata == null ? "" : new String(metadata, StandardCharsets.UTF_8);
    }

    private static byte[] readEntry(ZipFile zip, String path) throws IOException {
        ZipEntry entry = zip.getEntry(path);
        if (entry == null || entry.isDirectory()) return null;
        if (entry.getSize() > MAX_METADATA_BYTES) throw new IOException("oversized metadata: " + path);
        try (InputStream in = zip.getInputStream(entry)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int count;
            while ((count = in.read(buffer)) != -1) {
                if (out.size() + count > MAX_METADATA_BYTES) throw new IOException("oversized metadata: " + path);
                out.write(buffer, 0, count);
            }
            return out.toByteArray();
        }
    }

    private static boolean createTable(String metadata) {
        Matcher table = TABLE.matcher(metadata);
        while (table.find()) {
            if ("mods".equals(table.group(1).trim()) && "create".equals(field(MOD_ID, table.group(2)))) return true;
        }
        return false;
    }

    private static String minecraftRange(String metadata) {
        Matcher table = TABLE.matcher(metadata);
        while (table.find()) {
            String body = table.group(2);
            if (CREATE_DEPENDENCY.matcher(table.group(1).trim()).matches() && "minecraft".equals(field(MOD_ID, body))) {
                return field(VERSION_RANGE, body);
            }
        }
        return null;
    }

    private static String field(Pattern pattern, String body) {
        Matcher matcher = pattern.matcher(body);
        return matcher.find() ? matcher.group(2).trim() : null;
    }

    private static boolean allowsMinecraft(String range) {
        if (range == null) return false;
        if (TARGET_MINECRAFT.equals(range)) return true;
        try {
            return VersionRange.createFromVersionSpec(range).containsVersion(new DefaultArtifactVersion(TARGET_MINECRAFT));
        } catch (InvalidVersionSpecificationException invalid) {
            return false;
        }
    }

    private static boolean hasSuffix(File file, String suffix) {
        return file.getName().toLowerCase(Locale.ROOT).endsWith(suffix);
    }
}
