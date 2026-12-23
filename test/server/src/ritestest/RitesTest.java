package ritestest;

import com.destroystokyo.paper.entity.villager.Reputation;
import com.destroystokyo.paper.entity.villager.ReputationType;
import com.drewburr.rites.RitesPlugin;
import com.drewburr.rites.enchant.Magnet;
import com.drewburr.rites.rite.AltarShape;
import com.drewburr.rites.rite.Condition;
import com.drewburr.rites.rite.Point;
import com.drewburr.rites.rite.Rite;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import io.papermc.paper.registry.TypedKey;
import io.papermc.paper.registry.keys.tags.EnchantmentTagKeys;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.entity.Witch;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BookMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Vector;

/** Performs rites on a live server and writes the outcome to results.txt. */
public final class RitesTest extends JavaPlugin implements Listener {
    private static final Material[] GIFTS = {Material.IRON_BLOCK, Material.COPPER_BLOCK, Material.GOLD_BLOCK, Material.REDSTONE_BLOCK};
    private static final int[] AMOUNTS = {16, 16, 8, 16};

    private final List<String> results = new ArrayList<>();
    private final List<FakePlayer> players = new ArrayList<>();
    private RitesPlugin rites;
    private World world;
    private Block centre;
    private FakePlayer ann;

    @Override
    public void onEnable() {
        Bukkit.getPluginManager().registerEvents(this, this);
        // Everything in a rite is counted in ticks, so a faster clock changes nothing but the wait.
        String rate = System.getenv("TICK_RATE");
        Bukkit.getServerTickManager().setTickRate(rate == null ? 200 : Float.parseFloat(rate));
        rites = (RitesPlugin) Bukkit.getPluginManager().getPlugin("Rites");
        Bukkit.getScheduler().runTaskTimer(this, () -> players.forEach(FakePlayer::tick), 1, 1);
        Bukkit.getScheduler().runTaskLater(this, () -> new Thread(this::runAll, "rites-test").start(), 40);
    }

    /** A stormy night brings monsters, and they have no respect for rituals. */
    @EventHandler
    public void onSpawn(CreatureSpawnEvent event) {
        event.setCancelled(event.getSpawnReason() == CreatureSpawnEvent.SpawnReason.NATURAL);
    }

    private void runAll() {
        Path marker = Path.of("second-boot");
        try {
            sync(() -> {
                world = Bukkit.getWorlds().getFirst();
                centre = world.getBlockAt(8, -60, 8);
                world.addPluginChunkTicket(0, 0, this);
                ann = join("Ann");
                return null;
            });
            pause(40);
            if (Files.exists(marker)) {
                scenario("gear survives a restart", this::afterRestart);
            } else {
                fresh("conditions", this::conditions);
                fresh("magnet is only available from rites", this::sources);
                fresh("a quiet sky refuses the rite", this::quietSky);
                fresh("a client's click lays gear", this::clientClick);
                fresh("a held click lays gear once", this::heldLay);
                fresh("a held click takes gear once", this::heldTake);
                fresh("a held click on the bell rings once", this::heldBell);
                fresh("a click never leaves the client guessing about armor", this::noGhostArmor);
                fresh("a chestplate goes from I to II while another is worn", this::twoChestplates);
                fresh("the altar names what is wrong", this::altarProblems);
                fresh("commands list the rites", this::commands);
                fresh("the book explains the rite", this::book);
                fresh("solo rite", this::solo);
                fresh("second performance reaches level II", this::levelTwo);
                fresh("holding the button is no mistake", this::heldButton);
                fresh("magnet pulls items", this::magnet);
                fresh("too much gear alone", this::tooMuchGear);
                fresh("wrong order breaks the rite", this::wrongOrder);
                fresh("walking backwards breaks the rite", this::backwards);
                fresh("bell out of turn breaks the rite", this::earlyBell);
                fresh("the storm ending breaks the rite", this::stormEnds);
                fresh("running out of time breaks the rite", this::timeout);
                fresh("two helpers, two items", this::group);
                fresh("a helper leaving breaks the rite", this::helperLeaves);
                fresh("four villagers, three items", this::villagers);
                fresh("strangers and wrong trades don't help", this::unwillingVillagers);
                fresh("breaking the altar drops the gear", this::brokenAltar);
                fresh("reload mid-rite returns the offerings", this::reload);
                fresh("nitwit wanders and is fetched", this::nitwit);
                // Never filtered out, because the second boot depends on it.
                reset();
                scenario("lay gear before a restart", this::beforeRestart);
                Files.writeString(marker, "");
            }
        } catch (Exception e) {
            results.add("FAIL harness: " + e);
            getSLF4JLogger().error("harness", e);
        }
        try {
            Files.write(Path.of("results.txt"), results);
        } catch (java.io.IOException e) {
            getSLF4JLogger().error("results", e);
        }
        Bukkit.getScheduler().runTask(this, Bukkit::shutdown);
    }

