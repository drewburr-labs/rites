package com.drewburr.rites.rite.step;

import com.drewburr.rites.rite.Bearer;
import com.drewburr.rites.rite.Point;
import com.drewburr.rites.rite.Rite;
import com.drewburr.rites.rite.RiteSession;
import org.bukkit.entity.Player;

/** One act of a rite. A new instance is made for each performance, so steps can keep state. */
public interface Step {
    /** A null reason with done unset means the step goes on. */
    record Result(boolean isDone, String reason) {
        public static final Result CONTINUE = new Result(false, null);
        public static final Result DONE = new Result(true, null);

        public static Result broken(String reason) {
            return new Result(false, reason);
        }

        public boolean isBroken() {
            return reason != null;
        }
    }

    int seconds();

    /** What this player is shown while the step lasts: a nudge, not an instruction. */
    String hint(RiteSession session, Player player);

    /** The plain instruction, for administrators. */
    String describe(Rite rite);

    /** The heading of this act's page in the book. */
    String title();

    /** What to do, for this act's page in the book. */
    String instructions(Rite rite);

    /** Whether the time allowed starts again for each part of the act. */
    default boolean isTimedPerPart() {
        return false;
    }

    default void begin(RiteSession session) {}

    default Result tick(RiteSession session) {
        return Result.CONTINUE;
    }

    /** The caller rang the bell. Out of turn, that breaks the rite. */
    default Result onBell(RiteSession session) {
        return Result.broken("The bell spoke out of turn.");
    }

    default Result onPedestal(RiteSession session, Player player, Point point) {
        return Result.CONTINUE;
    }

    /** A villager that wandered off has been fetched, and needs to be sent where it belongs. */
    default void recall(RiteSession session, Bearer bearer) {
        bearer.sendTo(bearer.point().standing(session.centre(), session.rite().altar().radius() - 1.0));
    }
}
