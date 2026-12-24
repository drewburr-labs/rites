package com.drewburr.rites.rite;

import com.drewburr.rites.rite.step.Step;
import com.drewburr.rites.rite.step.WalkStep;
import com.drewburr.rites.rite.step.WatchStep;
import com.drewburr.rites.show.Show;
import com.drewburr.rites.show.Style;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** One performance of a rite, from its beginning to its answer. */
public final class RiteSession {
    public static final int PERIOD = 2;
    private static final int ANSWER_DELAY = 60;
    private static final int STILL_FROM = 30;
    private static final int LEAVE_MARGIN = 7;
    private static final int QUIET = 40;

    private final RiteManager manager;
    private final Rite rite;
    private final Block centre;
    private final Player caller;
    private final List<ItemDisplay> gear;
    private final Map<Point, ItemDisplay> offered = new EnumMap<>(Point.class);
    private final BossBar bar;
    private int quietUntil;

    private Show show;
    /** The act at which the show is at its height. */
    private int peak;
    private int stepIndex = -1;
    private Step step;
    private int ticks;
    private int stepTicks;
    private boolean answering;
    private boolean over;

    RiteSession(RiteManager manager, Rite rite, Block centre, Player caller, List<ItemDisplay> gear) {
        this.manager = manager;
        this.rite = rite;
        this.centre = centre;
        this.caller = caller;
        this.gear = gear;
        this.bar = BossBar.bossBar(Component.text(rite.name(), NamedTextColor.GOLD), 1, BossBar.Color.YELLOW, BossBar.Overlay.PROGRESS);
    }

    void open() {
        Toll.ring(centre);
        show = manager.stage().begin(rite.answer() == Answer.CANDLES ? Style.DARK : Style.STORM, rite.id(), rite.name(), centre, rite.altar().radius());
        gear.forEach(show::lift);
        peak = rite.steps().size() - 1;
        for (int i = peak; i >= 0; i--) {
            if (rite.steps().get(i).get() instanceof WatchStep) {
                peak = i;
            }
        }
        caller.showBossBar(bar);
        nextStep();
    }

    // What steps can see and do

    public Rite rite() {
        return rite;
    }

    public Block centre() {
        return centre;
    }

    public Player caller() {
        return caller;
    }

    public Block pedestal(Point point) {
        return point.from(centre, rite.altar().radius());
    }

    public void offer(Point point, ItemStack item) {
        offered.put(point, manager.relics().layOffering(pedestal(point), item));
        sound(Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.8f + 0.2f * offered.size());
    }

    /** Burns the offering at this point. */
    public void spend(Point point) {
        ItemDisplay display = offered.remove(point);
        if (display != null) {
            display.getWorld().spawnParticle(Particle.FLAME, display.getLocation(), 30, 0.2, 0.2, 0.2, 0.05);
            manager.relics().remove(display);
        }
    }

    /** Pulls the offerings from their pedestals (0) towards the gear (1). */
    public void drawOfferings(double fraction) {
        offered.forEach((point, display) -> {
            Location from = point.from(centre, rite.altar().radius()).getLocation().add(0.5, 1.35, 0.5);
            Location to = centre.getLocation().add(0.5, 1.6, 0.5);
            display.teleport(from.add(to.subtract(from).multiply(Math.clamp(fraction, 0, 0.9))));
        });
    }

    /** Resets the time allowed, for steps made of several acts. */
    public void resetClock() {
        stepTicks = 0;
    }

    /** Tells the caller something about what they just did, and holds back hints so that it can be read. */
    public void tell(String message) {
        quietUntil = ticks + QUIET;
        manager.whisper(caller, message);
    }

    private void hint() {
        if (ticks >= quietUntil) {
            manager.whisper(caller, step.hint(this));
        }
    }

    public void sound(Sound sound, float pitch) {
        centre.getWorld().playSound(centre.getLocation().toCenterLocation(), sound, 1.5f, pitch);
    }

    // Driven by the manager

    void tick() {
        if (over) {
            return;
        }
        ticks += PERIOD;
        if (answering) {
            tickAnswer();
            return;
        }
        String broken = findBreak();
        if (broken != null) {
            fail(broken);
            return;
        }
        show.level(level());
        if (step instanceof WalkStep && ticks % 4 == 0) {
            show.stir(caller);
        }
        stepTicks += PERIOD;
        int limit = step.seconds() * 20;
        if (stepTicks > limit) {
            fail("The moment has passed.");
            return;
        }
        handle(step.tick(this));
        if (over || answering) {
            return;
        }
        bar.progress(Math.clamp(1f - (float) stepTicks / limit, 0f, 1f));
        if (ticks % 20 == 0) {
            hint();
            for (Point point : offered.keySet()) {
                centre.getWorld().spawnParticle(Particle.ELECTRIC_SPARK, offered.get(point).getLocation(), 4, 0.2, 0.2, 0.2, 0.02);
            }
        }
    }

