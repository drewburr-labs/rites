package com.drewburr.rites.rite;

import com.drewburr.rites.rite.step.Step;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;

/** Everything that defines a rite. A performance of one is a {@link RiteSession}. */
public record Rite(
        String id,
        String name,
        Enchantment enchantment,
        AltarShape altar,
        List<Condition> beginConditions,
        List<Condition> throughoutConditions,
        Map<Point, Offering> offerings,
        List<Supplier<Step>> steps,
        Answer answer,
        Failure failure) implements Guide {

    public record Failure(boolean destroysPedestal, double nitwitWanderChance) {}

    @Override
    public ItemStack book() {
        return RiteBook.write(this);
    }

    @Override
    public List<String> describe() {
        List<String> lines = new ArrayList<>();
        lines.add("Altar: " + altar.centre().getKey().getKey() + " centre, four pedestals " + altar.radius()
                + " blocks out, on a round floor of " + AltarShape.floor(altar.radius()).size() + " "
                + altar.base().getKey().getKey() + ", bell within " + AltarShape.BELL_REACH);
        beginConditions.forEach(condition -> lines.add("To begin: " + condition.spec()));
        throughoutConditions.forEach(condition -> lines.add("Throughout: " + condition.spec()));
        lines.add("Lay the gear on the centre and ring the bell, holding the book of the rite");
        steps.forEach(step -> lines.add(step.get().describe(this)));
        return lines;
    }
}
