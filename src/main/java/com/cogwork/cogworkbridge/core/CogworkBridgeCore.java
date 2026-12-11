package com.cogwork.cogworkbridge.core;

import net.minecraftforge.fml.relauncher.FMLInjectionData;
import net.minecraftforge.fml.relauncher.IFMLLoadingPlugin;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.File;
import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/** Installs Cogwork Bridge's transformers and checks its external data dependency on both sides. */
@IFMLLoadingPlugin.Name("CogworkBridgeCore")
@IFMLLoadingPlugin.MCVersion("1.12.2")
@IFMLLoadingPlugin.SortingIndex(Integer.MIN_VALUE)
@IFMLLoadingPlugin.TransformerExclusions("com.cogwork.cogworkbridge.core")
public final class CogworkBridgeCore implements IFMLLoadingPlugin {
    private static final Logger LOGGER = LogManager.getLogger("CogworkBridgeCore");

    private static volatile List<TargetJar> targets = Collections.emptyList();
    private static volatile IOException archiveFailure;

    private static final CleanroomArchiveIsolation CLEANROOM = CleanroomArchiveIsolation.detect();

    static {
        if (CLEANROOM != null) {
            // CoreModManager initializes discovered coremod classes before Cleanroom registers Mixins.
            // A failed constructor can be skipped by that manager; a failed class initialization stops
            // launch instead of leaving the original Create Mixin container eligible for registration.
            initializeArchive(FMLInjectionData.data()[6]);
            if (archiveFailure != null) throw new IllegalStateException(archiveFailure.getMessage(), archiveFailure);
        }
    }

    @Override
    public String[] getASMTransformerClass() {
        return new String[]{"com.cogwork.cogworkbridge.core.ContraptionLightTransformer",
                "com.cogwork.cogworkbridge.core.ContraptionGuiTransformer",
                "com.cogwork.cogworkbridge.core.CartAssemblerRailTransformer",
                "com.cogwork.cogworkbridge.core.PackageAttackTransformer",
                "com.cogwork.cogworkbridge.core.GlassFurnaceTransformer",
                "com.cogwork.cogworkbridge.core.DivingEquipmentTransformer",
                "com.cogwork.cogworkbridge.core.DivingBootsTravelTransformer",
                "com.cogwork.cogworkbridge.core.EntityTrackerSafetyTransformer",
                "com.cogwork.cogworkbridge.core.ContraptionMouseOverTransformer"};
    }

    @Override
    public String getModContainerClass() {
        return null;
    }

    @Override
    public String getSetupClass() {
        return null;
    }

    @Override
    public void injectData(Map<String, Object> data) {
        if (CLEANROOM == null) {
            // Stock Forge has finished the manifest pass but has not scanned ordinary mod candidates.
            initializeArchive(data.get("mcLocation"));
        }
        IOException failure = archiveFailure;
        if (failure instanceof TargetJarLocator.IsolationException) {
            throw new IllegalStateException(failure.getMessage(), failure);
        }
        for (TargetJar target : targets) {
            try {
                ForgeArchiveIsolation.verifyNotOnLaunchClasspath(target.getFile());
            } catch (IOException unsafe) {
                throw new IllegalStateException("Cogwork Bridge cannot use Create as data: " + unsafe.getMessage()
                        + ". Remove the JAR from the classpath and put it in the separate "
                        + TargetJarLocator.RESOURCE_DIRECTORY + " directory.", unsafe);
            }
        }
    }

    private static void initializeArchive(Object location) {
        targets = Collections.emptyList();
        File gameDirectory = location instanceof File ? (File) location : null;
        archiveFailure = null;
        try {
            if (gameDirectory == null) throw new IOException("Forge did not supply mcLocation to Cogwork Bridge's core plugin.");
            TargetJar target = TargetJarLocator.resolve(gameDirectory, CLEANROOM);
            targets = Collections.singletonList(target);
            LOGGER.info("Using Create 1.21.1 archive as resources and recipes only: {} (version {})",
                    target.getFile(), target.getImplementationVersion());
        } catch (IOException failure) {
            archiveFailure = failure;
            // This log message is emitted even if a missing Forge mod dependency prevents
            // FMLConstructionEvent from being sent later.
            LOGGER.error(failure.getMessage());
        }
    }

    @Override
    public String getAccessTransformerClass() {
        return null;
    }

    public static List<TargetJar> getTargets() {
        return targets;
    }

    /** Called on both sides before the mod mounts resources or registers content. */
    public static void requireUpstreamArchive() {
        if (archiveFailure != null) throw new IllegalStateException(archiveFailure.getMessage(), archiveFailure);
        if (targets.isEmpty()) {
            throw new IllegalStateException("Cogwork Bridge's Forge core plugin did not initialize. "
                    + "Install the Forge release JAR in mods/ together with the original Create 1.21.1 JAR "
                    + "(or put Create in " + TargetJarLocator.RESOURCE_DIRECTORY + "/).");
        }
    }
}
