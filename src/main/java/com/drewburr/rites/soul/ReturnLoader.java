package com.drewburr.rites.soul;

import com.drewburr.rites.rite.AltarShape;
import com.drewburr.rites.rite.Condition;
import com.drewburr.rites.rite.Point;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.slf4j.Logger;

/** Reads the return from config.yml. */
public final class ReturnLoader {
    private ReturnLoader() {}

    /** Returns null if it is not configured, or not correctly. */
    public static Return load(ConfigurationSection config, Logger logger) {
        if (config == null) {
            return null;
        }
        try {
            return read(config);
        } catch (IllegalArgumentException e) {
            logger.error("Skipping the return: {}", e.getMessage());
            return null;
        }
    }

    private static Return read(ConfigurationSection config) {
        Set<Material> pedestals = new LinkedHashSet<>();
        List<String> names = config.getStringList("altar.pedestals");
        names.forEach(name -> pedestals.add(block(name)));
        if (pedestals.isEmpty()) {
            throw new IllegalArgumentException("the altar needs pedestals");
        }
        Map<Point, Return.Gift> offerings = new EnumMap<>(Point.class);
        Set<Material> seen = new HashSet<>();
        for (Point point : Point.values()) {
            String path = "offerings." + point.label();
            Material item = Material.matchMaterial(config.getString(path + ".item", ""));
            int amount = config.getInt(path + ".amount", 1);
            if (item == null || !item.isItem() || item.isAir() || !seen.add(item) || amount < 1 || amount > item.getMaxStackSize()) {
                throw new IllegalArgumentException("each offering must be a different item that fits in one stack, look at " + path);
            }
            offerings.put(point, new Return.Gift(item, amount));
        }
        int bow = number(config, "bow.hold", 5, 1, 120);
        double slowest = config.getDouble("spirits.slowest", 4);
        double fastest = config.getDouble("spirits.fastest", 6.2);
        if (slowest < 0 || fastest < slowest || fastest > 20) {
            throw new IllegalArgumentException("spirits.slowest and spirits.fastest must be from 0 to 20, in that order");
        }
        return new Return(config.getString("name", "The Return"),
                new AltarShape(block(config.getString("altar.centre", "")), pedestals, block(config.getString("altar.base", "")),
                        number(config, "altar.radius", 4, 3, 12)),
                config.getStringList("conditions").stream().map(Condition::parse).toList(), offerings,
                bow, number(config, "bow.seconds", 30, bow + 1, 600),
                number(config, "distance", 45, 20, 120), number(config, "seconds", 90, 5, 600),
                new Return.Spirits(number(config, "spirits.first", 2, 0, 30), slowest, fastest, number(config, "spirits.touches", 3, 1, 20)));
    }

    private static int number(ConfigurationSection config, String key, int fallback, int least, int most) {
        int number = config.getInt(key, fallback);
        if (number < least || number > most) {
            throw new IllegalArgumentException(key + " must be from " + least + " to " + most);
        }
        return number;
    }

    private static Material block(String name) {
        Material material = Material.matchMaterial(name);
        if (material == null || !material.isBlock()) {
            throw new IllegalArgumentException("unknown block: " + name);
        }
        return material;
    }
}
