package net.shuko.shukoboss.client.ysm;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import net.minecraft.util.GsonHelper;
import net.shuko.shukoboss.ShukoBoss;
import net.shuko.shukoboss.entity.ShukoAnimations;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Converts Yes Steve Model (YSM 1.x / 2.x, including {@code wine_fox} "Wine Fox / 酒狐") model &amp; animation JSON
 * files into GeckoLib 4 {@code .geo.json} (Bedrock 1.12.0) and {@code .animation.json} (GeckoLib format v2),
 * and generates {@code assets/shuko_boss/geckolib_config/shuko.json} for
 * {@link net.shuko.shukoboss.client.model.ShukoModelConfig}.
 */
public final class YsmModelConverter {
    /** YSM's default player render scale (ModelProperties.heightScale = 0.7f). */
    public static final float YSM_DEFAULT_SCALE = 0.7F;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private static final Set<String> PRUNE_ROOT_BONES = Set.of(
            "Backgrounds", "FOX", "Expression", "molang", "molang2", "molang3"
    );

    private static final List<String> HEAD_CANDIDATES = List.of("MHead", "Head", "head", "bipedHead", "AllHead");
    private static final List<String> RIGHT_ARM_CANDIDATES = List.of("RightArm", "right_arm", "bipedArmRight", "ArmRight");
    private static final List<String> LEFT_ARM_CANDIDATES = List.of("LeftArm", "left_arm", "bipedArmLeft", "ArmLeft");
    private static final List<String> RIGHT_HAND_CANDIDATES = List.of("RightHandLocator", "right_item", "RightItem", "right_hand", "RightHand", "bipedHandRight");
    private static final List<String> LEFT_HAND_CANDIDATES = List.of("LeftHandLocator", "left_item", "LeftItem", "left_hand", "LeftHand", "bipedHandLeft");

    private static final Map<String, List<String>> YSM_ANIM_CANDIDATES = Map.ofEntries(
            Map.entry(ShukoAnimations.IDLE, List.of("idle", "animation.shuko.idle", "misc.idle")),
            Map.entry(ShukoAnimations.WALK, List.of("walk", "animation.shuko.walk", "move.walk")),
            Map.entry(ShukoAnimations.RUN, List.of("run", "sprint", "walk", "animation.shuko.run")),
            Map.entry(ShukoAnimations.DEATH, List.of("death", "die", "sleep", "animation.shuko.death")),
            Map.entry(ShukoAnimations.PARALLEL, List.of("shuko.parallel", "pre_parallel3", "idle")),
            Map.entry(ShukoAnimations.MELEE, List.of("shuko.melee", "swing_hand", "iss:horizontal_slash_one_handed", "attack")),
            Map.entry(ShukoAnimations.BOW, List.of("shuko.bow", "use_mainhand:bow", "iss:charge_arrow", "use_mainhand", "swing_hand")),
            Map.entry(ShukoAnimations.CAST, List.of("shuko.cast", "extra6", "iss:charge_raised_hand", "extra0", "use_offhand")),
            Map.entry(ShukoAnimations.CHARGE, List.of("shuko.charge", "extra0", "iss:long_cast", "glide", "idle")),
            Map.entry(ShukoAnimations.RELEASE, List.of("shuko.release", "iss:long_cast_finish", "extra2", "swing_hand")),
            Map.entry(ShukoAnimations.BACKSTEP, List.of("shuko.backstep", "jump", "sneak", "extra3", "walk")),
            Map.entry(ShukoAnimations.TELEPORT, List.of("shuko.teleport", "attacked", "jump", "idle")),
            Map.entry(ShukoAnimations.PHASE, List.of("shuko.phase", "iss:stomp", "extra1", "extra0", "swing_hand"))
    );