    // Scenarios

    private void conditions() throws Exception {
        AltarShape shape = rite().altar();
        sync(() -> {
            world.setFullTime(18000);
            check(met("night", shape) && !met("day", shape), "18000 is night");
            check(met("moon:full_moon", shape) && !met("moon:new_moon", shape), "day 0 is a full moon");
            world.setFullTime(4 * 24000 + 18000);
            check(met("moon:new_moon", shape), "day 4 is a new moon");
            world.setFullTime(4 * 24000 + 6000);
            check(!met("night", shape) && met("day", shape), "6000 is day");
            String biome = centre.getBiome().getKey().toString();
            check(met("biome:" + biome, shape) && !met("biome:minecraft:desert", shape), "biome " + biome);
            check(met("biome:minecraft:desert|#minecraft:is_overworld", shape), "biome tag");
            check(met("open-sky", shape), "open sky");
            centre.getRelative(0, 10, 0).setType(Material.STONE);
            check(!met("open-sky", shape), "covered sky");
            centre.getRelative(0, 10, 0).setType(Material.AIR);
            check(met("darkness:8", shape), "dark");
            centre.getRelative(6, 0, 0).setType(Material.TORCH);
            return null;
        });
        pause(10);
        sync(() -> {
            check(!met("darkness:8", shape), "torch intrudes");
            centre.getRelative(6, 0, 0).setType(Material.AIR);
            for (String bad : List.of("tuesday", "moon:cheese", "biome:minecraft:nowhere", "darkness:x", "moon:")) {
                boolean accepted = true;
                try {
                    Condition.parse(bad);
                } catch (IllegalArgumentException expected) {
                    accepted = false;
                }
                check(!accepted, "accepted bad condition " + bad);
            }
            return null;
        });
    }

    private void sources() throws Exception {
        sync(() -> {
            var registry = RegistryAccess.registryAccess().getRegistry(RegistryKey.ENCHANTMENT);
            var key = TypedKey.create(RegistryKey.ENCHANTMENT, Magnet.get().getKey());
            for (var tag : List.of(EnchantmentTagKeys.IN_ENCHANTING_TABLE, EnchantmentTagKeys.ON_RANDOM_LOOT, EnchantmentTagKeys.TRADEABLE)) {
                check(!registry.getTag(tag).contains(key), "magnet is in " + tag.key());
            }
            check(Magnet.get().canEnchantItem(new ItemStack(Material.DIAMOND_BOOTS)), "should fit boots");
            check(!Magnet.get().canEnchantItem(new ItemStack(Material.DIAMOND_SWORD)), "shouldn't fit a sword");
            return null;
        });
    }

    private void quietSky() throws Exception {
        weather(false);
        sync(() -> {
            ann.clearReceived();
            return null;
        });
        lay(ann, Material.DIAMOND_HELMET);
        whispered("The ritual is not ready.");
        bell(ann);
        whispered("The ritual is not ready.");
        gift(ann, 0, 64);
        check(displays() == 1 && gear().size() == 1, "only the gear should be on the altar");
    }

    private void clientClick() throws Exception {
        pause(20);
        hand(ann, new ItemStack(Material.DIAMOND_HELMET));
        clientClicks(1);
        check(gear().size() == 1, "gear should be on the altar");
        pause(20);
        clientClicks(1);
        check(gear().isEmpty() && held(ann).getType() == Material.DIAMOND_HELMET, "a second click should take it back");
    }

