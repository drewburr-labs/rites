package com.drewburr.rites.rite.step;

import com.drewburr.rites.rite.Condition;
import com.drewburr.rites.rite.Rite;
import com.drewburr.rites.rite.RiteBook;
import com.drewburr.rites.rite.RiteSession;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;

/**
 * The caller sneaks at the altar with their head lowered to its centre, in complete darkness if the rite wants that. Any
 * light then, or rising, starts it again. Once their head is lowered, looking up or away breaks the rite.
 */
public final class BowStep implements Step {
    /** How long a head must be down before it counts, so that a glance on the way in is no mistake. */
    private static final int SETTLE = 20;
    /** Degrees below the horizon. It takes more to lower a head than to keep it lowered, so a twitch breaks nothing. */
    private static final float LOWERED = 15;
    private static final float STILL_LOWERED = 10;
    private static final double LEEWAY = 0.3;

    private final int seconds;
    private final int hold;
    private final int darkness;
    /** For how many ticks the caller has had their head lowered. */
    private int lowered;
    private int held;
    private boolean dark;
    private int sinceLook = 20;

    /** @param darkness how far no block may shed light, or 0 if light doesn't matter */
    public BowStep(int seconds, int hold, int darkness) {
        this.seconds = seconds;
        this.hold = hold;
        this.darkness = darkness;
    }

    @Override
    public int seconds() {
        return seconds;
    }

    @Override
    public String hint(RiteSession session) {
        Player player = session.caller();
        if (!GatherStep.isClose(session, player)) {
            return darkness > 0 ? "Come in from the dark." : "Be drawn in.";
        }
        if (!player.isSneaking()) {
            return "Bow your head.";
        }
        if (lowered == 0) {
            return "Lower your eyes to the " + RiteBook.name(session.centre().getType()) + ".";
        }
        return dark ? "Do not look away." : "Another light intrudes.";
    }

    @Override
    public String describe(Rite rite) {
        return "Sneak at the altar, looking down at its centre, for " + hold + "s"
                + (darkness > 0 ? " with no light within " + darkness + " blocks" : "") + " (" + seconds + "s)";
    }

    @Override
    public String title() {
        return darkness > 0 ? "The dark" : "The bow";
    }

    @Override
    public String instructions(Rite rite) {
        return "Sneak by the " + RiteBook.name(rite.altar().centre()) + " and look down at it for " + hold
                + " seconds.\n\nLooking up or away breaks the rite. " + (darkness > 0 ? "Rising, or a light, starts it again." : "Rising starts it again.");
    }

    @Override
    public Result tick(RiteSession session) {
        session.drawOfferings(0.8);
        // Looking for light means checking thousands of blocks, so only do it once a second.
        sinceLook += RiteSession.PERIOD;
        if (sinceLook >= 20) {
            sinceLook = 0;
            dark = darkness == 0 || Condition.isDark(session.centre(), darkness);
        }
        Player caller = session.caller();
        if (!caller.isSneaking() || !GatherStep.isClose(session, caller)) {
            // Rising is the way to rest, and only starts the bow again.
            lowered = 0;
        } else if (isLookingDown(caller, session.centre(), lowered > 0)) {
            lowered += RiteSession.PERIOD;
        } else if (lowered > SETTLE) {
            return Result.broken(caller.getName() + " looked away.");
        } else {
            lowered = 0;
        }
        held = dark && lowered > 0 ? held + RiteSession.PERIOD : 0;
        return held >= hold * 20 ? Result.DONE : Result.CONTINUE;
    }

    /** @param already whether they were before, which allows them to move a little */
    public static boolean isLookingDown(Player player, Block block, boolean already) {
        Location eye = player.getEyeLocation();
        if (eye.getPitch() < (already ? STILL_LOWERED : LOWERED)) {
            return false;
        }
        BoundingBox centre = BoundingBox.of(block).expand(already ? LEEWAY : 0);
        return centre.contains(eye.toVector()) || centre.rayTrace(eye.toVector(), eye.getDirection(), 6) != null;
    }
}