    private static final Pattern Q_PREFIX = Pattern.compile("\\bq\\.([A-Za-z0-9_]+)");
    private static final Pattern V_PREFIX = Pattern.compile("\\bv\\.([A-Za-z0-9_]+)");
    private static final Pattern T_PREFIX = Pattern.compile("\\bt\\.([A-Za-z0-9_]+)");
    private static final Pattern C_PREFIX = Pattern.compile("\\bc\\.([A-Za-z0-9_]+)");
    private static final Pattern MATH_PREFIX = Pattern.compile("\\bMath\\.([A-Za-z0-9_]+)");
    private static final Pattern VAR_DOT = Pattern.compile("\\bvariable\\.([A-Za-z0-9_]+)\\.([A-Za-z0-9_]+)");
    private static final Pattern SECOND_ORDER = Pattern.compile("\\bysm\\.second_order\\(\\s*['\"][^'\"]*['\"]\\s*,\\s*([^,]+?)\\s*(?:,[^)]*)?\\)");

    private YsmModelConverter() {
    }

    /**
     * Converts an unpacked YSM model folder into GeckoLib 4 resources inside {@code targetAssetsDir}
     * (e.g. {@code src/main/resources/assets/shuko_boss}).
     */
    public static ConversionResult convertDirectory(Path ysmDir, Path targetAssetsDir, String outputName) throws IOException {
        Path ysmMeta = ysmDir.resolve("ysm.json");
        Path geoSource;
        List<Path> animSources = new ArrayList<>();
        Path texSource = null;
        float scale = YSM_DEFAULT_SCALE;

        if (Files.isRegularFile(ysmMeta)) {
            JsonObject meta = readJson(ysmMeta);
            JsonObject props = GsonHelper.getAsJsonObject(meta, "properties", new JsonObject());
            scale = GsonHelper.getAsFloat(props, "height_scale", YSM_DEFAULT_SCALE);
            JsonObject playerFiles = GsonHelper.getAsJsonObject(
                    GsonHelper.getAsJsonObject(meta, "files", new JsonObject()), "player", new JsonObject());

            JsonObject modelObj = GsonHelper.getAsJsonObject(playerFiles, "model", new JsonObject());
            geoSource = ysmDir.resolve(GsonHelper.getAsString(modelObj, "main", "models/main.json"));

            JsonObject animObj = GsonHelper.getAsJsonObject(playerFiles, "animation", new JsonObject());
            for (String key : List.of("main", "arm", "extra", "iss")) {
                if (animObj.has(key)) {
                    Path p = ysmDir.resolve(animObj.get(key).getAsString());
                    if (Files.isRegularFile(p)) {
                        animSources.add(p);
                    }
                }
            }
            for (String fallback : List.of("animations/main.animation.json", "animations/arm.animation.json",
                    "animations/extra.animation.json", "animations/iss.animation.json")) {
                Path p = ysmDir.resolve(fallback);
                if (Files.isRegularFile(p) && !animSources.contains(p)) {
                    animSources.add(p);
                }
            }
            if (playerFiles.has("texture") && playerFiles.get("texture").isJsonArray()) {
                JsonArray arr = playerFiles.getAsJsonArray("texture");
                if (!arr.isEmpty()) {
                    JsonElement first = arr.get(0);
                    String rel = first.isJsonObject()
                            ? GsonHelper.getAsString(first.getAsJsonObject(), "uv", "textures/skin.png")
                            : first.getAsString();
                    texSource = ysmDir.resolve(rel);
                }
            }
        } else {
            Path infoFile = ysmDir.resolve("info.json");
            if (Files.isRegularFile(infoFile)) {
                scale = GsonHelper.getAsFloat(readJson(infoFile), "scale", YSM_DEFAULT_SCALE);
            }
            geoSource = ysmDir.resolve("main.json");
            for (String name : List.of("main.animation.json", "arm.animation.json", "extra.animation.json")) {
                Path p = ysmDir.resolve(name);
                if (Files.isRegularFile(p)) {
                    animSources.add(p);
                }
            }
            Path defaultPng = ysmDir.resolve("default.png");
            if (Files.isRegularFile(defaultPng)) {
                texSource = defaultPng;
            }
        }

        if (texSource == null || !Files.isRegularFile(texSource)) {
            Path skinPng = ysmDir.resolve("textures/skin.png");
            if (Files.isRegularFile(skinPng)) {
                texSource = skinPng;
            } else {
                try (var stream = Files.walk(ysmDir)) {
                    texSource = stream.filter(p -> p.toString().toLowerCase(Locale.ROOT).endsWith(".png"))
                            .findFirst()
                            .orElseThrow(() -> new IOException("No .png texture found in YSM directory: " + ysmDir));
                }
            }
        }

        Set<String> validBones = new HashSet<>();
        JsonObject convertedGeo = convertAndPruneGeometry(readJson(geoSource), validBones);
        JsonArray bones = convertedGeo.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject().getAsJsonArray("bones");
        BoneBindings bindings = ensureHandAndHeadBones(bones, validBones);

        List<JsonObject> rawAnims = new ArrayList<>();
        for (Path animPath : animSources) {
            rawAnims.add(readJson(animPath));
        }
        Map<String, String> animMapping = new LinkedHashMap<>();
        JsonObject convertedAnim = convertAnimations(rawAnims, validBones, animMapping);

        Path outGeo = targetAssetsDir.resolve("geo/entity/" + outputName + ".geo.json");
        Path outAnim = targetAssetsDir.resolve("animations/entity/" + outputName + ".animation.json");
        Path outTex = targetAssetsDir.resolve("textures/entity/" + outputName + ".png");
        Path outCfg = targetAssetsDir.resolve("geckolib_config/shuko.json");

        Files.createDirectories(outGeo.getParent());
        Files.createDirectories(outAnim.getParent());
        Files.createDirectories(outTex.getParent());
        Files.createDirectories(outCfg.getParent());

        Files.writeString(outGeo, GSON.toJson(convertedGeo) + "\n", StandardCharsets.UTF_8);
        Files.writeString(outAnim, GSON.toJson(convertedAnim) + "\n", StandardCharsets.UTF_8);
        Files.copy(texSource, outTex, StandardCopyOption.REPLACE_EXISTING);

        JsonObject cfg = buildConfigJson(outputName, scale, bindings, animMapping);
        Files.writeString(outCfg, GSON.toJson(cfg) + "\n", StandardCharsets.UTF_8);

        ShukoBoss.LOGGER.info("[shuko_boss] Converted YSM pack '{}' -> {}", ysmDir, outGeo);
        return new ConversionResult(outGeo, outAnim, outTex, outCfg, bindings, Map.copyOf(animMapping));
    }