    /** Clients repeat a click every four ticks while the button is held. */
    private void heldLay() throws Exception {
        pause(20);
        hand(ann, new ItemStack(Material.DIAMOND_HELMET));
        clientClicks(2);
        check(gear().size() == 1, "gear should still be on the altar after 2 clicks");
        clientClicks(4);
        check(gear().size() == 1, "gear should still be on the altar after 6 clicks");
    }

    private void clientClicks(int times) throws Exception {
        for (int i = 0; i < times; i++) {
            sync(() -> {
                ann.clickLikeAClient(centre);
                return null;
            });
            pause(4);
        }
    }

    private void heldTake() throws Exception {
        lay(ann, Material.DIAMOND_HELMET);
        pause(20);
        clientClicks(4);
        check(gear().isEmpty() && held(ann).getType() == Material.DIAMOND_HELMET, "the helmet should stay in hand");
    }

    private void heldBell() throws Exception {
        lay(ann, Material.DIAMOND_HELMET);
        for (int i = 0; i < 5; i++) {
            bell(ann);
        }
        gift(ann, 0, 64);
        check(displays() == 2, "the rite should have begun and still be going");
    }

    /** A client assumes that clicking with armor swaps it with what is worn, unless the server says otherwise. */
    private void noGhostArmor() throws Exception {
        int chestSlot = 6;
        pause(20);
        sync(() -> {
            ann.bukkit.getInventory().setChestplate(magnetic(Material.DIAMOND_CHESTPLATE, 1));
            return null;
        });
        hand(ann, new ItemStack(Material.DIAMOND_CHESTPLATE));
        pause(5);
        sync(() -> {
            ann.clearReceived();
            ann.clickLikeAClient(centre);
            return null;
        });
        pause(3);
        check(level(gear().getFirst()) == 0, "the held chestplate should be laid, not the worn one");
        check(sync(() -> level(ann.bukkit.getInventory().getChestplate())) == 1, "the worn chestplate should stay on");
        check(sync(() -> ann.wasToldAboutSlot(chestSlot)), "the client was not told what is worn");
    }

    private void twoChestplates() throws Exception {
        pause(20);
        sync(() -> {
            ann.bukkit.getInventory().setChestplate(new ItemStack(Material.DIAMOND_CHESTPLATE));
            return null;
        });
        hand(ann, new ItemStack(Material.DIAMOND_CHESTPLATE));
        for (int expected = 1; expected <= 2; expected++) {
            clientClicks(1);
            check(gear().size() == 1, "chestplate should be laid");
            perform(ann, 1);
            hand(ann, null);
            pause(10);
            clientClicks(1);
            pause(10);
            ItemStack back = held(ann);
            check(level(back) == expected, "expected level " + expected + ", got " + back);
        }
    }

    private void altarProblems() throws Exception {
        AltarShape shape = rite().altar();
        sync(() -> {
            check(shape.findProblem(centre) == null, "should be complete");
            pedestal(1).getRelative(0, -1, 0).setType(Material.STONE);
            check(shape.findProblem(centre).contains("east pedestal does not stand on iron block"), shape.findProblem(centre));
            pedestal(0).setType(Material.AIR);
            check(shape.findProblem(centre).contains("north pedestal is missing"), shape.findProblem(centre));
            pedestal(0).setType(Material.CHISELED_COPPER);
            pedestal(1).getRelative(0, -1, 0).setType(Material.IRON_BLOCK);
            centre.getRelative(1, 0, 1).setType(Material.AIR);
            check(shape.findProblem(centre).contains("no bell"), shape.findProblem(centre));
            return null;
        });
        lay(ann, Material.DIAMOND_HELMET);
        check(displays() == 0 && held(ann).getType() == Material.DIAMOND_HELMET, "an unfinished altar should not take gear");
    }

    private void commands() throws Exception {
        for (String command : List.of("rites", "rites about", "rites about calling")) {
            List<String> lines = new ArrayList<>();
            sync(() -> Bukkit.dispatchCommand(Bukkit.createCommandSender(message -> lines.add(
                    PlainTextComponentSerializer.plainText().serialize(message))), command));
            check(lines.size() > 1 && lines.toString().contains("The Calling"), command + " said " + lines);
        }
    }

