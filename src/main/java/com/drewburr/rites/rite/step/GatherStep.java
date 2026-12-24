package com.drewburr.rites.rite.step;

import com.drewburr.rites.rite.Rite;
import com.drewburr.rites.rite.RiteBook;
import com.drewburr.rites.rite.RiteSession;
import org.bukkit.Location;
import org.bukkit.entity.Entity;

/** The caller steps in to the altar, as the gear will draw things in, and stays for a moment. */
public final class GatherStep implements Step {
    private static final double CLOSE = 2.8;
    private static final int STAY = 40;

    private final int seconds;
    private int stayed;

    public GatherStep(int seconds) {
        this.seconds = seconds;
    }

    @Override
    public int seconds() {
        return seconds;
    }

    @Override
    public String hint(RiteSession session) {
        return isClose(session, session.caller()) ? "Stay close." : "Be drawn in.";
    }

    @Override
    public String describe(Rite rite) {
        return "Step in to the altar and stay (" + seconds + "s)";
    }

    @Override
    public String title() {
        return "The closing";
    }

    @Override
    public String instructions(Rite rite) {
        return "Step in close to the " + RiteBook.name(rite.altar().centre()) + ", and stay there.";
    }

    @Override
    public Result tick(RiteSession session) {
        session.drawOfferings(0.8);
        stayed = isClose(session, session.caller()) ? stayed + RiteSession.PERIOD : 0;
        return stayed >= STAY ? Result.DONE : Result.CONTINUE;
    }

    static boolean isClose(RiteSession session, Entity entity) {
        Location offset = entity.getLocation().subtract(session.centre().getLocation().add(0.5, 0, 0.5));
        return Math.hypot(offset.getX(), offset.getZ()) <= CLOSE;
    }
}
