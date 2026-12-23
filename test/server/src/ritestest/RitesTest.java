package ritestest;

import com.destroystokyo.paper.entity.villager.Reputation;
import com.destroystokyo.paper.entity.villager.ReputationType;
import com.drewburr.rites.RitesPlugin;
import com.drewburr.rites.enchant.Magnet;
import com.drewburr.rites.enchant.NightSight;
import com.drewburr.rites.rite.AltarShape;
import com.drewburr.rites.rite.Candles;
import com.drewburr.rites.rite.Condition;
import com.drewburr.rites.rite.Point;
import com.drewburr.rites.rite.Rite;
import io.papermc.paper.configuration.GlobalConfiguration;
import io.papermc.paper.configuration.type.number.IntOr;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import io.papermc.paper.registry.TypedKey;
import io.papermc.paper.registry.keys.tags.EnchantmentTagKeys;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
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
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.weather.LightningStrikeEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BookMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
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
        float ticks = rate == null ? 200 : Float.parseFloat(rate);
        Bukkit.getServerTickManager().setTickRate(ticks);
        // The server limits clicks by the wall clock, so keep that limit in step with the ticks.
        GlobalConfiguration.get().spamLimiter.incomingPacketThreshold = new IntOr.Disabled(OptionalInt.of(Math.round(300 * 20 / ticks)));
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
                fresh("breaking the floor breaks the rite", this::brokenFloor);
                fresh("commands list the rites", this::commands);
                fresh("the book explains the rite", this::book);
                fresh("solo rite", this::solo);
                fresh("second performance reaches level II", this::levelTwo);
                fresh("holding the button is no mistake", this::heldButton);
                fresh("magnet pulls items", this::magnet);
                fresh("one piece at a time", this::tooMuchGear);
                fresh("unrelated gifts are refused", this::unrelatedGift);
                fresh("magnet is only for chestplates", this::onlyChestplates);
                fresh("wrong order breaks the rite", this::wrongOrder);
                fresh("walking backwards breaks the rite", this::backwards);
                fresh("bell out of turn breaks the rite", this::earlyBell);
                fresh("the storm ending breaks the rite", this::stormEnds);
                fresh("running out of time breaks the rite", this::timeout);
                fresh("two helpers", this::group);
                fresh("a helper leaving breaks the rite", this::helperLeaves);
                fresh("four villagers", this::villagers);
                fresh("strangers and wrong trades don't help", this::unwillingVillagers);
                fresh("breaking the altar drops the gear", this::brokenAltar);
                fresh("reload mid-rite returns the offerings", this::reload);
                fresh("nitwit wanders and is fetched", this::nitwit);
                fresh("vigil: solo", this::vigilSolo);
                fresh("vigil: only on a dark new moon night", this::vigilConditions);
                fresh("vigil: offering apples is not eating them", this::vigilApples);
                fresh("vigil: putting a flame out early breaks it", this::vigilEarly);
                fresh("vigil: lighting out of order breaks it", this::vigilWrongFlame);
                fresh("vigil: a flame left too long breaks it", this::vigilLate);
                fresh("vigil: dawn breaks it", this::vigilDawn);
                fresh("vigil: light and standing up hold back the dark", this::vigilBow);
                fresh("vigil: looking up breaks the bow", () -> looking(0, -30));
                fresh("vigil: looking straight breaks the bow", () -> looking(0, 0));
                fresh("vigil: looking down but away breaks the bow", () -> looking(90, 30));
                fresh("vigil: the bow waits for a lowered head", this::vigilUnlowered);
                fresh("vigil: a helper looking up breaks it", this::vigilHelperLooksUp);
                fresh("vigil: two helpers", this::vigilGroup);
                fresh("vigil: only helmets", this::vigilHelmetsOnly);
                fresh("night sight follows the helmet", this::nightSight);
                fresh("an older config gains the vigil once", this::oldConfig);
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
            check(Magnet.get().canEnchantItem(new ItemStack(Material.DIAMOND_CHESTPLATE)), "should fit chestplates");
            check(!Magnet.get().canEnchantItem(new ItemStack(Material.DIAMOND_BOOTS)), "shouldn't fit boots");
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
        lay(ann, Material.DIAMOND_CHESTPLATE);
        whispered("The ritual is not ready.");
        bell(ann);
        whispered("The ritual is not ready.");
        gift(ann, 0, 64);
        check(displays() == 1 && gear().size() == 1, "only the gear should be on the altar");
    }

    private void clientClick() throws Exception {
        pause(20);
        hand(ann, new ItemStack(Material.DIAMOND_CHESTPLATE));
        clientClicks(1);
        check(gear().size() == 1, "gear should be on the altar");
        pause(20);
        clientClicks(1);
        check(gear().isEmpty() && held(ann).getType() == Material.DIAMOND_CHESTPLATE, "a second click should take it back");
    }

    /** Clients repeat a click every four ticks while the button is held. */
    private void heldLay() throws Exception {
        pause(20);
        hand(ann, new ItemStack(Material.DIAMOND_CHESTPLATE));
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
        lay(ann, Material.DIAMOND_CHESTPLATE);
        pause(20);
        clientClicks(4);
        check(gear().isEmpty() && held(ann).getType() == Material.DIAMOND_CHESTPLATE, "the helmet should stay in hand");
    }

    private void heldBell() throws Exception {
        lay(ann, Material.DIAMOND_CHESTPLATE);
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
            perform(ann);
            hand(ann, null);
            pause(10);
            clientClicks(1);
            pause(10);
            ItemStack back = held(ann);
            check(level(back) == expected, "expected level " + expected + ", got " + back);
        }
    }

    private void floor(Material material) {
        AltarShape.floor(4).forEach(tile -> centre.getRelative(tile.x(), -1, tile.z()).setType(material));
        centre.getRelative(0, -1, 0).setType(Material.DIRT);
    }

    private void brokenFloor() throws Exception {
        lay(ann, Material.DIAMOND_CHESTPLATE);
        bell(ann);
        gift(ann, 0, 16);
        sync(() -> {
            centre.getRelative(-2, -1, 3).setType(Material.AIR);
            return null;
        });
        broken(1);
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
            centre.getRelative(2, -1, -4).setType(Material.GOLD_BLOCK);
            check(shape.findProblem(centre).equals("The floor needs 1 more iron block: 4 north, 2 east of the centre."), shape.findProblem(centre));
            centre.getRelative(-1, -1, 0).setType(Material.SAND);
            check(shape.findProblem(centre).equals("The floor needs 2 more iron block: 1 west of the centre."), shape.findProblem(centre));
            floor(Material.IRON_BLOCK);
            centre.getRelative(3, -1, 4).setType(Material.SAND);
            check(shape.findProblem(centre) == null, "outside the circle doesn't matter: " + shape.findProblem(centre));
            centre.getRelative(1, 0, 1).setType(Material.AIR);
            check(shape.findProblem(centre).contains("no bell"), shape.findProblem(centre));
            return null;
        });
        lay(ann, Material.DIAMOND_CHESTPLATE);
        check(displays() == 0 && held(ann).getType() == Material.DIAMOND_CHESTPLATE, "an unfinished altar should not take gear");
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
        ItemStack vigil = sync(() -> ann.bukkit.getInventory().getItem(1));
        sync(() -> {
            ann.bukkit.setOp(false);
            return null;
        });
        check(book.getType() == Material.WRITTEN_BOOK, "should hold a book, got " + book);
        checkBook(book, List.of("Magnet", "Lodestone", "Chiseled Copper", "68 Iron Block", "5, 7, 9, 9, 9, 9, 9, 7, 5", "thunderstorm", "North: 16 Iron Block",
                "West: 16 Redstone Block", "3 laps", "ring the Bell"));
        checkBook(vigil, List.of("Night Sight", "Tinted Glass", "68 Polished Blackstone", "North: 16 Golden Apple", "new moon", "no light", "Flint and Steel",
                "40 seconds", "sneaks", "looks down", "ring the Bell"));
    }

    private void checkBook(ItemStack book, List<String> mentions) {
        BookMeta meta = (BookMeta) book.getItemMeta();
        StringBuilder text = new StringBuilder();
        for (int i = 1; i <= meta.getPageCount(); i++) {
            String page = PlainTextComponentSerializer.plainText().serialize(meta.page(i));
            getSLF4JLogger().info("BOOK page {} ({} lines)\n{}", i, lines(page), page);
            check(lines(page) <= 14, "page " + i + " is too long: " + lines(page) + " lines");
            text.append(page).append('\n');
        }
        for (String expected : mentions) {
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
        lay(ann, Material.DIAMOND_CHESTPLATE);
        bell(ann);
        gifts(ann);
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
        check(back.getType() == Material.DIAMOND_CHESTPLATE && level(back) == 1, "should get the helmet back, got " + back);
        check(sync(() -> ann.bukkit.getHealth()) == 20, "success should not hurt");
    }

    private void levelTwo() throws Exception {
        hand(ann, magnetic(Material.IRON_CHESTPLATE, 1));
        click(ann, centre);
        perform(ann);
        check(level(gear().getFirst()) == 2, "boots should have Magnet II");
        sync(() -> {
            ann.clearReceived();
            return null;
        });
        hand(ann, magnetic(Material.IRON_CHESTPLATE, 3));
        click(ann, centre);
        whispered("This piece is already at its full strength.");
        check(gear().size() == 1, "level III gear should be refused");
    }

    private void heldButton() throws Exception {
        lay(ann, Material.DIAMOND_CHESTPLATE);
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
            ann.bukkit.getInventory().setChestplate(magnetic(Material.DIAMOND_CHESTPLATE, 1));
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
        lay(ann, Material.DIAMOND_CHESTPLATE);
        hand(ann, new ItemStack(Material.IRON_CHESTPLATE));
        forget();
        click(ann, centre);
        whispered("The altar takes one piece at a time.");
        check(gear().size() == 1 && held(ann).getType() == Material.IRON_CHESTPLATE, "the second piece should stay in hand");
    }

    private void forget() throws Exception {
        sync(() -> {
            ann.clearReceived();
            return null;
        });
    }

    private void unrelatedGift() throws Exception {
        lay(ann, Material.DIAMOND_CHESTPLATE);
        for (Material item : List.of(Material.DIRT, Material.IRON_BLOCK)) {
            hand(ann, new ItemStack(item, 64));
            forget();
            sync(() -> {
                ann.clickLikeAClient(pedestal(0));
                return null;
            });
            whispered("The ritual has not begun.");
            check(held(ann).getAmount() == 64, item + " should not be placed before the bell");
        }
        pause(10);
        bell(ann);
        for (Material item : List.of(Material.DIRT, Material.ROTTEN_FLESH, Material.DIAMOND_CHESTPLATE)) {
            hand(ann, new ItemStack(item));
            forget();
            sync(() -> {
                ann.clickLikeAClient(pedestal(0));
                return null;
            });
            // Longer than a hint takes to come round again.
            pause(25);
            whispered("That is no gift for this rite.");
            check(displays() == 1 && held(ann).getType() == item, item + " should be refused");
        }
        gift(ann, 0, 16);
        check(displays() == 2, "the rite should go on");
    }

    private void onlyChestplates() throws Exception {
        for (Material item : List.of(Material.DIAMOND_HELMET, Material.DIAMOND_LEGGINGS, Material.DIAMOND_BOOTS, Material.ELYTRA)) {
            hand(ann, new ItemStack(item));
            forget();
            click(ann, centre);
            whispered("This altar has no use for that.");
            check(displays() == 0 && held(ann).getType() == item, item + " should be refused");
        }
        sync(() -> {
            ann.bukkit.getInventory().setBoots(magnetic(Material.DIAMOND_BOOTS, 3));
            ann.bukkit.teleport(at(0, 12));
            drop(Material.DIAMOND, 3, 12);
            return null;
        });
        pause(40);
        check(count(Material.DIAMOND) == 0, "Magnet should do nothing on boots");
        sync(() -> {
            ann.bukkit.getInventory().setBoots(null);
            return null;
        });
    }

    private void wrongOrder() throws Exception {
        lay(ann, Material.DIAMOND_CHESTPLATE);
        bell(ann);
        gift(ann, 0, 64);
        gift(ann, 2, 64);
        broken(1);
    }

    private void backwards() throws Exception {
        lay(ann, Material.DIAMOND_CHESTPLATE);
        bell(ann);
        gifts(ann);
        walk(ann, 1, -1);
        broken(1);
    }

    private void earlyBell() throws Exception {
        lay(ann, Material.DIAMOND_CHESTPLATE);
        bell(ann);
        gift(ann, 0, 16);
        pause(10);
        bell(ann);
        broken(1);
    }

    private void stormEnds() throws Exception {
        lay(ann, Material.DIAMOND_CHESTPLATE);
        bell(ann);
        gift(ann, 0, 16);
        weather(false);
        pause(25);
        broken(1);
    }

    private void timeout() throws Exception {
        lay(ann, Material.DIAMOND_CHESTPLATE);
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
        lay(ann, Material.DIAMOND_CHESTPLATE);
        stand(ben, 0, -3.2);
        stand(cat, 3.2, 0);
        bell(ann);
        gift(ann, 0, 64);
        check(displays() == 1, "the caller can't give for Ben");
        gift(ben, 0, 64);
        gift(cat, 1, 64);
        gift(ann, 2, 64);
        gift(ann, 3, 64);
        check(held(ben).getAmount() == 48, "helpers should not raise the price");
        walk(ann, 3, 1);
        stand(ann, 0, -1.6);
        bell(ann);
        pause(70);
        check(displays() == 5, "Ben and Cat haven't stepped in yet");
        stand(ben, 1.6, 0);
        stand(cat, -1.6, 0);
        bell(ann);
        pause(80);
        check(level(gear().getFirst()) == 1, "it should have Magnet I");
    }

    private void helperLeaves() throws Exception {
        FakePlayer ben = join("Ben");
        lay(ann, Material.DIAMOND_CHESTPLATE);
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
        lay(ann, Material.DIAMOND_CHESTPLATE);
        bell(ann);
        check(sync(() -> circle.stream().noneMatch(Villager::isAware)), "villagers should be held");
        gifts(ann);
        walk(ann, 3, 1);
        stand(ann, 0, -1.6);
        pause(40);
        bell(ann);
        pause(80);
        check(level(gear().getFirst()) == 1, "it should have Magnet I");
        check(sync(() -> circle.stream().allMatch(v -> v.isValid() && v.isAware())), "villagers should be free and unharmed");

        sync(() -> {
            world.getEntitiesByClass(ItemDisplay.class).forEach(Entity::remove);
            for (Point point : Point.values()) {
                circle.get(point.ordinal()).teleport(point.standing(centre, 3));
            }
            ann.bukkit.setHealth(20);
            return null;
        });
        lay(ann, Material.DIAMOND_CHESTPLATE);
        bell(ann);
        gift(ann, 1, 64);
        pause(20);
        check(gear().size() == 1, "gear should survive");
        check(sync(() -> ann.bukkit.getHealth() < 20 || !world.getEntitiesByClass(Witch.class).isEmpty()), "somebody should be struck");
        check(sync(() -> circle.stream().filter(Entity::isValid).allMatch(Villager::isAware)), "survivors should be free");
    }

    private void unwillingVillagers() throws Exception {
        List<Villager> crowd = List.of(villager(0, Villager.Profession.TOOLSMITH, false),
                villager(1, Villager.Profession.FARMER, true), villager(2, Villager.Profession.CLERIC, true));
        pause(5);
        lay(ann, Material.DIAMOND_CHESTPLATE);
        bell(ann);
        check(sync(() -> crowd.get(0).isAware() && crowd.get(1).isAware() && !crowd.get(2).isAware()), "only the cleric should join");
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
        lay(ann, Material.DIAMOND_CHESTPLATE);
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
        // However far it wandered, it has to walk back.
        await(400, () -> fool.getLocation().distance(centre.getLocation().add(0.5, 0, 0.5)) < 2);
        bell(ann);
        pause(80);
        check(level(gear().getFirst()) == 1, "should succeed");
    }

    private void brokenAltar() throws Exception {
        lay(ann, Material.DIAMOND_CHESTPLATE);
        sync(() -> {
            centre.setType(Material.AIR);
            return null;
        });
        pause(30);
        check(displays() == 0, "display should be gone");
        check(dropped(Material.DIAMOND_CHESTPLATE) + count(Material.DIAMOND_CHESTPLATE) == 1, "exactly one helmet should drop");
    }

    private void reload() throws Exception {
        lay(ann, Material.DIAMOND_CHESTPLATE);
        bell(ann);
        gift(ann, 0, 16);
        sync(() -> Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "rites reload"));
        sync(() -> Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "rites about calling"));
        check(displays() == 1, "gear should stay on the altar");
        check(dropped(Material.IRON_BLOCK) + count(Material.IRON_BLOCK) == 16, "the iron should drop");
    }

    // The vigil

    private static final Material[] LIGHTS = {Material.GOLDEN_APPLE, Material.GLOW_INK_SAC, Material.ENDER_EYE, Material.GLOWSTONE};

    private void darkAltar() throws Exception {
        sync(() -> {
            centre.setType(Material.TINTED_GLASS);
            for (int i = 0; i < 4; i++) {
                pedestal(i).setType(Material.CANDLE);
            }
            floor(Material.POLISHED_BLACKSTONE);
            world.setFullTime(4 * 24000 + 14000);
            return null;
        });
        pause(10);
        awaitDark();
    }

    private void light(FakePlayer player, int point) throws Exception {
        hand(player, new ItemStack(Material.FLINT_AND_STEEL));
        click(player, pedestal(point));
        pause(2);
    }

    private void offerLights(FakePlayer player) throws Exception {
        for (int i = 0; i < 4; i++) {
            hand(player, new ItemStack(LIGHTS[i], 64));
            click(player, pedestal(i));
            pause(2);
        }
    }

    private void kindle(FakePlayer player) throws Exception {
        for (int i = 0; i < 4; i++) {
            light(player, i);
        }
    }

    private void watch(FakePlayer player) throws Exception {
        hand(player, null);
        for (int i = 0; i < 4; i++) {
            pause(810);
            click(player, pedestal(i));
            pause(10);
            // The button is still down.
            click(player, pedestal(i));
            pause(2);
        }
        awaitDark();
    }

    private int flames() throws Exception {
        return sync(() -> {
            int lit = 0;
            for (int i = 0; i < 4; i++) {
                lit += Candles.isLit(pedestal(i)) ? 1 : 0;
            }
            return lit;
        });
    }

    private void vigilBroken() throws Exception {
        pause(15);
        check(displays() == 1, "only the helmet should remain, displays: " + displays());
        check(flames() == 0, "every flame should be out");
        check(sync(() -> ann.bukkit.hasPotionEffect(PotionEffectType.BLINDNESS)), "Ann should be blind");
        check(sync(() -> ann.bukkit.getHealth()) == 20, "the vigil should not strike anyone");
        int standing = sync(() -> {
            int count = 0;
            for (int i = 0; i < 4; i++) {
                count += pedestal(i).getType() == Material.CANDLE ? 1 : 0;
            }
            return count;
        });
        check(standing == 3, "one candle should be destroyed, standing: " + standing);
    }

    private static int sight(ItemStack item) {
        return item.getEnchantmentLevel(NightSight.get());
    }

    private void vigilSolo() throws Exception {
        darkAltar();
        lay(ann, Material.DIAMOND_HELMET);
        bell(ann);
        offerLights(ann);
        check(displays() == 5, "four offerings should be laid, displays: " + displays());
        kindle(ann);
        check(flames() == 4, "four flames should burn, got " + flames());
        watch(ann);
        check(flames() == 0 && displays() == 1, "flames and offerings should be spent: " + flames() + ", " + displays());
        stand(ann, 0, -1.6);
        sync(() -> {
            bow(ann);
            return null;
        });
        pause(370);
        sync(() -> {
            ann.bukkit.setSneaking(false);
            return null;
        });
        check(sight(gear().getFirst()) == 0, "nothing should happen before the closing bell");
        bell(ann);
        pause(80);
        check(sight(gear().getFirst()) == 1, "the helmet should have Night Sight");
        check(flames() == 4, "every candle should relight, got " + flames());
        check(!sync(() -> ann.bukkit.hasPotionEffect(PotionEffectType.BLINDNESS)), "success should not blind");
        hand(ann, gear().getFirst());
        sync(() -> {
            ann.clearReceived();
            return null;
        });
        click(ann, centre);
        whispered("This piece is already at its full strength.");
    }

    private void refused(String why) throws Exception {
        hand(ann, null);
        pause(10);
        bell(ann);
        hand(ann, new ItemStack(LIGHTS[0], 64));
        click(ann, pedestal(0));
        pause(2);
        check(displays() == 1, why);
        hand(ann, null);
    }

    private void vigilConditions() throws Exception {
        darkAltar();
        lay(ann, Material.DIAMOND_HELMET);
        sync(() -> {
            world.setFullTime(3 * 24000 + 14000);
            return null;
        });
        refused("the moon is wrong");
        sync(() -> {
            world.setFullTime(4 * 24000 + 6000);
            return null;
        });
        refused("it is day");
        sync(() -> {
            world.setFullTime(4 * 24000 + 14000);
            centre.getRelative(7, 0, 0).setType(Material.TORCH);
            return null;
        });
        refused("a torch is burning");
        sync(() -> {
            centre.getRelative(7, 0, 0).setType(Material.AIR);
            return null;
        });
        pause(20);
        awaitDark();
        bell(ann);
        hand(ann, new ItemStack(LIGHTS[0], 64));
        click(ann, pedestal(0));
        pause(2);
        check(displays() == 2, "the rite should begin once it is dark");
    }

    private void vigilApples() throws Exception {
        darkAltar();
        lay(ann, Material.DIAMOND_HELMET);
        pause(10);
        bell(ann);
        hand(ann, new ItemStack(Material.GOLDEN_APPLE, 64));
        // Long enough to eat one, had the button been held on anything else.
        for (int i = 0; i < 12; i++) {
            sync(() -> {
                ann.clickLikeAClient(pedestal(0));
                check(!ann.bukkit.isHandRaised(), "she should not start eating");
                return null;
            });
            pause(4);
        }
        check(held(ann).getAmount() == 48 && displays() == 2, "16 apples should be given and none eaten, left: " + held(ann).getAmount());
    }

    private void vigilEarly() throws Exception {
        darkAltar();
        lay(ann, Material.DIAMOND_HELMET);
        bell(ann);
        offerLights(ann);
        kindle(ann);
        pause(200);
        hand(ann, null);
        click(ann, pedestal(0));
        vigilBroken();
    }

    private void vigilWrongFlame() throws Exception {
        darkAltar();
        lay(ann, Material.DIAMOND_HELMET);
        bell(ann);
        offerLights(ann);
        light(ann, 0);
        light(ann, 2);
        vigilBroken();
    }

    private void vigilLate() throws Exception {
        darkAltar();
        lay(ann, Material.DIAMOND_HELMET);
        bell(ann);
        offerLights(ann);
        kindle(ann);
        pause(1350);
        check(flames() == 4, "there should still be time");
        pause(60);
        vigilBroken();
    }

    private void vigilDawn() throws Exception {
        darkAltar();
        lay(ann, Material.DIAMOND_HELMET);
        bell(ann);
        offerLights(ann);
        sync(() -> {
            world.setFullTime(4 * 24000 + 23500);
            return null;
        });
        pause(25);
        vigilBroken();
    }

    private void vigilBow() throws Exception {
        darkAltar();
        lay(ann, Material.DIAMOND_HELMET);
        bell(ann);
        offerLights(ann);
        kindle(ann);
        watch(ann);
        stand(ann, 0, -1.6);
        sync(() -> {
            bow(ann);
            centre.getRelative(7, 0, 0).setType(Material.TORCH);
            return null;
        });
        pause(330);
        sync(() -> {
            centre.getRelative(7, 0, 0).setType(Material.AIR);
            return null;
        });
        pause(200);
        sync(() -> {
            ann.bukkit.setSneaking(false);
            return null;
        });
        pause(4);
        sync(() -> {
            bow(ann);
            return null;
        });
        pause(200);
        // Had the torch or the rising not counted, the bow would be over and this bell would end the rite.
        bell(ann);
        vigilBroken();
    }

    private void vigilGroup() throws Exception {
        darkAltar();
        FakePlayer ben = join("Ben");
        FakePlayer cat = join("Cat");
        lay(ann, Material.DIAMOND_HELMET);
        stand(ben, 0, -3.2);
        stand(cat, 3.2, 0);
        bell(ann);
        List<FakePlayer> givers = List.of(ben, cat, ann, ann);
        for (int i = 0; i < 4; i++) {
            hand(givers.get(i), new ItemStack(LIGHTS[i], 64));
            click(givers.get(i), pedestal(i));
            pause(2);
        }
        light(ann, 0);
        check(flames() == 0, "the caller can't light Ben's candle");
        for (int i = 0; i < 4; i++) {
            light(givers.get(i), i);
        }
        for (int i = 0; i < 4; i++) {
            hand(givers.get(i), null);
            pause(810);
            click(givers.get(i), pedestal(i));
            pause(2);
        }
        awaitDark();
        stand(ann, 0, -1.6);
        stand(ben, 1.6, 0);
        stand(cat, -1.6, 0);
        sync(() -> {
            players.forEach(this::bow);
            return null;
        });
        pause(370);
        bell(ann);
        pause(80);
        check(sight(gear().getFirst()) == 1, "the helmet should have Night Sight");
    }

    /** Sneaks and looks down at the glass. */
    private void bow(FakePlayer player) {
        player.bukkit.setSneaking(true);
        Location eye = player.bukkit.getEyeLocation();
        Location look = eye.setDirection(centre.getLocation().toCenterLocation().subtract(eye).toVector());
        player.bukkit.setRotation(look.getYaw(), look.getPitch());
    }

    /** Turns Ann's head by this much from the glass. */
    private void turn(float yaw, float pitch) throws Exception {
        sync(() -> {
            ann.bukkit.setRotation(ann.bukkit.getYaw() + yaw, pitch);
            return null;
        });
    }

    private void toTheBow() throws Exception {
        darkAltar();
        lay(ann, Material.DIAMOND_HELMET);
        bell(ann);
        offerLights(ann);
        kindle(ann);
        watch(ann);
        stand(ann, 0, -1.6);
    }

    private void looking(float yaw, float pitch) throws Exception {
        toTheBow();
        sync(() -> {
            bow(ann);
            return null;
        });
        pause(60);
        turn(yaw, pitch);
        vigilBroken();
        check(ann.lately().contains("Ann looked away. The rite is broken."), "she should be told why: " + ann.lately());
    }

    private void vigilUnlowered() throws Exception {
        toTheBow();
        sync(() -> {
            ann.bukkit.setSneaking(true);
            return null;
        });
        turn(0, 0);
        pause(330);
        check(ann.lately().contains("Lower your eyes to the Tinted Glass."), "she should be told to look down: " + ann.lately());
        // A glance at the glass on the way in is no mistake.
        sync(() -> {
            bow(ann);
            return null;
        });
        pause(6);
        turn(0, 0);
        pause(10);
        // Rising is no mistake either, even after a long look.
        sync(() -> {
            bow(ann);
            return null;
        });
        pause(60);
        sync(() -> {
            ann.bukkit.setSneaking(false);
            return null;
        });
        pause(4);
        turn(90, 0);
        pause(10);
        sync(() -> {
            check(ann.lately().stream().noneMatch(said -> said.contains("broken")), "nothing should have broken it: " + ann.lately());
            bow(ann);
            return null;
        });
        pause(370);
        sync(() -> {
            ann.bukkit.setSneaking(false);
            return null;
        });
        turn(90, -40);
        bell(ann);
        pause(80);
        check(sight(gear().getFirst()) == 1, "it should succeed, and heads are free after the bow");
    }

    private void vigilHelperLooksUp() throws Exception {
        darkAltar();
        FakePlayer ben = join("Ben");
        lay(ann, Material.DIAMOND_HELMET);
        stand(ben, 0, -3.2);
        bell(ann);
        for (int i = 0; i < 4; i++) {
            hand(i == 0 ? ben : ann, new ItemStack(LIGHTS[i], 64));
            click(i == 0 ? ben : ann, pedestal(i));
            pause(2);
        }
        for (int i = 0; i < 4; i++) {
            light(i == 0 ? ben : ann, i);
        }
        for (int i = 0; i < 4; i++) {
            hand(i == 0 ? ben : ann, null);
            pause(810);
            click(i == 0 ? ben : ann, pedestal(i));
            pause(2);
        }
        awaitDark();
        stand(ann, 0, -1.6);
        stand(ben, 1.6, 0);
        sync(() -> {
            players.forEach(this::bow);
            return null;
        });
        pause(60);
        sync(() -> {
            ben.bukkit.setRotation(ben.bukkit.getYaw(), -20);
            return null;
        });
        vigilBroken();
        check(ann.lately().contains("Ben looked away. The rite is broken."), "it should name Ben: " + ann.lately());
    }

    private void vigilHelmetsOnly() throws Exception {
        darkAltar();
        for (Material item : List.of(Material.DIAMOND_CHESTPLATE, Material.DIAMOND_LEGGINGS, Material.DIAMOND_BOOTS, Material.ELYTRA,
                Material.DIAMOND_SWORD, Material.BOOK)) {
            check(!NightSight.get().canEnchantItem(new ItemStack(item)), item + " should not take Night Sight");
            hand(ann, new ItemStack(item));
            click(ann, centre);
            check(displays() == 0, item + " should not be laid");
        }
        for (Material item : List.of(Material.LEATHER_HELMET, Material.TURTLE_HELMET, Material.NETHERITE_HELMET)) {
            check(NightSight.get().canEnchantItem(new ItemStack(item)), item + " should take Night Sight");
        }
    }

    private void nightSight() throws Exception {
        ItemStack helmet = new ItemStack(Material.DIAMOND_HELMET);
        helmet.addUnsafeEnchantment(NightSight.get(), 1);
        sync(() -> {
            ann.bukkit.getInventory().setHelmet(helmet);
            return null;
        });
        pause(400);
        check(sync(() -> ann.bukkit.getPotionEffect(PotionEffectType.NIGHT_VISION).getDuration()) > 200, "night vision should stay above the flicker");
        sync(() -> {
            ann.bukkit.getInventory().setHelmet(null);
            return null;
        });
        pause(25);
        check(!sync(() -> ann.bukkit.hasPotionEffect(PotionEffectType.NIGHT_VISION)), "it should end with the helmet");
        sync(() -> ann.bukkit.addPotionEffect(new PotionEffect(PotionEffectType.NIGHT_VISION, 250, 0)));
        pause(45);
        check(sync(() -> ann.bukkit.hasPotionEffect(PotionEffectType.NIGHT_VISION)), "a potion should be left alone");
        sync(() -> {
            ann.bukkit.clearActivePotionEffects();
            return null;
        });
    }

    private void oldConfig() throws Exception {
        sync(() -> {
            var config = rites.getConfig();
            config.set("config-version", null);
            config.set("rites.vigil", null);
            config.set("rites.calling.answer", null);
            config.set("magnet.speed", 0.7);
            config.set("rites.calling.capacity.max-items", 3);
            rites.saveConfig();
            rites.reload();
            check(rites.rites().keySet().equals(java.util.Set.of("calling", "vigil")), "should gain the vigil, has " + rites.rites().keySet());
            String saved = Files.readString(rites.getDataPath().resolve("config.yml"));
            check(saved.contains("speed: 0.7") && saved.contains("rites:night_sight") && saved.contains("config-version: 3") && !saved.contains("capacity"), "should be saved with the owner's settings");
            check(rites.rites().get("vigil").steps().size() == 5, "the vigil should be whole");
            for (String item : List.of("golden_carrot", "diamond")) {
                rites.getConfig().set("config-version", 2);
                rites.getConfig().set("rites.vigil.offerings.north.item", item);
                rites.saveConfig();
                rites.reload();
                Material expected = item.equals("diamond") ? Material.DIAMOND : Material.GOLDEN_APPLE;
                check(rites.rites().get("vigil").offerings().get(Point.NORTH).item() == expected, item + " should become " + expected);
            }
            rites.getConfig().set("rites.vigil", null);
            rites.saveConfig();
            rites.reload();
            check(rites.rites().keySet().equals(java.util.Set.of("calling")), "a deleted rite should stay deleted");
            rites.saveResource("config.yml", true);
            rites.reload();
            return null;
        });
    }

    private void beforeRestart() throws Exception {
        lay(ann, Material.NETHERITE_CHESTPLATE);
        check(gear().size() == 1, "the chestplate should be laid");
    }

    private void afterRestart() throws Exception {
        check(gear().size() == 1, "boots should still be there");
        hand(ann, null);
        click(ann, centre);
        check(held(ann).getType() == Material.NETHERITE_CHESTPLATE, "should get them back");
        check(displays() == 0, "nothing should be left behind");
    }

    // Actions

    private void perform(FakePlayer caller) throws Exception {
        bell(caller);
        gifts(caller);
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
                // Copper weathers by itself, so any stage of it is still standing.
                count += rite().altar().pedestals().contains(pedestal(i).getType()) ? 1 : 0;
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

    private void gifts(FakePlayer giver) throws Exception {
        for (int i = 0; i < 4; i++) {
            gift(giver, i, 64);
            int expected = 64 - AMOUNTS[i];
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
            }
            floor(Material.IRON_BLOCK);
            ann.clearReceived();
            ann.bukkit.getInventory().clear();
            ann.bukkit.setHealth(20);
            ann.bukkit.setFireTicks(0);
            ann.bukkit.setNoDamageTicks(0);
            ann.bukkit.setSneaking(false);
            ann.bukkit.clearActivePotionEffects();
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
            getSLF4JLogger().info("Around the altar: {}", sync(this::surroundings));
        }
        getSLF4JLogger().info(results.getLast());
    }

    /** What might have got in the way of a scenario. */
    private String surroundings() {
        List<String> found = new ArrayList<>();
        for (int x = -12; x <= 12; x++) {
            for (int y = -4; y <= 12; y++) {
                for (int z = -12; z <= 12; z++) {
                    Block block = centre.getRelative(x, y, z);
                    if (block.getLightFromBlocks() == 15 || block.getType() == Material.FIRE || (y > 0 && !block.getType().isAir())) {
                        found.add(block.getType() + "@" + x + "," + y + "," + z);
                    }
                }
            }
        }
        rites.rites().values().forEach(rite -> {
            rite.beginConditions().forEach(c -> found.add(c.spec() + "=" + c.isMet(centre, rite.altar())));
            rite.throughoutConditions().forEach(c -> found.add(c.spec() + "=" + c.isMet(centre, rite.altar())));
        });
        world.getEntities().forEach(entity -> found.add(entity.getType() + "@" + entity.getLocation().toVector().subtract(centre.getLocation().toVector())));
        found.add("time " + world.getFullTime() + ", Ann has " + ann.bukkit.getHealth() + " health, dead " + ann.bukkit.isDead());
        found.add("Ann was told " + ann.lately());
        return String.join(" ", found);
    }

    /** The rites need a storm, but a stray bolt hurts people and lights fires that no scenario expects. */
    @EventHandler
    public void onStrike(LightningStrikeEvent event) {
        event.setCancelled(event.getCause() == LightningStrikeEvent.Cause.WEATHER);
    }

    @EventHandler
    public void onDamage(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player) {
            getSLF4JLogger().info("{} takes {} damage from {}", event.getEntity().getName(), event.getFinalDamage(), event.getCause());
        }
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

    /** Waits until something is true, for at most this many ticks. */
    private void await(int ticks, Callable<Boolean> condition) throws Exception {
        for (int waited = 0; waited < ticks && !sync(condition); waited += 2) {
            pause(2);
        }
    }

    /** The server works out light on another thread, in real time, so a fast clock can outrun it. */
    private void awaitDark() throws Exception {
        for (int waited = 0; waited < 2000 && !sync(() -> Condition.isDark(centre, 12)); waited += 10) {
            Thread.sleep(10);
        }
    }

    private void pause(int ticks) throws InterruptedException {
        CountDownLatch done = new CountDownLatch(1);
        Bukkit.getScheduler().runTaskLater(this, done::countDown, ticks);
        done.await();
    }
}
