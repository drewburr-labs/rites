package com.drewburr.rites.rite;

import com.drewburr.rites.rite.step.GatherStep;
import com.drewburr.rites.rite.step.OfferStep;
import com.drewburr.rites.rite.step.Step;
import com.drewburr.rites.rite.step.WalkStep;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import net.kyori.adventure.key.Key;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Villager;
import org.slf4j.Logger;

/** Reads rites from config.yml. A broken rite is reported and skipped, so it can't take the others down. */
public final class RiteLoader {
    private RiteLoader() {}

    public static Map<String, Rite> load(ConfigurationSection section, Logger logger) {
        Map<String, Rite> rites = new LinkedHashMap<>();
        if (section == null) {
            logger.warn("No rites are configured");
            return rites;
        }
        for (String id : section.getKeys(false)) {
            try {
                rites.put(id, read(id, require(section, id)));
            } catch (IllegalArgumentException e) {
                logger.error("Skipping rite '{}': {}", id, e.getMessage());
            }
        }
        return rites;
    }

    private static Rite read(String id, ConfigurationSection config) {
        ConfigurationSection altar = require(config, "altar");
        // In the configured order, because the book names the first.
        Set<Material> pedestals = new LinkedHashSet<>();
        altar.getStringList("pedestals").forEach(name -> pedestals.add(block(name)));
        int radius = altar.getInt("radius", 4);
        if (pedestals.isEmpty() || radius < 3 || radius > 12) {
            throw new IllegalArgumentException("the altar needs pedestals and a radius from 3 to 12");
        }

        Map<Point, Offering> offerings = new EnumMap<>(Point.class);
        Set<Material> seen = new HashSet<>();
        for (Point point : Point.values()) {
            Offering offering = offering(require(config, "offerings." + point.label()));
            if (!seen.add(offering.item())) {
                throw new IllegalArgumentException("each offering must be a different item");
            }
            offerings.put(point, offering);
        }

        Capacity capacity = new Capacity(
                config.getInt("capacity.helpers-per-extra-item", 2),
                config.getInt("capacity.max-items", 3),
                config.getDouble("capacity.extra-item-cost", 0.5));
        offerings.forEach((point, offering) -> {
            if (capacity.cost(offering.amount(), capacity.maxItems()) > offering.item().getMaxStackSize()) {
                throw new IllegalArgumentException("the " + point.label() + " offering won't fit in one stack at full capacity");
            }
        });

        List<Supplier<Step>> steps = new ArrayList<>();
        config.getMapList("steps").forEach(step -> steps.add(step(step)));
        if (steps.isEmpty()) {
            throw new IllegalArgumentException("a rite needs at least one step");
        }

        return new Rite(id, config.getString("name", id), enchantment(config.getString("enchantment", "")),
                new AltarShape(block(altar.getString("centre", "")), pedestals, block(altar.getString("base", "")), radius),
                config.getStringList("conditions.begin").stream().map(Condition::parse).toList(),
                config.getStringList("conditions.throughout").stream().map(Condition::parse).toList(),
                offerings, capacity, List.copyOf(steps),
                new Rite.Failure(config.getBoolean("failure.destroys-pedestal", true),
                        config.getDouble("failure.nitwit-wander-chance", 0.2)));
    }

    private static Supplier<Step> step(Map<?, ?> config) {
        int seconds = number(config, "seconds", 30);
        String act = String.valueOf(config.get("act"));
        return switch (act) {
            case "offer" -> () -> new OfferStep(seconds);
            case "walk" -> {
                int laps = number(config, "laps", 3);
                yield () -> new WalkStep(seconds, laps);
            }
            case "gather" -> () -> new GatherStep(seconds);
            default -> throw new IllegalArgumentException("unknown act: " + act);
        };
    }

    private static int number(Map<?, ?> config, String key, int fallback) {
        Object value = config.get(key);
        if (value == null) {
            return fallback;
        }
        if (value instanceof Number number && number.intValue() > 0) {
            return number.intValue();
        }
        throw new IllegalArgumentException(key + " must be a positive number");
    }

    private static Offering offering(ConfigurationSection config) {
        Material item = Material.matchMaterial(config.getString("item", ""));
        int amount = config.getInt("amount", 1);
        if (item == null || !item.isItem() || item.isAir() || amount < 1) {
            throw new IllegalArgumentException("bad offering at " + config.getCurrentPath());
        }
        Set<Villager.Profession> professions = new HashSet<>();
        for (String name : config.getStringList("villagers")) {
            Villager.Profession profession = Registry.VILLAGER_PROFESSION.get(NamespacedKey.minecraft(name));
            if (profession == null) {
                throw new IllegalArgumentException("unknown villager profession: " + name);
            }
            professions.add(profession);
        }
        return new Offering(item, amount, professions);
    }

    private static Enchantment enchantment(String name) {
        Enchantment enchantment = name.isEmpty() ? null
                : RegistryAccess.registryAccess().getRegistry(RegistryKey.ENCHANTMENT).get(Key.key(name));
        if (enchantment == null) {
            throw new IllegalArgumentException("unknown enchantment: " + name);
        }
        return enchantment;
    }

    private static Material block(String name) {
        Material material = Material.matchMaterial(name);
        if (material == null || !material.isBlock()) {
            throw new IllegalArgumentException("unknown block: " + name);
        }
        return material;
    }

    private static ConfigurationSection require(ConfigurationSection parent, String path) {
        ConfigurationSection section = parent.getConfigurationSection(path);
        if (section == null) {
            throw new IllegalArgumentException("missing section: " + path);
        }
        return section;
    }
}
