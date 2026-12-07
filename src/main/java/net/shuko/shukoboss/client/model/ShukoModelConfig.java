package net.shuko.shukoboss.client.model;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.GsonHelper;
import net.shuko.shukoboss.ShukoBoss;
import net.shuko.shukoboss.entity.ShukoAnimations;

import java.io.Reader;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Client-side loading configuration for Shuko's converted YSM (Yes Steve Model) -> GeckoLib 4 model.
 * <p>
 * Read from {@code assets/shuko_boss/geckolib_config/shuko.json} on every resource reload. Defaults match the
 * bundled converted YSM {@code wine_fox} ("Wine Fox / 酒狐") model:
 * {@code scale = 0.7}, {@code head = MHead}, {@code right_hand = RightHandLocator}, {@code left_hand = LeftHandLocator}.
 */
public record ShukoModelConfig(ResourceLocation model, ResourceLocation texture, ResourceLocation animation,
                               float scale, String headBone, String rightHandBone, String leftHandBone,
                               Map<String, String> animations) {

    public static final ResourceLocation CONFIG_LOCATION = ShukoBoss.id("geckolib_config/shuko.json");

    public static final ShukoModelConfig DEFAULT = new ShukoModelConfig(
            ShukoBoss.id("geo/entity/shuko.geo.json"),
            ShukoBoss.id("textures/entity/shuko.png"),
            ShukoBoss.id("animations/entity/shuko.animation.json"),
            0.7F, "MHead", "RightHandLocator", "LeftHandLocator", Map.of());

    private static volatile ShukoModelConfig current = DEFAULT;

    public static ShukoModelConfig get() {
        return current;
    }

    public static ShukoModelConfig parse(JsonObject json) {
        ResourceLocation model = new ResourceLocation(GsonHelper.getAsString(json, "model", DEFAULT.model.toString()));
        ResourceLocation texture = new ResourceLocation(GsonHelper.getAsString(json, "texture", DEFAULT.texture.toString()));
        ResourceLocation animation = new ResourceLocation(GsonHelper.getAsString(json, "animation", DEFAULT.animation.toString()));
        float scale = GsonHelper.getAsFloat(json, "scale", DEFAULT.scale);

        JsonObject bones = GsonHelper.getAsJsonObject(json, "bones", new JsonObject());
        String head = GsonHelper.getAsString(bones, "head", DEFAULT.headBone);
        String right = GsonHelper.getAsString(bones, "right_hand", DEFAULT.rightHandBone);
        String left = GsonHelper.getAsString(bones, "left_hand", DEFAULT.leftHandBone);

        Map<String, String> anims = new HashMap<>();
        JsonObject animJson = GsonHelper.getAsJsonObject(json, "animations", new JsonObject());
        for (Map.Entry<String, JsonElement> entry : animJson.entrySet()) {
            if (entry.getValue().isJsonPrimitive()) {
                anims.put(entry.getKey(), entry.getValue().getAsString());
            }
        }
        return new ShukoModelConfig(model, texture, animation, scale, head, right, left, Map.copyOf(anims));
    }

    /** Reload listener registered through RegisterClientReloadListenersEvent. */
    public static final class Loader implements ResourceManagerReloadListener {
        @Override
        public void onResourceManagerReload(ResourceManager manager) {
            ShukoModelConfig loaded = DEFAULT;
            Optional<Resource> resource = manager.getResource(CONFIG_LOCATION);
            if (resource.isPresent()) {
                try (Reader reader = resource.get().openAsReader()) {
                    loaded = parse(JsonParser.parseReader(reader).getAsJsonObject());
                    ShukoBoss.LOGGER.info("[shuko_boss] Loaded YSM->GeckoLib model config: model={}, scale={}", loaded.model, loaded.scale);
                } catch (Exception e) {
                    ShukoBoss.LOGGER.error("[shuko_boss] Failed to read {} - falling back to default YSM Wine Fox config", CONFIG_LOCATION, e);
                    loaded = DEFAULT;
                }
            }
            current = loaded;
            ShukoAnimations.applyOverrides(loaded.animations);
        }
    }
}
