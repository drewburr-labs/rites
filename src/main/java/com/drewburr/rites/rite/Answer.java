package com.drewburr.rites.rite;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

/** What the world does when a rite ends, well or badly. */
public enum Answer {
    /** Lightning strikes the gear and draws in every loose item. Broken, it goes astray and finds somebody. */
    LIGHTNING("The sky answers.") {
        @Override
        void build(Block centre, int ticks) {
            centre.getWorld().spawnParticle(Particle.ELECTRIC_SPARK, heart(centre), ticks / 2, 0.6, 0.8, 0.6, 0.1);
        }

        @Override
        void succeed(Rite rite, Block centre) {
            World world = centre.getWorld();
            Location heart = heart(centre);
            // Only the light and sound of a strike, so nobody who did everything right gets hurt.
            world.strikeLightningEffect(centre.getLocation().add(0.5, 1, 0.5));
            for (Item item : world.getNearbyEntitiesByType(Item.class, heart, 16)) {
                Vector path = heart.toVector().subtract(item.getLocation().toVector());
                item.setVelocity(path.multiply(0.15).add(new Vector(0, 0.25, 0)));
            }
        }

        @Override
        void fail(RiteManager manager, Rite rite, Block centre, List<LivingEntity> circle) {
            if (!circle.isEmpty()) {
                manager.strike(circle.get(ThreadLocalRandom.current().nextInt(circle.size())).getLocation());
            }
            centre.getWorld().playSound(heart(centre), Sound.ENTITY_GENERIC_EXPLODE, 1.5f, 0.7f);
        }
    },

    /** Every candle lights again by itself. Broken, they all go out and take everyone's sight with them. */
    CANDLES("The dark looks back, and you see it.") {
        @Override
        void build(Block centre, int ticks) {
            centre.getWorld().spawnParticle(Particle.SMOKE, heart(centre), ticks / 4, 0.4, 0.5, 0.4, 0.01);
            if (ticks % 20 == 0) {
                centre.getWorld().playSound(heart(centre), Sound.ENTITY_WARDEN_HEARTBEAT, 1.5f, 0.8f);
            }
        }

        @Override
        void succeed(Rite rite, Block centre) {
            World world = centre.getWorld();
            Candles.setAll(centre, rite.altar().radius(), true);
            for (Point point : Point.values()) {
                Location flame = point.from(centre, rite.altar().radius()).getLocation().add(0.5, 0.8, 0.5);
                world.spawnParticle(Particle.FLAME, flame, 25, 0.1, 0.2, 0.1, 0.04);
            }
            world.spawnParticle(Particle.END_ROD, heart(centre), 40, 0.3, 0.5, 0.3, 0.08);
            world.playSound(heart(centre), Sound.ITEM_FIRECHARGE_USE, 1.5f, 0.8f);
            world.playSound(heart(centre), Sound.BLOCK_BEACON_POWER_SELECT, 1.5f, 1.4f);
        }

        @Override
        void fail(RiteManager manager, Rite rite, Block centre, List<LivingEntity> circle) {
            Candles.setAll(centre, rite.altar().radius(), false);
            for (LivingEntity entity : circle) {
                entity.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 400, 0));
            }
            centre.getWorld().playSound(heart(centre), Sound.BLOCK_CANDLE_EXTINGUISH, 1.5f, 0.6f);
            centre.getWorld().playSound(heart(centre), Sound.ENTITY_WARDEN_NEARBY_CLOSEST, 1.5f, 0.7f);
        }
    };

    private final String words;

    Answer(String words) {
        this.words = words;
    }

    String words() {
        return words;
    }

    private static Location heart(Block centre) {
        return centre.getLocation().add(0.5, 1.6, 0.5);
    }

    /** Runs while everyone waits for the answer. */
    abstract void build(Block centre, int ticks);

    abstract void succeed(Rite rite, Block centre);

    /** Takes everyone still near the circle, villagers included. */
    abstract void fail(RiteManager manager, Rite rite, Block centre, List<LivingEntity> circle);
}
