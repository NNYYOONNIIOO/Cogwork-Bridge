package com.cogwork.cogworkbridge.client;

import com.cogwork.cogworkbridge.CogworkBridge;
import com.cogwork.cogworkbridge.client.model.OcclusionGeometry;
import com.cogwork.cogworkbridge.client.model.OcclusionModel;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.minecraft.client.resources.IResource;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.model.ICustomModelLoader;
import net.minecraftforge.client.model.IModel;
import net.minecraftforge.client.model.ModelLoader;

import java.io.IOException;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.EnumMap;

/**
 * Selects models from the runtime Create asset pack and lets Forge bake them.
 *
 * <p>The loader is deliberately a thin adapter.  The upstream jar remains an
 * asset-only resource pack, while Forge's own vanilla loader still handles
 * parent resolution, texture collection, culling, lighting and baking.  The
 * resource pack adapts the small JSON-format difference before this delegate
 * is called.</p>
 */
public final class UpstreamModelLoader implements ICustomModelLoader {

    public static final UpstreamModelLoader INSTANCE = new UpstreamModelLoader();
    private static final ICustomModelLoader VANILLA_LOADER = findVanillaLoader();
    private IResourceManager resources;

    private UpstreamModelLoader() {
    }

    @Override
    public void onResourceManagerReload(IResourceManager resourceManager) {
        resources = resourceManager;
        OcclusionGeometry.clear();
    }

    @Override
    public boolean accepts(ResourceLocation location) {
        if (!"create".equals(location.getNamespace())) {
            return false;
        }
        String path = location.getPath();
        return UpstreamTrackObjModel.accepts(location)
                || UpstreamFlywheelObjModel.accepts(location)
                || UpstreamBlazeBurnerObjModel.accepts(location)
                || UpstreamPowerObjModel.accepts(location)
                || UpstreamCrushingWheelObjModel.accepts(location)
                || UpstreamRollerObjModel.isItem(location) || UpstreamRollerObjModel.isWheel(location)
                // Forge's registry passes these as models/block/... without the .json suffix.
                || UpstreamCompositeModel.bodyLayer(location) != null
                || (path.startsWith("models/") && path.endsWith(".json"))
                || path.startsWith("block/")
                || path.startsWith("entity/")
                || path.startsWith("item/");
    }

    @Override
    public IModel loadModel(ResourceLocation location) throws Exception {
        IModel full = loadUpstreamModel(location);
        if (UpstreamCompositeModel.bodyLayer(location) == null) return new OcclusionModel(full);

        EnumMap<BlockRenderLayer, IModel> layers = new EnumMap<>(BlockRenderLayer.class);
        String path = location.getPath();
        if (!path.startsWith("models/")) path = "models/" + path;
        ResourceLocation jsonLocation = new ResourceLocation(location.getNamespace(), path + ".json");
        try (IResource resource = resources.getResource(jsonLocation)) {
            JsonElement names = new JsonParser().parse(new InputStreamReader(resource.getInputStream(),
                    StandardCharsets.UTF_8)).getAsJsonObject().get(UpstreamCompositeModel.LAYERS_KEY);
            if (names != null && names.isJsonArray()) {
                for (JsonElement name : names.getAsJsonArray()) {
                    BlockRenderLayer layer = BlockRenderLayer.valueOf(name.getAsString());
                    layers.put(layer, VANILLA_LOADER.loadModel(UpstreamCompositeModel.alias(location, layer)));
                }
            }
        } catch (IOException | RuntimeException exception) {
            CogworkBridge.LOGGER.warn("Could not split {}; keeping the complete translucent model",
                    location, exception);
            layers.clear();
        }
        // Also preserve the former rendering path for a pack that replaces this with plain 1.12 JSON.
        if (layers.isEmpty()) layers.put(BlockRenderLayer.TRANSLUCENT, full);
        return new UpstreamCompositeModel(full, layers);
    }

    private IModel loadUpstreamModel(ResourceLocation location) throws Exception {
        if (UpstreamTrackObjModel.accepts(location)) return UpstreamTrackObjModel.load(resources, location);
        if (UpstreamFlywheelObjModel.accepts(location)) return UpstreamFlywheelObjModel.load(resources, location);
        if (UpstreamPowerObjModel.accepts(location)) {
            return UpstreamPowerObjModel.load(resources, location);
        }
        if (UpstreamBlazeBurnerObjModel.accepts(location)) {
            return UpstreamBlazeBurnerObjModel.load(resources, location);
        }
        if (UpstreamCrushingWheelObjModel.accepts(location)) {
            return UpstreamCrushingWheelObjModel.load(resources, location);
        }
        if (UpstreamRollerObjModel.isItem(location)) {
            return UpstreamRollerObjModel.load(resources, true);
        }
        if (UpstreamRollerObjModel.isWheel(location)) {
            return UpstreamRollerObjModel.load(resources, false);
        }
        return VANILLA_LOADER.loadModel(location);
    }

    private static ICustomModelLoader findVanillaLoader() {
        try {
            Class<?> loaderClass = Class.forName(ModelLoader.class.getName() + "$VanillaLoader");
            Field instance = loaderClass.getDeclaredField("INSTANCE");
            instance.setAccessible(true);
            return (ICustomModelLoader) instance.get(null);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("Could not access Forge's vanilla model loader", exception);
        }
    }

    @Override
    public String toString() {
        return "CogworkBridgeUpstreamModelLoader";
    }
}
