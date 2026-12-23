package com.drewburr.rites.enchant;

import io.papermc.paper.plugin.bootstrap.BootstrapContext;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import io.papermc.paper.registry.TypedKey;
import io.papermc.paper.registry.data.EnchantmentRegistryEntry.EnchantmentCost;
import io.papermc.paper.registry.event.RegistryEvents;
import io.papermc.paper.registry.keys.EnchantmentKeys;
import io.papermc.paper.registry.keys.tags.ItemTypeTagKeys;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.NamespacedKey;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

/** Gear that stays with the one it is bound to when they die. Like {@link Magnet}, it can only come from a rite. */
@SuppressWarnings("UnstableApiUsage")
public final class Soulbound implements Listener {
    private static final TypedKey<Enchantment> KEY = EnchantmentKeys.create(Key.key("rites", "soulbound"));
    private static final NamespacedKey OWNER = new NamespacedKey("rites", "bound_to");
    private static final String BOUND_TO = "Bound to ";

    public static void register(BootstrapContext context) {
        // See Magnet.register about this constant and Paper 26.4.
        context.getLifecycleManager().registerEventHandler(RegistryEvents.ENCHANTMENT.compose(), event ->
                event.registry().register(KEY, entry -> entry
                        .description(Component.text("Soulbound"))
                        .supportedItems(event.getOrCreateTag(ItemTypeTagKeys.ENCHANTABLE_DURABILITY))
                        .weight(1)
                        .maxLevel(1)
                        .anvilCost(8)
                        .minimumCost(EnchantmentCost.of(25, 0))
                        .maximumCost(EnchantmentCost.of(75, 0))
                        .activeSlots(EquipmentSlotGroup.ANY)));
    }

    public static Enchantment get() {
        return RegistryAccess.registryAccess().getRegistry(RegistryKey.ENCHANTMENT).getOrThrow(KEY);
    }

    /** Binds a piece to someone, and to nobody else. */
    public static void bind(ItemStack item, Player owner) {
        item.addUnsafeEnchantment(get(), 1);
        item.editMeta(meta -> {
            meta.getPersistentDataContainer().set(OWNER, PersistentDataType.STRING, owner.getUniqueId().toString());
            List<Component> lore = meta.hasLore() ? new ArrayList<>(meta.lore()) : new ArrayList<>();
            lore.removeIf(line -> PlainTextComponentSerializer.plainText().serialize(line).startsWith(BOUND_TO));
            lore.add(Component.text(BOUND_TO + owner.getName(), NamedTextColor.DARK_AQUA, TextDecoration.ITALIC));
            meta.lore(lore);
        });
    }

    /** Someone else can carry a bound piece, but it doesn't know them. */
    public static boolean isBoundTo(ItemStack item, UUID player) {
        return item != null && !item.isEmpty() && item.getEnchantmentLevel(get()) > 0
                && player.toString().equals(item.getPersistentDataContainer().get(OWNER, PersistentDataType.STRING));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent event) {
        if (event.getKeepInventory()) {
            return;
        }
        event.getDrops().removeIf(item -> {
            boolean stays = isBoundTo(item, event.getEntity().getUniqueId());
            if (stays) {
                event.getItemsToKeep().add(item);
            }
            return stays;
        });
    }
}
