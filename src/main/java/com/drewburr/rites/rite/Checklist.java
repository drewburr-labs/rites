package com.drewburr.rites.rite;

import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.Player;

/** Tells someone who knows a rite, because they hold its book, everything that keeps it from beginning. */
public final class Checklist {
    private Checklist() {}

    public static void tell(Player player, String rite, List<String> problems) {
        player.sendMessage(Component.text(rite + " can't begin yet:", NamedTextColor.GOLD));
        problems.forEach(problem -> player.sendMessage(Component.text("- " + problem, NamedTextColor.GRAY)));
    }
}
