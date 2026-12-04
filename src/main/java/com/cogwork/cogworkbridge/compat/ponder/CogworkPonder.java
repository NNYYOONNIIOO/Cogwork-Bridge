package com.cogwork.cogworkbridge.compat.ponder;

import com.cogwork.cogworkbridge.Reference;
import com.google.gson.*;
import net.createmod.ponder.api.registration.*;
import com.cogwork.cogworkbridge.CogworkBridge;
import net.createmod.ponder.foundation.PonderSchematic;
import net.createmod.ponder.foundation.PonderIndex;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Client entry point; referenced only after Loader has detected the optional runtime. */
public final class CogworkPonder implements PonderPlugin {
    private final JsonObject data;
    private final UpstreamPonderStructures structures;
    public CogworkPonder() {
        try (InputStream stream = CogworkPonder.class.getResourceAsStream(
                "/assets/cogworkbridge/ponder/upstream-scenes.json")) {
            if (stream == null) throw new IOException("Missing compiled Ponder programs");
            data = new JsonParser().parse(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException e) { throw new IllegalStateException("Cannot read Ponder programs", e); }
        structures = new UpstreamPonderStructures(data);
    }
    public static void initialize() {
        CogworkPonder plugin = new CogworkPonder();
        PonderIndex.addPlugin(plugin);
    }
    @Override public String getModId() { return Reference.MOD_ID; }
    @Override public void onPonderReloadStart() {
        PonderText.invalidate();
        structures.invalidate();
    }

    @Override public void registerScenes(PonderSceneRegistrationHelper<ResourceLocation> helper) {
        JsonObject programs = data.getAsJsonObject("programs");
        Map<String, String> sceneIds = new LinkedHashMap<>();
        Map<String, Set<ResourceLocation>> subjects = new LinkedHashMap<>();
        Set<String> usedIds = new HashSet<>();
        Set<String> missingItems = new HashSet<>();
        for (JsonElement entry : data.getAsJsonArray("catalog")) {
            JsonObject row = entry.getAsJsonObject();
            String name = row.get("owner").getAsString() + "." + row.get("method").getAsString();
            JsonObject program = programs.getAsJsonObject(name);
            ResourceLocation schematic = new ResourceLocation(Reference.MOD_ID, row.get("structure").getAsString());
            ResourceLocation[] tags = new ResourceLocation[row.getAsJsonArray("tags").size()];
            for (int i = 0; i < tags.length; i++) tags[i] = new ResourceLocation(Reference.MOD_ID, row.getAsJsonArray("tags").get(i).getAsString());
            String key = name + "@" + schematic;
            String declaredId = sceneIds.computeIfAbsent(key, ignored -> {
                String id = program.get("id").getAsString();
                if (!usedIds.add(id)) {
                    id += "/" + schematic.getPath();
                    if (!usedIds.add(id)) throw new IllegalArgumentException("Conflicting Ponder scene " + key);
                }
                return id;
            });
            Set<ResourceLocation> registered = subjects.computeIfAbsent(key, ignored -> new LinkedHashSet<>());
            for (JsonElement component : row.getAsJsonArray("components"))
                for (String id : PonderData.components(component.getAsString())) {
                    ItemStack item = PonderData.item(id);
                    if (item.isEmpty()) {
                        if (missingItems.add(id)) CogworkBridge.LOGGER.warn("No registered item for Cogwork Ponder component {}", id);
                        continue;
                    }
                    ResourceLocation subject = item.getItem().getRegistryName();
                    if (!registered.add(subject)) continue;
                    // Ponder validates scene ids globally, including scenes attached to different items.
                    // Keep the first subject's id; every alias still uses the original program and text keys.
                    String registeredId = registered.size() == 1 ? declaredId
                            : declaredId + "/alias/" + subject.getNamespace() + "/" + subject.getPath();
                    // Native Ponder treats its authoring namespace as an in-memory schematic.
                    // The converted Create input remains in the separately supplied immutable archive.
                    ResourceLocation inMemory = new ResourceLocation("ponder_authoring", Reference.MOD_ID + "/" + schematic.getPath());
                    helper.addStoryBoard(subject, inMemory, (scene, util) -> {
                        try {
                            scene.getScene().setSchematic(structures.load(schematic));
                        } catch (IOException | RuntimeException failure) {
                            CogworkBridge.LOGGER.warn("Could not convert Ponder schematic {} for {}", schematic, name, failure);
                            scene.getScene().setSchematic(PonderSchematic.empty());
                            scene.title(registeredId, PonderText.get("create.ponder." + program.get("id").getAsString() + ".header", name));
                            scene.overlay().showText(120).independent().text("Could not read the Cogwork tutorial schematic; see the log.");
                            scene.idle(120);
                            return;
                        }
                        new PonderProgram(scene, util, name, registeredId).build(program);
                    }, tags);
                }
        }
    }
    @Override public void registerTags(PonderTagRegistrationHelper<ResourceLocation> helper) {
        if (!data.has("tags")) return;
        for (JsonElement entry : data.getAsJsonArray("tags")) {
            JsonObject row = entry.getAsJsonObject();
            String id = row.get("id").getAsString();
            ResourceLocation key = new ResourceLocation(Reference.MOD_ID, id);
            TagBuilder tag = helper.registerTag(key)
                    .title(PonderText.get("create.ponder.tag." + id, row.get("title").getAsString()))
                    .description(PonderText.get("create.ponder.tag." + id + ".description", row.get("description").getAsString()));
            ItemStack icon = PonderData.item(row.get("icon").getAsString());
            if (!icon.isEmpty()) tag.item(icon, true, false);
            if (row.get("index").getAsBoolean()) tag.addToIndex();
            tag.register();
            for (JsonElement component : row.getAsJsonArray("components"))
                for (String path : PonderData.components(component.getAsString())) {
                    ItemStack item = PonderData.item(path);
                    if (!item.isEmpty()) helper.addTagToComponent(item.getItem().getRegistryName(), key);
                }
        }
    }
    @Override public void registerSharedText(SharedTextRegistrationHelper helper) {
        PonderText.shared().forEach((key, value) -> helper.registerSharedText(key, value));
    }
}