    private void book() throws Exception {
        sync(() -> {
            ann.bukkit.setOp(true);
            return Bukkit.dispatchCommand(ann.bukkit, "rites book");
        });
        ItemStack book = held(ann);
        sync(() -> {
            ann.bukkit.setOp(false);
            return null;
        });
        check(book.getType() == Material.WRITTEN_BOOK, "should hold a book, got " + book);
        BookMeta meta = (BookMeta) book.getItemMeta();
        StringBuilder text = new StringBuilder();
        for (int i = 1; i <= meta.getPageCount(); i++) {
            String page = PlainTextComponentSerializer.plainText().serialize(meta.page(i));
            getSLF4JLogger().info("BOOK page {} ({} lines)\n{}", i, lines(page), page);
            check(lines(page) <= 14, "page " + i + " is too long: " + lines(page) + " lines");
            text.append(page).append('\n');
        }
        for (String expected : List.of("Magnet", "Lodestone", "Chiseled Copper", "Iron Block", "thunderstorm", "North: 16 Iron Block",
                "West: 16 Redstone Block", "3 laps", "ring the Bell")) {
            check(text.toString().contains(expected), "the book should mention " + expected);
        }
    }

    /** Lines a page takes at 18 characters, a little less than the client usually fits. */
    private static int lines(String page) {
        int lines = 0;
        for (String paragraph : page.split("\n", -1)) {
            int width = 0;
            lines++;
            for (String word : paragraph.split(" ")) {
                if (width > 0 && width + 1 + word.length() > 18) {
                    lines++;
                    width = 0;
                }
                width += word.length() + (width > 0 ? 1 : 0);
            }
        }
        return lines;
    }

    private void solo() throws Exception {
        lay(ann, Material.DIAMOND_HELMET);
        bell(ann);
        gifts(ann, 1);
        check(displays() == 5, "expected 5 displays, got " + displays());
        walk(ann, 3, 1);
        stand(ann, 0, -1.6);
        bell(ann);
        pause(80);
        check(level(gear().getFirst()) == 1, "helmet should have Magnet I");
        check(displays() == 1, "offerings should be gone");
        hand(ann, null);
        click(ann, centre);
        ItemStack back = held(ann);
        check(back.getType() == Material.DIAMOND_HELMET && level(back) == 1, "should get the helmet back, got " + back);
        check(sync(() -> ann.bukkit.getHealth()) == 20, "success should not hurt");
    }

    private void levelTwo() throws Exception {
        hand(ann, magnetic(Material.IRON_BOOTS, 1));
        click(ann, centre);
        perform(ann, 1);
        check(level(gear().getFirst()) == 2, "boots should have Magnet II");
        sync(() -> {
            ann.clearReceived();
            return null;
        });
        hand(ann, magnetic(Material.IRON_BOOTS, 3));
        click(ann, centre);
        whispered("This piece is already at its full strength.");
        check(gear().size() == 1, "level III gear should be refused");
    }

    private void heldButton() throws Exception {
        lay(ann, Material.DIAMOND_HELMET);
        bell(ann);
        gift(ann, 0, 64);
        for (int i = 0; i < 3; i++) {
            click(ann, pedestal(0));
        }
        check(held(ann).getAmount() == 48, "should be charged once");
        check(displays() == 2, "the rite should go on");
    }

    private void magnet() throws Exception {
        sync(() -> {
            ann.bukkit.getInventory().setHelmet(magnetic(Material.DIAMOND_HELMET, 1));
            ann.bukkit.teleport(at(0, 12));
            ann.bukkit.setSneaking(true);
            drop(Material.DIAMOND, 3, 12);
            drop(Material.EMERALD, 8, 12);
            return null;
        });
        pause(40);
        check(count(Material.DIAMOND) == 0, "sneaking should switch it off");
        sync(() -> {
            ann.bukkit.setSneaking(false);
            return null;
        });
        pause(40);
        check(count(Material.DIAMOND) == 1, "should pull the diamond");
        check(count(Material.EMERALD) == 0, "should not reach the emerald");
        sync(() -> {
            for (int i = 0; i < 36; i++) {
                ann.bukkit.getInventory().setItem(i, new ItemStack(Material.STONE_SWORD));
            }
            drop(Material.GOLD_INGOT, 3, 12);
            return null;
        });
        pause(30);
        Location rest = sync(() -> world.getEntitiesByClass(Item.class).stream()
                .filter(item -> item.getItemStack().getType() == Material.GOLD_INGOT).findFirst().orElseThrow().getLocation());
        check(rest.distance(at(3, 12)) < 1, "a full inventory should not pull");
    }

