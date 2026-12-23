package com.drewburr.rites.rite.step;

import com.drewburr.rites.rite.Bearer;
import com.drewburr.rites.rite.Rite;
import com.drewburr.rites.rite.RiteBook;
import com.drewburr.rites.rite.RiteSession;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

/** Everyone steps in to the altar, as the gear will draw things in, and the caller rings the bell to close. */
public final class GatherStep implements Step {
    private static final double CLOSE = 2.8;
    private static final double VILLAGER_PLACE = 1.8;

    private final int seconds;

    public GatherStep(int seconds) {
        this.seconds = seconds;
    }

    @Override
    public int seconds() {
        return seconds;
    }

    @Override
    public String hint(RiteSession session, Player player) {
        if (!isClose(session, player)) {
            return "Be drawn in.";
        }
        return player.equals(session.caller()) ? "End it as it began." : "Stay close.";
    }

    @Override
    public String describe(Rite rite) {
        return "Everyone steps in to the altar, then the caller rings the bell (" + seconds + "s)";
    }

    @Override
    public String title() {
        return "The closing";
    }

    @Override
    public String instructions(Rite rite) {
        return "Step in close to the " + RiteBook.name(rite.altar().centre()) + ", helpers too. Then ring the Bell.";
    }

    @Override
    public void begin(RiteSession session) {
        for (Bearer bearer : session.bearers()) {
            recall(session, bearer);
        }
    }

    @Override
    public void recall(RiteSession session, Bearer bearer) {
        drawIn(session, bearer);
    }

    static void drawIn(RiteSession session, Bearer bearer) {
        bearer.sendTo(bearer.point().standing(session.centre(), VILLAGER_PLACE));
    }

    @Override
    public Result tick(RiteSession session) {
        session.drawOfferings(0.8);
        return Result.CONTINUE;
    }

    @Override
    public Result onBell(RiteSession session) {
        boolean allIn = isClose(session, session.caller());
        for (Bearer bearer : session.bearers()) {
            allIn &= !bearer.isWandering() && isClose(session, bearer.entity());
        }
        if (!allIn) {
            session.tell(session.caller(), "Not everyone has been drawn in.");
            return Result.CONTINUE;
        }
        return Result.DONE;
    }

    static boolean isClose(RiteSession session, Entity entity) {
        Location offset = entity.getLocation().subtract(session.centre().getLocation().add(0.5, 0, 0.5));
        return Math.hypot(offset.getX(), offset.getZ()) <= CLOSE;
    }
}
