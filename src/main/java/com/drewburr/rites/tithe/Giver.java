package com.drewburr.rites.tithe;

import java.util.UUID;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Player;
import org.bukkit.entity.Pose;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/** Someone taking part in a tithe. Nothing done to them here is saved with the player, so a crash can't make it last. */
final class Giver {
    /** What is left of someone who is down, and what they get back when raised. */
    private static final double BARELY = 1;
    private static final double RAISED = 2;

    private final NamespacedKey cutKey;
    private final NamespacedKey downKey;
    final UUID id;
    final String name;
    /** Null while they are offline. */
    Player player;
    boolean down;
    /** The number of the last cut they made, from 1. */
    int cuts;
    int ticksOutside;

    Giver(Player player, NamespacedKey cutKey, NamespacedKey downKey) {
        this.id = player.getUniqueId();
        this.name = player.getName();
        this.player = player;
        this.cutKey = cutKey;
        this.downKey = downKey;
    }

    boolean isStanding() {
        return player != null && !down;
    }

    private static double most(Player player) {
        AttributeInstance health = player.getAttribute(Attribute.MAX_HEALTH);
        return health == null ? 20 : health.getValue();
    }

    /** Lowers their most possible health to that of someone who made this many cuts. */
    private void lower(int cuts, double cut) {
        AttributeInstance health = player.getAttribute(Attribute.MAX_HEALTH);
        if (health != null) {
            health.removeModifier(cutKey);
            if (cuts > 0) {
                health.addTransientModifier(new AttributeModifier(cutKey, -cuts * cut, AttributeModifier.Operation.ADD_NUMBER));
            }
        }
    }

    /** Makes a cut. Returns whether they survived it standing. */
    boolean cut(int number, double cut, double least) {
        double before = player.getHealth();
        cuts = number;
        lower(number, cut);
        double after = Math.min(before - least, most(player));
        if (after <= 0) {
            return false;
        }
        player.setHealth(after);
        return true;
    }

    void fall() {
        down = true;
        if (player != null) {
            player.setHealth(Math.min(BARELY, most(player)));
            weigh(Attribute.MOVEMENT_SPEED, true);
            weigh(Attribute.JUMP_STRENGTH, true);
            player.setSprinting(false);
            player.setCollidable(false);
            player.setPose(Pose.SNEAKING, true);
            cleanse();
        }
    }

    /** Raises them with the same cuts as everyone else. */
    void rise(int number, double cut) {
        down = false;
        cuts = number;
        lower(number, cut);
        free();
        player.setHealth(Math.min(RAISED, most(player)));
        shelter();
    }

    /** Ends what would go on hurting them by itself, such as withering and burning. */
    private void cleanse() {
        player.setFireTicks(0);
        for (PotionEffect effect : player.getActivePotionEffects()) {
            if (effect.getType().getEffectCategory() == PotionEffectType.Category.HARMFUL) {
                player.removePotionEffect(effect.getType());
            }
        }
    }

    /** Two seconds to get away from whatever brought them down. */
    private void shelter() {
        // The game stops protecting for the last 10 ticks, and until then lets through what a blow has over the last one.
        player.setNoDamageTicks(50);
        player.setLastDamage(10000);
    }

    private void free() {
        weigh(Attribute.MOVEMENT_SPEED, false);
        weigh(Attribute.JUMP_STRENGTH, false);
        player.setCollidable(true);
        player.setPose(Pose.STANDING, false);
    }

    private void weigh(Attribute attribute, boolean heavy) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance != null) {
            instance.removeModifier(downKey);
            if (heavy) {
                instance.addTransientModifier(new AttributeModifier(downKey, -1, AttributeModifier.Operation.MULTIPLY_SCALAR_1));
            }
        }
    }

    /** Ends everything the rite did to them. Whoever was down gets up with as much as if they had been raised. */
    void release() {
        if (player == null) {
            return;
        }
        lower(0, 0);
        free();
        if (!player.isDead()) {
            player.setHealth(Math.clamp(player.getHealth(), Math.min(RAISED, most(player)), most(player)));
            cleanse();
            shelter();
        }
    }
}
