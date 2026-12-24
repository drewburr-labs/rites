package com.drewburr.rites;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.configuration.Configuration;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

/** Brings rites from newer versions of the plugin into a config.yml written by an older one. */
final class ConfigUpdater {
    private static final String VERSION = "config-version";
    private static final int LATEST = 13;

    private ConfigUpdater() {}

    /** Returns whether anything changed. A rite is only ever added once, so deleting it afterwards sticks. */
    static boolean update(FileConfiguration config) {
        // Without the second argument this would find the version in the plugin's own defaults.
        int version = config.contains(VERSION, true) ? config.getInt(VERSION) : 1;
        Configuration defaults = config.getDefaults();
        if (version >= LATEST || defaults == null) {
            return false;
        }
        if (version < 6) {
            updateRites(config, defaults, version);
        }
        if (version < 8) {
            dropBell(config, defaults);
        }
        if (version < 7 && !config.contains("pages", true)) {
            copy(defaults, config, "pages");
        }
        if (version < 10) {
            moveTotem(config, defaults);
        }
        if (version < 11) {
            if (!config.contains("return", true)) {
                copy(defaults, config, "return");
            }
            // Without the section the owner wants no pages at all.
            if (config.contains("pages", true) && !config.contains("pages.return", true)) {
                copy(defaults, config, "pages.return");
            }
        }
        if (version == 11) {
            breakSoul(config, defaults);
        }
        if (version < 13) {
            dismissHelpers(config, defaults);
        }
        if (!config.contains("effects", true)) {
            config.set("effects", defaults.getString("effects"));
            config.setComments("effects", defaults.getComments("effects"));
        }
        config.set(VERSION, LATEST);
        config.setComments(VERSION, defaults.getComments(VERSION));
        return true;
    }

    /** Others used to stand in at the pedestals. Now a rite is performed by one person. */
    private static void dismissHelpers(FileConfiguration config, Configuration defaults) {
        ConfigurationSection rites = config.getConfigurationSection("rites");
        if (rites == null) {
            return;
        }
        for (String id : rites.getKeys(false)) {
            String path = "rites." + id;
            for (String point : List.of("north", "east", "south", "west")) {
                config.set(path + ".offerings." + point + ".villagers", null);
            }
            config.set(path + ".failure.nitwit-wander-chance", null);
            for (String described : List.of(path + ".offerings", path + ".steps", path + ".failure")) {
                if (config.contains(described, true) && defaults.contains(described)) {
                    config.setComments(described, defaults.getComments(described));
                }
            }
        }
    }

    /** The way back used to be one short dash. How far and how long are only changed if the owner hasn't. */
    private static void breakSoul(FileConfiguration config, Configuration defaults) {
        if (!config.contains("return", true)) {
            return;
        }
        if (config.getInt("return.distance") == 50) {
            config.set("return.distance", 45);
        }
        if (config.getInt("return.seconds") == 60) {
            config.set("return.seconds", 90);
        }
        config.set("return.spirits.count", null);
        config.set("return.spirits.speed", null);
        for (String key : List.of("first", "slowest", "fastest")) {
            config.set("return.spirits." + key, defaults.get("return.spirits." + key));
        }
        for (String path : List.of("return.distance", "return.spirits")) {
            config.setComments(path, defaults.getComments(path));
        }
    }

    /** The totem used to lie on the north cauldron. Whatever the owner chose instead is left alone. */
    private static void moveTotem(FileConfiguration config, Configuration defaults) {
        String north = "tithe.offerings.north";
        if (!"totem_of_undying".equals(config.getString(north + ".item")) || config.contains("tithe.offerings.centre", true)) {
            return;
        }
        List<Integer> amounts = config.getIntegerList(north + ".amounts");
        config.set("tithe.offerings.centre.item", "totem_of_undying");
        config.set("tithe.offerings.centre.amounts", amounts);
        config.set(north + ".item", "heart_of_the_sea");
        config.set(north + ".amounts", amounts.stream().map(amount -> 1).toList());
        config.setComments("tithe.offerings.centre", defaults.getComments("tithe.offerings.centre"));
    }