    /** Upgrades Bedrock 1.10.0 geometry to 1.12.0 and prunes YSM GUI/alternate-form subtrees. */
    public static JsonObject convertAndPruneGeometry(JsonObject sourceGeo, Set<String> outValidBones) {
        JsonObject result;
        if (sourceGeo.has("minecraft:geometry")) {
            result = sourceGeo.deepCopy();
            result.addProperty("format_version", "1.12.0");
        } else {
            JsonArray geometries = new JsonArray();
            for (Map.Entry<String, JsonElement> entry : sourceGeo.entrySet()) {
                if (entry.getKey().startsWith("geometry.") && entry.getValue().isJsonObject()) {
                    JsonObject legacy = entry.getValue().getAsJsonObject();
                    JsonObject desc = new JsonObject();
                    desc.addProperty("identifier", entry.getKey());
                    desc.addProperty("texture_width", GsonHelper.getAsInt(legacy, "texturewidth", 64));
                    desc.addProperty("texture_height", GsonHelper.getAsInt(legacy, "textureheight", 64));
                    desc.addProperty("visible_bounds_width", GsonHelper.getAsFloat(legacy, "visible_bounds_width", 3.0F));
                    desc.addProperty("visible_bounds_height", GsonHelper.getAsFloat(legacy, "visible_bounds_height", 3.5F));

                    JsonObject geoEntry = new JsonObject();
                    geoEntry.add("description", desc);
                    geoEntry.add("bones", legacy.has("bones") ? legacy.getAsJsonArray("bones").deepCopy() : new JsonArray());
                    geometries.add(geoEntry);
                }
            }
            result = new JsonObject();
            result.addProperty("format_version", "1.12.0");
            result.add("minecraft:geometry", geometries);
        }

        JsonObject geo0 = result.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject();
        JsonArray rawBones = geo0.getAsJsonArray("bones");
        Set<String> pruned = new HashSet<>();
        boolean changed = true;
        while (changed) {
            changed = false;
            for (JsonElement el : rawBones) {
                JsonObject b = el.getAsJsonObject();
                String name = GsonHelper.getAsString(b, "name", "");
                String parent = GsonHelper.getAsString(b, "parent", "");
                if (!pruned.contains(name) && (PRUNE_ROOT_BONES.contains(name) || (!parent.isEmpty() && pruned.contains(parent)))) {
                    pruned.add(name);
                    changed = true;
                }
            }
        }
        JsonArray kept = new JsonArray();
        for (JsonElement el : rawBones) {
            JsonObject b = el.getAsJsonObject();
            String name = GsonHelper.getAsString(b, "name", "");
            if (!pruned.contains(name)) {
                kept.add(b);
                outValidBones.add(name);
            }
        }
        geo0.add("bones", kept);
        return result;
    }

