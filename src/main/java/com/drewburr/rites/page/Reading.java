package com.drewburr.rites.page;

import com.drewburr.rites.rite.Candles;
import com.drewburr.rites.rite.Point;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** One reading of a page: flames show an order, and the reader repeats it. */
public final class Reading {
    static final int PERIOD = 2;
    /** How many flames each round shows. */
    static final int[] ROUNDS = {3, 4, 5};
    private static final int BURN_TICKS = 14;
    private static final int GAP_TICKS = 8;
    private static final int PAUSE_TICKS = 30;
    private static final int BELL_TICKS = 300;
    private static final double REACH = ReadingAltar.RADIUS + 5;

    private enum Act { WATCH, REPEAT, CLOSE }

    private final ReadingManager manager;
    private final Block lectern;
    private final Player reader;
    private final ItemDisplay page;
    private final ItemStack quill;
    private final ItemStack book;
    private final BossBar bar = BossBar.bossBar(Component.text("The Reading", NamedTextColor.GOLD), 1, BossBar.Color.YELLOW, BossBar.Overlay.PROGRESS);

    private Act act = Act.WATCH;
    private int round;
    private int ticks;
    private int touched;
    /** Counts down until the flame of the last touch goes out again. */
    private int flare;
    private List<Point> order = List.of();
    private boolean over;

    Reading(ReadingManager manager, Block lectern, Player reader, ItemDisplay page, ItemStack quill, ItemStack book) {
        this.manager = manager;
        this.lectern = lectern;
        this.reader = reader;
        this.page = page;
        this.quill = quill;
        this.book = book;
    }

    void open() {
        reader.showBossBar(bar);
        sound(Sound.ITEM_BOOK_PAGE_TURN, 0.7f);
        watch();
    }

    boolean isOver() {
        return over;
    }

    Player reader() {
        return reader;
    }

    ItemDisplay page() {
        return page;
    }

    /** The flames of this round, in order. */
    public List<Point> order() {
        return order;
    }

    /** Whether it is the reader's turn. */
    public boolean isWaiting() {
        return act == Act.REPEAT;
    }

    private void watch() {
        act = Act.WATCH;
        ticks = -PAUSE_TICKS;
        List<Point> next = new ArrayList<>();
        while (next.size() < ROUNDS[round]) {
            Point point = Point.values()[ThreadLocalRandom.current().nextInt(Point.values().length)];
            // Twice in a row would be hard to see, and a held button would pass for the second touch.
            if (next.isEmpty() || next.getLast() != point) {
                next.add(point);
            }
        }
        order = List.copyOf(next);
        manager.whisper(reader, round == 0 ? "Watch the flames." : "Some of it is clear. Watch again.");
    }

    void tick() {
        if (over) {
            return;
        }
        ticks += PERIOD;
        if (!reader.isOnline() || reader.isDead() || !reader.getWorld().equals(lectern.getWorld())
                || reader.getLocation().distance(lectern.getLocation().toCenterLocation()) > REACH) {
            fail("You left the page.");
            return;
        }
        if (!page.isValid() || ReadingAltar.findProblem(lectern) != null) {
            fail("The altar is broken.");
            return;
        }
        switch (act) {
            case WATCH -> show();
            case REPEAT -> {
                if (flare > 0) {
                    flare -= PERIOD;
                    if (flare <= 0) {
                        snuff();
                    }
                }
                countDown(limit());
            }
            case CLOSE -> countDown(BELL_TICKS);
        }
        lectern.getWorld().spawnParticle(Particle.ENCHANT, lectern.getLocation().add(0.5, 1.8, 0.5), 2, 0.4, 0.3, 0.4, 0.3);
    }

    private void show() {
        bar.progress(1);
        if (ticks < 0) {
            // The flame of the last touch burns a moment longer.
            if (ticks >= -PAUSE_TICKS / 2) {
                snuff();
            }
            return;
        }
        int step = ticks / (BURN_TICKS + GAP_TICKS);
        int within = ticks % (BURN_TICKS + GAP_TICKS);
        if (step >= order.size()) {
            act = Act.REPEAT;
            ticks = 0;
            touched = 0;
            flare = 0;
            snuff();
            manager.whisper(reader, "Now touch them in the same order.");
        } else if (within < PERIOD) {
            light(order.get(step));
        } else if (within >= BURN_TICKS) {
            snuff();
        }
    }

    private int limit() {
        // Enough to walk from each candle to the next.
        return 100 + 60 * order.size();
    }

    private void countDown(int limit) {
        if (ticks > limit) {
            fail("The moment has passed.");
        } else {
            bar.progress(Math.clamp(1f - (float) ticks / limit, 0f, 1f));
        }
    }

    void onTouch(Point point) {
        switch (act) {
            case WATCH -> manager.whisper(reader, "Watch first.");
            case CLOSE -> manager.whisper(reader, "Ring the bell.");
            case REPEAT -> {
                if (order.get(touched) != point) {
                    fail("The words blur.");
                    return;
                }
                snuff();
                light(point);
                flare = BURN_TICKS;
                if (++touched < order.size()) {
                    return;
                }
                if (++round < ROUNDS.length) {
                    sound(Sound.ITEM_BOOK_PAGE_TURN, 1);
                    watch();
                } else {
                    act = Act.CLOSE;
                    ticks = 0;
                    for (Point each : Point.values()) {
                        light(each);
                    }
                    manager.whisper(reader, "It is all there. Ring the bell.");
                }
            }
        }
    }

    void onBell() {
        if (act != Act.CLOSE) {
            fail("The bell rang too soon.");
            return;
        }
        close();
        manager.relics().remove(page);
        reader.getInventory().addItem(book).values().forEach(rest -> reader.getWorld().dropItem(reader.getLocation(), rest));
        Location above = lectern.getLocation().add(0.5, 1.5, 0.5);
        above.getWorld().spawnParticle(Particle.ENCHANT, above, 120, 0.5, 0.8, 0.5, 1);
        sound(Sound.BLOCK_ENCHANTMENT_TABLE_USE, 0.8f);
        say("The page is whole again.", NamedTextColor.GOLD);
    }

    private void fail(String reason) {
        close();
        snuff();
        sound(Sound.BLOCK_FIRE_EXTINGUISH, 0.7f);
        say(reason + " The Book and Quill is ruined, but the page is not.", NamedTextColor.RED);
    }

    /** Ends without a result, as when the server stops, and gives back what it took. */
    void cancel() {
        if (over) {
            return;
        }
        close();
        lectern.getWorld().dropItem(lectern.getLocation().add(0.5, 1.2, 0.5), quill);
    }

    private void close() {
        over = true;
        reader.hideBossBar(bar);
    }

    private void light(Point point) {
        Block candle = ReadingAltar.candle(lectern, point);
        Candles.set(candle, true);
        candle.getWorld().spawnParticle(Particle.FLAME, candle.getLocation().add(0.5, 0.7, 0.5), 8, 0.1, 0.1, 0.1, 0.02);
        // Each has a tone of its own, for those who remember better by ear.
        candle.getWorld().playSound(candle.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 1, 0.7f + 0.25f * point.ordinal());
    }

    private void snuff() {
        for (Point point : Point.values()) {
            Candles.set(ReadingAltar.candle(lectern, point), false);
        }
    }

    private void say(String message, NamedTextColor color) {
        reader.sendMessage(Component.text(message, color, TextDecoration.ITALIC));
    }

    private void sound(Sound sound, float pitch) {
        lectern.getWorld().playSound(lectern.getLocation().toCenterLocation(), sound, 1, pitch);
    }
}
