package com.drewburr.rites.tithe;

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
import org.bukkit.entity.EntityType;
import org.bukkit.inventory.ItemStack;

/**
 * Everything that defines the tithe. A performance of it is a {@link TitheSession}. Health is in points, two to a heart.
 *
 * @param life lies on the centre until the end, or null if nothing has to
 */
public record Tithe(
        String name,
        DiamondAltar altar,
        List<Condition> conditions,
        Offering life,
        Map<Point, Offering> offerings,
        List<Size> sizes,
        double cut,
        double leastCut,
        double monsterDamage,
        Seconds seconds,
        double heartLoss) implements Guide {
    public static final String ID = "tithe";

    /** The amounts are in the order of the sizes. */
    public record Offering(Material item, List<Integer> amounts) {}

    /**
     * @param hearts how many more than usual people have afterwards, no matter what they did before
     * @param minutes how long an outsider who breaks it loses hearts, and the group for half as long
     * @param leader comes with the last wave, or null
     */
    public record Size(int index, int radius, int people, int hearts, int minutes, List<Map<EntityType, Integer>> waves, EntityType leader) {}

    public record Seconds(int cut, int wave) {}

    /** What the conditions see of an altar this size. */
    AltarShape shape(Size size) {
        return new AltarShape(altar.centre(), java.util.Set.of(Material.CAULDRON), altar.base(), size.radius());
    }

    @Override
    public List<String> describe() {
        List<String> lines = new ArrayList<>();
        lines.add("Altar: " + altar.centre().getKey().getKey() + " centre, a cauldron at each point of a diamond floor of "
                + altar.base().getKey().getKey());
        sizes.forEach(size -> lines.add(size.radius() + " blocks to each point (" + DiamondAltar.floor(size.radius()).size()
                + " floor blocks): up to " + size.people() + " people, " + size.hearts() + " more hearts for good"));
        conditions.forEach(condition -> lines.add("To begin: " + condition.spec()));
        lines.add("Everyone inside when it begins takes part. No armor or shields, only swords and axes");
        lines.add("Right-click each cauldron with its gift: " + offerings.entrySet().stream().map(offering -> offering.getKey().label() + " "
                + offering.getValue().amounts().stream().map(String::valueOf).collect(Collectors.joining("/")) + " "
                + offering.getValue().item().getKey().getKey()).collect(Collectors.joining(", "))
                + ". Until it begins, an empty hand takes one back");
        if (life != null) {
            lines.add("Lay " + life.item().getKey().getKey() + " on the centre the same way. It stays there until the end");
        }
        lines.add("Use the book of the rite on the centre. That takes the gifts");
        lines.add("Four times: everyone clicks the glowing cauldron with their weapon, then kills the wave that comes");
        lines.add("Right-click someone who is down to raise them for a heart");
        return lines;
    }

    @Override
    public ItemStack book() {
        List<Component> pages = new ArrayList<>();
        pages.add(RiteBook.page(name, "Grants more hearts to everyone who takes part, for good.\n\n"
                + "Your heart can only grow after you bleed it dry."));
        pages.add(RiteBook.page("The altar", "At its heart, " + RiteBook.name(altar.centre()) + ".\n\nA Cauldron at each point of the floor: north, east, south, west."));
        pages.add(RiteBook.page("The floor", "A diamond of " + RiteBook.name(altar.base())
                + ", level with the ground.\n\nEach row is 2 longer than the last, from 1 at the north point to the middle, then shorter again."));
        pages.add(RiteBook.page("The sizes", "Blocks from the heart to a point, blocks of floor, most people, hearts gained:\n\n"
                + sizes.stream().map(size -> size.radius() + ": " + DiamondAltar.floor(size.radius()).size() + ", "
                        + size.people() + ", " + size.hearts()).collect(Collectors.joining("\n"))));
        pages.add(RiteBook.page("Before you begin", "Needed to begin:\n\n"
                + conditions.stream().map(condition -> "- " + condition.words()).collect(Collectors.joining("\n"))
                + "\n\nTake off all armor. Bring no shield, and only a sword or an axe."));
        pages.add(RiteBook.page("The offerings", "Use them on the Cauldrons, more for a larger floor:\n"
                + offerings.entrySet().stream().map(offering -> Character.toUpperCase(offering.getKey().label().charAt(0))
                        + offering.getKey().label().substring(1) + ": " + range(offering.getValue().amounts()) + " "
                        + RiteBook.name(offering.getValue().item())).collect(Collectors.joining("\n"))));
        if (life != null) {
            pages.add(RiteBook.page("The life", "Use " + range(life.amounts()) + " " + RiteBook.name(life.item()) + " on the "
                    + RiteBook.name(altar.centre()) + ".\n\nIt hangs above it until the end, and then it is spent."));
        }
        pages.add(RiteBook.page("To begin", "With all of it in place, step inside and use this book on the " + RiteBook.name(altar.centre())
                + ".\n\nThen nobody may join or leave.\n\nBefore, a bare hand takes one back."));
        pages.add(RiteBook.page("The cuts", "A Cauldron glows. Everyone uses their weapon on it once.\n\nA cut lowers your hearts"
                + " until the end. Nothing heals you.\n\nThen step back from it."));
        pages.add(RiteBook.page("The waves", "Kill them all and the next Cauldron glows.\n\nFour cuts, four waves, each worse."
                + "\n\nWhen the last of them dies, it is done."));
        pages.add(RiteBook.page("The fallen", "Nobody dies here. You fall, until someone uses a hand on you and gives you a heart of theirs."
                + "\n\nIf all fall, it breaks."));
        pages.add(RiteBook.page("The answer", "If one still stands, all are given their hearts, and keep them even in death."
                + "\n\nA larger circle includes all that the smaller ones give."));
        pages.add(RiteBook.page("If it breaks", "The offerings are gone, and you all lose hearts for a while.\n\nAn outsider who meddles breaks it, and pays"
                + " twice as long. Watching is safe."));
        return RiteBook.mark(RiteBook.bind(name, pages), ID);
    }

    private static String range(List<Integer> amounts) {
        int least = amounts.getFirst();
        int most = amounts.getLast();
        return least == most ? String.valueOf(least) : least + "-" + most;
    }
}
