package com.cogwork.cogworkbridge.client;

import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.block.model.ModelBlock;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.vertex.VertexFormat;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.MinecraftForgeClient;
import net.minecraftforge.client.model.BakedModelWrapper;
import net.minecraftforge.client.model.IModel;
import net.minecraftforge.common.model.IModelState;
import net.minecraftforge.common.model.animation.IClip;

import javax.annotation.Nullable;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.UnaryOperator;

/** Forge 1.12 counterpart for the known Create composite block models. */
final class UpstreamCompositeModel implements IModel {
    static final String LAYERS_KEY = "_cogworkbridge_layers";
    private static final String LAYER_SUFFIX = "__cogworkbridge_layer_";
    private final IModel full;
    private final EnumMap<BlockRenderLayer, IModel> layers;

    UpstreamCompositeModel(IModel full, EnumMap<BlockRenderLayer, IModel> layers) {
        this.full = full;
        this.layers = new EnumMap<>(layers);
    }

    // These are the alternate chunk passes enabled by the three blocks; selection of
    // children within those passes still comes from Create's render_type declarations.
    @Nullable static BlockRenderLayer bodyLayer(ResourceLocation location) {
        if (!"create".equals(location.getNamespace())) return null;
        String path = location.getPath();
        if (path.startsWith("models/")) path = path.substring("models/".length());
        if (path.endsWith(".json")) path = path.substring(0, path.length() - ".json".length());
        switch (path) {
            case "block/stock_link/block_horizontal":
            case "block/stock_link/block_horizontal_powered":
            case "block/stock_link/block_vertical":
            case "block/stock_link/block_vertical_powered":
            case "block/display_link/block":
            case "block/display_link/block_powered":
                return BlockRenderLayer.CUTOUT_MIPPED;
            case "block/nixie_tube/block":
                return BlockRenderLayer.SOLID;
            default:
                return null;
        }
    }

    @Nullable static BlockRenderLayer partLayer(JsonObject part) {
        JsonElement type = part.get("render_type");
        if (type == null || !type.isJsonPrimitive() || !type.getAsJsonPrimitive().isString()) return null;
        String name = type.getAsString();
        if (name.startsWith("minecraft:")) name = name.substring("minecraft:".length());
        switch (name) {
            case "solid": return BlockRenderLayer.SOLID;
            case "cutout_mipped": return BlockRenderLayer.CUTOUT_MIPPED;
            case "translucent": return BlockRenderLayer.TRANSLUCENT;
            default: return null;
        }
    }

    static EnumSet<BlockRenderLayer> partLayers(JsonObject children, BlockRenderLayer bodyLayer) {
        EnumSet<BlockRenderLayer> layers = EnumSet.noneOf(BlockRenderLayer.class);
        for (Map.Entry<String, JsonElement> child : children.entrySet()) {
            if (!child.getValue().isJsonObject()) return EnumSet.noneOf(BlockRenderLayer.class);
            JsonObject part = child.getValue().getAsJsonObject();
            BlockRenderLayer layer = partLayer(part);
            // Don't suppress an otherwise visible child if a different archive uses a pass
            // Forge doesn't have (or the block doesn't request). Keep the full legacy model.
            if ((layer != bodyLayer && layer != BlockRenderLayer.TRANSLUCENT)
                    || !part.has("elements") || !part.get("elements").isJsonArray()
                    || part.getAsJsonArray("elements").size() == 0) {
                return EnumSet.noneOf(BlockRenderLayer.class);
            }
            layers.add(layer);
        }
        return layers;
    }

    static ResourceLocation alias(ResourceLocation model, BlockRenderLayer layer) {
        return new ResourceLocation(model.getNamespace(), model.getPath() + LAYER_SUFFIX + layerName(layer));
    }

    @Nullable static BlockRenderLayer aliasLayer(ResourceLocation resource) {
        String path = resource.getPath();
        if (!"create".equals(resource.getNamespace()) || !path.endsWith(".json")) return null;
        int suffix = path.lastIndexOf(LAYER_SUFFIX);
        if (suffix < 0) return null;
        String name = path.substring(suffix + LAYER_SUFFIX.length(), path.length() - ".json".length());
        for (BlockRenderLayer layer : BlockRenderLayer.values()) if (layerName(layer).equals(name)) return layer;
        return null;
    }

    @Nullable static ResourceLocation aliasSource(ResourceLocation resource) {
        BlockRenderLayer layer = aliasLayer(resource);
        if (layer == null) return null;
        String path = resource.getPath();
        ResourceLocation source = new ResourceLocation(resource.getNamespace(),
                path.substring(0, path.lastIndexOf(LAYER_SUFFIX)) + ".json");
        BlockRenderLayer body = bodyLayer(source);
        return body != null && (layer == body || layer == BlockRenderLayer.TRANSLUCENT) ? source : null;
    }

    private static String layerName(BlockRenderLayer layer) { return layer.name().toLowerCase(Locale.ROOT); }

    @Override public Collection<ResourceLocation> getDependencies() { return collect(IModel::getDependencies); }
    @Override public Collection<ResourceLocation> getTextures() { return collect(IModel::getTextures); }
    @Override public IModelState getDefaultState() { return full.getDefaultState(); }
    @Override public Optional<? extends IClip> getClip(String name) { return full.getClip(name); }
    @Override public Optional<ModelBlock> asVanillaModel() { return full.asVanillaModel(); }
    @Override public IModel process(ImmutableMap<String, String> data) { return map(model -> model.process(data)); }
    @Override public IModel retexture(ImmutableMap<String, String> textures) { return map(model -> model.retexture(textures)); }
    @Override public IModel smoothLighting(boolean value) { return map(model -> model.smoothLighting(value)); }
    @Override public IModel gui3d(boolean value) { return map(model -> model.gui3d(value)); }
    @Override public IModel uvlock(boolean value) { return map(model -> model.uvlock(value)); }

    private Collection<ResourceLocation> collect(Function<IModel, Collection<ResourceLocation>> read) {
        ImmutableSet.Builder<ResourceLocation> result = ImmutableSet.builder();
        result.addAll(read.apply(full));
        for (IModel model : layers.values()) if (model != full) result.addAll(read.apply(model));
        return result.build();
    }

    private IModel map(UnaryOperator<IModel> transform) {
        IModel complete = transform.apply(full);
        EnumMap<BlockRenderLayer, IModel> parts = new EnumMap<>(BlockRenderLayer.class);
        layers.forEach((layer, model) -> parts.put(layer, model == full ? complete : transform.apply(model)));
        return new UpstreamCompositeModel(complete, parts);
    }

    @Override public IBakedModel bake(IModelState state, VertexFormat format,
                                      Function<ResourceLocation, TextureAtlasSprite> textures) {
        final IBakedModel complete = full.bake(state, format, textures);
        final EnumMap<BlockRenderLayer, IBakedModel> parts = new EnumMap<>(BlockRenderLayer.class);
        layers.forEach((layer, model) -> parts.put(layer, model == full ? complete : model.bake(state, format, textures)));
        // Keep the vanilla geometry intact. An occlusion snapshot of the wrapper would also erase the routing.
        return new BakedModelWrapper<IBakedModel>(complete) {
            @Override public List<BakedQuad> getQuads(@Nullable IBlockState blockState, @Nullable EnumFacing side, long random) {
                BlockRenderLayer layer = MinecraftForgeClient.getRenderLayer();
                if (layer == null) return complete.getQuads(blockState, side, random);
                IBakedModel part = parts.get(layer);
                return part == null ? Collections.emptyList() : part.getQuads(blockState, side, random);
            }
        };
    }
}
