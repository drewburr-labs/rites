package com.drewburr.rites.rite;

import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import io.papermc.paper.registry.TypedKey;
import io.papermc.paper.registry.tag.TagKey;
import io.papermc.paper.world.MoonPhase;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.stream.Collectors;
import net.kyori.adventure.key.Key;
import org.bukkit.HeightMap;
import org.bukkit.World;
import org.bukkit.block.Biome;
import org.bukkit.block.Block;

/**
 * Something about the world that must be true, and that players mostly cannot buy.
 *
 * @param words how the book puts it
 */
public record Condition(String spec, String words, String refusal, BiPredicate<Block, AltarShape> test) {
    public boolean isMet(Block centre, AltarShape shape) {
        return test.test(centre, shape);
    }

    /** Parses "name" or "name:argument", as written in config.yml. */
    public static Condition parse(String spec) {
        int colon = spec.indexOf(':');
        String name = colon < 0 ? spec : spec.substring(0, colon);
        String argument = colon < 0 ? "" : spec.substring(colon + 1);
        return switch (name) {
            case "thunderstorm" -> new Condition(spec, "a thunderstorm", "The sky is too quiet.",
                    (centre, shape) -> centre.getWorld().isThundering() && centre.getWorld().hasStorm());
            case "night" -> new Condition(spec, "night", "The sun is watching.", (centre, shape) -> isNight(centre.getWorld()));
            case "day" -> new Condition(spec, "day", "The sun is away.",
                    (centre, shape) -> !centre.getWorld().isFixedTime() && !isNight(centre.getWorld()));
            case "open-sky" -> new Condition(spec, "open sky above", "The circle cannot see the sky.", Condition::seesSky);
            case "moon" -> {
                Set<MoonPhase> phases = argument(spec, argument).stream()
                        .map(phase -> MoonPhase.valueOf(phase.toUpperCase(Locale.ROOT)))
                        .collect(Collectors.toCollection(() -> EnumSet.noneOf(MoonPhase.class)));
                yield new Condition(spec, words(argument, " or "), "The moon wears the wrong face.",
                        (centre, shape) -> phases.contains(centre.getWorld().getMoonPhase()));
            }
            case "biome" -> {
                List<BiPredicate<Block, AltarShape>> options = new ArrayList<>();
                for (String option : argument(spec, argument)) {
                    options.add(biome(option));
                }
                yield new Condition(spec, "in " + words(argument, " or "), "This land will not hear it.",
                        (centre, shape) -> options.stream().anyMatch(option -> option.test(centre, shape)));
            }
            case "darkness" -> {
                int radius = Integer.parseInt(argument);
                if (radius < 1 || radius > 24) {
                    throw new IllegalArgumentException("darkness must be between 1 and 24: " + spec);
                }
                yield new Condition(spec, "no light but the sky's within " + radius + " blocks", "Another light intrudes.", (centre, shape) -> isDark(centre, radius));
            }
            default -> throw new IllegalArgumentException("unknown condition: " + spec);
        };
    }

    private static String words(String argument, String or) {
        return argument.replace("minecraft:", "").replace("#", "").replace('_', ' ').replace("|", or);
    }

    private static List<String> argument(String spec, String argument) {
        if (argument.isBlank()) {
            throw new IllegalArgumentException("condition needs a value: " + spec);
        }
        return List.of(argument.split("\\|"));
    }

    private static boolean isNight(World world) {
        long time = world.getTime();
        return !world.isFixedTime() && time >= 13000 && time < 23000;
    }

    private static boolean seesSky(Block centre, AltarShape shape) {
        if (isCovered(centre)) {
            return false;
        }
        for (Point point : Point.values()) {
            if (isCovered(point.from(centre, shape.radius()))) {
                return false;
            }
        }
        return true;
    }

    private static boolean isCovered(Block block) {
        return block.getWorld().getHighestBlockYAt(block.getX(), block.getZ(), HeightMap.MOTION_BLOCKING) > block.getY();
    }

    /** Whether no block sheds light within this many blocks. Moonlight doesn't count. */
    public static boolean isDark(Block centre, int radius) {
        for (int x = -radius; x <= radius; x++) {
            for (int y = -1; y <= 4; y++) {
                for (int z = -radius; z <= radius; z++) {
                    if (centre.getRelative(x, y, z).getLightFromBlocks() > 0) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    private static BiPredicate<Block, AltarShape> biome(String option) {
        var registry = RegistryAccess.registryAccess().getRegistry(RegistryKey.BIOME);
        if (option.startsWith("#")) {
            TagKey<Biome> tag = TagKey.create(RegistryKey.BIOME, Key.key(option.substring(1)));
            if (!registry.hasTag(tag)) {
                throw new IllegalArgumentException("unknown biome tag: " + option);
            }
            return (centre, shape) -> registry.getTag(tag)
                    .contains(TypedKey.create(RegistryKey.BIOME, centre.getBiome().getKey()));
        }
        Key key = Key.key(option);
        if (registry.get(key) == null) {
            throw new IllegalArgumentException("unknown biome: " + option);
        }
        return (centre, shape) -> centre.getBiome().getKey().equals(key);
    }
}
