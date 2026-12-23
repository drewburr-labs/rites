package com.drewburr.rites.enchant;

import io.papermc.paper.plugin.bootstrap.BootstrapContext;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import io.papermc.paper.registry.TypedKey;
import io.papermc.paper.registry.data.EnchantmentRegistryEntry.EnchantmentCost;
import io.papermc.paper.registry.event.RegistryEvents;
import io.papermc.paper.registry.keys.EnchantmentKeys;
import io.papermc.paper.registry.keys.tags.ItemTypeTagKeys;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.EquipmentSlotGroup;

/**
 * A real enchantment for chestplates, so vanilla clients show it. It is left out of every enchantment tag, which keeps it
 * out of enchanting tables, villager trades and loot: the rite is the only source.
 */
@SuppressWarnings("UnstableApiUsage")
public final class Magnet {
    public static final int MAX_LEVEL = 3;
    private static final TypedKey<Enchantment> KEY = EnchantmentKeys.create(Key.key("rites", "magnet"));

    private Magnet() {}

    public static void register(BootstrapContext context) {
        // Paper 26.4 replaces this constant with RegistryEvents.compose(RegistryKey), which 26.3 doesn't have.
        // Switch when 26.3 support ends, or sooner if a later Paper removes the constant.
        context.getLifecycleManager().registerEventHandler(RegistryEvents.ENCHANTMENT.compose(), event ->
                event.registry().register(KEY, entry -> entry
                        .description(Component.text("Magnet"))
                        .supportedItems(event.getOrCreateTag(ItemTypeTagKeys.ENCHANTABLE_CHEST_ARMOR))
                        .weight(1)
                        .maxLevel(MAX_LEVEL)
                        .anvilCost(8)
                        .minimumCost(EnchantmentCost.of(25, 10))
                        .maximumCost(EnchantmentCost.of(75, 10))
                        .activeSlots(EquipmentSlotGroup.CHEST)));
    }

    public static Enchantment get() {
        return RegistryAccess.registryAccess().getRegistry(RegistryKey.ENCHANTMENT).getOrThrow(KEY);
    }
}
