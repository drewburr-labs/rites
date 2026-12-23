package com.drewburr.rites.show;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.bukkit.block.Block;
import org.bukkit.plugin.java.JavaPlugin;

/** Runs what there is to see of every rite. Nothing here changes what happens in one. */
public final class Stage {
    static final int PERIOD = 2;

    /** How much there is to see, from config.yml. */
    public enum Detail {
        OFF, LOW, FULL;

        public static Detail parse(String name) {
            try {
                return valueOf(name.toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                // YAML reads a bare "off" as false.
                return name.equalsIgnoreCase("false") ? OFF : FULL;
            }
        }
    }

    private final List<Show> shows = new ArrayList<>();
    private Detail detail = Detail.FULL;
    private Map<String, String> words = Map.of();

    public Stage(JavaPlugin plugin) {
        plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, 1, PERIOD);
    }

    /** @param words what the runes of each rite spell */
    public void configure(Detail detail, Map<String, String> words) {
        this.detail = detail;
        this.words = words;
    }

    /** Begins the show of a rite. The runes spell its hint, or its name if it has none. */
    public Show begin(Style style, String rite, String name, Block centre, int radius) {
        Show show = new Show(detail, style, words.getOrDefault(rite, name), centre, radius);
        shows.add(show);
        return show;
    }

    /** How many shows are still running, counting those whose rite is over. */
    public int running() {
        return shows.size();
    }

    public void clear() {
        shows.forEach(Show::clear);
        shows.clear();
    }

    private void tick() {
        for (Show show : List.copyOf(shows)) {
            show.tick();
        }
        shows.removeIf(Show::isOver);
    }
}
