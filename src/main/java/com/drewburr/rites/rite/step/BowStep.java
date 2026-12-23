package com.drewburr.rites.rite.step;

import com.drewburr.rites.rite.Bearer;
import com.drewburr.rites.rite.Condition;
import com.drewburr.rites.rite.Rite;
import com.drewburr.rites.rite.RiteBook;
import com.drewburr.rites.rite.RiteSession;
import org.bukkit.entity.Player;

/** Everyone bows at the altar in complete darkness and holds still. Any light, or anyone rising, starts it again. */
public final class BowStep implements Step {
    private final int seconds;
    private final int hold;
    private final int darkness;
    private int held;
    private boolean dark;
    private int sinceLook = 20;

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
    public String hint(RiteSession session, Player player) {
        if (!GatherStep.isClose(session, player)) {
            return "Come in from the dark.";
        }
        if (!player.isSneaking()) {
            return "Bow your head.";
        }
        return dark ? "Do not look away." : "Another light intrudes.";
    }

    @Override
    public String describe(Rite rite) {
        return "Everyone sneaks at the altar for " + hold + "s with no light within " + darkness + " blocks (" + seconds + "s)";
    }

    @Override
    public String title() {
        return "The dark";
    }

    @Override
    public String instructions(Rite rite) {
        return "Everyone sneaks beside the " + RiteBook.name(rite.altar().centre()) + " for " + hold
                + " seconds.\n\nIf anyone rises, or a light shows, start again.";
    }

    @Override
    public void begin(RiteSession session) {
        for (Bearer bearer : session.bearers()) {
            recall(session, bearer);
        }
    }

    @Override
    public void recall(RiteSession session, Bearer bearer) {
        GatherStep.drawIn(session, bearer);
    }

    @Override
    public Result tick(RiteSession session) {
        // Looking for light means checking thousands of blocks, so only do it once a second.
        sinceLook += RiteSession.PERIOD;
        if (sinceLook >= 20) {
            sinceLook = 0;
            dark = Condition.isDark(session.centre(), darkness);
        }
        held = dark && isEveryoneBowed(session) ? held + RiteSession.PERIOD : 0;
        return held >= hold * 20 ? Result.DONE : Result.CONTINUE;
    }

    private static boolean isEveryoneBowed(RiteSession session) {
        if (!isBowed(session, session.caller())) {
            return false;
        }
        for (Bearer bearer : session.bearers()) {
            boolean ready = bearer.player() == null
                    ? !bearer.isWandering() && GatherStep.isClose(session, bearer.entity())
                    : isBowed(session, bearer.player());
            if (!ready) {
                return false;
            }
        }
        return true;
    }

    private static boolean isBowed(RiteSession session, Player player) {
        return player.isSneaking() && GatherStep.isClose(session, player);
    }
}
