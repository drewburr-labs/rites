package com.drewburr.rites.rite.step;

import com.drewburr.rites.rite.Candles;
import com.drewburr.rites.rite.Point;
import com.drewburr.rites.rite.Rite;
import com.drewburr.rites.rite.RiteSession;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

/** The candles are lit in compass order, each by whoever stands there. */
public final class KindleStep implements Step {
    private final int seconds;
    private int index;

    public KindleStep(int seconds) {
        this.seconds = seconds;
    }

    @Override
    public double progress() {
        return index / (double) Point.values().length;
    }

    @Override
    public int seconds() {
        return seconds;
    }

    private Point point() {
        return Point.values()[index];
    }

    @Override
    public String hint(RiteSession session, Player player) {
        return player.equals(session.giver(point())) ? "The " + point().label() + " waits for a flame." : "Hold your place.";
    }

    @Override
    public String describe(Rite rite) {
        return "Light the candles in order from the north, with flint and steel or a fire charge (" + seconds + "s each)";
    }

    @Override
    public String title() {
        return "The kindling";
    }

    @Override
    public String instructions(Rite rite) {
        return "Light the candles in order: north, east, south, west.\n\nUse Flint and Steel or a Fire Charge.";
    }

    @Override
    public boolean isTimedPerPart() {
        return true;
    }

    @Override
    public Result onPedestal(RiteSession session, Player player, Point clicked) {
        ItemStack held = player.getInventory().getItemInMainHand();
        boolean isFlint = held.getType() == Material.FLINT_AND_STEEL;
        if (!isFlint && held.getType() != Material.FIRE_CHARGE) {
            return Result.CONTINUE;
        }
        if (clicked.ordinal() < index) {
            return Result.CONTINUE;
        }
        if (!player.equals(session.giver(clicked))) {
            session.tell(player, "This is not yours to light.");
            return Result.CONTINUE;
        }
        if (clicked != point()) {
            return Result.broken("The flames were out of order.");
        }
        if (session.isAbsent(clicked)) {
            session.tell(player, "Nobody is here to bear it.");
            return Result.CONTINUE;
        }
        Block candle = session.pedestal(clicked);
        Candles.set(candle, true);
        candle.getWorld().playSound(candle.getLocation().toCenterLocation(), Sound.ITEM_FLINTANDSTEEL_USE, 1, 1);
        if (isFlint) {
            player.damageItemStack(EquipmentSlot.HAND, 1);
        } else {
            player.getInventory().setItemInMainHand(held.getAmount() == 1 ? null : held.asQuantity(held.getAmount() - 1));
        }
        session.tempt();
        index++;
        session.resetClock();
        return index == Point.values().length ? Result.DONE : Result.CONTINUE;
    }
}
