package com.drewburr.rites.page;

import com.drewburr.rites.rite.Checklist;
import com.drewburr.rites.rite.Guide;
import com.drewburr.rites.rite.Point;
import com.drewburr.rites.rite.Relics;
import com.drewburr.rites.show.Stage;
import com.drewburr.rites.show.Style;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.LootGenerateEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BookMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

/** Hides torn pages in chests, and lets players read them on a lectern. */
public final class ReadingManager implements Listener {
    private static final String TOO_BRIGHT = "It is too bright here. The flames need darkness.";
    /** Clients repeat a click every 4 ticks while the button is held. */
    private static final int HELD_CLICK_TICKS = 8;

    private record Click(Block block, int tick) {}

    private final JavaPlugin plugin;
    private final Relics relics;
    private final Stage stage;
    private final Supplier<Map<String, Guide>> guides;
    private final NamespacedKey pageKey;
    private final Map<Block, Reading> readings = new HashMap<>();
    private final Map<UUID, Click> clicks = new HashMap<>();
    private Map<String, TornPage> pages = Map.of();

    public ReadingManager(JavaPlugin plugin, Relics relics, Stage stage, Supplier<Map<String, Guide>> guides) {
        this.stage = stage;
        this.plugin = plugin;
        this.relics = relics;
        this.guides = guides;
        this.pageKey = new NamespacedKey(plugin, "torn_page");
        relics.keepGiftsWhere(block -> block.getType() == Material.LECTERN);
        plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, 1, Reading.PERIOD);
    }

    public void setPages(Map<String, TornPage> loaded) {
        pages = loaded;
    }

    /** The page about this rite, or null if there is none. */
    public ItemStack page(String rite) {
        return pages.containsKey(rite) ? pages.get(rite).write(pageKey) : null;
    }

    public Map<String, TornPage> pages() {
        return pages;
    }

    /** The reading under way on this lectern, or null. */
    public Reading reading(Block lectern) {
        return readings.get(lectern);
    }

    public void cancelAll() {
        readings.values().forEach(Reading::cancel);
        readings.clear();
    }

    Relics relics() {
        return relics;
    }

    Stage stage() {
        return stage;
    }

    void whisper(Player player, String message) {
        player.sendActionBar(Component.text(message, NamedTextColor.GRAY, TextDecoration.ITALIC));
    }

    private void tick() {
        List.copyOf(readings.values()).forEach(Reading::tick);
        readings.values().removeIf(Reading::isOver);
    }

    /** Which rite this page is about, or null if it is no page. */
    private String riteOf(ItemStack item) {
        return item.isEmpty() ? null : item.getPersistentDataContainer().get(pageKey, PersistentDataType.STRING);
    }

    @EventHandler(ignoreCancelled = true)
    public void onLoot(LootGenerateEvent event) {
        NamespacedKey place = event.getLootTable().getKey();
        for (TornPage page : pages.values()) {
            if (page.places().contains(place) && guides.get().containsKey(page.rite()) && ThreadLocalRandom.current().nextDouble() < page.chance()) {
                event.getLoot().add(page.write(pageKey));
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent event) {
        Block block = event.getClickedBlock();
        Player player = event.getPlayer();
        if (block == null || event.getAction() != Action.RIGHT_CLICK_BLOCK || event.useInteractedBlock() == Event.Result.DENY
                || player.getGameMode() == GameMode.SPECTATOR) {
            return;
        }
        boolean mainHand = event.getHand() == EquipmentSlot.HAND;
        for (Map.Entry<Block, Reading> entry : readings.entrySet()) {
            if (entry.getValue().isOver()) {
                continue;
            }
            boolean isLectern = block.equals(entry.getKey());
            for (Point point : Point.values()) {
                if (block.equals(ReadingAltar.candle(entry.getKey(), point))) {
                    event.setCancelled(true);
                    if (mainHand && player.equals(entry.getValue().reader()) && !isHeld(player, block)) {
                        entry.getValue().onTouch(point);
                    }
                    return;
                }
            }
            if (isLectern) {
                event.setCancelled(true);
                return;
            }
        }
        if (block.getType() == Material.LECTERN && onLectern(player, block, mainHand)) {
            event.setCancelled(true);
        }
    }

    /** Lays a page on a lectern, or takes it back. Returns whether the click was used. */
    private boolean onLectern(Player player, Block lectern, boolean mainHand) {
        ItemDisplay lying = relics.giftOn(lectern);
        ItemStack held = player.getInventory().getItemInMainHand();
        String rite = riteOf(held);
        if (!mainHand) {
            return lying != null || rite != null;
        }
        if (lying == null && rite == null) {
            return false;
        }
        // Laying a page can empty the hand, so without this a held button would take it straight back.
        if (isHeld(player, lectern)) {
            return true;
        }
        if (lying != null) {
            if (held.isEmpty()) {
                relics.giveBack(lying, player);
                sound(lectern, 1);
            } else if (held.getType() == Material.WRITABLE_BOOK) {
                begin(player, lectern, lying);
            } else {
                whisper(player, "Use a Book and Quill to write it down, or take the page with an empty hand.");
            }
            return true;
        }
        List<String> problems = ReadingAltar.findProblems(lectern);
        if (!problems.isEmpty()) {
            if (!ReadingAltar.isBegun(lectern)) {
                // On a lectern that is just a lectern, a page can be read like any book.
                whisper(player, problems.getFirst());
                return false;
            }
            if (!ReadingAltar.isDark(lectern)) {
                problems.add(TOO_BRIGHT);
            }
            Checklist.tell(player, "The reading", problems);
            return true;
        }
        if (!guides.get().containsKey(rite)) {
            whisper(player, "The words mean nothing anymore.");
            return true;
        }
        relics.layGift(lectern, held.asQuantity(1));
        player.getInventory().setItemInMainHand(held.getAmount() == 1 ? null : held.asQuantity(held.getAmount() - 1));
        sound(lectern, 0.7f);
        whisper(player, ReadingAltar.isDark(lectern) ? "Now use a Book and Quill on it." : TOO_BRIGHT);
        return true;
    }

    /** Whether this click is only a repeat of the last one, from a button that is still down. */
    private boolean isHeld(Player player, Block block) {
        int now = plugin.getServer().getCurrentTick();
        Click last = clicks.put(player.getUniqueId(), new Click(block, now));
        return last != null && last.block().equals(block) && now - last.tick() < HELD_CLICK_TICKS;
    }

    private static void sound(Block lectern, float pitch) {
        lectern.getWorld().playSound(lectern.getLocation(), Sound.ITEM_BOOK_PUT, 1, pitch);
    }

    /** Begins a reading with the Book and Quill in this player's hand, if everything is right. */
    private void begin(Player player, Block lectern, ItemDisplay page) {
        Guide guide = guides.get().get(riteOf(page.getItemStack()));
        List<String> problems = ReadingAltar.findProblems(lectern);
        ItemStack held = player.getInventory().getItemInMainHand();
        if (!problems.isEmpty()) {
            Checklist.tell(player, "The reading", problems);
        } else if (guide == null) {
            whisper(player, "The words mean nothing anymore.");
        } else if (!ReadingAltar.isDark(lectern)) {
            whisper(player, TOO_BRIGHT);
        } else if (held.getItemMeta() instanceof BookMeta meta && meta.hasPages()) {
            whisper(player, "There is writing in that book already.");
        } else {
            ItemStack quill = held.asQuantity(1);
            player.getInventory().setItemInMainHand(held.getAmount() == 1 ? null : held.asQuantity(held.getAmount() - 1));
            Reading opened = new Reading(this, lectern, player, page, quill, guide.book(),
                    stage.begin(Style.WORDS, riteOf(page.getItemStack()), guide.name(), lectern, ReadingAltar.RADIUS));
            readings.put(lectern, opened);
            opened.open();
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        clicks.remove(event.getPlayer().getUniqueId());
    }
}
