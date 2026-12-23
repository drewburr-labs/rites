package com.drewburr.rites.rite.step;

import com.drewburr.rites.rite.Bearer;
import com.drewburr.rites.rite.Offering;
import com.drewburr.rites.rite.Point;
import com.drewburr.rites.rite.Rite;
import com.drewburr.rites.rite.RiteBook;
import com.drewburr.rites.rite.RiteSession;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** The offerings are given in compass order, each by whoever stands at that point. */
public final class OfferStep implements Step {
    private final int seconds;
    private int index;

    public OfferStep(int seconds) {
        this.seconds = seconds;
    }

    @Override
    public int seconds() {
        return seconds;
    }

    private Point point() {
        return Point.values()[index];
    }

    /** The player who gives at this point. The caller gives for empty points and for villagers. */
    private static Player giver(RiteSession session, Point point) {
        Bearer bearer = session.bearer(point);
        return bearer == null || bearer.player() == null ? session.caller() : bearer.player();
    }

    @Override
    public String hint(RiteSession session, Player player) {
        return player.equals(giver(session, point()))
                ? "The " + point().label() + " waits for its gift."
                : "Hold your place.";
    }

    @Override
    public String describe(Rite rite) {
        List<String> gifts = new ArrayList<>();
        rite.offerings().forEach((point, offering) ->
                gifts.add(point.label() + " " + offering.amount() + " " + offering.item().getKey().getKey()));
        return "Offer, in order, " + String.join(", ", gifts) + " (" + seconds + "s each)";
    }

    @Override
    public String title() {
        return "The offerings";
    }

    @Override
    public String instructions(Rite rite) {
        List<String> gifts = new ArrayList<>();
        rite.offerings().forEach((point, offering) -> gifts.add(
                Character.toUpperCase(point.label().charAt(0)) + point.label().substring(1) + ": "
                        + offering.amount() + " " + RiteBook.name(offering.item())));
        return "On the pedestals, in this order:\n" + String.join("\n", gifts);
    }

    @Override
    public boolean isTimedPerPart() {
        return true;
    }

    @Override
    public Result onPedestal(RiteSession session, Player player, Point clicked) {
        ItemStack held = player.getInventory().getItemInMainHand();
        boolean isGift = session.rite().offerings().values().stream().anyMatch(offering -> offering.item() == held.getType());
        if (!isGift) {
            return Result.CONTINUE;
        }
        Point point = point();
        if (!player.equals(giver(session, clicked))) {
            session.tell(player, "This is not yours to give.");
            return Result.CONTINUE;
        }
        if (clicked.ordinal() < index && held.getType() == session.rite().offerings().get(clicked).item()) {
            // Clients repeat a click while the button is held, so the same gift twice is no mistake.
            return Result.CONTINUE;
        }
        Offering offering = session.rite().offerings().get(point);
        if (clicked != point || held.getType() != offering.item()) {
            return Result.broken("The gift was wrong.");
        }
        Bearer bearer = session.bearer(point);
        if (bearer != null && bearer.isWandering()) {
            session.tell(player, "Nobody is here to bear it.");
            return Result.CONTINUE;
        }
        int cost = session.cost(point);
        if (held.getAmount() < cost) {
            session.tell(player, "It is not enough.");
            return Result.CONTINUE;
        }
        session.offer(point, held.asQuantity(cost));
        player.getInventory().setItemInMainHand(held.getAmount() == cost ? null : held.asQuantity(held.getAmount() - cost));
        if (bearer != null) {
            bearer.entity().swingMainHand();
        }
        session.tempt();
        index++;
        session.resetClock();
        return index == Point.values().length ? Result.DONE : Result.CONTINUE;
    }
}
