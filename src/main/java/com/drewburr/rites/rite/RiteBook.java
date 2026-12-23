package com.drewburr.rites.rite;

import com.drewburr.rites.rite.step.Step;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BookMeta;
import org.bukkit.persistence.PersistentDataType;

/** Writes the instructions for a rite as a book. It is built from the configured rite, so it is never out of date when given. */
public final class RiteBook {
    private static final int LONGEST_TITLE = 32;
    private static final String AUTHOR = "an unknown hand";
    private static final NamespacedKey KEY = new NamespacedKey("rites", "book");

    private RiteBook() {}

    public static ItemStack write(Rite rite) {
        return mark(bind(rite.name(), pages(rite)), rite.id());
    }

    /** Makes this the book of a rite, which is needed to begin it. */
    public static ItemStack mark(ItemStack book, String rite) {
        book.editPersistentDataContainer(data -> data.set(KEY, PersistentDataType.STRING, rite));
        return book;
    }

    /** Whether this player holds the book of a rite, in either hand. */
    public static boolean isHeldBy(Player player, String rite, String name) {
        return isAbout(player.getInventory().getItemInMainHand(), rite, name) || isAbout(player.getInventory().getItemInOffHand(), rite, name);
    }

    private static boolean isAbout(ItemStack item, String rite, String name) {
        if (item.getType() != Material.WRITTEN_BOOK) {
            return false;
        }
        String about = item.getPersistentDataContainer().get(KEY, PersistentDataType.STRING);
        // Books from before 0.7.0 have no mark. No player can sign with this name, because it has spaces.
        return about != null ? about.equals(rite)
                : item.getItemMeta() instanceof BookMeta meta && AUTHOR.equals(meta.getAuthor()) && title(name).equals(meta.getTitle());
    }

    private static String title(String name) {
        return name.length() > LONGEST_TITLE ? name.substring(0, LONGEST_TITLE) : name;
    }

    public static ItemStack bind(String title, List<Component> pages) {
        ItemStack book = new ItemStack(Material.WRITTEN_BOOK);
        book.editMeta(BookMeta.class, meta -> {
            meta.setTitle(title(title));
            meta.setAuthor(AUTHOR);
            pages.forEach(meta::addPages);
        });
        return book;
    }

    /** A page holds 14 lines of roughly 19 characters. Longer text is cut off by the client. */
    private static List<Component> pages(Rite rite) {
        AltarShape altar = rite.altar();
        List<Component> pages = new ArrayList<>();
        pages.add(page(rite.name(), Component.text("Grants ").append(rite.enchantment().description())
                .append(Component.text(rite.enchantment().getMaxLevel() == 1 ? "." : ".\n\nPerform it again on the same piece"
                        + " for a higher level, up to " + rite.enchantment().getMaxLevel() + "."))));
        pages.add(page("The altar", "At its heart, a " + name(altar.centre()) + ".\n\nA Bell within " + AltarShape.BELL_REACH
                + " blocks of it.\n\nFour pedestals: north, east, south and west, with " + (altar.radius() - 1)
                + " empty blocks between each and the heart."));
        pages.add(page("The pedestals", "On top, level with the heart: " + name(altar.pedestals().iterator().next())
                + (altar.pedestals().size() > 1 ? " or a variant of it" : "")
                + ".\n\nThey stand on the floor."));
        pages.add(page("The floor", "A circle of " + AltarShape.floor(altar.radius()).size() + " " + name(altar.base())
                + ", level with the ground.\n\nRows, north to south: " + rows(altar.radius())
                + ".\n\nUnder the heart, anything will do."));
        if (!rite.beginConditions().isEmpty()) {
            pages.add(page("Before you begin", "Needed at the first bell:\n\n" + list(rite.beginConditions())));
        }
        if (!rite.throughoutConditions().isEmpty()) {
            pages.add(page("The right time", "Needed from the first bell to the last:\n\n" + list(rite.throughoutConditions())));
        }
        pages.add(page("To begin", "Use the piece on the " + name(altar.centre())
                + ". It will float above it.\n\nThen ring the Bell, holding this book. A bar shows the time left for each act."));
        for (Supplier<Step> step : rite.steps()) {
            Step act = step.get();
            pages.add(page(act.title(), act.instructions(rite) + "\n\n" + act.seconds() + " seconds" + (act.isTimedPerPart() ? " each." : ".")));
        }
        pages.add(page("The answer", "Stand back and wait. When the rite is answered, take the piece with an empty hand."));
        pages.add(page("If it breaks", "A wrong or late act breaks the rite. So does leaving, or ringing the Bell out of turn."
                + "\n\nThe offerings burn. The piece survives."));
        pages.add(page("Helpers", "You can do this alone.\n\nWhoever stands by a pedestal at the first bell must act there,"
                + " stay, and step in at the end."));
        return pages;
    }

    private static String rows(int radius) {
        List<AltarShape.Tile> floor = AltarShape.floor(radius);
        return IntStream.rangeClosed(-radius, radius)
                // The heart has no tile of its own, but its row is as long as if it had.
                .mapToObj(z -> String.valueOf(floor.stream().filter(tile -> tile.z() == z).count() + (z == 0 ? 1 : 0)))
                .collect(Collectors.joining(", "));
    }

    public static Component page(String title, String body) {
        return page(title, Component.text(body));
    }

    private static Component page(String title, Component body) {
        return Component.text()
                .append(Component.text(title, NamedTextColor.DARK_RED, TextDecoration.BOLD))
                .append(Component.text("\n\n"))
                .append(body)
                .build();
    }

    private static String list(List<Condition> conditions) {
        return conditions.stream().map(condition -> "- " + condition.words())
                .collect(Collectors.joining("\n"));
    }

    /** "chiseled_copper" to "Chiseled Copper". */
    public static String name(Material material) {
        return Arrays.stream(material.getKey().getKey().split("_"))
                .map(word -> Character.toUpperCase(word.charAt(0)) + word.substring(1))
                .collect(Collectors.joining(" "));
    }
}
