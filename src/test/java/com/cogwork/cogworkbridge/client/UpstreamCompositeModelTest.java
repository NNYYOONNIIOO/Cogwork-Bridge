package com.cogwork.cogworkbridge.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UpstreamCompositeModelTest {
    @Test
    void usesDeclaredRenderTypesRatherThanChildNamesOrTextures() {
        JsonObject children = children("minecraft:translucent", "minecraft:cutout_mipped");
        assertEquals(EnumSet.of(BlockRenderLayer.CUTOUT_MIPPED, BlockRenderLayer.TRANSLUCENT),
                UpstreamCompositeModel.partLayers(children, BlockRenderLayer.CUTOUT_MIPPED));
        assertEquals(BlockRenderLayer.TRANSLUCENT, UpstreamCompositeModel.partLayer(children.getAsJsonObject("first")));
        assertEquals(BlockRenderLayer.CUTOUT_MIPPED, UpstreamCompositeModel.partLayer(children.getAsJsonObject("second")));
    }

    @Test
    void unknownOrUnsupportedPassKeepsTheCompleteModel() {
        assertTrue(UpstreamCompositeModel.partLayers(children("minecraft:translucent", "example:custom"),
                BlockRenderLayer.CUTOUT_MIPPED).isEmpty());
        assertTrue(UpstreamCompositeModel.partLayers(children("minecraft:solid", "minecraft:translucent"),
                BlockRenderLayer.CUTOUT_MIPPED).isEmpty());
    }

    @Test
    void aliasResolvesOnlyToKnownCreateModelsAndTheirSupportedPasses() {
        ResourceLocation model = new ResourceLocation("create", "models/block/nixie_tube/block");
        ResourceLocation solid = json(UpstreamCompositeModel.alias(model, BlockRenderLayer.SOLID));
        assertEquals(json(model), UpstreamCompositeModel.aliasSource(solid));
        assertEquals(BlockRenderLayer.SOLID, UpstreamCompositeModel.aliasLayer(solid));
        assertNull(UpstreamCompositeModel.aliasSource(json(UpstreamCompositeModel.alias(model, BlockRenderLayer.CUTOUT))));
        assertNull(UpstreamCompositeModel.aliasSource(json(UpstreamCompositeModel.alias(
                new ResourceLocation("example", model.getPath()), BlockRenderLayer.SOLID))));
    }

    private static JsonObject children(String first, String second) {
        return new JsonParser().parse("{\"first\":{\"render_type\":\"" + first
                + "\",\"elements\":[{}]},\"second\":{\"render_type\":\"" + second
                + "\",\"elements\":[{}]}}").getAsJsonObject();
    }

    private static ResourceLocation json(ResourceLocation model) {
        return new ResourceLocation(model.getNamespace(), model.getPath() + ".json");
    }
}
