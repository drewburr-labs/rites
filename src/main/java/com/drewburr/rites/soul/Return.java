package com.drewburr.rites.soul;

import com.drewburr.rites.rite.AltarShape;
import com.drewburr.rites.rite.Condition;
import com.drewburr.rites.rite.Guide;
import com.drewburr.rites.rite.Point;
import com.drewburr.rites.rite.RiteBook;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

/**
 * Everything that defines the return, in which someone dies and has to find the way back to their body.
 *
 * @param bow seconds of bowing until the heart stops
 * @param bowSeconds seconds allowed for that
 * @param distance how far away the pieces of the soul are cast, in blocks
 * @param seconds how long it has to gather them and find its way back
 */
public record Return(
        String name,
        AltarShape altar,
        List<Condition> conditions,
        Map<Point, Gift> offerings,
        int bow,
        int bowSeconds,
        int distance,
        int seconds,
        Spirits spirits) implements Guide {
    public static final String ID = "return";

    public record Gift(Material item, int amount) {}

    /**
     * What hunts the soul, in blocks each second. Someone sprinting makes 5.6.
     *
     * @param first how many there are before any piece is found. Each piece wakes another.
     * @param slowest how fast they are at first
     * @param fastest how fast they are once the soul is whole
     * @param touches how many of theirs it takes to be lost
     */
    public record Spirits(int first, double slowest, double fastest, int touches) {
        int count(int pieces) {
            return first + pieces;
        }

        double speed(int pieces) {
            return slowest + (fastest - slowest) * pieces / Point.values().length;
        }
    }

    @Override
    public List<String> describe() {
        List<String> lines = new ArrayList<>();
        lines.add("Altar: " + altar.centre().getKey().getKey() + " centre, four " + altar.pedestals().iterator().next().getKey().getKey() + " "
                + altar.radius() + " blocks out, on a round floor of " + AltarShape.floor(altar.radius()).size() + " " + altar.base().getKey().getKey());
        conditions.forEach(condition -> lines.add("To begin: " + condition.spec()));
        lines.add("Lay the piece on the centre, and give each point its offering: " + offerings.entrySet().stream().map(offering ->
                offering.getKey().label() + " " + offering.getValue().amount() + " " + offering.getValue().item().getKey().getKey()).collect(Collectors.joining(", ")));
        lines.add("Use the book of the rite on the centre");
        lines.add("Sneak at the altar, looking down at its centre, for " + bow + "s (" + bowSeconds + "s)");
        lines.add("The soul breaks into four pieces, " + distance + " blocks away in each direction. Gather them, then touch the body (" + seconds + "s)");
        lines.add(spirits.first() + " spirits hunt it, and each piece wakes another and makes them faster. Being touched " + spirits.touches() + " times, or being late, is a real death. Others can strike them down");
        return lines;
    }

    @Override
    public ItemStack book() {
        List<Component> pages = new ArrayList<>();
        pages.add(RiteBook.page(name, "Grants Soulbound to one piece of gear.\n\nWhen you die, it stays with you. It knows nobody else."));
        pages.add(RiteBook.page("The altar", "At its heart, a " + RiteBook.name(altar.centre()) + ".\n\nA " + RiteBook.name(altar.pedestals().iterator().next())
                + " north, east, south and west, with " + (altar.radius() - 1) + " empty blocks between each and the heart."));
        pages.add(RiteBook.page("The floor", "A circle of " + AltarShape.floor(altar.radius()).size() + " " + RiteBook.name(altar.base())
                + ", level with the ground.\n\nRows, north to south: " + RiteBook.rows(altar.radius()) + "."));
        if (altar.centre() == Material.SCULK_CATALYST && altar.base() == Material.SCULK) {
            pages.add(RiteBook.page("To grow it", "The heart feeds on death. Whatever dies beside it turns the ground to Sculk.\n\nIt spreads over dirt, stone and sand,"
                    + " but not planks or bricks."));
        }
        pages.add(RiteBook.page("The offerings", "Use them on the points:\n\n" + offerings.entrySet().stream().map(offering ->
                Character.toUpperCase(offering.getKey().label().charAt(0)) + offering.getKey().label().substring(1) + ": " + offering.getValue().amount() + " "
                        + RiteBook.name(offering.getValue().item())).collect(Collectors.joining("\n"))));
        pages.add(RiteBook.page("Before you begin", "Needed to begin:\n\n" + conditions.stream().map(condition -> "- " + condition.words()).collect(Collectors.joining("\n"))));
        pages.add(RiteBook.page("To begin", "Use the piece on the " + RiteBook.name(altar.centre()) + ", then this book.\n\nBefore that, a bare hand takes anything back."));
        pages.add(RiteBook.page("The death", "Sneak by the heart and look down at it for " + bow + " seconds.\n\nThen you die. Your body stays, and your soul breaks into four."));
        pages.add(RiteBook.page("The return", "The pieces lie " + distance + " blocks away, one in each direction. The thread leads to each, and then home.\n\nTouch your body within "
                + seconds + " seconds. You can't fight or use anything."));
        pages.add(RiteBook.page("The hungry", spirits.first() + " spirits hunt you. Each piece wakes another, and they grow faster.\n\nA touch throws you back. Number " + spirits.touches()
                + " is the last.\n\nThe living can strike them down."));
        pages.add(RiteBook.page("If you are lost", "You die, truly, at the altar.\n\nThe offerings are gone. The piece stays where it is."));
        return RiteBook.mark(RiteBook.bind(name, pages), ID);
    }
}
