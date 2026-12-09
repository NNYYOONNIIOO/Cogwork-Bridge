package com.cogwork.cogworkbridge.core;

import net.minecraft.launchwrapper.Launch;
import net.minecraft.launchwrapper.LaunchClassLoader;
import net.minecraftforge.fml.relauncher.CoreModManager;
import net.minecraftforge.fml.relauncher.libraries.LibraryManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.jar.Attributes;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TargetJarLocatorTest {
    private static final String METADATA = "[[mods]]\nmodId = \"create\"\n"
            + "[[dependencies.\"create\"]]\nmodId = \"minecraft\"\nversionRange = \"[1.21.1]\"\n";

    @TempDir Path gameDir;

    private Map<String, Object> originalBlackboard;
    private List<String> originalIgnored;

    @BeforeEach
    void prepareStockForgeDiscovery() {
        originalBlackboard = Launch.blackboard;
        Launch.blackboard = new HashMap<>();
        Launch.blackboard.put("forgeLaunchArgs", Collections.emptyMap());
        originalIgnored = new ArrayList<>(CoreModManager.getIgnoredMods());
        CoreModManager.getIgnoredMods().clear();
    }

    @AfterEach
    void restoreStockForgeDiscovery() {
        Launch.blackboard = originalBlackboard;
        CoreModManager.getIgnoredMods().clear();
        CoreModManager.getIgnoredMods().addAll(originalIgnored);
    }

    @Test
    void readsARenamedArchiveWithoutChangingEitherDirectory() throws IOException {
        Path file = fixture(resources(), "renamed.jar", METADATA, "1.21.1", true, true);
        Path disabled = Files.copy(file, Files.createDirectory(gameDir.resolve("mods")).resolve("old.jar.disabled"));
        byte[] before = Files.readAllBytes(file);

        TargetJar result = TargetJarLocator.resolve(gameDir.toFile());

        assertEquals(file.toRealPath(), result.getFile().toPath());
        assertEquals("fixture", result.getImplementationVersion());
        assertArrayEquals(before, Files.readAllBytes(file));
        assertArrayEquals(before, Files.readAllBytes(disabled));
        assertFalse(Files.exists(file.resolveSibling("renamed.jar.meta")));
        assertFalse(Files.exists(disabled.resolveSibling("old.jar.disabled.meta")));
    }

    @Test
    void stockForgeDoesNotDiscoverTheExternalArchiveEvenWithStartupManifestAttributes() throws IOException {
        Path file = fixture(resources(), "aaa-manifest-markers.jar", METADATA, "1.21.1", true, true,
                "TweakClass", "fixture.NotATweaker", "FMLCorePlugin", "fixture.NotACoremod");
        Path siblingMod = Files.createFile(mods().resolve("other-mod.jar"));
        assertEquals(Collections.singletonList(siblingMod.toFile()), LibraryManager.gatherLegacyCanidates(gameDir.toFile()));
        assertEquals(file.toRealPath(), TargetJarLocator.resolve(gameDir.toFile()).getFile().toPath());
        assertTrue(CoreModManager.getIgnoredMods().isEmpty());
    }

    @Test
    void refusesAnArchiveAlreadyOnTheLaunchClasspathWithoutTrustingAFileNameSkip() throws IOException {
        Path archive = fixture(mods(), "renamed-create.jar", METADATA, "1.21.1", true, true);
        LaunchClassLoader original = Launch.classLoader;
        try (LaunchClassLoader candidate = new LaunchClassLoader(new URL[]{archive.toUri().toURL()})) {
            Launch.classLoader = candidate;
            IOException failure = assertThrows(TargetJarLocator.IsolationException.class,
                    () -> TargetJarLocator.resolve(gameDir.toFile()));
            assertTrue(failure.getMessage().contains("already on the LaunchWrapper classpath"));
            assertTrue(CoreModManager.getIgnoredMods().isEmpty());
        } finally {
            Launch.classLoader = original;
        }
    }

    @Test
    void explainsMissingArchiveAndCreatesTheFallbackResourceDirectory() throws IOException {
        IOException failure = failWith("No enabled Create .jar was found");
        assertTrue(failure.getMessage().contains("both the client and dedicated server"));
        assertTrue(failure.getMessage().contains("客户端和独立服务端"));
        assertTrue(failure.getMessage().contains(gameDir.resolve("mods").toString()));
        assertTrue(failure.getMessage().contains(gameDir.resolve(TargetJarLocator.RESOURCE_DIRECTORY).toString()));
        assertTrue(Files.isDirectory(gameDir.resolve(TargetJarLocator.RESOURCE_DIRECTORY)));
    }

    @Test
    void requiresAnEnabledJarInTheResourceDirectory() throws IOException {
        fixture(resources(), "create.jar.disabled", METADATA, "1.21.1", true, true);
        failWith("No enabled Create .jar");
    }

    @Test
    void loadsRenamedCreateFromModsAndExcludesOnlyThatArchive() throws IOException {
        Path archive = fixture(mods(), "aaa-renamed.jar", METADATA, "1.21.1", true, true);
        Files.createFile(mods().resolve("other.jar"));
        byte[] originalBytes = Files.readAllBytes(archive);

        assertEquals(archive.toRealPath(), TargetJarLocator.resolve(gameDir.toFile()).getFile().toPath());
        assertEquals(Collections.singletonList("aaa-renamed.jar"), CoreModManager.getIgnoredMods());
        assertArrayEquals(originalBytes, Files.readAllBytes(archive));
        assertFalse(Files.exists(archive.resolveSibling("aaa-renamed.jar.meta")));
        assertFalse(Files.exists(gameDir.resolve(TargetJarLocator.RESOURCE_DIRECTORY)));
    }

    @Test
    void prefersTheVersionedModsFolderToAnExistingFallbackCopy() throws IOException {
        Path archive = fixture(Files.createDirectory(mods().resolve("1.12.2")), "actual.jar", METADATA, "1.21.1", true, true);
        fixture(resources(), "fallback.jar", METADATA, "1.21.1", true, true);
        assertEquals(archive.toRealPath(), TargetJarLocator.resolve(gameDir.toFile()).getFile().toPath());
        assertEquals(Collections.singletonList("actual.jar"), CoreModManager.getIgnoredMods());
    }

    @Test
    void excludesDuplicateCreateCandidatesBeforeReportingTheAmbiguity() throws IOException {
        fixture(mods(), "a.jar", METADATA, "1.21.1", true, true);
        fixture(mods(), "b.jar", METADATA, "1.21.1", true, true);
        failWith("Several Create archives were found in Forge mod folders");
        assertTrue(CoreModManager.getIgnoredMods().contains("a.jar"));
        assertTrue(CoreModManager.getIgnoredMods().contains("b.jar"));
    }

    @Test
    void refusesToHideAnUnrelatedForgeCandidateWithTheSameName() throws IOException {
        fixture(mods(), "shared.jar", METADATA, "1.21.1", true, true);
        Files.createFile(Files.createDirectory(mods().resolve("1.12.2")).resolve("shared.jar"));
        assertThrows(TargetJarLocator.IsolationException.class, () -> TargetJarLocator.resolve(gameDir.toFile()));
        failWith("an unrelated Forge candidate has the same filename");
        assertTrue(CoreModManager.getIgnoredMods().isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"ContainedDeps", "Maven-Artifact", "FMLAT", "TweakClass", "FMLCorePlugin"})
    void cannotPromiseIsolationForArchivesWithEarlyForgeAttributes(String key) throws IOException {
        fixture(mods(), "not-passive.jar", METADATA, "1.21.1", true, true, key, "fixture");
        CogworkBridgeCore plugin = new CogworkBridgeCore();
        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> plugin.injectData(Collections.singletonMap("mcLocation", gameDir.toFile())));
        assertTrue(failure.getMessage().contains("legacy startup attribute " + key));
        assertTrue(CogworkBridgeCore.getTargets().isEmpty());
        assertTrue(CoreModManager.getIgnoredMods().isEmpty());
    }

    @Test
    void toleratesAnOldPassiveSidecarWithoutRewritingIt() throws IOException {
        Path archive = fixture(mods(), "test.jar", METADATA, "1.21.1", true, true);
        Path sidecar = archive.resolveSibling("test.jar.meta");
        byte[] contents = "Manifest-Version: 1.0\r\nModType: JAR\r\n\r\n".getBytes(StandardCharsets.UTF_8);
        Files.write(sidecar, contents);
        assertEquals(archive.toRealPath(), TargetJarLocator.resolve(gameDir.toFile()).getFile().toPath());
        assertArrayEquals(contents, Files.readAllBytes(sidecar));
    }

    @Test
    void refusesAnExternalManifestWithAnEarlyForgeHook() throws IOException {
        org.junit.jupiter.api.Assumptions.assumeFalse(LibraryManager.DISABLE_EXTERNAL_MANIFEST);
        Path archive = fixture(mods(), "test.jar", METADATA, "1.21.1", true, true);
        Files.write(archive.resolveSibling("test.jar.meta"),
                "Manifest-Version: 1.0\r\nTweakClass: fixture.NotATweaker\r\n\r\n".getBytes(StandardCharsets.UTF_8));
        failWith("test.jar.meta declares the legacy startup attribute TweakClass");
    }

    @Test
    void excludesRecognizableButIncompatibleCreateBeforeReportingTheWrongVersion() throws IOException {
        fixture(mods(), "wrong.jar", METADATA.replace("[1.21.1]", "[1.21.10]"), "1.21.10", true, true);
        failWith("Create metadata does not support Minecraft 1.21.1");
        assertEquals(Collections.singletonList("wrong.jar"), CoreModManager.getIgnoredMods());
    }

    @Test
    void rejectsAnotherMinecraftPatchVersion() throws IOException {
        fixture(resources(), "wrong.jar", METADATA.replace("[1.21.1]", "[1.21.10]"), "1.21.10", true, true);
        failWith("Create metadata does not support Minecraft 1.21.1");
    }

    @Test
    void rejectsConflictingBuiltOnMinecraftEvenIfRangeAllowsTarget() throws IOException {
        fixture(resources(), "wrong.jar", METADATA.replace("[1.21.1]", "[1.21.1,1.22)"), "1.21.10", true, true);
        failWith("archive was built for Minecraft 1.21.10");
    }

    @Test
    void requiresCreateInTheModTableNotInAnotherModDependencies() throws IOException {
        String addonMetadata = METADATA.replace("modId = \"create\"", "modId = \"addon\"")
                + "[[dependencies.\"addon\"]]\nmodId = \"create\"\nversionRange = \"[6,)\"\n";
        fixture(resources(), "addon.jar", addonMetadata, "1.21.1", true, true);
        failWith("missing modern Create mod metadata");
    }

    @Test
    void rejectsCorruptAndIncompleteArchivesWithFileSpecificReasons() throws IOException {
        Path directory = resources();
        Files.write(directory.resolve("truncated.jar"), new byte[]{ 0, 1, 2 });
        fixture(directory, "assets-only.jar", METADATA, "1.21.1", true, false);
        fixture(directory, "recipes-only.jar", METADATA, "1.21.1", false, true);
        IOException failure = failWith("No compatible Create 1.21.1 JAR");
        assertTrue(failure.getMessage().contains("truncated.jar"));
        assertTrue(failure.getMessage().contains("assets-only.jar: missing data/create/recipe/"));
        assertTrue(failure.getMessage().contains("recipes-only.jar: missing expected assets/create/"));
    }

    @Test
    void rejectsAmbiguousValidArchivesInsteadOfOverridingRecipesByFilename() throws IOException {
        Path directory = resources();
        fixture(directory, "b.jar", METADATA, "1.21.1", true, true);
        fixture(directory, "a.jar", METADATA, "1.21.1", true, true);
        failWith("Several compatible Create JARs were found: [a.jar, b.jar]");
    }

    @Test
    void rejectsAFileAtTheResourceDirectoryPath() throws IOException {
        Files.createFile(gameDir.resolve(TargetJarLocator.RESOURCE_DIRECTORY));
        failWith("Resource directory must be a real directory");
    }

    @Test
    void pluginReportsMissingArchiveWithoutPretendingCreateIsAnFmlMod() {
        CogworkBridgeCore plugin = new CogworkBridgeCore();
        plugin.injectData(Collections.singletonMap("mcLocation", gameDir.toFile()));

        assertNull(plugin.getModContainerClass());
        assertTrue(CogworkBridgeCore.getTargets().isEmpty());
        IllegalStateException failure = assertThrows(IllegalStateException.class, CogworkBridgeCore::requireUpstreamArchive);
        assertTrue(failure.getMessage().contains(TargetJarLocator.RESOURCE_DIRECTORY));
    }

    @Test
    void pluginExposesExactlyTheValidatedArchive() throws IOException {
        Path archive = fixture(resources(), "archive.jar", METADATA, "1.21.1", true, true);
        CogworkBridgeCore plugin = new CogworkBridgeCore();
        plugin.injectData(Collections.singletonMap("mcLocation", gameDir.toFile()));

        assertNull(plugin.getModContainerClass());
        CogworkBridgeCore.requireUpstreamArchive();
        assertEquals(1, CogworkBridgeCore.getTargets().size());
        assertEquals(archive.toRealPath(), CogworkBridgeCore.getTargets().get(0).getFile().toPath());
    }

    private Path mods() throws IOException {
        return Files.createDirectories(gameDir.resolve("mods"));
    }

    private Path resources() throws IOException {
        return Files.createDirectory(gameDir.resolve(TargetJarLocator.RESOURCE_DIRECTORY));
    }

    private IOException failWith(String message) {
        IOException failure = assertThrows(IOException.class, () -> TargetJarLocator.resolve(gameDir.toFile()));
        assertTrue(failure.getMessage().contains(message), failure.getMessage());
        return failure;
    }

    private static Path fixture(Path directory, String name, String metadata, String builtFor,
                                boolean assets, boolean recipes, String... manifestAttributes) throws IOException {
        Manifest manifest = new Manifest();
        Attributes attributes = manifest.getMainAttributes();
        attributes.put(Attributes.Name.MANIFEST_VERSION, "1.0");
        attributes.put(Attributes.Name.IMPLEMENTATION_VERSION, "fixture");
        attributes.putValue("Built-On-Minecraft", builtFor);
        attributes.putValue("MixinConfigs", "fixture.mixins.json");
        for (int i = 0; i < manifestAttributes.length; i += 2) {
            attributes.putValue(manifestAttributes[i], manifestAttributes[i + 1]);
        }
        Path file = directory.resolve(name);
        try (JarOutputStream jar = new JarOutputStream(Files.newOutputStream(file), manifest)) {
            entry(jar, "META-INF/neoforge.mods.toml", metadata);
            entry(jar, "fixture.mixins.json", "{}");
            if (assets) entry(jar, "assets/create/blockstates/shaft.json", "{}");
            if (recipes) entry(jar, "data/create/recipe/mixing/test.json", "{}");
        }
        return file;
    }

    private static void entry(JarOutputStream jar, String name, String content) throws IOException {
        jar.putNextEntry(new JarEntry(name));
        jar.write(content.getBytes(StandardCharsets.UTF_8));
        jar.closeEntry();
    }
}