    /** The show grows until its peak. From there each flame that goes out takes some of it, down to nothing in the dark. */
    private double level() {
        if (step instanceof WatchStep) {
            double burning = 0;
            for (Point point : Point.values()) {
                burning += Candles.isLit(pedestal(point)) ? 0.25 : 0;
            }
            return burning;
        }
        if (stepIndex > peak) {
            return 0;
        }
        return peak == 0 ? 1 : Math.clamp((stepIndex + step.progress()) / peak, 0, 1);
    }

    void onPedestal(Player player, Point point) {
        if (!player.equals(caller)) {
            manager.whisper(player, "This is not your rite.");
        } else if (!answering && !over) {
            handle(step.onPedestal(this, player, point));
        }
    }

    boolean isOffered(ItemDisplay display) {
        return !over && offered.containsValue(display);
    }

    boolean isOver() {
        return over;
    }

    /** Ends without an answer or a penalty, as when the server stops. */
    void cancel() {
        if (!over) {
            offered.values().forEach(manager.relics()::drop);
            show.clear();
            close();
        }
    }

    private void nextStep() {
        List<Supplier<Step>> steps = rite.steps();
        stepIndex++;
        stepTicks = 0;
        if (stepIndex == steps.size()) {
            answering = true;
            ticks = 0;
            bar.color(BossBar.Color.BLUE);
            bar.progress(1);
            sound(Sound.BLOCK_BEACON_ACTIVATE, 0.6f);
            return;
        }
        step = steps.get(stepIndex).get();
        step.begin(this);
        quietUntil = 0;
        hint();
    }

    private void handle(Step.Result result) {
        if (result.isBroken()) {
            fail(result.reason());
        } else if (result.isDone()) {
            nextStep();
        }
    }

    private String findBreak() {
        if (!rite.altar().isComplete(centre)) {
            return "The circle is broken.";
        }
        if (gear.stream().anyMatch(display -> !display.isValid())) {
            return "The altar is empty.";
        }
        double reach = rite.altar().radius() + LEAVE_MARGIN;
        if (!caller.isOnline() || caller.isDead() || !caller.getWorld().equals(centre.getWorld())
                || caller.getLocation().distanceSquared(centre.getLocation().toCenterLocation()) > reach * reach) {
            return caller.getName() + " has left the circle.";
        }
        if (ticks % 20 == 0) {
            for (Condition condition : rite.throughoutConditions()) {
                if (!condition.isMet(centre, rite.altar())) {
                    return condition.refusal();
                }
            }
        }
        return null;
    }

    private void tickAnswer() {
        if (rite.answer() == Answer.LIGHTNING && ticks >= STILL_FROM) {
            // The breath before the strike
            show.hold();
        } else {
            rite.answer().build(centre, ticks);
        }
        if (ticks < ANSWER_DELAY) {
            return;
        }
        for (ItemDisplay display : gear) {
            if (display.isValid()) {
                ItemStack item = display.getItemStack();
                int level = Math.min(rite.enchantment().getMaxLevel(), item.getEnchantmentLevel(rite.enchantment()) + 1);
                item.addUnsafeEnchantment(rite.enchantment(), level);
                display.setItemStack(item);
            }
        }
        offered.values().forEach(manager.relics()::remove);
        rite.answer().succeed(rite, centre);
        if (rite.answer() == Answer.CANDLES) {
            show.eyes();
        } else {
            show.storm();
        }
        caller.sendMessage(Component.text(rite.answer().words(), NamedTextColor.AQUA, TextDecoration.ITALIC));
        close();
    }

    private void fail(String reason) {
        List.copyOf(offered.keySet()).forEach(this::spend);
        show.scatter();
        caller.sendMessage(Component.text(reason + " The rite is broken.", NamedTextColor.RED));
        close();

        double reach = rite.altar().radius() + LEAVE_MARGIN + 3;
        boolean isNear = caller.isValid() && caller.getWorld().equals(centre.getWorld())
                && caller.getLocation().distanceSquared(centre.getLocation()) <= reach * reach;
        rite.answer().fail(manager, rite, centre, isNear ? caller : null);
        if (rite.failure().destroysPedestal()) {
            Point point = Point.values()[ThreadLocalRandom.current().nextInt(Point.values().length)];
            Block pedestal = pedestal(point);
            if (rite.altar().pedestals().contains(pedestal.getType())) {
                pedestal.getWorld().spawnParticle(Particle.BLOCK, pedestal.getLocation().toCenterLocation(), 40, 0.3, 0.3, 0.3, pedestal.getBlockData());
                pedestal.setType(Material.AIR);
            }
        }
    }

    private void close() {
        over = true;
        caller.hideBossBar(bar);
    }
}
