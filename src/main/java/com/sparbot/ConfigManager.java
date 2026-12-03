package com.sparbot;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;

public final class ConfigManager {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static volatile Map<String, BotProfile> profiles = new LinkedHashMap<>();

    private ConfigManager() {}

    private static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve("sparbot.json");
    }

    public static void load() {
        Path p = path();
        if (Files.exists(p)) {
            try (Reader r = Files.newBufferedReader(p)) {
                Map<String, BotProfile> loaded = GSON.fromJson(
                        r, new TypeToken<LinkedHashMap<String, BotProfile>>() {}.getType());
                if (loaded != null && !loaded.isEmpty()) {
                    Map<String, BotProfile> normalized = new LinkedHashMap<>();
                    for (Map.Entry<String, BotProfile> e : loaded.entrySet()) {
                        normalized.put(e.getKey().toLowerCase(), e.getValue());
                    }
                    profiles = normalized;
                    return;
                }
            } catch (Exception e) {
                SparBotMod.LOGGER.error("Could not read sparbot.json, using defaults", e);
            }
        }
        profiles = defaults();
        save();
    }

    public static void save() {
        try (Writer w = Files.newBufferedWriter(path())) {
            GSON.toJson(profiles, w);
        } catch (IOException e) {
            SparBotMod.LOGGER.error("Could not write sparbot.json", e);
        }
    }

    public static boolean has(String level) {
        return profiles.containsKey(level.toLowerCase());
    }

    public static BotProfile get(String level) {
        BotProfile p = profiles.get(level.toLowerCase());
        if (p != null) return p;
        return profiles.values().iterator().next();
    }

    public static List<String> names() {
        return new ArrayList<>(profiles.keySet());
    }

    public static List<String> fieldNames() {
        List<String> out = new ArrayList<>();
        for (Field f : BotProfile.class.getFields()) {
            if (!Modifier.isStatic(f.getModifiers())) out.add(f.getName());
        }
        return out;
    }

    /** Returns null on success, otherwise an error message. */
    public static String setField(String level, String field, String value) {
        BotProfile p = profiles.get(level.toLowerCase());
        if (p == null) return "Unknown level: " + level;
        try {
            Field f = BotProfile.class.getField(field);
            Class<?> t = f.getType();
            if (t == int.class) f.setInt(p, (int) Math.round(Double.parseDouble(value)));
            else if (t == double.class) f.setDouble(p, Double.parseDouble(value));
            else if (t == boolean.class) f.setBoolean(p, Boolean.parseBoolean(value));
            else if (t == String.class) f.set(p, value);
            else return "Unsupported field type";
            save();
            return null;
        } catch (NoSuchFieldException e) {
            return "Unknown field: " + field;
        } catch (NumberFormatException e) {
            return "Bad value: " + value;
        } catch (Exception e) {
            return "Could not set field: " + e.getMessage();
        }
    }

    private static BotProfile make(String name, int weapon, int armor, int reactionMs, double cps,
                                   double discipline, double accuracy, double jitter, double turn,
                                   double reach, double hit, double speed, double strafe,
                                   int strafeMs, double crit, double wtap) {
        BotProfile p = new BotProfile();
        p.displayName = name;
        p.weaponTier = weapon;
        p.armorTier = armor;
        p.reactionMs = reactionMs;
        p.cps = cps;
        p.cooldownDiscipline = discipline;
        p.aimAccuracy = accuracy;
        p.aimJitterDeg = jitter;
        p.turnSpeedDeg = turn;
        p.reach = reach;
        p.hitChance = hit;
        p.speedMultiplier = speed;
        p.strafeChance = strafe;
        p.strafeSwitchMs = strafeMs;
        p.jumpCritChance = crit;
        p.wTapChance = wtap;
        return p;
    }

    private static Map<String, BotProfile> defaults() {
        Map<String, BotProfile> m = new LinkedHashMap<>();
        // Level 3 "dream"  = "precision" archetype: steady ~8 CPS, very few missed hits.
        // Level 4 "morolo" = "hybrid" archetype: fast hands + reads + adaptable movement.
        // Reach stays at vanilla 3.0. On 1.9+ combat, swings below full charge deal little damage, so
        // top levels use a high cooldownDiscipline instead of raw click spam.
        //                      name      wpn arm react  cps  disc  acc  jit  turn  reach hit   spd   strafe sMs  crit  wtap
        m.put("noob",   make("Noob",   1,  1,  600,  4.0, 0.00, 0.50, 10.0, 10.0, 2.6, 0.55, 0.85, 0.15, 900, 0.03, 0.00));
        m.put("pro",    make("Pro",    3,  3,  220,  6.0, 0.85, 0.90,  3.0, 35.0, 3.0, 0.88, 1.00, 0.60, 600, 0.50, 0.50));
        m.put("dream",  make("Dream",  4,  4,  110,  8.0, 0.95, 0.97,  1.2, 60.0, 3.0, 0.95, 1.00, 0.85, 450, 0.85, 0.85));
        m.put("morolo", make("Morolo", 4,  4,   60,  9.0, 1.00, 0.99,  0.6, 90.0, 3.0, 0.98, 1.00, 0.95, 350, 0.95, 0.95));
        return m;
    }
}
