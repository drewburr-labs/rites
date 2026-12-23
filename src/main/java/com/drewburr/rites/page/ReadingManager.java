package com.drewburr.rites.page;

import com.drewburr.rites.rite.AltarShape;
import com.drewburr.rites.rite.Checklist;
import com.drewburr.rites.rite.Guide;
import com.drewburr.rites.rite.Point;
import com.drewburr.rites.rite.Relics;
import java.util.ArrayList;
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
import org.bukkit.event.block.BellRingEvent;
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
    private final Supplier<Map<String, Guide>> guides;
    private final NamespacedKey pageKey;
    private final Map<Block, Reading> readings = new HashMap<>();
    private final Map<UUID, Click> clicks = new HashMap<>();
    private final Map<UUID, Integer> bellClicks = new HashMap<>();
    private Map<String, TornPage> pages = Map.of();

    public ReadingManager(JavaPlugin plugin, Relics relics, Supplier<Map<String, Guide>> guides) {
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
            } else {
                whisper(player, "A page lies here. Ring the bell, or take it with an empty hand.");
            }
            return true;
        }
        String problem = ReadingAltar.findProblem(lectern);
        if (problem != null) {
            whisper(player, problem);
            // On a lectern that is just a lectern, a page can be read like any book.
            return ReadingAltar.isBegun(lectern);
        }
        if (!guides.get().containsKey(rite)) {
            whisper(player, "The words mean nothing anymore.");
            return true;
        }
        relics.layGift(lectern, held.asQuantity(1));
        player.getInventory().setItemInMainHand(held.getAmount() == 1 ? null : held.asQuantity(held.getAmount() - 1));
        sound(lectern, 0.7f);
        if (!ReadingAltar.isDark(lectern)) {
            whisper(player, TOO_BRIGHT);
        }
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

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBell(BellRingEvent event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        // A held button rings again and again.
        int now = plugin.getServer().getCurrentTick();
        Integer last = bellClicks.put(player.getUniqueId(), now);
        if (last != null && now - last < HELD_CLICK_TICKS) {
            return;
        }
        int reach = AltarShape.BELL_REACH;
        for (int x = -reach; x <= reach; x++) {
            for (int y = -reach; y <= 1; y++) {
                for (int z = -reach; z <= reach; z++) {
                    Block lectern = event.getBlock().getRelative(x, y, z);
                    if (lectern.getType() == Material.LECTERN && ring(player, lectern)) {
                        return;
                    }
                }
            }
        }
        if (riteOf(player.getInventory().getItemInMainHand()) != null) {
            explain(player, event.getBlock());
        }
    }

    /** Tells someone who rings with a page in hand what is missing. */
    private void explain(Player player, Block bell) {
        int reach = AltarShape.BELL_REACH;
        List<String> problems = List.of("No lectern within " + reach + " blocks of the bell.");
        for (int x = -reach; x <= reach; x++) {
            for (int y = -reach; y <= 1; y++) {
                for (int z = -reach; z <= reach; z++) {
                    Block lectern = bell.getRelative(x, y, z);
                    if (lectern.getType() == Material.LECTERN) {
                        problems = new ArrayList<>(ReadingAltar.findProblems(lectern));
                        problems.add("The page belongs on the lectern.");
                        if (!ReadingAltar.isDark(lectern)) {
                            problems.add(TOO_BRIGHT);
                        }
                    }
                }
            }
        }
        Checklist.tell(player, "The reading", problems);
    }

    /** Returns whether the bell was meant for this lectern. */
    private boolean ring(Player player, Block lectern) {
        Reading reading = readings.get(lectern);
        if (reading != null && !reading.isOver()) {
            if (player.equals(reading.reader())) {
                reading.onBell();
            }
            return true;
        }
        ItemDisplay page = relics.giftOn(lectern);
        if (page == null) {
            return false;
        }
        Guide guide = guides.get().get(riteOf(page.getItemStack()));
        String problem = ReadingAltar.findProblem(lectern);
        ItemStack held = player.getInventory().getItemInMainHand();
        if (problem != null) {
            whisper(player, problem);
        } else if (guide == null) {
            whisper(player, "The words mean nothing anymore.");
        } else if (!ReadingAltar.isDark(lectern)) {
            whisper(player, TOO_BRIGHT);
        } else if (held.getType() != Material.WRITABLE_BOOK) {
            whisper(player, "Hold a Book and Quill to write it down.");
        } else if (held.getItemMeta() instanceof BookMeta meta && meta.hasPages()) {
            whisper(player, "There is writing in that book already.");
        } else {
            ItemStack quill = held.asQuantity(1);
            player.getInventory().setItemInMainHand(held.getAmount() == 1 ? null : held.asQuantity(held.getAmount() - 1));
            Reading opened = new Reading(this, lectern, player, page, quill, guide.book());
            readings.put(lectern, opened);
            opened.open();
        }
        return true;
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        clicks.remove(event.getPlayer().getUniqueId());
        bellClicks.remove(event.getPlayer().getUniqueId());
    }
}
