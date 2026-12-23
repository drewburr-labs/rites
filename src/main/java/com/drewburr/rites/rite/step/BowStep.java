package com.drewburr.rites.rite.step;

import com.drewburr.rites.rite.Bearer;
import com.drewburr.rites.rite.Condition;
import com.drewburr.rites.rite.Rite;
import com.drewburr.rites.rite.RiteBook;
import com.drewburr.rites.rite.RiteSession;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;

/**
 * Everyone sneaks at the altar with their head lowered to its centre, in complete darkness if the rite wants that. Any
 * light then, or anyone rising, starts it again. Once a head is lowered, looking up or away breaks the rite.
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
    /** For how many ticks each player has had their head lowered. */
    private final Map<Player, Integer> lowered = new HashMap<>();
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
    public String hint(RiteSession session, Player player) {
        if (!GatherStep.isClose(session, player)) {
            return darkness > 0 ? "Come in from the dark." : "Be drawn in.";
        }
        if (!player.isSneaking()) {
            return "Bow your head.";
        }
        if (!lowered.containsKey(player)) {
            return "Lower your eyes to the " + RiteBook.name(session.centre().getType()) + ".";
        }
        return dark ? "Do not look away." : "Another light intrudes.";
    }

    @Override
    public String describe(Rite rite) {
        return "Everyone sneaks at the altar, looking down at its centre, for " + hold + "s"
                + (darkness > 0 ? " with no light within " + darkness + " blocks" : "") + " (" + seconds + "s)";
    }

    @Override
    public String title() {
        return darkness > 0 ? "The dark" : "The bow";
    }

    @Override
    public String instructions(Rite rite) {
        return "Everyone sneaks by the " + RiteBook.name(rite.altar().centre()) + " and looks down at it for " + hold
                + " seconds.\n\nLooking up or away breaks the rite. " + (darkness > 0 ? "Rising, or a light, starts it again." : "Rising starts it again.");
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
        session.drawOfferings(0.8);
        // Looking for light means checking thousands of blocks, so only do it once a second.
        sinceLook += RiteSession.PERIOD;
        if (sinceLook >= 20) {
            sinceLook = 0;
            dark = darkness == 0 || Condition.isDark(session.centre(), darkness);
        }
        String broken = watchHeads(session);
        if (broken != null) {
            return Result.broken(broken);
        }
        held = dark && isEveryoneBowed(session) ? held + RiteSession.PERIOD : 0;
        return held >= hold * 20 ? Result.DONE : Result.CONTINUE;
    }

    /** Follows where everyone is looking. Returns what broke the rite, or null. */
    private String watchHeads(RiteSession session) {
        List<Player> players = new ArrayList<>(List.of(session.caller()));
        for (Bearer bearer : session.bearers()) {
            if (bearer.player() != null) {
                players.add(bearer.player());
            }
        }
        for (Player player : players) {
            int ticks = lowered.getOrDefault(player, 0);
            if (!player.isSneaking() || !GatherStep.isClose(session, player)) {
                // Rising is the way to rest, and only starts the bow again.
                lowered.remove(player);
            } else if (isLookingDown(player, session.centre(), ticks > 0)) {
                lowered.put(player, ticks + RiteSession.PERIOD);
            } else if (ticks > SETTLE) {
                return player.getName() + " looked away.";
            } else {
                lowered.remove(player);
            }
        }
        return null;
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

    private boolean isEveryoneBowed(RiteSession session) {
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

    private boolean isBowed(RiteSession session, Player player) {
        return player.isSneaking() && GatherStep.isClose(session, player) && lowered.containsKey(player);
    }
}
