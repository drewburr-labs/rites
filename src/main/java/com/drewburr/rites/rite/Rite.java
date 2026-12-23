package com.drewburr.rites.rite;

import com.drewburr.rites.rite.step.Step;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import org.bukkit.enchantments.Enchantment;

/** Everything that defines a rite. A performance of one is a {@link RiteSession}. */
public record Rite(
        String id,
        String name,
        Enchantment enchantment,
        AltarShape altar,
        List<Condition> beginConditions,
        List<Condition> throughoutConditions,
        Map<Point, Offering> offerings,
        Capacity capacity,
        List<Supplier<Step>> steps,
        Failure failure) {

    public record Failure(boolean destroysPedestal, double nitwitWanderChance) {}

    /** Plain instructions, for administrators. Players are meant to work it out. */
    public List<String> describe() {
        List<String> lines = new ArrayList<>();
        lines.add("Altar: " + altar.centre().getKey().getKey() + " centre, four pedestals " + altar.radius()
                + " blocks out on " + altar.base().getKey().getKey() + ", bell within " + AltarShape.BELL_REACH);
        beginConditions.forEach(condition -> lines.add("To begin: " + condition.spec()));
        throughoutConditions.forEach(condition -> lines.add("Throughout: " + condition.spec()));
        lines.add("Lay the gear on the centre and ring the bell");
        steps.forEach(step -> lines.add(step.get().describe(this)));
        lines.add("Up to " + capacity.maxItems() + " items: one alone, one more per "
                + capacity.helpersPerExtraItem() + " helpers");
        return lines;
    }
}