    /** Rewrites YSM/Bedrock Molang shorthand into GeckoLib 4 mclib-compatible syntax. */
    public static String rewriteMolang(String expr) {
        String s = expr.trim();
        while (s.endsWith(";")) {
            s = s.substring(0, s.length() - 1).trim();
        }
        s = SECOND_ORDER.matcher(s).replaceAll("($1)");
        if (s.isEmpty() || s.startsWith("'") || s.contains("'") || s.contains(";")) {
            return "0";
        }
        int eqIdx = s.indexOf('=');
        if (eqIdx > 0 && s.charAt(eqIdx - 1) != '!' && s.charAt(eqIdx - 1) != '<' && s.charAt(eqIdx - 1) != '>'
                && (eqIdx + 1 >= s.length() || s.charAt(eqIdx + 1) != '=')) {
            s = s.substring(eqIdx + 1).trim();
        }
        int nullCoalesce = s.indexOf("??");
        if (nullCoalesce >= 0) {
            s = s.substring(nullCoalesce + 2).trim();
        }
        s = Q_PREFIX.matcher(s).replaceAll("query.$1");
        s = V_PREFIX.matcher(s).replaceAll("variable.$1");
        s = VAR_DOT.matcher(s).replaceAll("variable.$1_$2");
        s = T_PREFIX.matcher(s).replaceAll("temp.$1");
        s = C_PREFIX.matcher(s).replaceAll("context.$1");
        s = MATH_PREFIX.matcher(s).replaceAll(m -> "math." + m.group(1).toLowerCase(Locale.ROOT));
        return rewriteComparisonOperators(fixTwoBranchTernary(s));
    }

    private static String rewriteComparisonOperators(String expr) {
        StringBuilder buf = new StringBuilder();
        int n = expr.length();
        int i = 0;
        while (i < n) {
            if (expr.charAt(i) == '(') {
                int depth = 1;
                int j = i + 1;
                while (j < n && depth > 0) {
                    if (expr.charAt(j) == '(') depth++;
                    else if (expr.charAt(j) == ')') depth--;
                    j++;
                }
                buf.append('(').append(rewriteComparisonOperators(expr.substring(i + 1, j - 1))).append(')');
                i = j;
            } else {
                buf.append(expr.charAt(i));
                i++;
            }
        }
        String flat = buf.toString();
        StringBuilder out = new StringBuilder();
        int depth = 0;
        int last = 0;
        for (int idx = 0; idx < flat.length(); ) {
            char ch = flat.charAt(idx);
            if (ch == '(') {
                depth++;
                idx++;
            } else if (ch == ')') {
                depth--;
                idx++;
            } else if (depth == 0 && idx + 1 < flat.length()
                    && ((ch == '&' && flat.charAt(idx + 1) == '&') || (ch == '|' && flat.charAt(idx + 1) == '|'))) {
                out.append(rewriteCmpSegment(flat.substring(last, idx))).append(flat, idx, idx + 2);
                idx += 2;
                last = idx;
            } else if (depth == 0 && (ch == '?' || ch == ':' || ch == ',')) {
                out.append(rewriteCmpSegment(flat.substring(last, idx))).append(ch);
                idx++;
                last = idx;
            } else {
                idx++;
            }
        }
        out.append(rewriteCmpSegment(flat.substring(last)));
        return out.toString();
    }

