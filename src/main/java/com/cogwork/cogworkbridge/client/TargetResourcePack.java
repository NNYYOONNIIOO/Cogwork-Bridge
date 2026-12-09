package com.cogwork.cogworkbridge.client;

import com.cogwork.cogworkbridge.CogworkBridge;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.client.FMLFileResourcePack;
import net.minecraftforge.fml.common.ModContainer;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.FileNotFoundException;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Enumeration;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;

/**
 * Resource pack that reads straight out of the user's upstream Create jar.
 *
 * <p>Extends {@link FMLFileResourcePack}, whose {@code FileResourcePack} base opens
 * the container's source file as a zip. That means the jar does <em>not</em> need
 * to be on the classpath or loaded as a mod - which is exactly what we need, since
 * the upstream jar must never be treated as a 1.12.2 mod.
 *
 * <p>A small allow-list is served from Cogwork Bridge's own jar instead, because
 * 1.21.1 and 1.12.2 disagree on the language file format:
 * {@code lang/*.lang} is the 1.12.2 form, upstream ships JSON.
 */
public final class TargetResourcePack extends FMLFileResourcePack {

    private static final Gson JSON = new Gson();
    private static final String PLACEMENT_INDICATOR = "textures/gui/placement_indicator.png";
    private static final String PONDER_INDICATOR = "assets/ponder/" + PLACEMENT_INDICATOR;
    private static final String PONDER_WIDGETS = "textures/gui/ponder_widgets.png";
    private static final String PONDER_WIDGETS_SOURCE = "assets/ponder/textures/gui/widgets.png";
    private static final Set<String> LOCAL_OVERRIDES = new HashSet<>(Arrays.asList(
            "lang/en_us.lang",
            "lang/zh_cn.lang"
    ));
    private static final Set<String> EXPLICIT_16X16_TEXTURES = new HashSet<>(Arrays.asList(
            "create:block/axis",
            "create:block/axis_top",
            "create:block/cogwheel_axis"
    ));
    private final Map<ResourceLocation, Integer> textureSizes = new HashMap<>();
    private final File sourceFile;
    private boolean ponderLoaded;
    private byte[] indicatorBytes;
    private byte[] ponderWidgetsBytes;

    public TargetResourcePack(ModContainer container) {
        super(container);
        sourceFile = container.getSource();
    }

    @Override
    public boolean resourceExists(ResourceLocation location) {
        ResourceLocation compositeSource = UpstreamCompositeModel.aliasSource(location);
        if (compositeSource != null) return super.resourceExists(compositeSource);
        return isGeneratedSailModel(location)
                || isGeneratedWaterWheelModel(location)
                || isBlueprintModelAlias(location) && super.resourceExists(blueprintModelSource(location))
                || isLocalOverride(location)
                || isPlacementIndicator(location) && ponderIndicator() != null
                || isPonderWidgets(location) && ponderWidgets() != null
                || super.resourceExists(location);
    }

    @Override
    public InputStream getInputStream(ResourceLocation location) throws IOException {
        ResourceLocation compositeSource = UpstreamCompositeModel.aliasSource(location);
        if (compositeSource != null) {
            return adaptModel(compositeSource, super.getInputStream(compositeSource),
                    UpstreamCompositeModel.aliasLayer(location));
        }
        if (isBlueprintModelAlias(location)) {
            ResourceLocation source = blueprintModelSource(location);
            return adaptModel(source, super.getInputStream(source));
        }
        if (isGeneratedSailModel(location)) {
            String path = location.getPath();
            String file = path.substring(path.lastIndexOf('/') + 1, path.length() - ".json".length());
            String color = file.substring(0, file.length() - "_sail".length());
            String model = "{\"parent\":\"create:block/white_sail\",\"textures\":{\"0\":\"create:block/sail/canvas_"
                    + color + "\"}}";
            return new ByteArrayInputStream(model.getBytes(StandardCharsets.UTF_8));
        }
        if (isGeneratedWaterWheelModel(location)) {
            return new ByteArrayInputStream("{}".getBytes(StandardCharsets.UTF_8));
        }
        if (isLocalOverride(location)) {
            String path = "/assets/cogworkbridge/" + location.getPath();
            InputStream stream = TargetResourcePack.class.getResourceAsStream(path);
            if (stream == null) {
                throw new FileNotFoundException(location.toString());
            }
            return stream;
        }

        if (isPlacementIndicator(location)) {
            byte[] indicator = ponderIndicator();
            if (indicator != null) {
                return new ByteArrayInputStream(indicator);
            }
        }
        if (isPonderWidgets(location)) {
            byte[] widgets = ponderWidgets();
            if (widgets != null) return new ByteArrayInputStream(widgets);
        }

        InputStream stream = super.getInputStream(location);
        if (!isUpstreamModel(location)) {
            return stream;
        }
        return adaptModel(location, stream);
    }

