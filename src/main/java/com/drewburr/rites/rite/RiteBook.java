package com.drewburr.rites.rite;

import com.drewburr.rites.rite.step.Step;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BookMeta;

/** Writes the instructions for a rite as a book. It is built from the configured rite, so it is never out of date when given. */
public final class RiteBook {
    private static final int LONGEST_TITLE = 32;

    private RiteBook() {}

    public static ItemStack write(Rite rite) {
        ItemStack book = new ItemStack(Material.WRITTEN_BOOK);
        book.editMeta(BookMeta.class, meta -> {
            String title = rite.name();
            meta.setTitle(title.length() > LONGEST_TITLE ? title.substring(0, LONGEST_TITLE) : title);
            meta.setAuthor("an unknown hand");
            pages(rite).forEach(meta::addPages);
        });
        return book;
    }

    /** A page holds 14 lines of roughly 19 characters. Longer text is cut off by the client. */
    private static List<Component> pages(Rite rite) {
        AltarShape altar = rite.altar();
        List<Component> pages = new ArrayList<>();
        pages.add(page(rite.name(), Component.text("Grants ").append(rite.enchantment().description())
                .append(Component.text(".\n\nPerform it again on the same piece for a higher level, up to "
                        + rite.enchantment().getMaxLevel() + "."))));
        pages.add(page("The altar", "At its heart, a " + name(altar.centre()) + ".\n\nA Bell within " + AltarShape.BELL_REACH
                + " blocks of it.\n\nFour pedestals: north, east, south and west, with " + (altar.radius() - 1)
                + " empty blocks between each and the heart."));
        pages.add(page("The pedestals", "On top, level with the heart: " + name(altar.pedestals().iterator().next())
                + (altar.pedestals().size() > 1 ? " or a variant of it" : "")
                + ".\n\nDirectly beneath, level with the floor: " + name(altar.base()) + "."));
        if (!rite.beginConditions().isEmpty()) {
            pages.add(page("Before you begin", "Needed at the first bell:\n\n" + list(rite.beginConditions())));
        }
        if (!rite.throughoutConditions().isEmpty()) {
            pages.add(page("The right time", "Needed from the first bell to the last:\n\n" + list(rite.throughoutConditions())));
        }
        pages.add(page("To begin", "Use the piece on the " + name(altar.centre())
                + ". It will float above it.\n\nThen ring the Bell. A bar shows the time left for each act."));
        for (Supplier<Step> step : rite.steps()) {
            Step act = step.get();
            pages.add(page(act.title(), act.instructions(rite) + "\n\n" + act.seconds() + " seconds" + (act.isTimedPerPart() ? " each." : ".")));
        }
        pages.add(page("The answer", "Stand back and wait. When the rite is answered, take the piece with an empty hand."));
        pages.add(page("If it breaks", "A wrong or late act breaks the rite. So does leaving, or ringing the Bell out of turn."
                + "\n\nThe offerings burn. The piece survives."));
        Capacity capacity = rite.capacity();
        if (capacity.maxItems() > 1) {
            pages.add(page("Helpers", "Alone, you can enhance 1 piece. Every " + capacity.helpersPerExtraItem()
                    + " helpers allow 1 more, up to " + capacity.maxItems() + ".\n\nThey stand by the pedestals at the first bell."
                    + " Each extra piece costs more."));
        }
        return pages;
    }

    private static Component page(String title, String body) {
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
        return conditions.stream().map(condition -> "- " + condition.spec().replace('-', ' ').replace('_', ' '))
                .collect(Collectors.joining("\n"));
    }

    /** "chiseled_copper" to "Chiseled Copper". */
    public static String name(Material material) {
        return Arrays.stream(material.getKey().getKey().split("_"))
                .map(word -> Character.toUpperCase(word.charAt(0)) + word.substring(1))
                .collect(Collectors.joining(" "));
    }
}