    private void tooMuchGear() throws Exception {
        lay(ann, Material.DIAMOND_HELMET);
        lay(ann, Material.DIAMOND_BOOTS);
        check(gear().size() == 2, "two pieces should fit");
        bell(ann);
        gift(ann, 0, 64);
        check(displays() == 2, "the rite should not have begun");
    }

    private void wrongOrder() throws Exception {
        lay(ann, Material.DIAMOND_HELMET);
        bell(ann);
        gift(ann, 0, 64);
        gift(ann, 2, 64);
        broken(1);
    }

    private void backwards() throws Exception {
        lay(ann, Material.DIAMOND_HELMET);
        bell(ann);
        gifts(ann, 1);
        walk(ann, 1, -1);
        broken(1);
    }

    private void earlyBell() throws Exception {
        lay(ann, Material.DIAMOND_HELMET);
        bell(ann);
        gift(ann, 0, 16);
        pause(10);
        bell(ann);
        broken(1);
    }

    private void stormEnds() throws Exception {
        lay(ann, Material.DIAMOND_HELMET);
        bell(ann);
        gift(ann, 0, 16);
        weather(false);
        pause(25);
        broken(1);
    }

    private void timeout() throws Exception {
        lay(ann, Material.DIAMOND_HELMET);
        bell(ann);
        pause(560);
        gift(ann, 0, 16);
        check(displays() == 2, "should still be going at 28 seconds");
        pause(560);
        check(displays() == 2, "each offering should reset the clock");
        pause(60);
        broken(1);
    }

    private void group() throws Exception {
        FakePlayer ben = join("Ben");
        FakePlayer cat = join("Cat");
        lay(ann, Material.DIAMOND_HELMET);
        lay(ann, Material.DIAMOND_BOOTS);
        stand(ben, 0, -3.2);
        stand(cat, 3.2, 0);
        bell(ann);
        gift(ann, 0, 64);
        check(displays() == 2, "the caller can't give for Ben");
        gift(ben, 0, 64);
        gift(cat, 1, 64);
        gift(ann, 2, 64);
        gift(ann, 3, 64);
        check(held(ben).getAmount() == 40, "two items should cost 24");
        walk(ann, 3, 1);
        stand(ann, 0, -1.6);
        bell(ann);
        pause(70);
        check(displays() == 6, "Ben and Cat haven't stepped in yet");
        stand(ben, 1.6, 0);
        stand(cat, -1.6, 0);
        bell(ann);
        pause(80);
        check(gear().size() == 2 && gear().stream().allMatch(item -> level(item) == 1), "both pieces should have Magnet I");
    }

    private void helperLeaves() throws Exception {
        FakePlayer ben = join("Ben");
        lay(ann, Material.DIAMOND_HELMET);
        stand(ben, 0, -3.2);
        bell(ann);
        gift(ben, 0, 16);
        stand(ben, 0, 40);
        pause(5);
        broken(1);
    }

