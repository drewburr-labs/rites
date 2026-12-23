package com.drewburr.rites.rite.step;

import com.drewburr.rites.rite.Rite;
import com.drewburr.rites.rite.RiteSession;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

/** The caller circles the altar sunwise, and the offerings are drawn in with every lap. */
public final class WalkStep implements Step {
    private static final double INNER = 1.5;
    private static final double OUTER_MARGIN = 3;
    private static final double FORGIVEN_TURN = 120;

    private final int seconds;
    private final int laps;
    private final LapCounter counter = new LapCounter();
    private int completed;

    public WalkStep(int seconds, int laps) {
        this.seconds = seconds;
        this.laps = laps;
    }

    @Override
    public double progress() {
        return Math.clamp(counter.laps() / laps, 0, 1);
    }

    @Override
    public int seconds() {
        return seconds;
    }

    @Override
    public String hint(RiteSession session, Player player) {
        return player.equals(session.caller()) ? "Walk as the sun walks. " + completed + " of " + laps : "Hold your place.";
    }

    @Override
    public String describe(Rite rite) {
        return "The caller walks " + laps + " laps sunwise, north to east (" + seconds + "s)";
    }

    @Override
    public String title() {
        return "The walk";
    }

    @Override
    public String instructions(Rite rite) {
        return "Walk " + laps + (laps == 1 ? " lap" : " laps") + " around the altar: north, east, south, west."
                + "\n\nKeep near the pedestals. Do not turn back.";
    }

    @Override
    public Result tick(RiteSession session) {
        Location offset = session.caller().getLocation().subtract(session.centre().getLocation().add(0.5, 0, 0.5));
        double distance = Math.hypot(offset.getX(), offset.getZ());
        if (distance < INNER || distance > session.rite().altar().radius() + OUTER_MARGIN) {
            counter.leave();
            return Result.CONTINUE;
        }
        counter.moveTo(offset.getX(), offset.getZ());
        if (counter.lost() > FORGIVEN_TURN) {
            return Result.broken("The circle was walked against the sun.");
        }
        session.drawOfferings(counter.laps() / laps * 0.6);
        if ((int) counter.laps() > completed) {
            completed = (int) counter.laps();
            session.sound(Sound.BLOCK_AMETHYST_BLOCK_RESONATE, 0.7f + 0.2f * completed);
        }
        return completed >= laps ? Result.DONE : Result.CONTINUE;
    }
}