    private static String rewriteCmpSegment(String seg) {
        int depth = 0;
        for (int i = 0; i + 1 < seg.length(); i++) {
            char ch = seg.charAt(i);
            if (ch == '(') depth++;
            else if (ch == ')') depth--;
            else if (depth == 0) {
                String two = seg.substring(i, i + 2);
                if ("<=".equals(two)) {
                    return "(!(" + seg.substring(0, i).trim() + ">" + rewriteCmpSegment(seg.substring(i + 2).trim()) + "))";
                }
                if (">=".equals(two)) {
                    return "(!(" + seg.substring(0, i).trim() + "<" + rewriteCmpSegment(seg.substring(i + 2).trim()) + "))";
                }
                if ("==".equals(two)) {
                    return "(!(" + seg.substring(0, i).trim() + "!=" + rewriteCmpSegment(seg.substring(i + 2).trim()) + "))";
                }
            }
        }
        return seg;
    }

    private static String fixTwoBranchTernary(String expr) {
        StringBuilder out = new StringBuilder();
        int n = expr.length();
        int i = 0;
        while (i < n) {
            if (expr.charAt(i) == '(') {
                int depth = 1;
                int j = i + 1;
                while (j < n && depth > 0) {
                    if (expr.charAt(j) == '(') depth++;
                    else if (expr.charAt(j) == ')') depth--;
                    j++;
                }
                out.append('(').append(fixTwoBranchTernary(expr.substring(i + 1, j - 1))).append(')');
                i = j;
            } else {
                out.append(expr.charAt(i));
                i++;
            }
        }
        String flat = out.toString();
        int depth = 0;
        int qPos = -1;
        boolean hasColon = false;
        for (int idx = 0; idx < flat.length(); idx++) {
            char ch = flat.charAt(idx);
            if (ch == '(') depth++;
            else if (ch == ')') depth--;
            else if (depth == 0) {
                if (ch == '?' && qPos == -1) qPos = idx;
                else if (ch == ':' && qPos != -1) {
                    hasColon = true;
                    break;
                }
            }
        }
        if (qPos != -1 && !hasColon) {
            return flat + ":0";
        }
        return flat;
    }

    /** Merges YSM animation files into a GeckoLib 4 animation JSON and populates {@code outSlotMap}. */
    public static JsonObject convertAnimations(List<JsonObject> sources, Set<String> validBones, Map<String, String> outSlotMap) {
        JsonObject merged = new JsonObject();
        for (JsonObject doc : sources) {
            JsonObject anims = GsonHelper.getAsJsonObject(doc, "animations", new JsonObject());
            for (Map.Entry<String, JsonElement> entry : anims.entrySet()) {
                String animName = entry.getKey();
                if (!entry.getValue().isJsonObject() || "gui".equals(animName) || animName.startsWith("——")) {
                    continue;
                }
                JsonObject srcAnim = entry.getValue().getAsJsonObject();
                if (srcAnim.has("timeline") && !srcAnim.has("bones")) {
                    continue;
                }
                JsonObject normBones = new JsonObject();
                if (srcAnim.has("bones") && srcAnim.get("bones").isJsonObject()) {
                    JsonObject bones = srcAnim.getAsJsonObject("bones");
                    for (String boneName : bones.keySet()) {
                        if (!validBones.isEmpty() && !validBones.contains(boneName)) {
                            continue;
                        }
                        JsonObject channels = bones.getAsJsonObject(boneName);
                        JsonObject normCh = new JsonObject();
                        for (String ch : List.of("rotation", "position", "scale")) {
                            if (channels.has(ch)) {
                                normCh.add(ch, normalizeChannel(channels.get(ch), "scale".equals(ch)));
                            }
                        }
                        if (normCh.size() > 0) {
                            normBones.add(boneName, normCh);
                        }
                    }
                }
                if (normBones.size() == 0 && !"idle".equals(animName)) {
                    continue;
                }
                JsonObject cleaned = new JsonObject();
                if (srcAnim.has("loop")) {
                    cleaned.add("loop", srcAnim.get("loop").deepCopy());
                }
                if (srcAnim.has("animation_length")) {
                    cleaned.add("animation_length", srcAnim.get("animation_length").deepCopy());
                }
                cleaned.add("bones", normBones);
                if (!merged.has(animName)) {
                    merged.add(animName, cleaned);
                }
            }
        }
        if (merged.size() == 0) {
            JsonObject fallback = new JsonObject();
            fallback.addProperty("loop", true);
            fallback.addProperty("animation_length", 2.0);
            fallback.add("bones", new JsonObject());
            merged.add("idle", fallback);
        }

        String defaultClip = merged.keySet().iterator().next();
        for (String key : ShukoAnimations.ALL) {
            List<String> candidates = YSM_ANIM_CANDIDATES.getOrDefault(key, List.of());
            String selected = candidates.stream().filter(merged::has).findFirst().orElse(defaultClip);
            outSlotMap.put(key, selected);
        }

        JsonObject out = new JsonObject();
        out.addProperty("format_version", "1.8.0");
        out.add("animations", merged);
        out.addProperty("geckolib_format_version", 2);
        return out;
    }

