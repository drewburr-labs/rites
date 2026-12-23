package com.drewburr.rites.tithe;

import com.drewburr.rites.rite.Condition;
import com.drewburr.rites.rite.Point;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Mob;
import org.slf4j.Logger;

/** Reads the tithe from config.yml. */
public final class TitheLoader {
    private TitheLoader() {}

    /** Returns null if it is not configured, or not correctly. */
    public static Tithe load(ConfigurationSection config, Logger logger) {
        if (config == null) {
            return null;
        }
        try {
            return read(config);
        } catch (IllegalArgumentException e) {
            logger.error("Skipping the tithe: {}", e.getMessage());
            return null;
        }
    }

    private static Tithe read(ConfigurationSection config) {
        List<Tithe.Size> sizes = new ArrayList<>();
        for (Map<?, ?> size : config.getMapList("sizes")) {
            sizes.add(size(sizes.size(), size));
        }
        if (sizes.isEmpty()) {
            throw new IllegalArgumentException("it needs at least one size");
        }
        Map<Point, Tithe.Offering> offerings = new EnumMap<>(Point.class);
        Set<Material> seen = new HashSet<>();
        for (Point point : Point.values()) {
            String path = "offerings." + point.label();
            Material item = Material.matchMaterial(config.getString(path + ".item", ""));
            List<Integer> amounts = config.getIntegerList(path + ".amounts");
            if (item == null || !item.isItem() || item.isAir() || !seen.add(item)) {
                throw new IllegalArgumentException("each offering must be a different item, look at " + path);
            }
            if (amounts.size() != sizes.size() || amounts.stream().anyMatch(amount -> amount < 1 || amount > item.getMaxStackSize())) {
                throw new IllegalArgumentException(path + ".amounts needs one amount for each size, and each must fit in one stack");
            }
            offerings.put(point, new Tithe.Offering(item, amounts));
        }
        double cut = config.getDouble("cut.maximum", 1.5) * 2;
        double least = config.getDouble("cut.least", 0.5) * 2;
        double loss = config.getDouble("heart-loss", 0.5);
        if (cut <= 0 || cut > 4.5 || least <= 0 || loss < 0 || loss > 0.9) {
            throw new IllegalArgumentException("cut.maximum must be up to 2.25, cut.least above 0, and heart-loss from 0 to 0.9");
        }
        return new Tithe(config.getString("name", "The Tithe"),
                new DiamondAltar(block(config.getString("altar.centre", "")), block(config.getString("altar.base", ""))),
                config.getStringList("conditions").stream().map(Condition::parse).toList(),
                offerings, List.copyOf(sizes), cut, least,
                new Tithe.Seconds(seconds(config, "offer", 30), seconds(config, "cut", 60),
                        seconds(config, "wave", 180), seconds(config, "close", 60)),
                new Tithe.FullMoon(Math.max(0, config.getInt("full-moon.minutes", 5)),
                        Math.clamp(config.getDouble("full-moon.health", 1.5), 0.1, 10)),
                new Tithe.LifeSteal(Math.clamp(config.getDouble("life-steal.monsters", 0.2), 0, 1),
                        Math.clamp(config.getDouble("life-steal.players", 0.1), 0, 1)),
                loss);
    }

    private static Tithe.Size size(int index, Map<?, ?> config) {
        int radius = number(config, "radius");
        if (radius < 3 || radius > 16) {
            throw new IllegalArgumentException("a radius must be from 3 to 16");
        }
        List<Map<EntityType, Integer>> waves = new ArrayList<>();
        if (config.get("waves") instanceof List<?> list) {
            for (Object entry : list) {
                Map<EntityType, Integer> wave = new LinkedHashMap<>();
                if (entry instanceof Map<?, ?> monsters) {
                    monsters.keySet().forEach(name -> wave.put(monster(name), number(monsters, name)));
                }
                if (wave.isEmpty()) {
                    throw new IllegalArgumentException("a wave needs monsters");
                }
                waves.add(wave);
            }
        }
        if (waves.size() != Point.values().length) {
            throw new IllegalArgumentException("each size needs four waves");
        }
        return new Tithe.Size(index, radius, number(config, "people"), number(config, "minutes"), waves,
                config.get("leader") == null ? null : monster(config.get("leader")));
    }

    private static EntityType monster(Object name) {
        try {
            EntityType type = EntityType.valueOf(String.valueOf(name).toUpperCase(Locale.ROOT));
            if (type.getEntityClass() != null && Mob.class.isAssignableFrom(type.getEntityClass())) {
                return type;
            }
        } catch (IllegalArgumentException e) {
            // Reported below
        }
        throw new IllegalArgumentException("unknown monster: " + name);
    }

    private static int number(Map<?, ?> config, Object key) {
        if (config.get(key) instanceof Number number && number.intValue() > 0) {
            return number.intValue();
        }
        throw new IllegalArgumentException(key + " must be a positive number");
    }

    private static int seconds(ConfigurationSection config, String key, int fallback) {
        int seconds = config.getInt("seconds." + key, fallback);
        if (seconds < 1) {
            throw new IllegalArgumentException("seconds." + key + " must be a positive number");
        }
        return seconds;
    }

    private static Material block(String name) {
        Material material = Material.matchMaterial(name);
        if (material == null || !material.isBlock()) {
            throw new IllegalArgumentException("unknown block: " + name);
        }
        return material;
    }
}