    private synchronized byte[] ponderIndicator() {
        loadPonderResources();
        return indicatorBytes;
    }

    private synchronized byte[] ponderWidgets() {
        loadPonderResources();
        return ponderWidgetsBytes;
    }

    private void loadPonderResources() {
        if (ponderLoaded) return;
        ponderLoaded = true;
        try (ZipFile source = new ZipFile(sourceFile)) {
            Enumeration<? extends ZipEntry> entries = source.entries();
            while (entries.hasMoreElements()) {
                ZipEntry nested = entries.nextElement();
                if (!nested.getName().startsWith("META-INF/jarjar/ponder")
                        || !nested.getName().endsWith(".jar")) {
                    continue;
                }
                try (ZipInputStream ponder = new ZipInputStream(source.getInputStream(nested))) {
                    ZipEntry entry;
                    while ((entry = ponder.getNextEntry()) != null) {
                        if (PONDER_INDICATOR.equals(entry.getName())) {
                            indicatorBytes = readAll(ponder);
                        } else if (PONDER_WIDGETS_SOURCE.equals(entry.getName())) {
                            ponderWidgetsBytes = readAll(ponder);
                        }
                        if (indicatorBytes != null && ponderWidgetsBytes != null) return;
                    }
                }
            }
        } catch (IOException exception) {
            CogworkBridge.LOGGER.warn("Could not read the upstream Ponder GUI textures", exception);
        }
    }

    private static boolean isPlacementIndicator(ResourceLocation location) {
        return "create".equals(location.getNamespace())
                && PLACEMENT_INDICATOR.equals(location.getPath());
    }

    private static boolean isPonderWidgets(ResourceLocation location) {
        return "create".equals(location.getNamespace()) && PONDER_WIDGETS.equals(location.getPath());
    }