    private static JsonArray normalizeVec3(JsonElement raw, float defaultScalar) {
        JsonArray arr = new JsonArray();
        if (raw.isJsonArray()) {
            JsonArray src = raw.getAsJsonArray();
            for (int i = 0; i < 3; i++) {
                if (i < src.size()) {
                    JsonElement el = src.get(i);
                    if (el.isJsonPrimitive() && el.getAsJsonPrimitive().isString()) {
                        arr.add(rewriteMolang(el.getAsString()));
                    } else {
                        arr.add(el.deepCopy());
                    }
                } else {
                    arr.add(defaultScalar);
                }
            }
            return arr;
        }
        JsonElement scalar = (raw.isJsonPrimitive() && raw.getAsJsonPrimitive().isString())
                ? new JsonPrimitive(rewriteMolang(raw.getAsString()))
                : raw.deepCopy();
        arr.add(scalar);
        arr.add(scalar.deepCopy());
        arr.add(scalar.deepCopy());
        return arr;
    }

    private static JsonObject normalizeChannel(JsonElement raw, boolean isScale) {
        float def = isScale ? 1.0F : 0.0F;
        if (!raw.isJsonObject()) {
            JsonObject vec = new JsonObject();
            vec.add("vector", normalizeVec3(raw, def));
            return vec;
        }
        JsonObject obj = raw.getAsJsonObject();
        if (obj.has("vector")) {
            JsonObject res = new JsonObject();
            res.add("vector", normalizeVec3(obj.get("vector"), def));
            if (obj.has("easing")) {
                res.add("easing", obj.get("easing").deepCopy());
            }
            return res;
        }
        JsonObject keyframes = new JsonObject();
        for (Map.Entry<String, JsonElement> kf : obj.entrySet()) {
            JsonElement val = kf.getValue();
            if (val.isJsonObject()) {
                JsonObject frame = val.getAsJsonObject();
                JsonElement vecSrc = frame.has("post") ? frame.get("post")
                        : frame.has("vector") ? frame.get("vector")
                        : frame.get("pre");
                if (vecSrc != null && vecSrc.isJsonObject() && vecSrc.getAsJsonObject().has("vector")) {
                    vecSrc = vecSrc.getAsJsonObject().get("vector");
                }
                JsonObject entry = new JsonObject();
                entry.add("vector", vecSrc != null ? normalizeVec3(vecSrc, def) : normalizeVec3(new JsonPrimitive(def), def));
                if (frame.has("easing")) {
                    entry.add("easing", frame.get("easing").deepCopy());
                } else if (frame.has("lerp_mode") && "catmullrom".equals(frame.get("lerp_mode").getAsString())) {
                    entry.addProperty("easing", "catmullrom");
                }
                keyframes.add(kf.getKey(), entry);
            } else {
                JsonObject entry = new JsonObject();
                entry.add("vector", normalizeVec3(val, def));
                keyframes.add(kf.getKey(), entry);
            }
        }
        return keyframes;
    }

