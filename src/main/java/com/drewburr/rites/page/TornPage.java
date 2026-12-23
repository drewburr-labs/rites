package com.drewburr.rites.page;

import com.drewburr.rites.rite.AltarShape;
import com.drewburr.rites.rite.RiteBook;
import java.util.List;
import java.util.Set;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BookMeta;
import org.bukkit.persistence.PersistentDataType;

/**
 * A page about one rite, found in chests. It only hints at what the rite gives, but is exact about how to read the rest.
 *
 * @param words the hint
 * @param chance from 0 to 1, for each chest
 * @param places the loot tables it is found in
 */
public record TornPage(String rite, String words, double chance, Set<NamespacedKey> places) {
    static final String TITLE = "Torn Page";

    ItemStack write(NamespacedKey key) {
        ItemStack page = RiteBook.bind(TITLE, List.of(
                RiteBook.page(TITLE, words),
                RiteBook.page("The lectern", "There is more here, for those who read it by the right light.\n\nIt takes a Lectern, and a Bell within "
                        + AltarShape.BELL_REACH + " blocks of it."),
                RiteBook.page("The lights", "Four Bookshelves, level with the Lectern: north, east, south and west, with "
                        + (ReadingAltar.RADIUS - 1) + " empty blocks between.\n\nOne Candle on top of each."),
                RiteBook.page("To begin", "It must be dark: at night, or in an unlit room.\n\nUse this page on the Lectern.\n\nThen ring the Bell, holding an empty Book and Quill."),
                RiteBook.page("The flames", "Candles light up one by one. Watch.\n\nThen touch them in the same order. " + Reading.ROUNDS.length
                        + " times, each longer than the last.\n\nThen ring the Bell."),
                RiteBook.page("If you err", "The Book and Quill is gone. This page is not.\n\nWhen it is read, it becomes a book that tells you everything.")));
        page.editMeta(BookMeta.class, meta -> {
            // Tattered books can't be copied. The book it becomes can.
            meta.setGeneration(BookMeta.Generation.TATTERED);
            meta.setItemModel(NamespacedKey.minecraft("paper"));
            meta.lore(List.of(Component.text("Most of it is missing.", NamedTextColor.GRAY, TextDecoration.ITALIC)));
            meta.getPersistentDataContainer().set(key, PersistentDataType.STRING, rite);
        });
        return page;
    }
}