    // Do not close the input here: ZIP entries share the same stream.
    private static byte[] readAll(InputStream input) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int count;
        while ((count = input.read(buffer)) != -1) {
            output.write(buffer, 0, count);
        }
        return output.toByteArray();
    }

    private InputStream adaptModel(ResourceLocation location, InputStream source) throws IOException {
        return adaptModel(location, source, null);
    }

    private InputStream adaptModel(ResourceLocation location, InputStream source, BlockRenderLayer selectedLayer)
            throws IOException {
        byte[] contents;
        try (InputStream input = source) {
            contents = readAll(input);
        }

        JsonObject model;
        try (InputStreamReader reader = new InputStreamReader(
                new ByteArrayInputStream(contents), StandardCharsets.UTF_8)) {
            model = new JsonParser().parse(reader).getAsJsonObject();
        } catch (RuntimeException exception) {
            throw new IOException("Invalid upstream model JSON: " + location, exception);
        }

        boolean remappedTextures = false;
        String modelPath = location.getPath();
        if ("create".equals(location.getNamespace())
                && ("models/block/track/bogey/coupling_head.json".equals(modelPath)
                || "models/block/track/bogey/coupling_cable.json".equals(modelPath))) {
            // 1.12 cannot resolve the child's #0 -> #wheel alias in its parent model.
            JsonObject textures = model.getAsJsonObject("textures");
            if (textures != null && textures.has("0") && "#wheel".equals(textures.get("0").getAsString())) {
                String wheel = "create:block/bogey/wheel";
                textures.addProperty("0", wheel);
                if (!textures.has("particle")) textures.addProperty("particle", wheel);
                remappedTextures = true;
            }
        }
        // These generated overlays belong to the modern trim atlas (not individual PNGs).
        // Vanilla 1.12 cannot set the trim_type predicate; keep the base cardboard model
        // and any unrelated item overrides instead of asking Forge to bake missing sprites.
        if (location.getPath().startsWith("models/item/cardboard_") && model.has("overrides")
                && model.get("overrides").isJsonArray()) {
            JsonArray overrides = model.getAsJsonArray("overrides");
            for (int i = overrides.size() - 1; i >= 0; i--) {
                JsonElement entry = overrides.get(i);
                if (!entry.isJsonObject()) continue;
                JsonElement predicate = entry.getAsJsonObject().get("predicate");
                if (predicate != null && predicate.isJsonObject()
                        && (predicate.getAsJsonObject().has("minecraft:trim_type")
                        || predicate.getAsJsonObject().has("trim_type"))) {
                    overrides.remove(i);
                    remappedTextures = true;
                }
            }
        }
        // The valve's dial panels use inverted cuboid coordinates in Create's
        // models. 1.12 bakes those panels with reversed winding, hiding them.
        if (location.getPath().contains("/fluid_valve/block_") && model.has("elements")) {
            for (JsonElement value : model.getAsJsonArray("elements")) {
                JsonObject element = value.getAsJsonObject();
                if (!element.has("from") || !element.has("to")) continue;
                JsonArray from = element.getAsJsonArray("from"), to = element.getAsJsonArray("to");
                if (from.size() != 3 || to.size() != 3) continue;
                for (int axis = 0; axis < 3; axis++) {
                    float start = from.get(axis).getAsFloat(), end = to.get(axis).getAsFloat();
                    if (start <= end) continue;
                    // Put the outward face just beyond the casing to avoid z-fighting.
                    from.set(axis, new com.google.gson.JsonPrimitive(end - .01F));
                    to.set(axis, new com.google.gson.JsonPrimitive(start + .01F));
                    remappedTextures = true;
                }
            }
        }
        BlockRenderLayer bodyLayer = UpstreamCompositeModel.bodyLayer(location);
        if (bodyLayer != null && model.has("children") && model.get("children").isJsonObject()) {
            JsonObject children = model.getAsJsonObject("children");
            EnumSet<BlockRenderLayer> layers = UpstreamCompositeModel.partLayers(children, bodyLayer);
            if (selectedLayer != null && !layers.contains(selectedLayer)) {
                throw new FileNotFoundException(location + " has no composite layer " + selectedLayer);
            }
            JsonArray elements = new JsonArray();
            for (Map.Entry<String, JsonElement> child : children.entrySet()) {
                JsonObject part = child.getValue().getAsJsonObject();
                if (selectedLayer == null || UpstreamCompositeModel.partLayer(part) == selectedLayer) {
                    appendModelPart(model, elements, part, "part_" + child.getKey() + "_");
                }
            }
            model.add("elements", elements);
            model.remove("children");
            model.remove("loader");
            // Vanilla still receives the full geometry for item-model parent resolution.
            // The loader only selects aliases if this resolved JSON advertised the split.
            if (selectedLayer == null && !layers.isEmpty()) {
                JsonArray layerNames = new JsonArray();
                for (BlockRenderLayer layer : layers) layerNames.add(layer.name());
                model.add(UpstreamCompositeModel.LAYERS_KEY, layerNames);
            }
            remappedTextures = true;
        } else if (selectedLayer != null) {
            throw new FileNotFoundException(location + " is not a layered composite model");
        }
        if (location.getPath().endsWith("/item/wand_of_symmetry/item.json")) {
            JsonArray elements = model.getAsJsonArray("elements");
            for (String partName : new String[]{"bits", "core", "core_glow"}) {
                ResourceLocation partLocation = new ResourceLocation("create",
                        "models/item/wand_of_symmetry/" + partName + ".json");
                try (InputStream partStream = super.getInputStream(partLocation);
                     InputStreamReader reader = new InputStreamReader(partStream, StandardCharsets.UTF_8)) {
                    appendModelPart(model, elements, new JsonParser().parse(reader).getAsJsonObject(),
                            "wand_" + partName + "_");
                }
            }
            remappedTextures = true;
        }
        if (location.getPath().endsWith("/item/handheld_worldshaper/item.json")) {
            JsonArray elements = model.getAsJsonArray("elements");
            for (String partName : new String[]{"core", "core_glow", "accelerator"}) {
                ResourceLocation partLocation = new ResourceLocation("create",
                        "models/item/handheld_worldshaper/" + partName + ".json");
                try (InputStream partStream = super.getInputStream(partLocation);
                     InputStreamReader reader = new InputStreamReader(partStream, StandardCharsets.UTF_8)) {
                    appendModelPart(model, elements, new JsonParser().parse(reader).getAsJsonObject(),
                            "worldshaper_" + partName + "_");
                }
            }
            remappedTextures = true;
        }
        if (location.getPath().endsWith("/item/potato_cannon/item.json")) {
            ResourceLocation cogLocation = new ResourceLocation("create", "models/item/potato_cannon/cog.json");
            try (InputStream partStream = super.getInputStream(cogLocation);
                 InputStreamReader reader = new InputStreamReader(partStream, StandardCharsets.UTF_8)) {
                appendModelPart(model, model.getAsJsonArray("elements"),
                        new JsonParser().parse(reader).getAsJsonObject(), "cannon_cog_");
            }
            remappedTextures = true;
        }
        remappedTextures |= remapModernVanillaParent(model);
        remappedTextures |= remapModernVanillaTextures(model);
        if (!model.has("texture_size")) {
            return new ByteArrayInputStream(remappedTextures
                    ? JSON.toJson(model).getBytes(StandardCharsets.UTF_8) : contents);
        }

        try {
            JsonArray textureSize = model.getAsJsonArray("texture_size");
            if (textureSize.size() != 2) {
                throw new IllegalArgumentException("texture_size must have two entries");
            }
            positiveSize(textureSize.get(0));
            positiveSize(textureSize.get(1));
            // These upstream models already store vanilla's 0..16 UVs even
            // though their source textures and Blockbench metadata are 32x32.
            // Scaling them again selects the wrong quarter of the texture.
            String path = location.getPath();
            if (!path.contains("/fluid_pipe/") && !path.contains("/mechanical_pump/")
                    && !path.contains("/funnel/") && !path.contains("/toolbox/")
                    && !path.contains("/item/potato_cannon/") && !path.contains("/block/track/")
                    && !path.contains("/block/track_overlay/")) {
                normalizeFaceUvs(location, model);
            }
            model.remove("texture_size");
        } catch (RuntimeException | IOException exception) {
            throw new IOException("Invalid texture_size in upstream model " + location, exception);
        }

        return new ByteArrayInputStream(JSON.toJson(model).getBytes(StandardCharsets.UTF_8));
    }

    /** Merge modern composite/partial geometry while preserving each part's texture bindings. */
    private static void appendModelPart(JsonObject model, JsonArray elements, JsonObject part, String prefix) {
        JsonObject textures = model.has("textures") ? model.getAsJsonObject("textures") : new JsonObject();
        model.add("textures", textures);
        JsonObject partTextures = part.has("textures") ? part.getAsJsonObject("textures") : new JsonObject();
        for (Map.Entry<String, JsonElement> texture : partTextures.entrySet()) {
            String value = texture.getValue().getAsString();
            if (value.startsWith("#") && partTextures.has(value.substring(1)))
                value = "#" + prefix + value.substring(1);
            textures.addProperty(prefix + texture.getKey(), value);
            if (texture.getKey().equals("particle") && !textures.has("particle"))
                textures.addProperty("particle", value);
        }
        if (!part.has("elements")) return;
        for (JsonElement element : part.getAsJsonArray("elements")) {
            JsonObject faces = element.getAsJsonObject().getAsJsonObject("faces");
            if (faces != null) for (Map.Entry<String, JsonElement> entry : faces.entrySet()) {
                JsonObject face = entry.getValue().getAsJsonObject();
                String texture = face.get("texture").getAsString();
                if (texture.startsWith("#") && partTextures.has(texture.substring(1)))
                    face.addProperty("texture", "#" + prefix + texture.substring(1));
            }
            elements.add(element);
        }
    }

    private static boolean remapModernVanillaParent(JsonObject model) {
        if (!model.has("parent")) return false;
        String parent = model.get("parent").getAsString();
        String mapped;
        switch (parent) {
            case "minecraft:block/slab": mapped = "minecraft:block/half_slab"; break;
            case "minecraft:block/slab_top": mapped = "minecraft:block/upper_slab"; break;
            case "minecraft:block/cube_column_horizontal": mapped = "cogworkbridge:block/cube_column_horizontal"; break;
            case "minecraft:block/template_wall_post": mapped = "minecraft:block/wall_post"; break;
            case "minecraft:block/template_wall_side": mapped = "minecraft:block/wall_side"; break;
            case "minecraft:block/template_glass_pane_post": mapped = "minecraft:block/pane_post"; break;
            case "minecraft:block/template_glass_pane_side": mapped = "minecraft:block/pane_side"; break;
            case "minecraft:block/template_glass_pane_side_alt": mapped = "minecraft:block/pane_side_alt"; break;
            case "minecraft:block/template_glass_pane_noside": mapped = "minecraft:block/pane_noside"; break;
            case "minecraft:block/template_glass_pane_noside_alt": mapped = "minecraft:block/pane_noside_alt"; break;
            default: mapped = parent; break;
        }
        if (mapped.equals(parent)) return false;
        model.addProperty("parent", mapped);
        return true;
    }

    private static boolean remapModernVanillaTextures(JsonObject model) {
        if (!model.has("textures") || !model.get("textures").isJsonObject()) {
            return false;
        }
        JsonObject textures = model.getAsJsonObject("textures");
        boolean changed = false;
        for (Map.Entry<String, JsonElement> entry : textures.entrySet()) {
            if (!entry.getValue().isJsonPrimitive() || !entry.getValue().getAsJsonPrimitive().isString()) {
                continue;
            }
            String value = entry.getValue().getAsString();
            String replacement;
            switch (value) {
                case "minecraft:block/glass_pane_top":
                case "block/glass_pane_top": replacement = "minecraft:blocks/glass_pane_top"; break;
                case "minecraft:block/iron_bars":
                case "block/iron_bars": replacement = "minecraft:blocks/iron_bars"; break;
                case "minecraft:block/oak_planks":
                case "block/oak_planks": replacement = "minecraft:blocks/planks_oak"; break;
                case "minecraft:block/spruce_planks":
                case "block/spruce_planks": replacement = "minecraft:blocks/planks_spruce"; break;
                case "minecraft:block/birch_planks":
                case "block/birch_planks": replacement = "minecraft:blocks/planks_birch"; break;
                case "minecraft:block/jungle_planks":
                case "block/jungle_planks": replacement = "minecraft:blocks/planks_jungle"; break;
                case "minecraft:block/acacia_planks":
                case "block/acacia_planks": replacement = "minecraft:blocks/planks_acacia"; break;
                case "minecraft:block/dark_oak_planks":
                case "block/dark_oak_planks": replacement = "minecraft:blocks/planks_big_oak"; break;
                case "minecraft:block/crimson_planks":
                case "block/crimson_planks": replacement = "farmers_future_delight:block/crimson_planks"; break;
                case "minecraft:block/warped_planks":
                case "block/warped_planks": replacement = "farmers_future_delight:block/warped_planks"; break;
                case "minecraft:block/mangrove_planks":
                case "block/mangrove_planks": replacement = "create:block/palettes/mangrove_window"; break;
                case "minecraft:block/cherry_planks":
                case "block/cherry_planks": replacement = "create:block/palettes/cherry_window"; break;
                case "minecraft:block/bamboo_planks":
                case "block/bamboo_planks": replacement = "create:block/palettes/bamboo_window"; break;
                case "minecraft:block/spruce_log":
                case "block/spruce_log": replacement = "minecraft:blocks/log_spruce"; break;
                case "minecraft:block/stripped_oak_log":
                case "block/stripped_oak_log": replacement = "farmers_future_delight:block/stripped_oak_log"; break;
                case "minecraft:block/spruce_log_top":
                case "block/spruce_log_top": replacement = "minecraft:blocks/log_spruce_top"; break;
                case "minecraft:block/stripped_spruce_log_top":
                case "block/stripped_spruce_log_top": replacement = "minecraft:blocks/log_spruce_top"; break;
                case "minecraft:block/stripped_spruce_log":
                case "block/stripped_spruce_log": replacement = "minecraft:blocks/log_spruce"; break;
                case "minecraft:block/stripped_dark_oak_log_top":
                case "block/stripped_dark_oak_log_top": replacement = "minecraft:blocks/log_big_oak_top"; break;
                case "minecraft:block/stripped_dark_oak_log":
                case "block/stripped_dark_oak_log": replacement = "minecraft:blocks/log_big_oak"; break;
                case "minecraft:block/dark_oak_log":
                case "block/dark_oak_log": replacement = "minecraft:blocks/log_big_oak"; break;
                case "minecraft:block/dark_oak_log_top":
                case "block/dark_oak_log_top": replacement = "minecraft:blocks/log_big_oak_top"; break;
                case "minecraft:block/anvil":
                case "block/anvil": replacement = "minecraft:blocks/anvil_base"; break;
                case "minecraft:block/redstone_torch":
                case "block/redstone_torch": replacement = "minecraft:blocks/redstone_torch_on"; break;
                case "minecraft:block/redstone_torch_off":
                case "block/redstone_torch_off": replacement = "minecraft:blocks/redstone_torch_off"; break;
                case "minecraft:block/cobblestone":
                case "block/cobblestone": replacement = "minecraft:blocks/cobblestone"; break;
                case "minecraft:block/smooth_stone":
                case "block/smooth_stone": replacement = "minecraft:blocks/stone_slab_top"; break;
                case "minecraft:block/smooth_stone_slab_side":
                case "block/smooth_stone_slab_side": replacement = "minecraft:blocks/stone_slab_side"; break;
                case "minecraft:block/lever":
                case "block/lever": replacement = "minecraft:blocks/lever"; break;
                case "minecraft:blocks/planks_dark_oak": replacement = "minecraft:blocks/planks_big_oak"; break;
                case "minecraft:block/stonecutter_bottom":
                case "block/stonecutter_bottom": replacement = "minecraft:blocks/stone_slab_top"; break;
                case "minecraft:block/stone":
                case "block/stone": replacement = "minecraft:blocks/stone"; break;
                case "minecraft:block/stonecutter_saw":
                case "block/stonecutter_saw": replacement = "create:block/saw_reversed"; break;
                case "minecraft:block/polished_andesite":
                case "block/polished_andesite": replacement = "minecraft:blocks/stone_andesite_smooth"; break;
                case "minecraft:block/obsidian":
                case "block/obsidian": replacement = "minecraft:blocks/obsidian"; break;
                case "minecraft:block/black_stained_glass":
                case "block/black_stained_glass": replacement = "minecraft:blocks/glass_black"; break;
                case "minecraft:block/white_stained_glass":
                case "block/white_stained_glass": replacement = "minecraft:blocks/glass_white"; break;
                case "minecraft:block/light_blue_stained_glass":
                case "block/light_blue_stained_glass": replacement = "minecraft:blocks/glass_light_blue"; break;
                case "minecraft:block/white_concrete_powder":
                case "block/white_concrete_powder": replacement = "minecraft:blocks/concrete_powder_white"; break;
                case "minecraft:block/light_blue_concrete_powder":
                case "block/light_blue_concrete_powder": replacement = "minecraft:blocks/concrete_powder_light_blue"; break;
                case "minecraft:block/copper_block":
                case "block/copper_block": replacement = "create:block/copper_casing"; break;
                case "minecraft:block/piston_bottom":
                case "block/piston_bottom": replacement = "minecraft:blocks/piston_bottom"; break;
                case "minecraft:block/piston_inner":
                case "block/piston_inner": replacement = "minecraft:blocks/piston_inner"; break;
                case "minecraft:block/piston_side":
                case "block/piston_side": replacement = "minecraft:blocks/piston_side"; break;
                case "minecraft:block/piston_top":
                case "block/piston_top": replacement = "minecraft:blocks/piston_top_normal"; break;
                case "minecraft:block/piston_top_sticky":
                case "block/piston_top_sticky": replacement = "minecraft:blocks/piston_top_sticky"; break;
                case "minecraft:block/rail":
                case "block/rail": replacement = "minecraft:blocks/rail_normal"; break;
                case "minecraft:block/powered_rail":
                case "block/powered_rail": replacement = "minecraft:blocks/rail_golden"; break;
                case "minecraft:block/powered_rail_on":
                case "block/powered_rail_on": replacement = "minecraft:blocks/rail_golden_powered"; break;
                case "minecraft:block/detector_rail":
                case "block/detector_rail": replacement = "minecraft:blocks/rail_detector"; break;
                case "minecraft:block/detector_rail_on":
                case "block/detector_rail_on": replacement = "minecraft:blocks/rail_detector_powered"; break;
                case "minecraft:block/activator_rail":
                case "block/activator_rail": replacement = "minecraft:blocks/rail_activator"; break;
                case "minecraft:block/activator_rail_on":
                case "block/activator_rail_on": replacement = "minecraft:blocks/rail_activator_powered"; break;
                default: replacement = null; break;
            }
            if (replacement != null) {
                textures.addProperty(entry.getKey(), replacement);
                changed = true;
            }
        }
        return changed;
    }

    private static double positiveSize(JsonElement element) {
        double value = element.getAsDouble();
        if (!Double.isFinite(value) || value <= 0.0D) {
            throw new IllegalArgumentException("texture_size entries must be positive numbers");
        }
        return value;
    }

    private void normalizeFaceUvs(ResourceLocation modelLocation, JsonObject model) throws IOException {
        JsonArray elements = model.getAsJsonArray("elements");
        if (elements == null) {
            return;
        }
        JsonObject textures = model.has("textures")
                ? model.getAsJsonObject("textures")
                : new JsonObject();
        for (JsonElement element : elements) {
            JsonObject faces = element.getAsJsonObject().getAsJsonObject("faces");
            if (faces == null) {
                continue;
            }
            for (Map.Entry<String, JsonElement> faceEntry : faces.entrySet()) {
                JsonObject face = faceEntry.getValue().getAsJsonObject();
                JsonArray uv = face.getAsJsonArray("uv");
                if (uv == null) {
                    continue;
                }
                if (uv.size() != 4) {
                    throw new IllegalArgumentException("face UV must have four entries");
                }
                String texture = resolveTexture(face.get("texture").getAsString(), textures);
                int textureSize = rawTextureIs16x16(texture)
                        ? 16
                        : texture.startsWith("#") ? 16 : textureSize(textureLocation(texture));
                double uScale = 16.0D / textureSize;
                double vScale = uScale;
                JsonArray normalized = new JsonArray();
                normalized.add(uv.get(0).getAsDouble() * uScale);
                normalized.add(uv.get(1).getAsDouble() * vScale);
                normalized.add(uv.get(2).getAsDouble() * uScale);
                normalized.add(uv.get(3).getAsDouble() * vScale);
                face.add("uv", normalized);
            }
        }
    }

    private static String resolveTexture(String reference, JsonObject textures) {
        Set<String> visited = new HashSet<>();
        while (reference.startsWith("#") && visited.add(reference)) {
            JsonElement target = textures.get(reference.substring(1));
            if (target == null) {
                break;
            }
            reference = target.getAsString();
        }
        return reference;
    }

    private static boolean rawTextureIs16x16(String texture) {
        return EXPLICIT_16X16_TEXTURES.contains(texture);
    }

    private int textureSize(ResourceLocation texture) throws IOException {
        Integer cached = textureSizes.get(texture);
        if (cached != null) {
            return cached;
        }

        ResourceLocation metadata = new ResourceLocation(
                texture.getNamespace(), texture.getPath() + ".mcmeta");
        if (super.resourceExists(metadata)) {
            try (InputStream input = super.getInputStream(metadata);
                 InputStreamReader reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
                JsonObject root = new JsonParser().parse(reader).getAsJsonObject();
                JsonObject textureMeta = root.getAsJsonObject("texture");
                if (textureMeta != null && textureMeta.has("width")) {
                    int width = textureMeta.get("width").getAsInt();
                    if (width > 0) {
                        textureSizes.put(texture, width);
                        return width;
                    }
                }
            } catch (RuntimeException exception) {
                throw new IOException("Invalid texture metadata: " + metadata, exception);
            }
        }

        ResourceLocation png = new ResourceLocation(
                texture.getNamespace(), texture.getPath() + ".png");
        if (!super.resourceExists(png)) {
            return 16;
        }
        try (InputStream input = super.getInputStream(png)) {
            int width = inspectPngWidth(input);
            textureSizes.put(texture, width);
            return width;
        }
    }

    private static int inspectPngWidth(InputStream input) throws IOException {
        byte[] header = new byte[24];
        int offset = 0;
        while (offset < header.length) {
            int read = input.read(header, offset, header.length - offset);
            if (read < 0) {
                throw new IOException("Truncated PNG");
            }
            offset += read;
        }
        if ((header[0] & 0xFF) != 0x89 || header[1] != 'P' || header[2] != 'N' || header[3] != 'G') {
            throw new IOException("Invalid PNG");
        }
        int width = readBigEndianInt(header, 16);
        int height = readBigEndianInt(header, 20);
        if (width <= 0 || width != height) {
            throw new IOException("Only square block textures are supported");
        }
        return width;
    }

    private static int readBigEndianInt(byte[] bytes, int offset) {
        return ((bytes[offset] & 0xFF) << 24)
                | ((bytes[offset + 1] & 0xFF) << 16)
                | ((bytes[offset + 2] & 0xFF) << 8)
                | (bytes[offset + 3] & 0xFF);
    }

    private static ResourceLocation textureLocation(String texture) {
        if (texture.contains(":")) {
            String namespace = texture.substring(0, texture.indexOf(':'));
            String path = texture.substring(texture.indexOf(':') + 1);
            if (!path.startsWith("textures/")) {
                path = "textures/" + path;
            }
            return new ResourceLocation(namespace, path);
        }
        return new ResourceLocation("minecraft", "textures/" + texture);
    }

    private static boolean isUpstreamModel(ResourceLocation location) {
        String path = location.getPath();
        return "create".equals(location.getNamespace())
                && (path.startsWith("models/")
                    || path.startsWith("block/")
                    || path.startsWith("item/"))
                && path.endsWith(".json");
    }

    /** 1.12 adds block/ to blockstate model paths; Create stores these models under entity/. */
    private static boolean isBlueprintModelAlias(ResourceLocation location) {
        if (!"create".equals(location.getNamespace())) return false;
        String path = location.getPath();
        return path.startsWith("models/block/entity/minecart_coupling/")
                || path.equals("models/block/entity/crafting_blueprint_small.json")
                || path.equals("models/block/entity/crafting_blueprint_medium.json")
                || path.equals("models/block/entity/crafting_blueprint_large.json");
    }

    private static ResourceLocation blueprintModelSource(ResourceLocation location) {
        return new ResourceLocation("create", location.getPath().replace("models/block/entity/", "models/entity/"));
    }

    private static boolean isLocalOverride(ResourceLocation location) {
        return "create".equals(location.getNamespace())
                && LOCAL_OVERRIDES.contains(location.getPath());
    }

    private static boolean isGeneratedSailModel(ResourceLocation location) {
        if (!"create".equals(location.getNamespace())) return false;
        String path = location.getPath();
        if (!path.startsWith("models/") || !path.endsWith(".json")) return false;
        String file = path.substring(path.lastIndexOf('/') + 1, path.length() - ".json".length());
        if (!file.endsWith("_sail")) return false;
        switch (file.substring(0, file.length() - "_sail".length())) {
            case "orange":
            case "magenta":
            case "light_blue":
            case "yellow":
            case "lime":
            case "pink":
            case "gray":
            case "light_gray":
            case "cyan":
            case "purple":
            case "blue":
            case "brown":
            case "green":
            case "red":
            case "black": return true;
            default: return false;
        }
    }

    private static boolean isGeneratedWaterWheelModel(ResourceLocation location) {
        if (!"create".equals(location.getNamespace())) return false;
        String path = location.getPath();
        return path.startsWith("models/block/water_wheel/material_") && path.endsWith(".json")
                || path.equals("models/item/water_wheel.json");
    }

}
