package net.shuko.shukoboss;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies language parity (ja_jp / en_us), sound definitions &amp; .ogg assets, and procedural textures
 * including the Stun debuff icon and new attack entity textures.
 */
class AssetAndLangVerificationTest {

    private static JsonObject readJson(String relPath) throws Exception {
        InputStream stream = AssetAndLangVerificationTest.class.getClassLoader().getResourceAsStream(relPath);
        assertNotNull(stream, "Missing classpath resource: " + relPath);
        try (Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    @Test
    void japaneseAndEnglishLangFilesHaveExactKeyParityAndRequiredEntries() throws Exception {
        JsonObject ja = readJson("assets/shuko_boss/lang/ja_jp.json");
        JsonObject en = readJson("assets/shuko_boss/lang/en_us.json");

        assertEquals(ja.keySet(), en.keySet(), "ja_jp.json and en_us.json must have identical translation keys");

        List<String> requiredKeys = List.of(
                "effect.shuko_boss.stun",
                "entity.shuko_boss.moonlight_slash",
                "entity.shuko_boss.sake_puddle",
                "entity.shuko_boss.torii_laser",
                "entity.shuko_boss.shuko_clone",
                "entity.shuko_boss.hyakki_array",
                "message.shuko_boss.torii_laser",
                "message.shuko_boss.hyakki_array",
                "subtitles.shuko_boss.entity.shuko.moonlight_slash",
                "subtitles.shuko_boss.entity.shuko.sake_detonate",
                "subtitles.shuko_boss.entity.shuko.torii_laser",
                "subtitles.shuko_boss.entity.shuko.stun_hit"
        );
        for (String key : requiredKeys) {
            assertTrue(ja.has(key), "Missing ja_jp key: " + key);
            assertTrue(en.has(key), "Missing en_us key: " + key);
            assertFalse(ja.get(key).getAsString().isBlank(), "Blank ja_jp value for: " + key);
            assertFalse(en.get(key).getAsString().isBlank(), "Blank en_us value for: " + key);
        }
    }

    @Test
    void soundsJsonReferencesExistingOggAssetsAndTranslatedSubtitles() throws Exception {
        JsonObject sounds = readJson("assets/shuko_boss/sounds.json");
        JsonObject ja = readJson("assets/shuko_boss/lang/ja_jp.json");
        JsonObject en = readJson("assets/shuko_boss/lang/en_us.json");
        Set<String> jaKeys = ja.keySet();
        Set<String> enKeys = en.keySet();

        for (Map.Entry<String, JsonElement> entry : sounds.entrySet()) {
            JsonObject def = entry.getValue().getAsJsonObject();
            String subtitle = def.get("subtitle").getAsString();
            assertTrue(jaKeys.contains(subtitle), "Missing ja_jp subtitle: " + subtitle);
            assertTrue(enKeys.contains(subtitle), "Missing en_us subtitle: " + subtitle);

            for (JsonElement s : def.getAsJsonArray("sounds")) {
                String soundName = s.isJsonObject() ? s.getAsJsonObject().get("name").getAsString() : s.getAsString();
                String path = soundName.replace("shuko_boss:", "assets/shuko_boss/sounds/") + ".ogg";
                try (InputStream ogg = AssetAndLangVerificationTest.class.getClassLoader().getResourceAsStream(path)) {
                    assertNotNull(ogg, "Missing .ogg sound file referenced by " + entry.getKey() + ": " + path);
                }
            }
        }
    }

    @Test
    void mobEffectIconsAndEntityTexturesHaveValidDimensions() throws Exception {
        verifyImage("assets/shuko_boss/textures/mob_effect/stun.png", 18, 18);
        verifyImage("assets/shuko_boss/textures/mob_effect/shuko_curse.png", 18, 18);
        verifyImage("assets/shuko_boss/textures/mob_effect/severe_burn.png", 18, 18);
        verifyImage("assets/shuko_boss/textures/mob_effect/inari_blessing.png", 18, 18);
        verifyImage("assets/shuko_boss/textures/entity/moonlight_slash.png", 32, 32);
        verifyImage("assets/shuko_boss/textures/entity/sake_puddle.png", 32, 32);
        verifyImage("assets/shuko_boss/textures/entity/foxfire.png", 16, 16);
        verifyImage("assets/shuko_boss/textures/entity/white.png", 4, 4);
    }

    private static void verifyImage(String relPath, int expectedW, int expectedH) throws Exception {
        try (InputStream in = AssetAndLangVerificationTest.class.getClassLoader().getResourceAsStream(relPath)) {
            assertNotNull(in, "Missing texture resource: " + relPath);
            BufferedImage img = ImageIO.read(in);
            assertNotNull(img, "Failed to decode PNG: " + relPath);
            assertEquals(expectedW, img.getWidth(), "Unexpected width for " + relPath);
            assertEquals(expectedH, img.getHeight(), "Unexpected height for " + relPath);
        }
    }
}
