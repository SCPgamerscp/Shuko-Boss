package net.shuko.shukoboss;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.shuko.shukoboss.client.model.ShukoModelConfig;
import net.shuko.shukoboss.entity.ShukoAnimations;
import org.junit.jupiter.api.Test;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.core.molang.MolangParser;
import software.bernie.geckolib.loading.json.raw.Model;
import software.bernie.geckolib.loading.object.BakedAnimations;
import software.bernie.geckolib.loading.object.BakedModelFactory;
import software.bernie.geckolib.loading.object.GeometryTree;
import software.bernie.geckolib.util.JsonUtil;

import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies that the converted Yes Steve Model (YSM {@code wine_fox} "Wine Fox / 酒狐") geometry and
 * animations parse cleanly through GeckoLib 4's actual {@link JsonUtil#GEO_GSON}, {@link BakedModelFactory},
 * {@link BakedAnimations}, and {@link MolangParser} with zero Molang or bone errors.
 */
class YsmGeckoAssetVerificationTest {

    private static Reader openAsset(String relPath) {
        var stream = YsmGeckoAssetVerificationTest.class.getClassLoader().getResourceAsStream(relPath);
        assertNotNull(stream, "Missing classpath resource: " + relPath);
        return new InputStreamReader(stream, StandardCharsets.UTF_8);
    }

    @Test
    void convertedYsmWineFoxGeometryLoadsInGeckoLib4() throws Exception {
        ShukoModelConfig cfg;
        try (Reader r = openAsset("assets/shuko_boss/geckolib_config/shuko.json")) {
            cfg = ShukoModelConfig.parse(JsonParser.parseReader(r).getAsJsonObject());
        }
        assertEquals(0.7F, cfg.scale(), 1.0E-4F);
        assertEquals("MHead", cfg.headBone());
        assertEquals("RightHandLocator", cfg.rightHandBone());
        assertEquals("LeftHandLocator", cfg.leftHandBone());

        Model rawModel;
        try (Reader r = openAsset("assets/shuko_boss/geo/entity/shuko.geo.json")) {
            rawModel = JsonUtil.GEO_GSON.fromJson(r, Model.class);
        }
        assertNotNull(rawModel);
        assertTrue(rawModel.minecraftGeometry().length > 0);
        assertEquals(256.0, rawModel.minecraftGeometry()[0].modelProperties().textureWidth());
        assertEquals(256.0, rawModel.minecraftGeometry()[0].modelProperties().textureHeight());
        assertTrue(rawModel.minecraftGeometry()[0].bones().length >= 140,
                "Expected full YSM Wine Fox humanoid bone hierarchy (140+ bones)");

        GeometryTree tree = GeometryTree.fromModel(rawModel);
        BakedGeoModel baked = BakedModelFactory.getForNamespace(ShukoBoss.MOD_ID).constructGeoModel(tree);
        assertTrue(baked.getBone(cfg.headBone()).isPresent(), "Missing head bone: " + cfg.headBone());
        assertTrue(baked.getBone(cfg.rightHandBone()).isPresent(), "Missing right hand bone: " + cfg.rightHandBone());
        assertTrue(baked.getBone(cfg.leftHandBone()).isPresent(), "Missing left hand bone: " + cfg.leftHandBone());
    }

    @Test
    void convertedYsmWineFoxAnimationsAndMolangParseCleanly() throws Exception {
        ShukoModelConfig cfg;
        try (Reader r = openAsset("assets/shuko_boss/geckolib_config/shuko.json")) {
            cfg = ShukoModelConfig.parse(JsonParser.parseReader(r).getAsJsonObject());
        }
        ShukoAnimations.applyOverrides(cfg.animations());

        JsonObject rawAnimDoc;
        try (Reader r = openAsset("assets/shuko_boss/animations/entity/shuko.animation.json")) {
            rawAnimDoc = JsonParser.parseReader(r).getAsJsonObject();
        }

        // Explicitly parse every vector expression through MolangParser.parseJson so no MolangException is swallowed
        JsonObject animsObj = rawAnimDoc.getAsJsonObject("animations");
        int checkedVectors = 0;
        for (Map.Entry<String, JsonElement> animEntry : animsObj.entrySet()) {
            JsonObject bones = animEntry.getValue().getAsJsonObject().getAsJsonObject("bones");
            for (Map.Entry<String, JsonElement> boneEntry : bones.entrySet()) {
                JsonObject channels = boneEntry.getValue().getAsJsonObject();
                for (Map.Entry<String, JsonElement> chEntry : channels.entrySet()) {
                    JsonObject chObj = chEntry.getValue().getAsJsonObject();
                    if (chObj.has("vector")) {
                        for (JsonElement comp : chObj.getAsJsonArray("vector")) {
                            assertNotNull(MolangParser.parseJson(comp),
                                    "Failed Molang in " + animEntry.getKey() + "/" + boneEntry.getKey());
                            checkedVectors++;
                        }
                    } else {
                        for (Map.Entry<String, JsonElement> kf : chObj.entrySet()) {
                            for (JsonElement comp : kf.getValue().getAsJsonObject().getAsJsonArray("vector")) {
                                assertNotNull(MolangParser.parseJson(comp),
                                        "Failed Molang in " + animEntry.getKey() + "/" + boneEntry.getKey() + "@" + kf.getKey());
                                checkedVectors++;
                            }
                        }
                    }
                }
            }
        }
        assertTrue(checkedVectors > 1000, "Expected 1000+ YSM keyframe components verified, got " + checkedVectors);

        // Also deserialize through GeckoLib's own BakedAnimationsAdapter (which takes the "animations" sub-object)
        BakedAnimations bakedAnims = JsonUtil.GEO_GSON.fromJson(animsObj, BakedAnimations.class);
        assertNotNull(bakedAnims);
        for (String slot : ShukoAnimations.ALL) {
            String animName = ShukoAnimations.name(slot);
            assertNotNull(bakedAnims.getAnimation(animName),
                    "Missing GeckoLib Animation for slot '" + slot + "' -> '" + animName + "'");
        }
    }
}
