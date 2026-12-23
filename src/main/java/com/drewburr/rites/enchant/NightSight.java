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

/** Sight in the dark, for helmets. Like {@link Magnet}, it can only come from a rite. */
@SuppressWarnings("UnstableApiUsage")
public final class NightSight {
    private static final TypedKey<Enchantment> KEY = EnchantmentKeys.create(Key.key("rites", "night_sight"));

    private NightSight() {}

    public static void register(BootstrapContext context) {
        // See Magnet.register about this constant and Paper 26.4.
        context.getLifecycleManager().registerEventHandler(RegistryEvents.ENCHANTMENT.compose(), event ->
                event.registry().register(KEY, entry -> entry
                        .description(Component.text("Night Sight"))
                        .supportedItems(event.getOrCreateTag(ItemTypeTagKeys.ENCHANTABLE_HEAD_ARMOR))
                        .weight(1)
                        .maxLevel(1)
                        .anvilCost(8)
                        .minimumCost(EnchantmentCost.of(25, 0))
                        .maximumCost(EnchantmentCost.of(75, 0))
                        .activeSlots(EquipmentSlotGroup.HEAD)));
    }

    public static Enchantment get() {
        return RegistryAccess.registryAccess().getRegistry(RegistryKey.ENCHANTMENT).getOrThrow(KEY);
    }
}
