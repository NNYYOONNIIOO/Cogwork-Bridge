package com.cogwork.cogworkbridge.compat;

import com.cogwork.cogworkbridge.CogworkBridge;
import java.lang.reflect.InvocationTargetException;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Loader;

/** Client-only tutorial registration without a hard dependency on an optional adapter or its API. */
public final class PonderBridge {
    private static final String JAVA_8_MOD_ID = "ponder_legacy";
    private static final String FORGE_PONDER_VERSION = "0.3.7-beta-forge.1";
    private static final String UNSUPPORTED_ALPHA_VERSION = "1.3.0-alpha.1-mc1.12.2";
    private static final String CLEANROOM_MOD_ID = "ponder-legacy";
    private static final String ADAPTER = "com.cogwork.cogworkbridge.compat.ponder.CogworkPonder";

    private PonderBridge() { }

    public static void initialize() {
        if (FMLCommonHandler.instance().getSide().isServer()) return;
        if (!Loader.isModLoaded(JAVA_8_MOD_ID)) {
            if (Loader.isModLoaded(CLEANROOM_MOD_ID)) {
                CogworkBridge.LOGGER.warn("Cogwork tutorials are unavailable with Ponder Legacy (ponder-legacy): "
                        + "that edition requires Cleanroom. The Java 8 Forge adapter targets Ponder Legacy (Forge, ponder_legacy).");
            }
            return;
        }

        String version = Loader.instance().getIndexedModList().get(JAVA_8_MOD_ID).getVersion();
        if (!FORGE_PONDER_VERSION.equals(version)) {
            if (UNSUPPORTED_ALPHA_VERSION.equals(version)) {
                CogworkBridge.LOGGER.warn("Cogwork tutorials are disabled for Ponder {} because its UI can crash on stock Forge. "
                        + "Use the locally built stock Forge Ponder {} instead.", version, FORGE_PONDER_VERSION);
            } else {
                CogworkBridge.LOGGER.warn("Cogwork tutorials are disabled for Ponder {} ({}); expected the stock Forge build {}.",
                        version, JAVA_8_MOD_ID, FORGE_PONDER_VERSION);
            }
            return;
        }

        Class<?> adapter;
        try {
            adapter = Class.forName(ADAPTER, false, PonderBridge.class.getClassLoader());
        } catch (ClassNotFoundException e) {
            CogworkBridge.LOGGER.warn("Ponder is installed, but this Cogwork Bridge JAR is missing its tutorial adapter. "
                    + "Use a Forge build of Cogwork Bridge with the tutorial adapter enabled.");
            return;
        }
        try {
            adapter.getMethod("initialize").invoke(null);
        } catch (InvocationTargetException e) {
            throw new IllegalStateException("Could not register Cogwork Ponder tutorials", e.getCause());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Incompatible Cogwork Ponder adapter", e);
        }
    }
}
