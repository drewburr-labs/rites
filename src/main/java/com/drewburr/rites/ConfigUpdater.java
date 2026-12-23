package com.drewburr.rites;

import org.bukkit.configuration.Configuration;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

/** Brings rites from newer versions of the plugin into a config.yml written by an older one. */
final class ConfigUpdater {
    private static final String VERSION = "config-version";
    private static final int LATEST = 5;

    private ConfigUpdater() {}

    /** Returns whether anything changed. A rite is only ever added once, so deleting it afterwards sticks. */
    static boolean update(FileConfiguration config) {
        // Without the second argument this would find the version in the plugin's own defaults.
        int version = config.contains(VERSION, true) ? config.getInt(VERSION) : 1;
        Configuration defaults = config.getDefaults();
        if (version >= LATEST || defaults == null) {
            return false;
        }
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
        config.set(VERSION, LATEST);
        config.setComments(VERSION, defaults.getComments(VERSION));
        return true;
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
