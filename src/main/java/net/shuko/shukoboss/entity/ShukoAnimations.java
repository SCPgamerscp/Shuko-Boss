package net.shuko.shukoboss.entity;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Logical animation keys used by {@link ShukoEntity} and the animation names they resolve to inside
 * the converted YSM -> GeckoLib 4 {@code shuko.animation.json}.
 * <p>
 * Defaults match the converted Yes Steve Model {@code wine_fox} ("Wine Fox / 酒狐") animations.
 * When another YSM pack is converted via {@code tools/ysm2geckolib/convert.py} or {@code YsmModelConverter},
 * {@code assets/shuko_boss/geckolib_config/shuko.json} updates these mappings via {@link #applyOverrides(Map)}.
 */
public final class ShukoAnimations {
    public static final String IDLE = "idle";
    public static final String WALK = "walk";
    public static final String RUN = "run";
    public static final String DEATH = "death";
    public static final String PARALLEL = "parallel";
    public static final String MELEE = "melee";
    public static final String BOW = "bow";
    public static final String CAST = "cast";
    public static final String CHARGE = "charge";
    public static final String RELEASE = "release";
    public static final String BACKSTEP = "backstep";
    public static final String TELEPORT = "teleport";
    public static final String PHASE = "phase";

    public static final String[] ALL = {
            IDLE, WALK, RUN, DEATH, PARALLEL, MELEE, BOW, CAST, CHARGE, RELEASE, BACKSTEP, TELEPORT, PHASE
    };
    /** One-shot combat animations triggered by the server on the "action" controller. */
    public static final String[] ACTIONS = {MELEE, BOW, CAST, CHARGE, RELEASE, BACKSTEP, TELEPORT, PHASE};

    private static final Map<String, String> DEFAULTS = Map.ofEntries(
            Map.entry(IDLE, "idle"),
            Map.entry(WALK, "walk"),
            Map.entry(RUN, "run"),
            Map.entry(DEATH, "death"),
            Map.entry(PARALLEL, "shuko.parallel"),
            Map.entry(MELEE, "shuko.melee"),
            Map.entry(BOW, "shuko.bow"),
            Map.entry(CAST, "shuko.cast"),
            Map.entry(CHARGE, "shuko.charge"),
            Map.entry(RELEASE, "shuko.release"),
            Map.entry(BACKSTEP, "shuko.backstep"),
            Map.entry(TELEPORT, "shuko.teleport"),
            Map.entry(PHASE, "shuko.phase")
    );

    private static final Map<String, String> NAMES = new ConcurrentHashMap<>();

    static {
        resetDefaults();
    }

    private ShukoAnimations() {
    }

    public static String defaultName(String key) {
        return DEFAULTS.getOrDefault(key, key);
    }

    public static String name(String key) {
        return NAMES.getOrDefault(key, defaultName(key));
    }

    public static void resetDefaults() {
        NAMES.clear();
        NAMES.putAll(DEFAULTS);
    }

    public static void applyOverrides(Map<String, String> overrides) {
        resetDefaults();
        overrides.forEach((key, value) -> {
            if (value != null && !value.isBlank()) {
                NAMES.put(key, value);
            }
        });
    }
}
