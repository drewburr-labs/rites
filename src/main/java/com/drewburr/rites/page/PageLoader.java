package com.drewburr.rites.page;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.slf4j.Logger;

/** Reads the torn pages from config.yml. */
public final class PageLoader {
    private PageLoader() {}

    /** Without the section there are no pages. */
    public static Map<String, TornPage> load(ConfigurationSection config, Logger logger) {
        Map<String, TornPage> pages = new LinkedHashMap<>();
        if (config == null) {
            return pages;
        }
        for (String rite : config.getKeys(false)) {
            ConfigurationSection section = config.getConfigurationSection(rite);
            if (section == null) {
                logger.error("Skipping the page about '{}': it needs words, a chance and found-in", rite);
                continue;
            }
            Set<NamespacedKey> places = new HashSet<>();
            for (String name : section.getStringList("found-in")) {
                NamespacedKey place = NamespacedKey.fromString(name);
                if (place == null || Bukkit.getLootTable(place) == null) {
                    logger.warn("The page about '{}' can't be found in '{}', because there is no such loot table", rite, name);
                } else {
                    places.add(place);
                }
            }
            pages.put(rite, new TornPage(rite, section.getString("words", ""), Math.clamp(section.getDouble("chance", 0.1), 0, 1), Set.copyOf(places)));
        }
        return pages;
    }
}
