package com.drewburr.rites.rite.step;

import com.drewburr.rites.rite.Candles;
import com.drewburr.rites.rite.Point;
import com.drewburr.rites.rite.Rite;
import com.drewburr.rites.rite.RiteSession;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

/** The candles burn low one at a time, and each is put out only once it has. The offering goes with its flame. */
public final class WatchStep implements Step {
    private final int seconds;
    private final int watch;
    private int index;
    private int waited;

    public WatchStep(int seconds, int watch) {
        this.seconds = seconds;
        this.watch = watch;
    }

    /** Covers the watch as well as the time to act, because both run on the same clock. */
    @Override
    public int seconds() {
        return watch + seconds;
    }

    private Point point() {
        return Point.values()[index];
    }

    private boolean isLow() {
        return waited >= watch * 20;
    }

    @Override
    public String hint(RiteSession session, Player player) {
        if (!isLow()) {
            return "Keep watch.";
        }
        return player.equals(session.giver(point())) ? "The " + point().label() + " flame is spent. Let it go." : "Hold your place.";
    }

    @Override
    public String describe(Rite rite) {
        return "Wait " + watch + "s for each candle to burn low, from the north, then click it out within " + seconds + "s";
    }

    @Override
    public String title() {
        return "The watch";
    }

    @Override
    public String instructions(Rite rite) {
        return "In the same order, each candle burns " + watch + " seconds, then chimes and turns blue.\n\nOnly then, use it to put it out.";
    }

    @Override
    public boolean isTimedPerPart() {
        return true;
    }

    @Override
    public Result tick(RiteSession session) {
        for (int i = index; i < Point.values().length; i++) {
            if (!Candles.isLit(session.pedestal(Point.values()[i]))) {
                return Result.broken("A flame died before its time.");
            }
        }
        boolean wasLow = isLow();
        waited += RiteSession.PERIOD;
        if (isLow()) {
            Location flame = session.pedestal(point()).getLocation().add(0.5, 0.8, 0.5);
            flame.getWorld().spawnParticle(Particle.SOUL_FIRE_FLAME, flame, 2, 0.08, 0.12, 0.08, 0.01);
            if (!wasLow) {
                flame.getWorld().playSound(flame, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 2, 0.6f);
            }
        }
        return Result.CONTINUE;
    }

    @Override
    public Result onPedestal(RiteSession session, Player player, Point clicked) {
        if (clicked.ordinal() < index) {
            // Already out. Most likely the button is still down.
            return Result.CONTINUE;
        }
        if (!player.equals(session.giver(clicked))) {
            session.tell(player, "This is not yours to end.");
            return Result.CONTINUE;
        }
        if (clicked != point() || !isLow()) {
            return Result.broken("The flame was not finished.");
        }
        if (session.isAbsent(clicked)) {
            session.tell(player, "Nobody is here to bear it.");
            return Result.CONTINUE;
        }
        Candles.set(session.pedestal(clicked), false);
        session.pedestal(clicked).getWorld().playSound(session.pedestal(clicked).getLocation().toCenterLocation(),
                Sound.BLOCK_CANDLE_EXTINGUISH, 1.5f, 0.8f);
        session.spend(clicked);
        session.tempt();
        index++;
        waited = 0;
        session.resetClock();
        return index == Point.values().length ? Result.DONE : Result.CONTINUE;
    }
}