    private static BoneBindings ensureHandAndHeadBones(JsonArray bones, Set<String> validBones) {
        List<JsonObject> locatorBones = new ArrayList<>();
        for (JsonElement el : bones) {
            JsonObject b = el.getAsJsonObject();
            if (b.has("locators") && b.get("locators").isJsonObject()) {
                String parent = b.get("name").getAsString();
                for (Map.Entry<String, JsonElement> loc : b.getAsJsonObject("locators").entrySet()) {
                    if (!validBones.contains(loc.getKey()) && loc.getValue().isJsonArray()) {
                        JsonObject child = new JsonObject();
                        child.addProperty("name", loc.getKey());
                        child.addProperty("parent", parent);
                        child.add("pivot", loc.getValue().deepCopy());
                        locatorBones.add(child);
                        validBones.add(loc.getKey());
                    }
                }
            }
        }
        locatorBones.forEach(bones::add);

        String head = findBone(bones, HEAD_CANDIDATES, "MHead");
        String rightHand = findBone(bones, RIGHT_HAND_CANDIDATES, null);
        if (rightHand == null) {
            String rightArm = findBone(bones, RIGHT_ARM_CANDIDATES, null);
            rightHand = "right_item";
            if (rightArm != null) {
                bones.add(makeAttachmentBone(rightHand, rightArm, findBoneObject(bones, rightArm), -1.0F));
                validBones.add(rightHand);
            }
        }
        String leftHand = findBone(bones, LEFT_HAND_CANDIDATES, null);
        if (leftHand == null) {
            String leftArm = findBone(bones, LEFT_ARM_CANDIDATES, null);
            leftHand = "left_item";
            if (leftArm != null) {
                bones.add(makeAttachmentBone(leftHand, leftArm, findBoneObject(bones, leftArm), 1.0F));
                validBones.add(leftHand);
            }
        }
        return new BoneBindings(head, rightHand, leftHand);
    }

    private static JsonObject makeAttachmentBone(String name, String parent, JsonObject armBone, float xOffset) {
        JsonArray p = armBone != null && armBone.has("pivot") ? armBone.getAsJsonArray("pivot") : null;
        float px = p != null ? p.get(0).getAsFloat() : 0.0F;
        float py = p != null ? p.get(1).getAsFloat() : 22.0F;
        float pz = p != null ? p.get(2).getAsFloat() : 0.0F;
        JsonArray pivot = new JsonArray();
        pivot.add(px + xOffset);
        pivot.add(py - 10.0F);
        pivot.add(pz);

        JsonObject child = new JsonObject();
        child.addProperty("name", name);
        child.addProperty("parent", parent);
        child.add("pivot", pivot);
        return child;
    }

    private static String findBone(JsonArray bones, List<String> candidates, String fallback) {
        for (String c : candidates) {
            for (JsonElement el : bones) {
                String n = el.getAsJsonObject().get("name").getAsString();
                if (n.equals(c)) {
                    return n;
                }
            }
        }
        for (String c : candidates) {
            for (JsonElement el : bones) {
                String n = el.getAsJsonObject().get("name").getAsString();
                if (n.equalsIgnoreCase(c)) {
                    return n;
                }
            }
        }
        return fallback;
    }

    private static JsonObject findBoneObject(JsonArray bones, String name) {
        for (JsonElement el : bones) {
            JsonObject obj = el.getAsJsonObject();
            if (name.equals(obj.get("name").getAsString())) {
                return obj;
            }
        }
        return null;
    }

    private static JsonObject buildConfigJson(String name, float scale, BoneBindings bindings, Map<String, String> anims) {
        JsonObject cfg = new JsonObject();
        cfg.addProperty("model", ShukoBoss.MOD_ID + ":geo/entity/" + name + ".geo.json");
        cfg.addProperty("texture", ShukoBoss.MOD_ID + ":textures/entity/" + name + ".png");
        cfg.addProperty("animation", ShukoBoss.MOD_ID + ":animations/entity/" + name + ".animation.json");
        cfg.addProperty("scale", scale);

        JsonObject bones = new JsonObject();
        bones.addProperty("head", bindings.headBone());
        bones.addProperty("right_hand", bindings.rightHandBone());
        bones.addProperty("left_hand", bindings.leftHandBone());
        cfg.add("bones", bones);

        JsonObject animObj = new JsonObject();
        anims.forEach(animObj::addProperty);
        cfg.add("animations", animObj);
        return cfg;
    }

    private static JsonObject readJson(Path path) throws IOException {
        try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    public record BoneBindings(String headBone, String rightHandBone, String leftHandBone) {
    }

    public record ConversionResult(Path geoPath, Path animationPath, Path texturePath, Path configPath,
                                   BoneBindings bones, Map<String, String> animations) {
    }
}