    /** Rites used to end with a bell. Now they end with a bow, or with the last of the monsters. */
    private static void dropBell(FileConfiguration config, Configuration defaults) {
        for (String rite : List.of("calling", "vigil")) {
            String path = "rites." + rite + ".steps";
            if (!config.contains(path, true)) {
                continue;
            }
            List<Map<?, ?>> steps = new ArrayList<>(config.getMapList(path));
            boolean hasBow = steps.stream().anyMatch(step -> "bow".equals(step.get("act")));
            if (!steps.isEmpty() && "gather".equals(steps.getLast().get("act"))) {
                Map<?, ?> gather = steps.removeLast();
                if (!hasBow) {
                    Map<Object, Object> bow = new LinkedHashMap<>(gather);
                    bow.put("act", "bow");
                    bow.put("hold", 5);
                    bow.put("darkness", 0);
                    // Holding a bow takes longer than ringing a bell did.
                    bow.put("seconds", gather.get("seconds") instanceof Number seconds ? Math.max(15, seconds.intValue()) : 30);
                    steps.add(bow);
                }
                config.set(path, steps);
            }
        }
        config.set("tithe.seconds.close", null);
        for (String path : List.of("rites.calling.conditions", "rites.calling.steps", "rites.vigil.steps", "tithe.conditions", "tithe.offerings", "tithe.seconds")) {
            if (config.contains(path, true)) {
                config.setComments(path, defaults.getComments(path));
            }
        }
    }

    private static void updateRites(FileConfiguration config, Configuration defaults, int version) {
        if (version < 2) {
            addVigil(config, defaults);
        }
        // Carrots turned out to be too easy to come by. Anything the owner chose instead is left alone.
        String north = "rites.vigil.offerings.north.item";
        if (config.contains(north, true) && "golden_carrot".equals(config.getString(north))) {
            config.set(north, "golden_apple");
        }
        if (version < 4 && !config.contains("tithe", true)) {
            copy(defaults, config, "tithe");
        }
        // Gifts are laid before the bell now, with all the time in the world.
        if (config.contains("tithe.seconds.offer", true)) {
            config.set("tithe.seconds.offer", null);
            config.setComments("tithe.seconds", defaults.getComments("tithe.seconds"));
            config.setComments("tithe.offerings", defaults.getComments("tithe.offerings"));
        }
        if (config.contains("tithe", true) && !config.contains("tithe.monster-damage", true)) {
            config.set("tithe.monster-damage", defaults.getDouble("tithe.monster-damage"));
            config.setComments("tithe.monster-damage", defaults.getComments("tithe.monster-damage"));
        }
        updateSizes(config);
        // There are only so many ancient cities.
        String west = "tithe.offerings.west";
        if ("echo_shard".equals(config.getString(west + ".item")) && config.getIntegerList(west + ".amounts").equals(List.of(2, 3, 4, 5))) {
            config.set(west + ".amounts", List.of(1, 2, 3, 4));
        }
        // Life steal for a while became hearts for good.
        config.set("tithe.life-steal", null);
        config.set("tithe.full-moon", null);
        if (config.contains("tithe", true)) {
            for (String path : List.of("tithe", "tithe.sizes", "tithe.heart-loss")) {
                config.setComments(path, defaults.getComments(path));
            }
        }
    }

    private static void addVigil(FileConfiguration config, Configuration defaults) {
        if (!config.contains("rites.vigil", true)) {
            copy(defaults, config, "rites.vigil");
        }
        // Rites used to take several pieces at once.
        ConfigurationSection rites = config.getConfigurationSection("rites");
        if (rites != null) {
            rites.getKeys(false).forEach(id -> config.set("rites." + id + ".capacity", null));
        }
    }

    /** The first arenas were cramped, and gave no hearts. Distances the owner chose are left alone. */
    private static void updateSizes(FileConfiguration config) {
        if (!config.contains("tithe.sizes", true)) {
            return;
        }
        List<Integer> wider = List.of(7, 10, 13, 16);
        List<Integer> hearts = List.of(1, 3, 6, 10);
        List<Map<?, ?>> sizes = config.getMapList("tithe.sizes");
        boolean cramped = sizes.stream().<Object>map(size -> size.get("radius")).toList().equals(List.of(4, 6, 8, 10));
        List<Map<Object, Object>> updated = new ArrayList<>();
        for (Map<?, ?> size : sizes) {
            Map<Object, Object> copy = new LinkedHashMap<>(size);
            if (cramped) {
                copy.put("radius", wider.get(updated.size()));
            }
            copy.putIfAbsent("hearts", hearts.get(Math.min(updated.size(), hearts.size() - 1)));
            updated.add(copy);
        }
        config.set("tithe.sizes", updated);
    }

    private static void copy(Configuration from, FileConfiguration to, String path) {
        ConfigurationSection section = from.getConfigurationSection(path);
        for (String key : section.getKeys(true)) {
            if (!section.isConfigurationSection(key)) {
                to.set(path + "." + key, section.get(key));
            }
        }
        to.setComments(path, from.getComments(path));
        for (String key : section.getKeys(true)) {
            to.setComments(path + "." + key, section.getComments(key));
        }
    }
}