    private void villagers() throws Exception {
        List<Villager> circle = List.of(villager(0, Villager.Profession.TOOLSMITH, true), villager(1, Villager.Profession.MASON, true),
                villager(2, Villager.Profession.CLERIC, true), villager(3, Villager.Profession.LIBRARIAN, true));
        pause(5);
        lay(ann, Material.DIAMOND_HELMET);
        lay(ann, Material.DIAMOND_BOOTS);
        lay(ann, Material.DIAMOND_LEGGINGS);
        bell(ann);
        check(sync(() -> circle.stream().noneMatch(Villager::isAware)), "villagers should be held");
        gifts(ann, 3);
        walk(ann, 3, 1);
        stand(ann, 0, -1.6);
        pause(40);
        bell(ann);
        pause(80);
        check(gear().size() == 3 && gear().stream().allMatch(item -> level(item) == 1), "all three should have Magnet I");
        check(sync(() -> circle.stream().allMatch(v -> v.isValid() && v.isAware())), "villagers should be free and unharmed");

        sync(() -> {
            world.getEntitiesByClass(ItemDisplay.class).forEach(Entity::remove);
            for (Point point : Point.values()) {
                circle.get(point.ordinal()).teleport(point.standing(centre, 3));
            }
            ann.bukkit.setHealth(20);
            return null;
        });
        lay(ann, Material.DIAMOND_HELMET);
        bell(ann);
        gift(ann, 1, 64);
        pause(20);
        check(gear().size() == 1, "gear should survive");
        check(sync(() -> ann.bukkit.getHealth() < 20 || !world.getEntitiesByClass(Witch.class).isEmpty()), "somebody should be struck");
        check(sync(() -> circle.stream().filter(Entity::isValid).allMatch(Villager::isAware)), "survivors should be free");
    }

    private void unwillingVillagers() throws Exception {
        villager(0, Villager.Profession.TOOLSMITH, false);
        villager(1, Villager.Profession.FARMER, true);
        villager(2, Villager.Profession.CLERIC, true);
        pause(5);
        lay(ann, Material.DIAMOND_HELMET);
        lay(ann, Material.DIAMOND_BOOTS);
        bell(ann);
        gift(ann, 0, 64);
        check(displays() == 2, "one willing villager is not enough for two items");
    }

    private void nitwit() throws Exception {
        sync(() -> {
            rites.getConfig().set("rites.calling.failure.nitwit-wander-chance", 1.0);
            rites.saveConfig();
            rites.reload();
            return null;
        });
        Villager fool = villager(0, Villager.Profession.NITWIT, true);
        pause(5);
        lay(ann, Material.DIAMOND_HELMET);
        bell(ann);
        gift(ann, 0, 16);
        check(sync(fool::isAware), "the nitwit should wander");
        for (int i = 1; i < 4; i++) {
            gift(ann, i, 16);
        }
        walk(ann, 3, 1);
        stand(ann, 0, -1.6);
        bell(ann);
        check(displays() == 5, "can't end without the nitwit");
        sync(() -> new PlayerInteractEntityEvent(ann.bukkit, fool, EquipmentSlot.HAND).callEvent());
        check(!sync(fool::isAware), "the nitwit should be fetched");
        pause(120);
        bell(ann);
        pause(80);
        check(level(gear().getFirst()) == 1, "should succeed");
    }

    private void brokenAltar() throws Exception {
        lay(ann, Material.DIAMOND_HELMET);
        sync(() -> {
            centre.setType(Material.AIR);
            return null;
        });
        pause(30);
        check(displays() == 0, "display should be gone");
        check(dropped(Material.DIAMOND_HELMET) + count(Material.DIAMOND_HELMET) == 1, "exactly one helmet should drop");
    }

