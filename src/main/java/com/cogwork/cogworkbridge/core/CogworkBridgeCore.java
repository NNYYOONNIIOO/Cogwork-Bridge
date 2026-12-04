package com.cogwork.cogworkbridge.core;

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
    private static volatile Exception archiveFailure;

    @Override
    public String[] getASMTransformerClass() {
        return new String[]{"com.cogwork.cogworkbridge.core.ContraptionLightTransformer",
                "com.cogwork.cogworkbridge.core.ContraptionGuiTransformer",
                "com.cogwork.cogworkbridge.core.CartAssemblerRailTransformer",
                "com.cogwork.cogworkbridge.core.PackageAttackTransformer",
                "com.cogwork.cogworkbridge.core.GlassFurnaceTransformer",
                "com.cogwork.cogworkbridge.core.DivingEquipmentTransformer",
                "com.cogwork.cogworkbridge.core.DivingBootsTravelTransformer",
                "com.cogwork.cogworkbridge.core.EntityTrackerSafetyTransformer"};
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
        // Forge supplies mcLocation on both sides. The manifest pass is complete,
        // but FML has not yet scanned ordinary mod and library candidates.
        Object location = data.get("mcLocation");
        targets = Collections.emptyList();
        File gameDirectory = location instanceof File ? (File) location : null;
        archiveFailure = null;
        try {
            if (gameDirectory == null) throw new IOException("Forge did not supply mcLocation to Cogwork Bridge's core plugin.");
            TargetJar target = TargetJarLocator.resolve(gameDirectory);
            targets = Collections.singletonList(target);
            LOGGER.info("Using Create 1.21.1 archive as resources and recipes only: {} (version {})",
                    target.getFile(), target.getImplementationVersion());
        } catch (TargetJarLocator.IsolationException failure) {
            LOGGER.error(failure.getMessage());
            throw new IllegalStateException(failure.getMessage(), failure);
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