    private void reload() throws Exception {
        lay(ann, Material.DIAMOND_HELMET);
        bell(ann);
        gift(ann, 0, 16);
        sync(() -> Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "rites reload"));
        sync(() -> Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "rites about calling"));
        check(displays() == 1, "gear should stay on the altar");
        check(dropped(Material.IRON_BLOCK) + count(Material.IRON_BLOCK) == 16, "the iron should drop");
    }

    private void beforeRestart() throws Exception {
        lay(ann, Material.NETHERITE_BOOTS);
        check(gear().size() == 1, "boots should be laid");
    }

    private void afterRestart() throws Exception {
        check(gear().size() == 1, "boots should still be there");
        hand(ann, null);
        click(ann, centre);
        check(held(ann).getType() == Material.NETHERITE_BOOTS, "should get them back");
        check(displays() == 0, "nothing should be left behind");
    }

    // Actions

    private void perform(FakePlayer caller, int items) throws Exception {
        bell(caller);
        gifts(caller, items);
        walk(caller, 3, 1);
        stand(caller, 0, -1.6);
        bell(caller);
        pause(80);
    }

    private void broken(int gearLeft) throws Exception {
        pause(15);
        check(displays() == gearLeft, "offerings should burn and the gear stay, displays: " + displays());
        check(gear().stream().allMatch(item -> level(item) == 0), "gear should be unchanged");
        check(sync(() -> players.stream().anyMatch(player -> player.bukkit.getHealth() < 20)), "somebody should be struck");
        int standing = sync(() -> {
            int count = 0;
            for (int i = 0; i < 4; i++) {
                count += pedestal(i).getType() == Material.CHISELED_COPPER ? 1 : 0;
            }
            return count;
        });
        check(standing == 3, "one pedestal should be destroyed, standing: " + standing);
        check(sync(() -> {
            for (int x = -10; x <= 10; x++) {
                for (int z = -10; z <= 10; z++) {
                    if (centre.getRelative(x, 0, z).getType() == Material.FIRE) {
                        return false;
                    }
                }
            }
            return true;
        }), "nothing should catch fire");
    }

    private void gifts(FakePlayer giver, int items) throws Exception {
        for (int i = 0; i < 4; i++) {
            gift(giver, i, 64);
            int expected = 64 - (int) Math.ceil(AMOUNTS[i] * (1 + (items - 1) * 0.5));
            int left = held(giver).getAmount();
            check(left == expected, GIFTS[i] + ": expected " + expected + " left, got " + left);
        }
    }

    private void gift(FakePlayer giver, int point, int amount) throws Exception {
        hand(giver, new ItemStack(GIFTS[point], amount));
        click(giver, pedestal(point));
        pause(2);
    }

    /** Checks the latest message above Ann's hotbar, and forgets it. */
    private void whispered(String expected) throws Exception {
        // The server sends packets at the end of a tick, not as soon as they are written.
        pause(2);
        List<String> whispers = sync(() -> {
            List<String> heard = ann.whispers();
            ann.clearReceived();
            return heard;
        });
        check(!whispers.isEmpty() && whispers.getLast().equals(expected), "expected \"" + expected + "\", got " + whispers);
    }

    private void lay(FakePlayer player, Material material) throws Exception {
        hand(player, new ItemStack(material));
        click(player, centre);
    }

    private void bell(FakePlayer player) throws Exception {
        click(player, centre.getRelative(1, 0, 1));
        pause(4);
    }

    private void walk(FakePlayer player, double laps, int direction) throws Exception {
        double total = laps * 2 * Math.PI + 0.2;
        for (double angle = 0; angle < total; angle += 0.09) {
            double at = angle * direction;
            stand(player, Math.sin(at) * 2.5, -Math.cos(at) * 2.5);
            pause(1);
        }
        pause(4);
    }

    private void stand(FakePlayer player, double x, double z) throws Exception {
        sync(() -> player.bukkit.teleport(at(x, z)));
    }

    private void hand(FakePlayer player, ItemStack item) throws Exception {
        sync(() -> {
            player.bukkit.getInventory().setItemInMainHand(item);
            return null;
        });
    }

    private void click(FakePlayer player, Block block) throws Exception {
        sync(() -> {
            player.click(block);
            return null;
        });
    }

    // State

    private FakePlayer join(String name) throws Exception {
        return sync(() -> {
            FakePlayer player = new FakePlayer(name, at(0, -2));
            player.bukkit.setGameMode(GameMode.SURVIVAL);
            players.add(player);
            return player;
        });
    }

    private Villager villager(int point, Villager.Profession profession, boolean trusted) throws Exception {
        return sync(() -> world.spawn(Point.values()[point].standing(centre, 3), Villager.class, villager -> {
            villager.setProfession(profession);
            villager.setVillagerLevel(2);
            villager.setVillagerExperience(20);
            if (trusted) {
                Reputation reputation = new Reputation();
                reputation.setReputation(ReputationType.TRADING, 10);
                villager.setReputation(ann.bukkit.getUniqueId(), reputation);
            }
        }));
    }

    private static ItemStack magnetic(Material material, int level) {
        ItemStack item = new ItemStack(material);
        item.addUnsafeEnchantment(Magnet.get(), level);
        return item;
    }

    private void drop(Material material, double x, double z) {
        world.dropItem(at(x, z), new ItemStack(material), item -> item.setPickupDelay(0)).setVelocity(new Vector());
    }

    private int dropped(Material material) throws Exception {
        return sync(() -> world.getEntitiesByClass(Item.class).stream().map(Item::getItemStack)
                .filter(item -> item.getType() == material).mapToInt(ItemStack::getAmount).sum());
    }

    private int count(Material material) throws Exception {
        return sync(() -> ann.bukkit.getInventory().all(material).values().stream().mapToInt(ItemStack::getAmount).sum());
    }

    private ItemStack held(FakePlayer player) throws Exception {
        return sync(() -> player.bukkit.getInventory().getItemInMainHand().clone());
    }

    private Location at(double x, double z) {
        return centre.getLocation().add(0.5 + x, 0, 0.5 + z);
    }

    private Block pedestal(int point) {
        return Point.values()[point].from(centre, 4);
    }

    private Rite rite() {
        return rites.rites().get("calling");
    }

    private boolean met(String spec, AltarShape shape) {
        return Condition.parse(spec).isMet(centre, shape);
    }

    private static int level(ItemStack item) {
        return item.getEnchantmentLevel(Magnet.get());
    }

    private int displays() throws Exception {
        return sync(() -> world.getEntitiesByClass(ItemDisplay.class).size());
    }

    private List<ItemStack> gear() throws Exception {
        return sync(() -> world.getEntitiesByClass(ItemDisplay.class).stream()
                .filter(display -> Math.abs(display.getLocation().getX() - centre.getX() - 0.5) < 0.1
                        && Math.abs(display.getLocation().getZ() - centre.getZ() - 0.5) < 0.1)
                .map(ItemDisplay::getItemStack).toList());
    }

    private void weather(boolean storm) throws Exception {
        sync(() -> {
            world.setStorm(storm);
            world.setThundering(storm);
            world.setWeatherDuration(100000);
            world.setThunderDuration(100000);
            return null;
        });
    }

    private void reset() throws Exception {
        sync(() -> {
            rites.reload();
            for (Entity entity : world.getEntities()) {
                if (!(entity instanceof Player)) {
                    entity.remove();
                }
            }
            for (FakePlayer player : List.copyOf(players)) {
                if (player != ann) {
                    player.leave();
                    players.remove(player);
                }
            }
            centre.setType(Material.LODESTONE);
            centre.getRelative(1, 0, 1).setType(Material.BELL);
            for (int i = 0; i < 4; i++) {
                pedestal(i).setType(Material.CHISELED_COPPER);
                pedestal(i).getRelative(0, -1, 0).setType(Material.IRON_BLOCK);
            }
            ann.bukkit.getInventory().clear();
            ann.bukkit.setHealth(20);
            ann.bukkit.setFireTicks(0);
            ann.bukkit.setNoDamageTicks(0);
            ann.bukkit.setSneaking(false);
            ann.bukkit.teleport(at(0, -2));
            return null;
        });
        weather(true);
        pause(25);
    }

    // Plumbing

    private interface Scenario {
        void run() throws Exception;
    }

    private void fresh(String name, Scenario scenario) throws Exception {
        String only = System.getenv("RITES_ONLY");
        if (only != null && !name.matches(only)) {
            return;
        }
        reset();
        scenario(name, scenario);
    }

    private void scenario(String name, Scenario scenario) throws Exception {
        try {
            scenario.run();
            results.add("PASS " + name);
        } catch (AssertionError e) {
            results.add("FAIL " + name + ": " + e.getMessage() + " at line " + e.getStackTrace()[1].getLineNumber());
        }
        getSLF4JLogger().info(results.getLast());
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private <T> T sync(Callable<T> action) throws Exception {
        if (Bukkit.isPrimaryThread()) {
            return action.call();
        }
        try {
            return Bukkit.getScheduler().callSyncMethod(this, action).get();
        } catch (java.util.concurrent.ExecutionException e) {
            if (e.getCause() instanceof AssertionError error) {
                throw error;
            }
            throw e;
        }
    }

    private void pause(int ticks) throws InterruptedException {
        CountDownLatch done = new CountDownLatch(1);
        Bukkit.getScheduler().runTaskLater(this, done::countDown, ticks);
        done.await();
    }
}
