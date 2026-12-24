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
import com.drewburr.rites.tithe.DiamondAltar;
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
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Monster;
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
    private final List<FakePlayer> players = new CopyOnWriteArrayList<>();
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
                fresh("a held click with the book begins once", this::heldBook);
                fresh("a click never leaves the client guessing about armor", this::noGhostArmor);
                fresh("a chestplate goes from I to II while another is worn", this::twoChestplates);
                fresh("the altar names what is wrong", this::altarProblems);
                fresh("breaking the floor breaks the rite", this::brokenFloor);
                fresh("show: the calling builds up and bursts", this::showCalling);
                fresh("show: the vigil fades to nothing", this::showVigil);
                fresh("show: the tithe floods and drains", this::showTithe);
                fresh("show: the reading", this::showReading);
                fresh("show: less, or none at all", this::showDetail);
                fresh("commands list the rites", this::commands);
                fresh("the book explains the rite", this::book);
                fresh("a rite needs its book in hand", this::needsBook);
                fresh("the book tells everything that is missing", this::checklist);
                fresh("tithe: the book tells everything that is missing", this::titheChecklist);
                fresh("pages: hidden in chests", this::pagesInChests);
                fresh("pages: a reading turns one into its book", this::pageRead);
                fresh("pages: mistakes cost the quill and not the page", this::pageMistakes);
                fresh("pages: when it refuses", this::pageRefusals);
                fresh("pages: a reading needs darkness", this::pageDarkness);
                fresh("solo rite", this::solo);
                fresh("second performance reaches level II", this::levelTwo);
                fresh("holding the button is no mistake", this::heldButton);
                fresh("magnet pulls items", this::magnet);
                fresh("one piece at a time", this::tooMuchGear);
                fresh("unrelated gifts are refused", this::unrelatedGift);
                fresh("magnet is only for chestplates", this::onlyChestplates);
                fresh("wrong order breaks the rite", this::wrongOrder);
                fresh("walking backwards breaks the rite", this::backwards);
                fresh("using the book again changes nothing", this::bookAgain);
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
                fresh("tithe: alone, from the book to the last kill", this::titheSolo);
                fresh("tithe: a cut always costs, and can bring you down", this::titheCuts);
                for (org.bukkit.Difficulty difficulty : List.of(org.bukkit.Difficulty.EASY, org.bukkit.Difficulty.NORMAL, org.bukkit.Difficulty.HARD)) {
                    fresh("tithe: monsters hit the same on " + difficulty, () -> titheDamage(difficulty));
                }
                fresh("tithe: an arrow in the air doesn't kill once it is over", this::titheLateArrow);
                fresh("tithe: withering doesn't kill once it is over", this::titheLateWither);
                fresh("tithe: the raised are safe for a moment", this::titheRaisedSafe);
                fresh("tithe: monsters stay inside", this::titheConfined);
                fresh("tithe: monsters cross the largest", this::titheCross);
                fresh("tithe: one person may try the largest", this::titheLargest);
                fresh("tithe: when it refuses to begin", this::titheRefusals);
                fresh("tithe: the fallen are raised for a heart", this::titheRaise);
                fresh("tithe: one left standing is enough, even without the caller", this::titheFallenCaller);
                fresh("tithe: when all fall it breaks", this::titheAllFall);
                fresh("tithe: a lost connection is a fall", this::titheDisconnect);
                fresh("tithe: leaving breaks it, stumbling doesn't", this::titheLeave);
                fresh("tithe: armor breaks it", () -> titheBreaks("Ann is hiding behind armor.", () -> ann.bukkit.getInventory().setHelmet(new ItemStack(Material.IRON_HELMET))));
                fresh("tithe: only swords and axes", this::titheWeapons);
                fresh("tithe: a wave left alive breaks it", this::titheTimeout);
                fresh("tithe: gifts are laid first, and nothing is lost until it begins", this::titheGifts);
                fresh("tithe: cauldrons at the wrong distance are explained", this::titheDistance);
                fresh("tithe: lost hearts can be forgiven", this::titheForgive);
                fresh("tithe: monsters hunt those inside", this::titheHunt);
                fresh("tithe: an idle outsider only harms themself", this::titheIdleOutsider);
                fresh("tithe: watching from outside is safe", this::titheWatcher);
                fresh("tithe: an outsider hitting someone breaks it", () -> titheInterference(ben -> ann.bukkit.damage(1, ben.bukkit)));
                fresh("tithe: an outsider hitting a monster breaks it", () -> titheInterference(ben -> monsters().getFirst().damage(1, ben.bukkit)));
                fresh("tithe: an outsider breaking a block breaks it", () -> titheInterference(ben -> ben.bukkit.breakBlock(centre.getRelative(2, -1, 0))));
                fresh("tithe: an outsider using a cauldron breaks it", () -> titheInterference(ben -> ben.click(centre.getRelative(7, 0, 0))));
                fresh("tithe: an outsider touching the centre breaks it", () -> titheInterference(ben -> ben.click(centre)));
                fresh("tithe: an outsider shooting in breaks it", () -> titheInterference(ben -> {
                    ben.bukkit.teleport(at(0, -12));
                    ben.bukkit.launchProjectile(org.bukkit.entity.Arrow.class, new Vector(0.05, 0.1, 1.2));
                }));
                fresh("tithe: an outsider throwing something in breaks it", () -> titheInterference(ben -> {
                    Item item = world.dropItem(at(1, -2), new ItemStack(Material.BREAD));
                    item.setThrower(ben.bukkit.getUniqueId());
                }));
                fresh("tithe: an outsider raising someone breaks it", this::titheOutsiderRaises);
                fresh("tithe: hearts stay through death and leaving", this::titheHearts);
                fresh("tithe: hearts can be set by command", this::titheSetHearts);
                fresh("tithe: a harder one includes the easier, and helping takes nothing away", this::titheSkip);
                fresh("tithe: helping someone through an outgrown one", this::titheHelp);
                fresh("tithe: dying does not end the loss", this::titheDeath);
                fresh("tithe: the server stopping returns the offerings", this::titheReload);
                fresh("return: die, come back, and keep it from then on", this::returnWhole);
                fresh("return: a soul can do nothing else", this::returnSoul);
                fresh("return: the spirits hunt, and three touches are a death", this::returnTaken);
                fresh("return: too late is a death", this::returnLate);
                fresh("return: the living can strike the spirits", this::returnHelp);
                fresh("return: leaving is a death", this::returnQuit);
                fresh("return: the server stopping gives everything back", this::returnReload);
                fresh("return: when it refuses", this::returnRefusals);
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
        begin(ann);
        told(ann, "- Still needed: a thunderstorm.");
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

    private void heldBook() throws Exception {
        lay(ann, Material.DIAMOND_CHESTPLATE);
        for (int i = 0; i < 5; i++) {
            begin(ann);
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
        begin(ann);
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
            pedestal(3).setType(Material.AIR);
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
                "West: 16 Redstone Block", "3 laps", "looks down at it for 5", "use this book on it"));
        checkBook(vigil, List.of("Night Sight", "Tinted Glass", "68 Polished Blackstone", "North: 16 Golden Apple", "new moon", "no light", "Flint and Steel",
                "40 seconds", "sneaks", "looks down", "use this book on it"));
        checkBook(sync(() -> ann.bukkit.getInventory().getItem(2)), List.of("more hearts", "Crying Obsidian", "Red Nether Bricks", "7: 112, 2, 1",
                "16: 544, 8, 10", "night", "armor", "4-10 Ghast Tear", "1 Heart Of The Sea", "Use 1 Totem Of Undying on the Crying Obsidian", "Cauldron", "use this book on the Crying Obsidian"));
        checkBook(sync(() -> ann.bukkit.getInventory().getItem(3)), List.of("Soulbound", "Sculk Catalyst", "Soul Lantern", "68 Sculk", "full moon", "1 Name Tag", "16 Ender Pearl",
                "45 blocks", "90 seconds", "2 spirits"));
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

    private ItemStack guide(String rite) throws Exception {
        return sync(() -> rites.guides().get(rite).book());
    }

    private void needsBook() throws Exception {
        lay(ann, Material.DIAMOND_CHESTPLATE);
        pause(10);
        ItemStack forged = new ItemStack(Material.WRITTEN_BOOK);
        forged.editMeta(BookMeta.class, meta -> {
            meta.setTitle("The Calling");
            meta.setAuthor("Ann");
            meta.addPages(net.kyori.adventure.text.Component.text("Trust me"));
        });
        for (ItemStack wrong : List.of(new ItemStack(Material.BOOK), forged)) {
            pause(10);
            useOnCentre(ann, wrong);
        }
        pause(10);
        forget();
        useOnCentre(ann, guide("vigil"));
        whispered("This book belongs to another altar.");
        forget();
        useOnCentre(ann, guide("tithe"));
        whispered("This book belongs to another altar.");
        gift(ann, 0, 64);
        check(displays() == 1, "nothing should have begun");
        // One from before books were marked, held in the main hand.
        ItemStack old = guide("calling");
        old.editPersistentDataContainer(data -> data.remove(new NamespacedKey("rites", "book")));
        hand(ann, old);
        pause(10);
        forget();
        sync(() -> {
            ann.clickLikeAClient(centre);
            return null;
        });
        pause(4);
        check(!sync(ann::wasShownBook), "the book should not open");
        check(held(ann).getType() == Material.WRITTEN_BOOK, "the book should not be used up");
        gift(ann, 0, 64);
        check(displays() == 2, "the rite should have begun, displays: " + displays());
    }

    private void checklist() throws Exception {
        weather(false);
        sync(() -> {
            pedestal(0).setType(Material.AIR);
            pedestal(2).setType(Material.DIRT);
            centre.getRelative(1, -1, 0).setType(Material.SAND);
            centre.getRelative(0, -1, 3).setType(Material.SAND);
            return null;
        });
        forget();
        begin(ann);
        told(ann, "The Calling can't begin yet:");
        for (String line : List.of("Missing Chiseled Copper, 4 blocks north of the Lodestone.", "Missing Chiseled Copper, 4 blocks south of the Lodestone.",
                "The Iron Block floor is incomplete: 2 of 68 missing, the nearest 1 east of the Lodestone.",
                "Nothing lies on the Lodestone. Use the piece on it.", "Still needed: a thunderstorm.")) {
            told(ann, "- " + line);
        }
        desk();
        sync(() -> {
            flame(0).setType(Material.AIR);
            flame(1).setType(Material.AIR);
            flame(1).getRelative(0, -1, 0).setType(Material.AIR);
            return null;
        });
        hand(ann, page("vigil"));
        pause(10);
        forget();
        click(ann, centre);
        told(ann, "The reading can't begin yet:");
        told(ann, "- The north bookshelf needs a candle on top.");
        told(ann, "- The east bookshelf is missing, 4 blocks from the lectern.");
        check(isPage(held(ann)), "she should keep the page");
    }

    private void titheChecklist() throws Exception {
        sync(() -> {
            clearDiamond();
            for (int i = 0; i < 4; i++) {
                pedestal(i).setType(Material.AIR);
            }
            centre.setType(Material.CRYING_OBSIDIAN);
            return null;
        });
        forget();
        begin(ann);
        told(ann, "- No Cauldrons around the Crying Obsidian. They belong 7, 10, 13 or 16 blocks from it.");
        sync(() -> {
            cauldron(1, 10).setType(Material.CAULDRON);
            cauldron(2, 10).setType(Material.CAULDRON);
            // Left over from trying another size
            cauldron(0, 16).setType(Material.CAULDRON);
            world.setFullTime(6000);
            return null;
        });
        pause(10);
        forget();
        begin(ann);
        for (String line : List.of("Missing Cauldron, 10 blocks north of the Crying Obsidian.", "Missing Cauldron, 10 blocks west of the Crying Obsidian.",
                "The Red Nether Bricks floor is incomplete: 220 of 220 missing, the nearest 1 north of the Crying Obsidian.",
                "The east Cauldron waits for 6 Ghast Tear.", "Still needed: night.")) {
            told(ann, "- " + line);
        }
        told(ann, "- The Crying Obsidian waits for 1 Totem Of Undying.");
        openTithe();
        bleed(ann, 0, SMALL);
        about(health(ann), 17, "it should begin once all is right");
    }

    private Block flame(int point) {
        return Point.values()[point].from(centre, 4).getRelative(0, 1, 0);
    }

    private void desk() throws Exception {
        sync(() -> {
            centre.setType(Material.LECTERN);
            for (int i = 0; i < 4; i++) {
                flame(i).getRelative(0, -1, 0).setType(Material.BOOKSHELF);
                flame(i).setType(i == 0 ? Material.CANDLE : Material.RED_CANDLE);
            }
            ann.bukkit.teleport(at(-1.5, -1.5));
            world.setFullTime(18000);
            return null;
        });
        pause(4);
    }

    private ItemStack page(String rite) throws Exception {
        return sync(() -> rites.readings().page(rite));
    }

    private void layPage(String rite) throws Exception {
        hand(ann, page(rite));
        pause(10);
        click(ann, centre);
        check(displays() == 1 && held(ann).isEmpty(), "the page should lie on the lectern");
        pause(10);
    }

    private void startReading() throws Exception {
        hand(ann, new ItemStack(Material.WRITABLE_BOOK));
        pause(10);
        click(ann, centre);
        pause(4);
        check(held(ann).isEmpty() && sync(() -> rites.readings().reading(centre)) != null, "the reading should begin");
    }

    private List<Point> awaitTurn() throws Exception {
        await(400, () -> rites.readings().reading(centre).isWaiting());
        check(sync(() -> rites.readings().reading(centre).isWaiting()), "it should be her turn");
        return sync(() -> rites.readings().reading(centre).order());
    }

    private void touch(Point point) throws Exception {
        click(ann, flame(point.ordinal()));
        pause(4);
    }

    private boolean ended() throws Exception {
        pause(6);
        return sync(() -> rites.readings().reading(centre)) == null;
    }

    private static boolean isPage(ItemStack item) {
        return item != null && item.getItemMeta() instanceof BookMeta meta && "Torn Page".equals(meta.getTitle());
    }

    private void pagesInChests() throws Exception {
        Block block = centre.getRelative(3, 0, 0);
        int places = 0;
        for (var page : List.copyOf(sync(() -> rites.readings().pages().values()))) {
            check(!page.places().isEmpty(), page.rite() + " should be found somewhere");
            for (double chance : new double[] {1, 0}) {
                sync(() -> {
                    rites.getConfig().set("pages." + page.rite() + ".chance", chance);
                    rites.saveConfig();
                    rites.reload();
                    return null;
                });
                for (NamespacedKey place : page.places()) {
                    places++;
                    long found = sync(() -> {
                        block.setType(Material.AIR);
                        block.setType(Material.CHEST);
                        var chest = (org.bukkit.block.Chest) block.getState();
                        chest.setLootTable(Bukkit.getLootTable(place));
                        chest.update();
                        // As a player would. Looking inside from code doesn't fill it.
                        ann.click(block);
                        ann.bukkit.closeInventory();
                        return java.util.Arrays.stream(((org.bukkit.block.Chest) block.getState()).getInventory().getContents())
                                .filter(RitesTest::isPage).count();
                    });
                    check(found == (int) chance, place + " should have " + (int) chance + " pages at a chance of " + chance + ", got " + found);
                }
            }
        }
        check(places == 24, "every place should be tried, got " + places);
        sync(() -> {
            block.setType(Material.AIR);
            rites.saveResource("config.yml", true);
            rites.reload();
            return null;
        });
    }

    private void pageRead() throws Exception {
        for (String rite : List.of("calling", "vigil", "tithe", "return")) {
            ItemStack page = page(rite);
            checkBook(page, List.of("Torn Page", "Lectern", "Four Bookshelves", "3 empty blocks", "Candle", "Book and Quill", "must be dark", "same order", "sneak by the Lectern"));
            String hint = PlainTextComponentSerializer.plainText().serialize(((BookMeta) page.getItemMeta()).page(1));
            check(!hint.contains("Magnet") && !hint.contains("Night") && !hint.contains("hearts") && !hint.contains("Soulbound"), "a page should only hint: " + hint);
            check(sync(() -> Bukkit.getCraftingRecipe(new ItemStack[] {page, new ItemStack(Material.WRITABLE_BOOK), null, null, null, null, null, null, null}, world)) == null,
                    "a page should not be copied");
        }
        desk();
        // The button is held down for a while.
        hand(ann, page("vigil"));
        for (int i = 0; i < 5; i++) {
            click(ann, centre);
            pause(4);
        }
        check(displays() == 1 && held(ann).isEmpty(), "a held button should lay it once");
        pause(10);
        startReading();
        for (int round = 0; round < 3; round++) {
            List<Point> order = awaitTurn();
            check(order.size() == 3 + round, "round " + round + " should show " + (3 + round) + ", got " + order);
            for (Point point : order) {
                touch(point);
            }
        }
        check(sync(() -> Candles.isLit(flame(0)) && Candles.isLit(flame(3))), "all candles should burn at the end");
        // Looking up only starts the bow again.
        sync(() -> {
            bow(ann);
            return null;
        });
        pause(40);
        turn(0, -20);
        pause(10);
        sync(() -> {
            bow(ann);
            return null;
        });
        pause(40);
        check(displays() == 1, "it should take a whole bow");
        pause(30);
        check(ended() && displays() == 0, "the page should be gone");
        ItemStack book = sync(() -> java.util.Arrays.stream(ann.bukkit.getInventory().getContents())
                .filter(item -> item != null && item.getType() == Material.WRITTEN_BOOK).findFirst().orElse(null));
        check(book != null && !isPage(book) && "The Vigil".equals(((BookMeta) book.getItemMeta()).getTitle()), "she should have the book, got " + book);
        check(count(Material.WRITABLE_BOOK) == 0, "the quill should be used up");
    }

    private void ruined(String reason) throws Exception {
        check(ended(), "it should be over: " + reason);
        told(ann, reason + " The Book and Quill is ruined, but the page is not.");
        check(displays() == 1 && count(Material.WRITABLE_BOOK) == 0 && count(Material.WRITTEN_BOOK) == 0, "only the page should be left");
    }

    private void pageMistakes() throws Exception {
        desk();
        layPage("calling");
        startReading();
        List<Point> order = awaitTurn();
        touch(order.getFirst());
        touch(order.getFirst());
        // The same candle again so soon is a held button, not a mistake.
        check(sync(() -> rites.readings().reading(centre)) != null, "a held button should be forgiven");
        touch(java.util.Arrays.stream(Point.values()).filter(point -> point != order.get(0) && point != order.get(1)).findFirst().orElseThrow());
        ruined("The words blur.");
        check(sync(() -> !Candles.isLit(flame(0)) && !Candles.isLit(flame(1))), "the candles should go out");

        startReading();
        awaitTurn();
        pause(300);
        ruined("The moment has passed.");

        startReading();
        stand(ann, 0, -8);
        check(!ended(), "there should be room to stand back and watch");
        stand(ann, 0, -10);
        ruined("You left the page.");
        stand(ann, -1.5, -1.5);

        startReading();
        sync(() -> {
            flame(2).setType(Material.AIR);
            return null;
        });
        ruined("The altar is broken.");
        sync(() -> {
            flame(2).setType(Material.CANDLE);
            return null;
        });

        // Nobody is to blame for a reload.
        startReading();
        sync(() -> {
            rites.reload();
            return null;
        });
        check(dropped(Material.WRITABLE_BOOK) + count(Material.WRITABLE_BOOK) == 1 && displays() == 1, "a reload should give the quill back");
        hand(ann, null);
        pause(50);
        check(displays() == 1, "the page should wait");
        sync(() -> {
            ann.bukkit.getInventory().clear();
            return null;
        });
        click(ann, centre);
        check(displays() == 0 && isPage(held(ann)), "an empty hand should take the page back");
        pause(10);
        layPage("calling");
        sync(() -> {
            centre.setType(Material.AIR);
            return null;
        });
        pause(50);
        check(displays() == 0 && dropped(Material.WRITTEN_BOOK) + count(Material.WRITTEN_BOOK) == 1, "breaking the lectern should drop the page");
    }

    private void tooBright(String why) throws Exception {
        hand(ann, new ItemStack(Material.WRITABLE_BOOK));
        pause(10);
        forget();
        click(ann, centre);
        whispered("It is too bright here. The flames need darkness.");
        check(held(ann).getType() == Material.WRITABLE_BOOK && displays() == 1, "nothing should be taken: " + why);
    }

    private void room(Material material) throws Exception {
        sync(() -> {
            for (int x = -6; x <= 6; x++) {
                for (int z = -6; z <= 6; z++) {
                    boolean isWall = Math.abs(x) == 6 || Math.abs(z) == 6;
                    for (int y = 0; y <= 4; y++) {
                        if (isWall || y == 4) {
                            centre.getRelative(x, y, z).setType(material);
                        }
                    }
                }
            }
            return null;
        });
    }

    /** Waits for the light, which the server works out in real time. */
    private void awaitLight(boolean bright) throws Exception {
        for (int waited = 0; waited < 3000 && sync(() -> centre.getRelative(0, 1, 0).getLightLevel() > 4) != bright; waited += 10) {
            Thread.sleep(10);
        }
    }

    private void pageDarkness() throws Exception {
        desk();
        sync(() -> {
            world.setFullTime(6000);
            return null;
        });
        pause(4);
        hand(ann, page("vigil"));
        forget();
        click(ann, centre);
        whispered("It is too bright here. The flames need darkness.");
        check(displays() == 1, "the page can still be laid");
        tooBright("by day");
        try {
            room(Material.STONE);
            awaitLight(false);
            // Four candles that still burn from the last reading are no obstacle.
            sync(() -> {
                for (int i = 0; i < 4; i++) {
                    Candles.set(flame(i), true);
                }
                return null;
            });
            Thread.sleep(300);
            startReading();
            sync(() -> {
                rites.reload();
                centre.getRelative(1, 1, 0).setType(Material.GLOWSTONE);
                return null;
            });
            awaitLight(true);
            tooBright("a lit room");
        } finally {
            sync(() -> {
                centre.getRelative(1, 1, 0).setType(Material.AIR);
                return null;
            });
            room(Material.AIR);
        }
        sync(() -> {
            world.setFullTime(18000);
            return null;
        });
        pause(4);
        awaitLight(false);
        startReading();
    }

    private void pageRefusals() throws Exception {
        // Built as small as it was in 0.6.0
        sync(() -> {
            centre.setType(Material.LECTERN);
            for (Point point : Point.values()) {
                point.from(centre, 2).setType(Material.BOOKSHELF);
                point.from(centre, 2).getRelative(0, 1, 0).setType(Material.CANDLE);
            }
            return null;
        });
        hand(ann, page("tithe"));
        forget();
        click(ann, centre);
        told(ann, "- The north bookshelf is missing, 4 blocks from the lectern.");
        check(isPage(held(ann)), "the page should stay in her hand");
        sync(() -> {
            for (Point point : Point.values()) {
                point.from(centre, 2).getRelative(0, 1, 0).setType(Material.AIR);
                point.from(centre, 2).setType(Material.AIR);
            }
            return null;
        });
        pause(10);
        desk();
        sync(() -> {
            flame(3).setType(Material.AIR);
            return null;
        });
        hand(ann, page("tithe"));
        forget();
        click(ann, centre);
        told(ann, "- The west bookshelf needs a candle on top.");
        check(displays() == 0 && isPage(held(ann)), "she should keep the page");
        desk();
        layPage("tithe");
        hand(ann, new ItemStack(Material.STICK));
        forget();
        click(ann, centre);
        whispered("Use a Book and Quill to write it down, or take the page with an empty hand.");
        ItemStack written = new ItemStack(Material.WRITABLE_BOOK);
        written.editMeta(BookMeta.class, meta -> meta.addPages(net.kyori.adventure.text.Component.text("My diary")));
        hand(ann, written);
        pause(10);
        forget();
        click(ann, centre);
        whispered("There is writing in that book already.");
        check(held(ann).equals(written) && displays() == 1, "a diary should be safe");

        // Someone else can't spoil it.
        FakePlayer ben = join("Ben");
        startReading();
        List<Point> order = awaitTurn();
        sync(() -> {
            ben.click(flame((order.getFirst().ordinal() + 1) % 4));
            ben.click(centre);
            return null;
        });
        check(!ended() && displays() == 1, "Ben should not disturb it");
        sync(() -> {
            rites.reload();
            return null;
        });
        for (int i = 0; i < 4; i++) {
            int point = i;
            sync(() -> {
                flame(point).setType(Material.AIR);
                flame(point).getRelative(0, -1, 0).setType(Material.AIR);
                return null;
            });
        }
        sync(() -> {
            centre.setType(Material.AIR);
            return null;
        });
        pause(50);
        sync(() -> {
            centre.setType(Material.LECTERN);
            return null;
        });
        hand(ann, page("tithe"));
        click(ann, centre);
        check(sync(() -> ((org.bukkit.block.data.type.Lectern) centre.getBlockData()).hasBook()), "an ordinary lectern should hold a page like any book");
    }

    private void solo() throws Exception {
        lay(ann, Material.DIAMOND_CHESTPLATE);
        begin(ann);
        gifts(ann);
        check(displays() == 5, "expected 5 displays, got " + displays());
        walk(ann, 3, 1);
        stand(ann, 0, -1.6);
        bowAll(ann);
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
        begin(ann);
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
            check(held(ann).getAmount() == 64, item + " should not be placed before it begins");
        }
        pause(10);
        begin(ann);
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
        begin(ann);
        gift(ann, 0, 64);
        gift(ann, 2, 64);
        broken(1);
    }

    private void backwards() throws Exception {
        lay(ann, Material.DIAMOND_CHESTPLATE);
        begin(ann);
        gifts(ann);
        walk(ann, 1, -1);
        broken(1);
    }

    private void bookAgain() throws Exception {
        lay(ann, Material.DIAMOND_CHESTPLATE);
        begin(ann);
        gift(ann, 0, 16);
        pause(10);
        forget();
        begin(ann);
        check(displays() == 2 && sync(() -> ann.lately().stream().noneMatch(said -> said.contains("begin yet"))), "the rite should go on");
        gift(ann, 1, 16);
        check(displays() == 3, "and take the next gift");
    }

    private void stormEnds() throws Exception {
        lay(ann, Material.DIAMOND_CHESTPLATE);
        begin(ann);
        gift(ann, 0, 16);
        weather(false);
        pause(25);
        broken(1);
    }

    private void timeout() throws Exception {
        lay(ann, Material.DIAMOND_CHESTPLATE);
        begin(ann);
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
        begin(ann);
        gift(ann, 0, 64);
        check(displays() == 1, "the caller can't give for Ben");
        gift(ben, 0, 64);
        gift(cat, 1, 64);
        gift(ann, 2, 64);
        gift(ann, 3, 64);
        check(held(ben).getAmount() == 48, "helpers should not raise the price");
        walk(ann, 3, 1);
        stand(ann, 0, -1.6);
        bowAll(ann);
        pause(70);
        check(displays() == 5, "Ben and Cat haven't stepped in yet");
        stand(ben, 1.6, 0);
        stand(cat, -1.6, 0);
        bowAll(ann, ben, cat);
        pause(80);
        check(level(gear().getFirst()) == 1, "it should have Magnet I");
    }

    private void helperLeaves() throws Exception {
        FakePlayer ben = join("Ben");
        lay(ann, Material.DIAMOND_CHESTPLATE);
        stand(ben, 0, -3.2);
        begin(ann);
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
        begin(ann);
        check(sync(() -> circle.stream().noneMatch(Villager::isAware)), "villagers should be held");
        gifts(ann);
        walk(ann, 3, 1);
        stand(ann, 0, -1.6);
        pause(40);
        bowAll(ann);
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
        begin(ann);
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
        begin(ann);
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
        begin(ann);
        gift(ann, 0, 16);
        check(sync(fool::isAware), "the nitwit should wander");
        for (int i = 1; i < 4; i++) {
            gift(ann, i, 16);
        }
        walk(ann, 3, 1);
        stand(ann, 0, -1.6);
        bowAll(ann);
        check(displays() == 5, "can't end without the nitwit");
        sync(() -> new PlayerInteractEntityEvent(ann.bukkit, fool, EquipmentSlot.HAND).callEvent());
        check(!sync(fool::isAware), "the nitwit should be fetched");
        // However far it wandered, it has to walk back.
        await(400, () -> fool.getLocation().distance(centre.getLocation().add(0.5, 0, 0.5)) < 2);
        bowAll(ann);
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
        begin(ann);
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
        begin(ann);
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
        pause(290);
        check(sight(gear().getFirst()) == 0, "nothing should happen before the bow is over");
        pause(20);
        sync(() -> {
            ann.bukkit.setSneaking(false);
            return null;
        });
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
        begin(ann);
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
        begin(ann);
        hand(ann, new ItemStack(LIGHTS[0], 64));
        click(ann, pedestal(0));
        pause(2);
        check(displays() == 2, "the rite should begin once it is dark");
    }

    private void vigilApples() throws Exception {
        darkAltar();
        lay(ann, Material.DIAMOND_HELMET);
        pause(10);
        begin(ann);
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
        begin(ann);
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
        begin(ann);
        offerLights(ann);
        light(ann, 0);
        light(ann, 2);
        vigilBroken();
    }

    private void vigilLate() throws Exception {
        darkAltar();
        lay(ann, Material.DIAMOND_HELMET);
        begin(ann);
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
        begin(ann);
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
        begin(ann);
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
        // Had the torch or the rising not counted, the bow would be over long before this.
        pause(280);
        check(sight(gear().getFirst()) == 0, "it should have started again");
        pause(110);
        check(sight(gear().getFirst()) == 1, "it should end after a whole bow");
    }

    private void vigilGroup() throws Exception {
        darkAltar();
        FakePlayer ben = join("Ben");
        FakePlayer cat = join("Cat");
        lay(ann, Material.DIAMOND_HELMET);
        stand(ben, 0, -3.2);
        stand(cat, 3.2, 0);
        begin(ann);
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
        pause(390);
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
        begin(ann);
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
        begin(ann);
        pause(80);
        check(sight(gear().getFirst()) == 1, "it should succeed, and heads are free after the bow");
    }

    private void vigilHelperLooksUp() throws Exception {
        darkAltar();
        FakePlayer ben = join("Ben");
        lay(ann, Material.DIAMOND_HELMET);
        stand(ben, 0, -3.2);
        begin(ann);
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
            config.set("tithe", null);
            config.set("rites.calling.answer", null);
            config.set("magnet.speed", 0.7);
            config.set("rites.calling.capacity.max-items", 3);
            rites.saveConfig();
            rites.reload();
            check(rites.rites().keySet().equals(java.util.Set.of("calling", "vigil")), "should gain the vigil, has " + rites.rites().keySet());
            String saved = Files.readString(rites.getDataPath().resolve("config.yml"));
            check(saved.contains("speed: 0.7") && saved.contains("rites:night_sight") && saved.contains("config-version: 12") && saved.contains("wither_skeleton_skull") && !saved.contains("capacity"), "should be saved with the owner's settings");
            check(rites.rites().get("vigil").steps().size() == 4, "the vigil should be whole");
            check(rites.guides().containsKey("tithe"), "should gain the tithe");
            check("full".equals(rites.getConfig().getString("effects")) && saved.contains("effects: full"), "should gain the effects");
            check(rites.readings().pages().keySet().equals(java.util.Set.of("calling", "vigil", "tithe", "return")), "should gain the pages");
            for (String item : List.of("golden_carrot", "diamond")) {
                rites.getConfig().set("config-version", 2);
                rites.getConfig().set("rites.vigil.offerings.north.item", item);
                rites.saveConfig();
                rites.reload();
                Material expected = item.equals("diamond") ? Material.DIAMOND : Material.GOLDEN_APPLE;
                check(rites.rites().get("vigil").offerings().get(Point.NORTH).item() == expected, item + " should become " + expected);
            }
            for (String path : List.of("rites.calling.steps", "rites.vigil.steps")) {
                // As they were in 0.7.0
                var steps = new ArrayList<java.util.Map<?, ?>>(rites.getConfig().getMapList(path));
                steps.removeIf(step -> path.contains("calling") && "bow".equals(step.get("act")));
                steps.add(java.util.Map.of("act", "gather", "seconds", 30));
                rites.getConfig().set(path, steps);
            }
            rites.getConfig().set("tithe.seconds.close", 60);
            rites.getConfig().set("tithe.offerings.centre", null);
            rites.getConfig().set("tithe.offerings.north.item", "totem_of_undying");
            rites.getConfig().set("config-version", 5);
            rites.getConfig().set("tithe.monster-damage", null);
            rites.getConfig().set("tithe.heart-loss", 0.3);
            var sizes = new ArrayList<java.util.Map<Object, Object>>();
            for (var size : rites.getConfig().getMapList("tithe.sizes")) {
                var old = new java.util.LinkedHashMap<Object, Object>(size);
                old.put("radius", 4 + 2 * sizes.size());
                old.remove("hearts");
                sizes.add(old);
            }
            rites.getConfig().set("tithe.sizes", sizes);
            rites.getConfig().set("tithe.offerings.west.amounts", List.of(2, 3, 4, 5));
            rites.getConfig().set("tithe.life-steal.monsters", 0.2);
            rites.getConfig().set("tithe.full-moon.minutes", 5);
            rites.saveConfig();
            rites.reload();
            check(rites.getConfig().contains("tithe.monster-damage", true) && rites.getConfig().getDouble("tithe.heart-loss") == 0.3, "an older tithe should gain the monsters' damage");
            check(rites.getConfig().getMapList("tithe.sizes").stream().map(size -> size.get("radius")).toList().equals(List.of(7, 10, 13, 16)), "the arenas should grow");
            check(rites.getConfig().getIntegerList("tithe.offerings.west.amounts").equals(List.of(1, 2, 3, 4)), "echo shards should be fewer");
            check(!rites.getConfig().contains("tithe.life-steal", true) && !rites.getConfig().contains("tithe.full-moon", true), "life steal should be gone");
            check(rites.getConfig().getMapList("tithe.sizes").stream().map(size -> size.get("hearts")).toList().equals(List.of(1, 3, 6, 10)), "sizes should give hearts");
            check(rites.guides().containsKey("tithe"), "the tithe should still load");
            check(rites.getConfig().getMapList("rites.calling.steps").stream().map(step -> step.get("act")).toList().equals(List.of("offer", "walk", "bow")), "the calling should end with a bow");
            check(rites.getConfig().getMapList("rites.vigil.steps").stream().map(step -> step.get("act")).toList().equals(List.of("offer", "kindle", "watch", "bow")), "so should the vigil");
            check(rites.rites().get("calling").steps().size() == 3 && !rites.getConfig().contains("tithe.seconds.close", true), "and nothing should wait for a bell");
            check("totem_of_undying".equals(rites.getConfig().getString("tithe.offerings.centre.item")) && "heart_of_the_sea".equals(rites.getConfig().getString("tithe.offerings.north.item")), "the totem should move to the middle");
            // As the return was in 0.11.0
            rites.getConfig().set("config-version", 11);
            rites.getConfig().set("return.distance", 50);
            rites.getConfig().set("return.seconds", 75);
            rites.getConfig().set("return.spirits", null);
            rites.getConfig().set("return.spirits.count", 5);
            rites.getConfig().set("return.spirits.speed", 4.5);
            rites.getConfig().set("return.spirits.touches", 4);
            rites.saveConfig();
            rites.reload();
            var soul = rites.returns().rite();
            check(soul.distance() == 45 && soul.seconds() == 75 && soul.spirits().first() == 2 && soul.spirits().touches() == 4, "the return should change, but not what the owner chose: " + soul);
            check(!rites.getConfig().contains("return.spirits.count", true), "and lose what it no longer needs");
            rites.getConfig().set("rites.vigil", null);
            rites.saveConfig();
            rites.reload();
            check(rites.rites().keySet().equals(java.util.Set.of("calling")), "a deleted rite should stay deleted");
            rites.saveResource("config.yml", true);
            rites.reload();
            return null;
        });
    }

    // The show

    private <T extends org.bukkit.entity.Display> long seen(Class<T> kind) throws Exception {
        return sync(() -> world.getEntitiesByClass(kind).stream().filter(display -> {
            var size = display.getTransformation().getScale();
            return size.x() > 0.01 && size.y() > 0.01 && size.z() > 0.01;
        }).count());
    }

    private long runes() throws Exception {
        return seen(org.bukkit.entity.TextDisplay.class);
    }

    private long blood() throws Exception {
        return sync(() -> world.getEntitiesByClass(org.bukkit.entity.BlockDisplay.class).stream()
                .filter(display -> display.getBlock().getMaterial() == Material.RED_CONCRETE && display.getTransformation().getScale().y() > 0.01).count());
    }

    /** Waits for the show to end, and checks that it took everything with it. */
    private void curtain() throws Exception {
        await(600, () -> rites.stage().running() == 0);
        check(sync(() -> rites.stage().running()) == 0, "the show should end");
        check(sync(() -> world.getEntitiesByClass(org.bukkit.entity.TextDisplay.class).isEmpty()
                && world.getEntitiesByClass(org.bukkit.entity.BlockDisplay.class).isEmpty()), "nothing of it should be left");
    }

    private void showCalling() throws Exception {
        lay(ann, Material.DIAMOND_CHESTPLATE);
        begin(ann);
        pause(30);
        long early = runes();
        check(early > 0, "runes should appear at once");
        gifts(ann);
        pause(20);
        long later = runes();
        check(later > early, "there should be more after the offerings, " + early + " and then " + later);
        walk(ann, 3, 1);
        pause(20);
        long most = runes();
        check(most > later && most >= 80, "and most after the walk: " + most);
        check(sync(() -> world.getEntitiesByClass(org.bukkit.entity.TextDisplay.class).stream().anyMatch(rune -> rune.getY() > centre.getY() + 18)), "some should be in the sky");
        check(seen(org.bukkit.entity.BlockDisplay.class) == 2, "a column of light should stand there");
        check(sync(() -> world.getEntitiesByClass(ItemDisplay.class).stream().anyMatch(item -> item.getTransformation().getTranslation().y() > 0.8)), "the chestplate should rise");
        stand(ann, 0, -1.6);
        bowAll(ann);
        pause(80);
        check(level(gear().getFirst()) == 1, "it should have Magnet I");
        curtain();
        check(sync(() -> world.getEntitiesByClass(ItemDisplay.class).iterator().next().getTransformation().getTranslation().y()) < 0.01, "the chestplate should come down");

        // A broken one cleans up as well.
        pause(10);
        lay(ann, Material.DIAMOND_CHESTPLATE);
        hand(ann, null);
        click(ann, centre);
        pause(10);
        lay(ann, Material.DIAMOND_CHESTPLATE);
        begin(ann);
        gift(ann, 1, 64);
        curtain();
    }

    private void showVigil() throws Exception {
        darkAltar();
        lay(ann, Material.DIAMOND_HELMET);
        begin(ann);
        offerLights(ann);
        kindle(ann);
        pause(20);
        long before = runes();
        check(before > 60, "the runes should be at their most, got " + before);
        hand(ann, null);
        for (int i = 0; i < 4; i++) {
            pause(810);
            click(ann, pedestal(i));
            pause(20);
            long now = runes();
            check(now < before, "each flame should take some, had " + before + ", then " + now);
            before = now;
        }
        check(before == 0, "nothing should be left in the dark, got " + before);
        awaitDark();
        check(sync(() -> Condition.isDark(centre, 12)), "the show should not shed light");
        stand(ann, 0, -1.6);
        sync(() -> {
            bow(ann);
            return null;
        });
        pause(400);
        check(sight(gear().getFirst()) == 1, "the helmet should have Night Sight");
        check(sync(() -> world.getEntitiesByClass(org.bukkit.entity.TextDisplay.class).stream()
                .filter(text -> PlainTextComponentSerializer.plainText().serialize(text.text()).equals("\u25C9")).count()) == 36, "eyes should open");
        curtain();
    }

    /** Blood that can be seen in this column, as heights above the altar's floor. */
    private List<Integer> bloodAt(int x, int z) throws Exception {
        return sync(() -> world.getEntitiesByClass(org.bukkit.entity.BlockDisplay.class).stream()
                .filter(display -> display.getBlock().getMaterial() == Material.RED_CONCRETE && display.getTransformation().getScale().y() > 0.01)
                .filter(display -> display.getLocation().getBlockX() == centre.getX() + x && display.getLocation().getBlockZ() == centre.getZ() + z)
                .map(display -> display.getLocation().getBlockY() - centre.getY()).sorted().toList());
    }

    private void showTithe() throws Exception {
        openTithe();
        sync(() -> {
            // Past the edge to the north east, a wall with a dry block behind it. To the south west, a hole two deep.
            for (int[] at : new int[][] {{5, -4}, {6, -4}, {4, -5}, {4, -6}, {5, -6}, {6, -5}}) {
                centre.getRelative(at[0], 0, at[1]).setType(Material.STONE);
            }
            centre.getRelative(-5, -1, 4).setType(Material.AIR);
            centre.getRelative(-5, -2, 4).setType(Material.AIR);
            return null;
        });
        for (int i = 0; i < 4; i++) {
            bleed(ann, i, SMALL);
            pause(10);
            // One in the cauldron and one across the floor for each
            check(blood() == 2 * (i + 1), "blood should run after cut " + (i + 1) + ", got " + blood());
            calm();
            check(displays() == 1 && sync(() -> world.getEntitiesByClass(ItemDisplay.class).iterator().next().getTransformation().getTranslation().y()) > 0, "the totem should hang in the air");
            slay(ann);
        }
        check(hearts(ann) == 1 && displays() == 0, "Ann should gain a heart, and the totem should be spent");
        pause(50);
        long flood = blood();
        // Every tile but the four cauldrons, next to what pours over them and what ran before.
        check(flood > 200, "the whole floor and more should be under blood, got " + flood);
        check(bloodAt(4, 3).equals(List.of(0)) && bloodAt(3, 6).equals(List.of(0)), "it should run over the edge, " + bloodAt(4, 3) + bloodAt(3, 6));
        check(bloodAt(5, -5).isEmpty() && bloodAt(5, -4).isEmpty(), "it should not run through walls");
        check(bloodAt(-5, 4).equals(List.of(-2, -1, 0)), "it should fall into the hole, got " + bloodAt(-5, 4));
        check(bloodAt(0, 16).isEmpty() && bloodAt(10, 10).isEmpty(), "it should end somewhere");
        pause(50);
        check(blood() < flood, "it should drain");
        curtain();
        sync(() -> {
            centre.getRelative(-5, -1, 4).setType(Material.GRASS_BLOCK);
            centre.getRelative(-5, -2, 4).setType(Material.DIRT);
            return null;
        });
        check(sync(() -> DiamondAltar.floor(SMALL).stream().filter(tile -> centre.getRelative(tile.x(), 0, tile.z()).getType() != Material.AIR).count()) == 4,
                "only the cauldrons should stand there");
    }

    private void showReading() throws Exception {
        desk();
        layPage("vigil");
        startReading();
        for (int round = 0; round < 3; round++) {
            for (Point point : awaitTurn()) {
                touch(point);
            }
        }
        pause(20);
        check(runes() > 60, "the runes should be at their most, got " + runes());
        sync(() -> {
            bow(ann);
            return null;
        });
        pause(80);
        check(ended(), "the reading should be done");
        curtain();
    }

    private void showDetail() throws Exception {
        for (String detail : List.of("low", "off")) {
            sync(() -> {
                rites.getConfig().set("effects", detail);
                rites.saveConfig();
                rites.reload();
                return null;
            });
            openTithe();
            bleed(ann, 0, SMALL);
            pause(20);
            check(detail.equals("off") ? runes() == 0 : runes() > 0 && runes() <= 16, detail + " should show less, got " + runes());
            check(seen(org.bukkit.entity.BlockDisplay.class) == (detail.equals("off") ? 1 : 2), "and no light in the sky");
            calm();
            slay(ann);
            for (int i = 1; i < 4; i++) {
                bleed(ann, i, SMALL);
                calm();
                slay(ann);
            }
            check(hearts(ann) == 1, "the rite should go as ever");
            curtain();
            reset();
        }
        sync(() -> {
            rites.saveResource("config.yml", true);
            rites.reload();
            return null;
        });
        // Nothing stays when the plugin has to stop halfway.
        openTithe();
        bleed(ann, 0, SMALL);
        pause(20);
        sync(() -> {
            rites.reload();
            return null;
        });
        check(sync(() -> world.getEntitiesByClass(org.bukkit.entity.Display.class).stream().allMatch(ItemDisplay.class::isInstance)), "a reload should clear the stage");
        check(displays() == 1 && sync(() -> world.getEntitiesByClass(ItemDisplay.class).iterator().next().getTransformation().getTranslation().y()) < 0.01,
                "only the totem should be left, back where it was laid");
    }

    // The tithe

    private static final int SMALL = 7;
    private static final int LARGE = 16;
    private static final Material[] LIVES = {Material.HEART_OF_THE_SEA, Material.GHAST_TEAR, Material.WITHER_SKELETON_SKULL, Material.ECHO_SHARD};

    private Block cauldron(int point, int radius) {
        return Point.values()[point].from(centre, radius);
    }

    private void diamond(int radius) throws Exception {
        sync(() -> {
            world.setFullTime(4 * 24000 + 14000);
            for (int i = 0; i < 4; i++) {
                pedestal(i).setType(Material.AIR);
            }
            centre.setType(Material.CRYING_OBSIDIAN);
            for (int i = 0; i < 4; i++) {
                cauldron(i, radius).setType(Material.CAULDRON);
            }
            DiamondAltar.floor(radius).forEach(tile -> centre.getRelative(tile.x(), -1, tile.z()).setType(Material.RED_NETHER_BRICKS));
            return null;
        });
    }

    /** Leaves nothing of a diamond for the next scenario. */
    private void clearDiamond() {
        for (int x = -17; x <= 17; x++) {
            for (int z = -17; z <= 17; z++) {
                centre.getRelative(x, -1, z).setType(Material.GRASS_BLOCK);
                centre.getRelative(x, 0, z).setType(Material.AIR);
            }
        }
    }

    private void forgetFates() throws ReflectiveOperationException {
        var field = rites.fates().getClass().getDeclaredField("fates");
        field.setAccessible(true);
        ((java.util.Map<?, ?>) field.get(rites.fates())).clear();
        for (String key : List.of("heart_loss", "tithe_hearts")) {
            ann.bukkit.getAttribute(Attribute.MAX_HEALTH).removeModifier(new NamespacedKey("rites", key));
        }
    }

    private void giveLives(FakePlayer giver, int radius, int[] amounts) throws Exception {
        for (int i = 0; i < 4; i++) {
            hand(giver, new ItemStack(LIVES[i], LIVES[i].getMaxStackSize()));
            click(giver, cauldron(i, radius));
            check(sync(() -> giver.bukkit.getInventory().getItemInMainHand().getAmount()).equals(LIVES[i].getMaxStackSize() - amounts[0 + i]), LIVES[i] + " should cost " + amounts[i]);
            pause(2);
        }
        hand(giver, new ItemStack(Material.TOTEM_OF_UNDYING));
        click(giver, centre);
        check(held(giver).isEmpty(), "the middle should take the totem");
        pause(10);
        hand(giver, new ItemStack(Material.DIAMOND_SWORD));
    }

    private List<Mob> monsters() {
        return world.getEntitiesByClass(Mob.class).stream().filter(mob -> mob instanceof Monster && mob.isValid()).toList();
    }

    /** Waits for the wave, and keeps it from fighting, so that a scenario decides who gets hurt. */
    private void calm() throws Exception {
        await(100, () -> !monsters().isEmpty());
        sync(() -> {
            monsters().forEach(monster -> monster.setAI(false));
            return null;
        });
    }

    private void slay(FakePlayer hunter) throws Exception {
        sync(() -> {
            monsters().forEach(monster -> monster.damage(1000, hunter.bukkit));
            return null;
        });
        pause(6);
    }

    /** Opens a small tithe with Ann and whoever is inside, up to the first cut. */
    private void openTithe() throws Exception {
        diamond(SMALL);
        giveLives(ann, SMALL, new int[] {1, 4, 1, 1});
        check(displays() == 5, "five gifts should wait, got " + displays());
        pause(10);
        begin(ann);
        check(displays() == 1, "it should take all but the totem, left: " + displays());
    }

    private void bleed(FakePlayer giver, int point, int radius) throws Exception {
        click(giver, cauldron(point, radius));
        pause(2);
    }

    private double health(FakePlayer player) throws Exception {
        return sync(() -> player.bukkit.getHealth());
    }

    private void health(FakePlayer player, double health) throws Exception {
        sync(() -> {
            player.bukkit.setHealth(health);
            return null;
        });
    }

    private double most(FakePlayer player) throws Exception {
        return sync(() -> player.bukkit.getAttribute(Attribute.MAX_HEALTH).getValue());
    }

    private int hearts(FakePlayer player) throws Exception {
        return sync(() -> rites.fates().hearts(player.bukkit.getUniqueId()));
    }

    private int bereft(FakePlayer player) throws Exception {
        return sync(() -> rites.fates().bereftSeconds(player.bukkit.getUniqueId()));
    }

    private static void about(double actual, double expected, String what) {
        check(Math.abs(actual - expected) < 0.01, what + ": expected " + expected + ", got " + actual);
    }

    private static void about(int actual, int expected, String what) {
        check(actual <= expected && actual >= expected - 8, what + ": expected about " + expected + " seconds, got " + actual);
    }

    private void told(FakePlayer player, String message) throws Exception {
        pause(2);
        List<String> heard = sync(player::lately);
        check(heard.contains(message), player.bukkit.getName() + " should be told \"" + message + "\", got " + heard);
    }

    private void titheFailed(String reason, int seconds) throws Exception {
        pause(6);
        told(ann, reason + " The rite is broken.");
        about(bereft(ann), seconds, "Ann's loss");
        about(most(ann), 10, "Ann's most health");
        check(hearts(ann) == 0, "nobody should gain hearts");
        check(displays() == 0, "offerings should be gone");
    }

    private void titheSolo() throws Exception {
        openTithe();
        int[] waves = {2, 3, 4, 5};
        double[] left = {17, 14, 11, 8};
        for (int i = 0; i < 4; i++) {
            check(sync(this::monsters).isEmpty(), "nothing should come before cut " + (i + 1));
            begin(ann);
            bleed(ann, i, SMALL);
            check(sync(this::monsters).isEmpty(), "there should be a moment to step back");
            calm();
            check(sync(this::monsters).size() == waves[i], "wave " + (i + 1) + " should be " + waves[i] + ", got " + sync(this::monsters).size());
            Location mouth = cauldron(i, SMALL).getLocation().add(0.5, 0, 0.5);
            check(sync(() -> monsters().stream().allMatch(monster -> monster.getLocation().distance(mouth) < 6)), "they should rise around the cauldron");
            about(health(ann), left[i], "health after cut " + (i + 1));
            about(most(ann), left[i], "most health after cut " + (i + 1));
            // The button is still down.
            bleed(ann, i, SMALL);
            about(health(ann), left[i], "one click should be one cut");
            sync(() -> {
                ann.bukkit.heal(5);
                ann.bukkit.setFoodLevel(20);
                return null;
            });
            about(health(ann), left[i], "nothing should heal");
            int before = sync(() -> world.getEntitiesByClass(Item.class).size());
            sync(() -> {
                monsters().getFirst().damage(1000, ann.bukkit);
                return null;
            });
            pause(10);
            bleed(ann, Math.min(3, i + 1), SMALL);
            about(health(ann), left[i], "the next cauldron should wait for the whole wave");
            slay(ann);
            check(sync(() -> world.getEntitiesByClass(Item.class).size()) == before && sync(() -> world.getEntitiesByClass(org.bukkit.entity.ExperienceOrb.class).isEmpty()), "monsters should drop nothing");
        }
        check(hearts(ann) == 1, "she should gain a heart");
        about(health(ann), 22, "she should be healed");
        about(most(ann), 22, "her hearts should be back, and one more");
        check(bereft(ann) == 0, "nobody should be punished");
        curtain();
    }

    private void titheCuts() throws Exception {
        openTithe();
        health(ann, 4);
        bleed(ann, 0, SMALL);
        about(health(ann), 3, "a cut below the maximum should cost half a heart");
        about(most(ann), 17, "the maximum should drop all the same");
        calm();
        slay(ann);
        health(ann, 1);
        bleed(ann, 1, SMALL);
        titheFailed("Nobody is left standing.", 15 * 60 / 2);
        check(health(ann) >= 2, "nobody should die");
    }

    private void struck(org.bukkit.entity.EntityType type, double expected) throws Exception {
        double lost = sync(() -> {
            ann.bukkit.setHealth(14);
            ann.bukkit.setNoDamageTicks(0);
            monsters().stream().filter(monster -> monster.getType() == type).findFirst().orElseThrow().attack(ann.bukkit);
            return 14 - ann.bukkit.getHealth();
        });
        about(lost, expected, "a hit from a " + type);
    }

    private void titheDamage(org.bukkit.Difficulty difficulty) throws Exception {
        try {
            sync(() -> {
                world.setDifficulty(difficulty);
                return null;
            });
            diamond(LARGE);
            giveLives(ann, LARGE, new int[] {1, 10, 4, 4});
            begin(ann);
            bleed(ann, 0, LARGE);
            calm();
            slay(ann);
            bleed(ann, 1, LARGE);
            calm();
            check(sync(this::monsters).size() == 11, "the second wave should come");
            struck(org.bukkit.entity.EntityType.ZOMBIE, 3);
            pause(30);
            struck(org.bukkit.entity.EntityType.ZOMBIE, 3);
            struck(org.bukkit.entity.EntityType.WITHER_SKELETON, 8);
            sync(() -> {
                check(monsters().stream().allMatch(monster -> monster.getHealth() == 20), "health should not depend on the difficulty");
                check(monsters().stream().filter(monster -> monster.getAttribute(Attribute.SPAWN_REINFORCEMENTS) != null)
                        .allMatch(monster -> monster.getAttribute(Attribute.SPAWN_REINFORCEMENTS).getValue() == 0), "they should not call others");
                var arrow = monsters().stream().filter(monster -> monster.getType() == org.bukkit.entity.EntityType.SKELETON).findFirst().orElseThrow()
                        .launchProjectile(org.bukkit.entity.Arrow.class, new Vector(0, 1, 0));
                double expected = switch (difficulty) {
                    case EASY -> 3;
                    case HARD -> 2 / 1.5;
                    default -> 2;
                };
                about(arrow.getDamage(), expected, "an arrow");
                arrow.remove();
                ann.bukkit.setHealth(2);
                ann.bukkit.setNoDamageTicks(0);
                monsters().stream().filter(monster -> monster.getType() == org.bukkit.entity.EntityType.ZOMBIE).findFirst().orElseThrow().attack(ann.bukkit);
                return null;
            });
            told(ann, "A zombie hit you for 1.5 hearts, and you had 1 heart left.");
        } finally {
            sync(() -> {
                world.setDifficulty(org.bukkit.Difficulty.EASY);
                return null;
            });
        }
    }

    /** Up to a second wave on the largest altar, with everything in it standing still. */
    private void secondWave() throws Exception {
        diamond(LARGE);
        giveLives(ann, LARGE, new int[] {1, 10, 4, 4});
        begin(ann);
        bleed(ann, 0, LARGE);
        calm();
        slay(ann);
        bleed(ann, 1, LARGE);
        calm();
    }

    private void titheLateArrow() throws Exception {
        secondWave();
        sync(() -> {
            Mob skeleton = monsters().stream().filter(monster -> monster.getType() == org.bukkit.entity.EntityType.SKELETON).findFirst().orElseThrow();
            skeleton.teleport(at(0, 6));
            ann.bukkit.teleport(at(0, -2));
            skeleton.launchProjectile(org.bukkit.entity.Arrow.class, new Vector(0, 0.08, -1.2));
            // Something else brings her down while it flies.
            ann.bukkit.setNoDamageTicks(0);
            ann.bukkit.damage(1000);
            check(!ann.bukkit.isDead(), "falling should not kill");
            // Long enough for the arrow to be the first thing to hurt her.
            ann.bukkit.setNoDamageTicks(0);
            return null;
        });
        pause(40);
        check(bereft(ann) > 0, "it should be over");
        check(!sync(() -> ann.bukkit.isDead()), "the arrow should not kill her");
    }

    private void titheLateWither() throws Exception {
        secondWave();
        sync(() -> {
            ann.bukkit.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.WITHER, 200, 0));
            ann.bukkit.setFireTicks(200);
            // Too hungry to heal faster than she withers.
            ann.bukkit.setFoodLevel(6);
            return null;
        });
        fell(ann);
        pause(220);
        check(bereft(ann) > 0, "it should be over");
        check(!sync(() -> ann.bukkit.isDead()), "withering should not kill her");
    }

    private void titheRaisedSafe() throws Exception {
        FakePlayer ben = titheWithBen();
        bleed(ann, 0, SMALL);
        bleed(ben, 0, SMALL);
        calm();
        sync(() -> {
            ben.bukkit.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.WITHER, 400, 1));
            return null;
        });
        fell(ben);
        sync(() -> {
            ann.clickEntity(ben.bukkit);
            monsters().getFirst().attack(ben.bukkit);
            ben.bukkit.damage(1500);
            return null;
        });
        about(health(ben), 2, "nothing should hurt Ben right after he is raised");
        pause(35);
        about(health(ben), 2, "the withering should be gone");
        pause(20);
        sync(() -> {
            ben.bukkit.damage(1);
            return null;
        });
        about(health(ben), 1, "it should only last a moment");
    }

    private void titheConfined() throws Exception {
        secondWave();
        double[] furthest = {-100};
        int[] shoves = {0};
        sync(() -> {
            // Only the skeletons, and close to the edge, so that backing away from her leads out.
            monsters().stream().filter(monster -> monster.getType() != org.bukkit.entity.EntityType.SKELETON).forEach(Entity::remove);
            check(monsters().size() == 3, "three skeletons should be left");
            monsters().forEach(monster -> {
                monster.teleport(at(8, 7));
                monster.setAI(true);
            });
            ann.bukkit.teleport(at(6, 5));
            return null;
        });
        for (int i = 0; i < 300; i++) {
            int turn = i;
            sync(() -> {
                ann.bukkit.setHealth(ann.bukkit.getAttribute(Attribute.MAX_HEALTH).getValue());
                ann.bukkit.teleport(at(6, 5));
                for (Mob monster : monsters()) {
                    furthest[0] = Math.max(furthest[0], DiamondAltar.beyond(centre, LARGE, monster.getLocation()));
                    if (turn % 40 == 39) {
                        // As hard as a knockback sword hits.
                        monster.setVelocity(new Vector(0.8, 0.4, 0.8));
                        shoves[0]++;
                    }
                }
                return null;
            });
            pause(2);
        }
        check(bereft(ann) == 0 && sync(this::monsters).size() == 3 && shoves[0] == 21, "the fight should go on, shoves: " + shoves[0]);
        check(furthest[0] > -1.5, "they should have been at the edge, got to " + furthest[0]);
        check(furthest[0] < 2.5, "they should not get out, got " + furthest[0] + " beyond");
        getSLF4JLogger().info("CONFINED furthest {}", furthest[0]);
        sync(() -> {
            monsters().getFirst().teleport(at(20, 20));
            return null;
        });
        pause(4);
        check(sync(() -> monsters().stream().allMatch(monster -> DiamondAltar.beyond(centre, LARGE, monster.getLocation()) <= 0.5)), "even from far out they should come back");
    }

    private void titheCross() throws Exception {
        diamond(LARGE);
        giveLives(ann, LARGE, new int[] {1, 10, 4, 4});
        begin(ann);
        bleed(ann, 0, LARGE);
        calm();
        slay(ann);
        bleed(ann, 1, LARGE);
        // As far from the east as it gets. Of all that comes, wither skeletons see the least far.
        stand(ann, -14, 0);
        calm();
        sync(() -> {
            monsters().stream().filter(monster -> monster.getType() != org.bukkit.entity.EntityType.WITHER_SKELETON).forEach(Entity::remove);
            check(monsters().size() == 1 && monsters().getFirst().getLocation().distance(ann.bukkit.getLocation()) > 20, "it should start far away");
            monsters().getFirst().setAI(true);
            return null;
        });
        double before = health(ann);
        await(600, () -> ann.bukkit.getHealth() < before);
        check(health(ann) < before, "it should find her");
    }

    private void titheLargest() throws Exception {
        diamond(LARGE);
        giveLives(ann, LARGE, new int[] {1, 10, 4, 4});
        begin(ann);
        int[] waves = {8, 11, 13, 16};
        for (int i = 0; i < 4; i++) {
            bleed(ann, i, LARGE);
            calm();
            check(sync(this::monsters).size() == waves[i], "wave " + (i + 1) + " should be " + waves[i] + ", got " + sync(this::monsters).size());
            if (i == 3) {
                check(sync(() -> monsters().stream().filter(monster -> monster.customName() != null && monster.getHealth() == 60).count()) == 1, "a leader should come");
            }
            slay(ann);
        }
        check(hearts(ann) == 10, "she should gain them all at once");
        about(most(ann), 40, "her most health");
        about(health(ann), 40, "her health");
    }

    private void refusedWith(String message) throws Exception {
        forget();
        pause(10);
        begin(ann);
        told(ann, "- " + message);
        check(displays() == 5 && bereft(ann) == 0, "refusing should cost nothing, gifts: " + displays());
    }

    private void titheRefusals() throws Exception {
        diamond(SMALL);
        giveLives(ann, SMALL, new int[] {1, 4, 1, 1});
        hand(ann, null);
        sync(() -> {
            centre.getRelative(2, -1, 1).setType(Material.DIRT);
            return null;
        });
        refusedWith("The Red Nether Bricks floor is incomplete: 1 of 112 missing, the nearest 1 south, 2 east of the Crying Obsidian.");
        diamond(SMALL);
        sync(() -> {
            ann.bukkit.getInventory().setBoots(new ItemStack(Material.LEATHER_BOOTS));
            return null;
        });
        refusedWith("Take off your armor and put away your shield.");
        sync(() -> {
            ann.bukkit.getInventory().setBoots(null);
            ann.bukkit.getInventory().setItemInOffHand(new ItemStack(Material.SHIELD));
            return null;
        });
        refusedWith("Take off your armor and put away your shield.");
        sync(() -> {
            ann.bukkit.getInventory().setItemInOffHand(null);
            world.setFullTime(4 * 24000 + 6000);
            return null;
        });
        refusedWith("Still needed: night.");
        sync(() -> {
            world.setFullTime(4 * 24000 + 14000);
            ann.bukkit.setGameMode(GameMode.CREATIVE);
            return null;
        });
        refusedWith("There is no blood to give in creative mode.");
        sync(() -> {
            ann.bukkit.setGameMode(GameMode.SURVIVAL);
            return null;
        });
        FakePlayer ben = join("Ben");
        join("Cat");
        refusedWith("There is only room for 2.");
        sync(() -> {
            ben.bukkit.teleport(at(0, 30));
            players.getLast().bukkit.getInventory().setChestplate(new ItemStack(Material.IRON_CHESTPLATE));
            return null;
        });
        refusedWith("Cat: Take off your armor and put away your shield.");
    }

    private FakePlayer titheWithBen() throws Exception {
        FakePlayer ben = join("Ben");
        stand(ben, 2, 0);
        openTithe();
        hand(ben, new ItemStack(Material.IRON_AXE));
        return ben;
    }

    private void fell(FakePlayer player) throws Exception {
        sync(() -> {
            player.bukkit.setNoDamageTicks(0);
            player.bukkit.damage(1000);
            return null;
        });
        check(!sync(() -> player.bukkit.isDead()), "nobody should die in a tithe");
    }

    private void titheRaise() throws Exception {
        FakePlayer ben = titheWithBen();
        bleed(ann, 0, SMALL);
        check(sync(this::monsters).isEmpty(), "the wave should wait for Ben");
        bleed(ben, 0, SMALL);
        calm();
        check(sync(this::monsters).size() == 2, "the wave should not grow with the group");
        // Knocked over the edge, and then brought down out there.
        stand(ben, 5, 4);
        fell(ben);
        told(ann, "Ben is down.");
        check(sync(() -> DiamondAltar.beyond(centre, SMALL, ben.bukkit.getLocation())) < 0, "the circle should take Ben back");
        about(health(ben), 1, "Ben should be barely alive");
        sync(() -> {
            monsters().getFirst().damage(1, ben.bukkit);
            check(monsters().getFirst().getHealth() == 20, "the fallen can't fight");
            return null;
        });
        slay(ann);
        bleed(ann, 1, SMALL);
        calm();
        check(sync(this::monsters).size() == 3, "the wave should not wait for the fallen");
        sync(() -> {
            ann.clickEntity(ben.bukkit);
            return null;
        });
        about(health(ann), 12, "raising should cost a heart");
        about(health(ben), 2, "Ben should get a heart");
        about(most(ben), 14, "Ben should have the same cuts as Ann");
        sync(() -> {
            ann.clickEntity(ben.bukkit);
            return null;
        });
        about(health(ann), 12, "raising again should cost nothing");
        fell(ben);
        health(ann, 2);
        sync(() -> {
            ann.clickEntity(ben.bukkit);
            return null;
        });
        about(health(ann), 2, "a last heart can't be given");
        about(health(ben), 1, "Ben should stay down");
    }

    private void titheFallenCaller() throws Exception {
        FakePlayer ben = titheWithBen();
        bleed(ann, 0, SMALL);
        bleed(ben, 0, SMALL);
        calm();
        fell(ann);
        slay(ben);
        for (int i = 1; i < 4; i++) {
            bleed(ben, i, SMALL);
            calm();
            slay(ben);
        }
        check(hearts(ann) == 1 && hearts(ben) == 1, "both should gain a heart");
        about(health(ann), 22, "Ann should be healed");
        check(sync(() -> ann.bukkit.getWalkSpeed() > 0 && ann.bukkit.getAttribute(Attribute.MOVEMENT_SPEED).getValue() > 0), "Ann should be able to walk");
    }

    private void titheAllFall() throws Exception {
        FakePlayer ben = titheWithBen();
        bleed(ann, 0, SMALL);
        bleed(ben, 0, SMALL);
        calm();
        fell(ann);
        fell(ben);
        titheFailed("Nobody is left standing.", 15 * 60 / 2);
        about(bereft(ben), 15 * 60 / 2, "Ben's loss");
        check(sync(this::monsters).isEmpty(), "the monsters should go");
    }

    private void titheDisconnect() throws Exception {
        FakePlayer ben = titheWithBen();
        bleed(ann, 0, SMALL);
        bleed(ben, 0, SMALL);
        calm();
        sync(() -> {
            ben.leave();
            players.remove(ben);
            return null;
        });
        told(ann, "Ben is gone. Hold on without them.");
        slay(ann);
        FakePlayer back = join("Ben");
        stand(back, 1, 0);
        about(health(back), 1, "Ben should come back down");
        sync(() -> {
            ann.clickEntity(back.bukkit);
            return null;
        });
        about(most(back), 14, "Ben should pay the cut he missed");
        sync(() -> {
            back.leave();
            players.remove(back);
            return null;
        });
        for (int i = 1; i < 4; i++) {
            bleed(ann, i, SMALL);
            calm();
            slay(ann);
        }
        FakePlayer again = join("Ben");
        check(hearts(again) == 1, "Ben should gain a heart though he was away");
        about(health(again), 22, "Ben should be healed on his return");
    }

    private void titheLeave() throws Exception {
        openTithe();
        stand(ann, 0, -9);
        pause(20);
        stand(ann, 0, -2);
        pause(20);
        bleed(ann, 0, SMALL);
        calm();
        about(health(ann), 17, "a stumble should be forgiven");
        stand(ann, 0, -12);
        titheFailed("Ann has left the circle.", 15 * 60 / 2);
    }

    private void titheBreaks(String reason, Runnable deed) throws Exception {
        openTithe();
        sync(() -> {
            deed.run();
            return null;
        });
        titheFailed(reason, 15 * 60 / 2);
    }

    private void titheWeapons() throws Exception {
        openTithe();
        hand(ann, new ItemStack(Material.STICK));
        bleed(ann, 0, SMALL);
        about(health(ann), 20, "a stick should not cut");
        hand(ann, new ItemStack(Material.IRON_AXE));
        bleed(ann, 0, SMALL);
        calm();
        hand(ann, null);
        sync(() -> {
            Mob monster = monsters().getFirst();
            monster.damage(5, ann.bukkit);
            check(monster.getHealth() == 20, "fists should do nothing");
            return null;
        });
        check(sync(this::monsters).size() == 2, "fists should not break the rite");
        sync(() -> {
            Mob monster = monsters().getFirst();
            monster.teleport(at(0, 2.5));
            ann.bukkit.teleport(at(1.5, -1));
            ann.bukkit.launchProjectile(org.bukkit.entity.Arrow.class, monster.getEyeLocation().subtract(ann.bukkit.getEyeLocation()).toVector().normalize().multiply(2));
            return null;
        });
        titheFailed("Ann used a forbidden weapon.", 15 * 60 / 2);
    }

    private void titheTimeout() throws Exception {
        openTithe();
        bleed(ann, 0, SMALL);
        calm();
        pause(180 * 20 - 100);
        check(bereft(ann) == 0, "there should still be time");
        pause(100);
        titheFailed("The moment has passed.", 15 * 60 / 2);
    }

    private void titheGifts() throws Exception {
        diamond(SMALL);
        hand(ann, new ItemStack(Material.GHAST_TEAR, 8));
        forget();
        click(ann, cauldron(0, SMALL));
        whispered("That gift belongs elsewhere.");
        hand(ann, new ItemStack(Material.TOTEM_OF_UNDYING));
        click(ann, cauldron(0, SMALL));
        whispered("That gift belongs elsewhere.");
        hand(ann, new ItemStack(Material.HEART_OF_THE_SEA));
        click(ann, centre);
        whispered("That gift belongs elsewhere.");
        hand(ann, new ItemStack(Material.GHAST_TEAR, 3));
        click(ann, cauldron(1, SMALL));
        whispered("It is not enough. The east wants 4.");
        check(held(ann).getAmount() == 3 && displays() == 0, "nothing should be taken");
        stand(ann, 0, 5);
        // In any order, and with the button held down so long that it would take the gift back.
        hand(ann, new ItemStack(Material.WITHER_SKELETON_SKULL));
        for (int i = 0; i < 6; i++) {
            sync(() -> {
                ann.clickLikeAClient(cauldron(2, SMALL));
                return null;
            });
            pause(4);
        }
        check(displays() == 1 && held(ann).isEmpty(), "a held button should lay the skull once");
        check(sync(() -> cauldron(2, SMALL).getRelative(0, 0, -1).getType().isAir()), "the skull should not be placed as a block");
        pause(10);
        click(ann, cauldron(2, SMALL));
        check(displays() == 0 && held(ann).getType() == Material.WITHER_SKELETON_SKULL, "an empty hand should take it back");
        pause(10);
        click(ann, cauldron(2, SMALL));
        forget();
        begin(ann);
        told(ann, "- The north Cauldron waits for 1 Heart Of The Sea.");
        check(displays() == 1 && bereft(ann) == 0, "ringing early should cost nothing");
        sync(() -> {
            rites.reload();
            return null;
        });
        pause(50);
        check(displays() == 1, "gifts should wait through a reload");
        sync(() -> {
            cauldron(2, SMALL).setType(Material.AIR);
            return null;
        });
        pause(50);
        check(displays() == 0 && dropped(Material.WITHER_SKELETON_SKULL) + count(Material.WITHER_SKELETON_SKULL) == 1, "breaking the cauldron should drop the gift");
    }

    private void titheDistance() throws Exception {
        sync(() -> {
            clearDiamond();
            centre.setType(Material.CRYING_OBSIDIAN);
            for (int i = 0; i < 4; i++) {
                cauldron(i, 5).setType(Material.CAULDRON);
            }
            return null;
        });
        forget();
        begin(ann);
        told(ann, "- The north cauldron is 5 blocks from the centre. It belongs at 7, 10, 13 or 16.");
    }

    private void titheForgive() throws Exception {
        titheBreaks("Ann is hiding behind armor.", () -> ann.bukkit.getInventory().setHelmet(new ItemStack(Material.IRON_HELMET)));
        check(!sync(() -> Bukkit.dispatchCommand(ann.bukkit, "rites forgive")) || bereft(ann) > 0, "players can't forgive themselves");
        sync(() -> Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "rites forgive Ann"));
        check(bereft(ann) == 0, "the loss should be gone");
        about(most(ann), 20, "her hearts should be back");
        told(ann, "Your heart is whole again.");

        // Everyone at once, and an operator without naming anyone.
        FakePlayer ben = join("Ben");
        for (String command : List.of("rites forgive @a", "rites forgive @a[name=Ann]", "rites forgive")) {
            reset(true);
            ben = join("Ben");
            stand(ben, 0, -10);
            openTithe();
            FakePlayer meddler = ben;
            sync(() -> {
                ann.bukkit.damage(1, meddler.bukkit);
                return null;
            });
            check(bereft(ann) > 0 && bereft(ben) > 0, "both should have lost hearts");
            sync(() -> {
                ann.bukkit.setOp(true);
                Bukkit.dispatchCommand(ann.bukkit, command);
                ann.bukkit.setOp(false);
                return null;
            });
            check(bereft(ann) == 0, "/" + command + " should forgive Ann");
            check((bereft(ben) == 0) == command.endsWith("@a"), "/" + command + " and Ben: " + bereft(ben));
        }
    }

    private void titheHunt() throws Exception {
        openTithe();
        FakePlayer ben = join("Ben");
        stand(ben, 0, -10);
        bleed(ann, 0, SMALL);
        // The monsters shove her around, and she has no client to walk back with.
        await(1200, () -> {
            if (bereft(ann) == 0 && DiamondAltar.beyond(centre, SMALL, ann.bukkit.getLocation()) > 0) {
                ann.bukkit.teleport(at(0, -2));
            }
            return bereft(ann) > 0;
        });
        titheFailed("Nobody is left standing.", 15 * 60 / 2);
        check(health(ben) == 20, "monsters should leave Ben alone");
    }

    private void titheIdleOutsider() throws Exception {
        openTithe();
        FakePlayer ben = join("Ben");
        sync(() -> {
            ben.bukkit.getInventory().setChestplate(new ItemStack(Material.NETHERITE_CHESTPLATE));
            ben.bukkit.teleport(at(0, -10));
            return null;
        });
        pause(25);
        told(ben, "Blood is being given here. Come no closer.");
        about(health(ben), 20, "standing near should not hurt");
        stand(ben, 0, -3);
        pause(45);
        check(health(ben) < 20 && health(ben) > 0, "standing inside should hurt, health " + health(ben));
        pause(80);
        check(sync(() -> ben.bukkit.isDead()), "standing inside should kill");
        check(bereft(ann) == 0 && bereft(ben) == 0, "the rite should go on, and idling is not a crime");
        bleed(ann, 0, SMALL);
        about(health(ann), 17, "Ann should be able to go on");
    }

    private void titheWatcher() throws Exception {
        openTithe();
        FakePlayer ben = join("Ben");
        stand(ben, 0, -12);
        pause(100);
        about(health(ben), 20, "watching should be safe");
        check(sync(ben::lately).stream().noneMatch(said -> said.contains("closer")), "he should not be warned that far away");
    }

    private interface Deed {
        void by(FakePlayer outsider) throws Exception;
    }

    private void titheInterference(Deed deed) throws Exception {
        openTithe();
        bleed(ann, 0, SMALL);
        calm();
        FakePlayer ben = join("Ben");
        stand(ben, 0, -10);
        pause(4);
        sync(() -> {
            deed.by(ben);
            return null;
        });
        pause(14);
        titheFailed("Ben broke the circle.", 15 * 60 / 2);
        told(ben, "Ben broke the circle. The rite is broken.");
        about(bereft(ben), 15 * 60, "Ben's loss");
        about(most(ben), 10, "Ben's most health");
        check(sync(() -> monsters().size() == 2 && monsters().stream().allMatch(monster -> ben.bukkit.equals(monster.getTarget()))), "the monsters should turn on Ben");
        double before = health(ann);
        sync(() -> {
            ann.bukkit.setNoDamageTicks(0);
            ann.bukkit.damage(2, monsters().getFirst());
            return null;
        });
        about(health(ann), before, "the monsters should leave Ann alone");
        check(sync(() -> centre.getRelative(2, -1, 0).getType()) == Material.RED_NETHER_BRICKS, "the floor should be whole");
    }

    private void titheOutsiderRaises() throws Exception {
        FakePlayer ben = titheWithBen();
        bleed(ann, 0, SMALL);
        bleed(ben, 0, SMALL);
        calm();
        fell(ben);
        FakePlayer cat = join("Cat");
        stand(cat, 0, -10);
        sync(() -> {
            cat.clickEntity(ben.bukkit);
            return null;
        });
        titheFailed("Cat broke the circle.", 15 * 60 / 2);
        about(bereft(cat), 15 * 60, "Cat's loss");
        check(health(ben) >= 2, "Ben should be on his feet");
    }

    private void finishTithe() throws Exception {
        openTithe();
        finish();
    }

    private void finish() throws Exception {
        for (int i = 0; i < 4; i++) {
            bleed(ann, i, SMALL);
            calm();
            slay(ann);
        }
        check(hearts(ann) == 1, "Ann should gain a heart");
    }

    private void annComesBack() throws Exception {
        players.remove(ann);
        sync(() -> {
            ann.leave();
            ann = new FakePlayer("Ann", at(0, -2), true);
            players.add(ann);
            return null;
        });
        pause(4);
    }

    private void annDies() throws Exception {
        sync(() -> {
            ann.bukkit.setHealth(0);
            return null;
        });
        sync(() -> {
            ann.bukkit.spigot().respawn();
            return null;
        });
        pause(4);
    }

    private void titheHearts() throws Exception {
        finishTithe();
        annComesBack();
        about(most(ann), 22, "most health after leaving");
        about(health(ann), 22, "health after leaving");
        health(ann, 21);
        annComesBack();
        about(health(ann), 21, "leaving should not heal");
        annDies();
        sync(() -> {
            Player body = Bukkit.getPlayer("Ann");
            about(body.getAttribute(Attribute.MAX_HEALTH).getValue(), 22, "most health after dying");
            about(body.getHealth(), 22, "health after dying");
            return null;
        });
        annComesBack();
        // A loss counts the extra hearts too, and gives them back.
        FakePlayer ben = join("Ben");
        openTithe();
        sync(() -> {
            ann.bukkit.getInventory().setHelmet(new ItemStack(Material.IRON_HELMET));
            return null;
        });
        pause(6);
        about(most(ann), 11, "half of 11 hearts should be gone");
        check(hearts(ben) == 0, "Ben should gain nothing from a broken rite");
        sync(() -> Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "rites forgive Ann"));
        about(most(ann), 22, "all her hearts should be back");
    }

    private void titheSetHearts() throws Exception {
        FakePlayer ben = join("Ben");
        sync(() -> {
            try {
                Bukkit.dispatchCommand(ann.bukkit, "rites hearts Ann 10");
            } catch (org.bukkit.command.CommandException e) {
                // Refused, one way or another. What matters is below.
            }
            return null;
        });
        check(hearts(ann) == 0, "players can't give themselves hearts");
        sync(() -> Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "rites hearts Ann 10"));
        about(most(ann), 40, "Ann's most health");
        about(most(ben), 20, "Ben's most health");
        told(ann, "Your heart has grown. You now have 10 hearts more than you were born with.");
        health(ann, 40);
        sync(() -> Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "rites hearts ann 3"));
        about(most(ann), 26, "Ann's most health after");
        about(health(ann), 26, "Ann's health after");
        // Nothing but a name will do, not even from an operator.
        for (String who : List.of("@a", "@s", "@p", "@a[name=Ann]", "Nobody")) {
            sync(() -> {
                ann.bukkit.setOp(true);
                try {
                    Bukkit.dispatchCommand(ann.bukkit, "rites hearts " + who + " 5");
                } catch (org.bukkit.command.CommandException e) {
                    // Refused
                } finally {
                    ann.bukkit.setOp(false);
                }
                return null;
            });
            check(hearts(ann) == 3 && hearts(ben) == 0, who + " should change nobody");
        }
        annComesBack();
        about(most(ann), 26, "it should last");
        sync(() -> Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "rites hearts Ann 0"));
        pause(25);
        check(hearts(ann) == 0 && hearts(ben) == 0, "she should be reset");
        about(most(ann), 20, "Ann's most health at the end");
        annComesBack();
        about(most(ann), 20, "the reset should last");
        // Earning them works again afterwards.
        stand(ben, 0, 30);
        finishTithe();
    }

    private void titheSkip() throws Exception {
        diamond(LARGE);
        giveLives(ann, LARGE, new int[] {1, 10, 4, 4});
        begin(ann);
        for (int i = 0; i < 4; i++) {
            bleed(ann, i, LARGE);
            calm();
            slay(ann);
        }
        check(hearts(ann) == 10, "the largest should give everything");
        sync(() -> {
            clearDiamond();
            return null;
        });
        diamond(SMALL);
        giveLives(ann, SMALL, new int[] {1, 4, 1, 1});
        forget();
        pause(10);
        begin(ann);
        told(ann, "- This circle has nothing left to give you.");
        check(displays() == 5, "the gifts should stay");
        about(most(ann), 40, "she should keep her hearts");

        // With someone who can still gain from it, it opens.
        FakePlayer ben = join("Ben");
        stand(ben, 2, 0);
        hand(ann, new ItemStack(Material.DIAMOND_SWORD));
        hand(ben, new ItemStack(Material.IRON_AXE));
        pause(10);
        begin(ann);
        check(displays() == 1, "it should take all but the totem");
        for (int i = 0; i < 4; i++) {
            bleed(ann, i, SMALL);
            bleed(ben, i, SMALL);
            calm();
            slay(ann);
        }
        check(hearts(ben) == 1, "Ben should gain a heart");
        about(most(ben), 22, "Ben's most health");
        check(hearts(ann) == 10, "Ann should lose nothing by helping, has " + hearts(ann));
        about(most(ann), 40, "Ann's most health");
        about(health(ann), 40, "Ann should be healed");
    }

    private void titheHelp() throws Exception {
        finishTithe();
        FakePlayer ben = join("Ben");
        stand(ben, 2, 0);
        openTithe();
        hand(ben, new ItemStack(Material.IRON_AXE));
        for (int i = 0; i < 4; i++) {
            bleed(ann, i, SMALL);
            bleed(ben, i, SMALL);
            calm();
            slay(ann);
        }
        check(hearts(ann) == 1 && hearts(ben) == 1, "only Ben should gain, Ann has " + hearts(ann) + " and Ben " + hearts(ben));
        told(ann, "You already had all that this circle can give.");
    }

    private void titheDeath() throws Exception {
        FakePlayer ben = join("Ben");
        stand(ben, 0, -10);
        openTithe();
        sync(() -> {
            ann.bukkit.damage(1, ben.bukkit);
            return null;
        });
        titheFailed("Ben broke the circle.", 15 * 60 / 2);
        annDies();
        check(bereft(ann) > 0, "dying should not end the loss");
        sync(() -> {
            Player body = Bukkit.getPlayer("Ann");
            about(body.getAttribute(Attribute.MAX_HEALTH).getValue(), 10, "most health after dying");
            return null;
        });
        annComesBack();
    }

    private void titheReload() throws Exception {
        openTithe();
        bleed(ann, 0, SMALL);
        calm();
        sync(() -> {
            rites.reload();
            return null;
        });
        for (Material life : LIVES) {
            check(dropped(life) + count(life) > 0, life + " should come back");
        }
        check(bereft(ann) == 0 && sync(this::monsters).isEmpty(), "nobody should be punished");
        check(displays() == 1, "the totem should wait where it was");
        pause(10);
        sync(() -> {
            // The gifts dropped at her feet, and she may be holding some by now.
            ann.bukkit.getInventory().clear();
            ann.click(centre);
            return null;
        });
        check(count(Material.TOTEM_OF_UNDYING) == 1 && displays() == 0, "an empty hand should take it back");
        about(most(ann), 20, "her hearts should be back");
    }

    // The return

    private static final Material[] TIES = {Material.NAME_TAG, Material.LEAD, Material.ENDER_PEARL, Material.NETHERITE_INGOT};
    private static final int[] TIED = {1, 8, 16, 1};

    private void grave() throws Exception {
        sync(() -> {
            centre.setType(Material.SCULK_CATALYST);
            for (int i = 0; i < 4; i++) {
                pedestal(i).setType(Material.SOUL_LANTERN);
            }
            floor(Material.SCULK);
            world.setFullTime(14000);
            return null;
        });
        pause(4);
    }

    private void giveTies() throws Exception {
        for (int i = 0; i < 4; i++) {
            hand(ann, new ItemStack(TIES[i], TIES[i].getMaxStackSize()));
            click(ann, pedestal(i));
            check(count(TIES[i]) == TIES[i].getMaxStackSize() - TIED[i], TIES[i] + " should cost " + TIED[i]);
            pause(2);
        }
        sync(() -> {
            ann.bukkit.getInventory().clear();
            return null;
        });
    }

    private com.drewburr.rites.soul.ReturnSession soul() throws Exception {
        return sync(() -> rites.returns().session(centre));
    }

    /** Up to the moment Ann's soul lands. */
    private void dieHere() throws Exception {
        grave();
        lay(ann, Material.DIAMOND_SWORD);
        giveTies();
        check(displays() == 5, "five things should wait, got " + displays());
        pause(10);
        begin(ann);
        check(displays() == 1 && soul() != null, "it should take all but the sword, left " + displays());
        stand(ann, 0, -1.6);
        sync(() -> {
            bow(ann);
            return null;
        });
        await(140, () -> rites.returns().session(centre).isSoul());
        check(soul().isSoul(), "her heart should stop");
        sync(() -> {
            ann.bukkit.setSneaking(false);
            return null;
        });
    }

    private long bodies() throws Exception {
        return sync(() -> (long) world.getEntitiesByClass(org.bukkit.entity.Mannequin.class).size());
    }

    private List<org.bukkit.entity.Vex> hungry() {
        return List.copyOf(world.getEntitiesByClass(org.bukkit.entity.Vex.class));
    }

    private long shards() throws Exception {
        return sync(() -> world.getEntitiesByClass(ItemDisplay.class).stream().filter(Entity::isGlowing).count());
    }

    /** Follows the thread to the next place. */
    private void follow() throws Exception {
        sync(() -> {
            ann.walkTo(rites.returns().session(centre).goal());
            return null;
        });
        pause(4);
    }

    /** All the way home, with nothing in the way. */
    private void goHome() throws Exception {
        for (int i = 0; i < 5; i++) {
            sync(() -> {
                hungry().forEach(Entity::remove);
                return null;
            });
            follow();
        }
    }

    private void returned() throws Exception {
        pause(6);
        check(soul() == null && bodies() == 0 && sync(this::hungry).isEmpty(), "nothing of it should be left");
        Player now = sync(() -> Bukkit.getPlayer("Ann"));
        check(now == null || sync(() -> !now.hasPotionEffect(PotionEffectType.DARKNESS) && !now.hasPotionEffect(PotionEffectType.INVISIBILITY)), "she should see and be seen");
    }

    private void returnWhole() throws Exception {
        dieHere();
        Location home = soul().home();
        double far = sync(() -> ann.bukkit.getLocation().distance(home));
        check(far > 30 && far < 60, "her soul should be far away, is " + far);
        check(bodies() == 1 && sync(this::hungry).size() == 2 && shards() == 4, "her body should stay, two should hunt her, and four pieces lie about");
        pause(4);
        check(sync(() -> ann.bukkit.hasPotionEffect(PotionEffectType.DARKNESS)), "it should be dark");
        sync(() -> {
            ann.walkTo(home);
            return null;
        });
        pause(4);
        check(soul() != null && soul().isSoul(), "a soul in pieces can't go home");
        List<Location> places = new ArrayList<>();
        for (int i = 1; i <= 4; i++) {
            Location next = sync(() -> rites.returns().session(centre).goal());
            places.add(next);
            follow();
            check(soul().found() == i && shards() == 4 - i, "she should have " + i + " pieces, has " + soul().found());
            check(sync(this::hungry).size() == 2 + i, "each should wake another, there are " + sync(this::hungry).size());
        }
        for (Point point : Point.values()) {
            Location there = point.from(centre, 45).getLocation();
            check(places.stream().filter(place -> Math.hypot(place.getX() - there.getX(), place.getZ() - there.getZ()) < 3).count() == 1, "one piece should lie to the " + point.label());
        }
        check(sync(() -> hungry().stream().allMatch(vex -> vex.getLocation().distance(home) < 9)), "they should wait for her at her body");
        check(sync(() -> rites.returns().session(centre).goal().equals(home)), "the thread should lead home");
        follow();
        returned();
        check(shards() == 0, "no piece should be left");
        pause(10);
        // Some client mods only notice that it is light again when night vision changes.
        check(sync(ann::sight).equals(List.of("+darkness", "-darkness", "+night_vision", "-night_vision")), "she should see again, was told " + sync(ann::sight));
        check(!sync(() -> ann.bukkit.hasPotionEffect(PotionEffectType.NIGHT_VISION)), "but not better than before");
        check(!sync(() -> ann.bukkit.isDead()), "she should live");
        hand(ann, null);
        pause(10);
        click(ann, centre);
        ItemStack sword = held(ann);
        check(sword.getType() == Material.DIAMOND_SWORD && sword.getEnchantmentLevel(com.drewburr.rites.enchant.Soulbound.get()) == 1, "the sword should be bound, got " + sword);
        check(sword.lore().stream().map(PlainTextComponentSerializer.plainText()::serialize).toList().equals(List.of("Bound to Ann")), "it should say to whom");
        curtain();

        // Twice, and among other things.
        for (int i = 0; i < 2; i++) {
            sync(() -> {
                ann.bukkit.getInventory().clear();
                ann.bukkit.getInventory().setItem(5, sword);
                ann.bukkit.getInventory().setItem(6, new ItemStack(Material.DIRT, 3));
                return null;
            });
            annDies();
            check(sync(() -> sword.equals(Bukkit.getPlayer("Ann").getInventory().getItem(5))), "she should wake up with her sword where it was");
            check(dropped(Material.DIRT) == 3 && dropped(Material.DIAMOND_SWORD) == 0, "only the rest should drop");
            sync(() -> {
                world.getEntitiesByClass(Item.class).forEach(Entity::remove);
                return null;
            });
            annComesBack();
        }
        // It doesn't know anyone else.
        FakePlayer ben = join("Ben");
        sync(() -> {
            ben.bukkit.getInventory().setItem(0, sword);
            ben.bukkit.setHealth(0);
            return null;
        });
        check(dropped(Material.DIAMOND_SWORD) == 1, "Ben should lose it");
        sync(() -> {
            world.getEntitiesByClass(Item.class).forEach(Entity::remove);
            ann.bukkit.getInventory().clear();
            return null;
        });
        pause(10);
        hand(ann, sword);
        forget();
        click(ann, centre);
        whispered("This piece already knows you.");
    }

    private void returnSoul() throws Exception {
        sync(() -> ann.bukkit.addPotionEffect(new PotionEffect(PotionEffectType.NIGHT_VISION, 3600, 0)));
        dieHere();
        pause(4);
        Location home = soul().home();
        FakePlayer ben = join("Ben");
        sync(() -> {
            hungry().forEach(Entity::remove);
            Location here = ann.bukkit.getLocation();
            ann.bukkit.setNoDamageTicks(0);
            ann.bukkit.damage(5);
            check(ann.bukkit.getHealth() == 20, "nothing living should hurt her");
            org.bukkit.entity.Cow cow = world.spawn(here, org.bukkit.entity.Cow.class);
            cow.damage(5, ann.bukkit);
            check(cow.getHealth() == 10, "she should not hurt anything");
            cow.remove();
            ann.bukkit.teleport(home);
            check(ann.bukkit.getLocation().distance(here) < 1, "no other way back should work");
            check(!ann.bukkit.breakBlock(here.getBlock().getRelative(0, -1, 0)), "she should not dig");
            ann.bukkit.getInventory().setItemInMainHand(new ItemStack(Material.DIRT));
            check(!ann.bukkit.dropItem(false) || world.getEntitiesByClass(Item.class).isEmpty(), "she should not drop anything");
            // Nor can anyone take the altar apart behind her back.
            check(!ben.bukkit.breakBlock(pedestal(0)) && pedestal(0).getType() == Material.SOUL_LANTERN, "the altar should be safe");
            ben.click(centre);
            return null;
        });
        check(displays() == 1 && soul().isSoul(), "it should go on");
        sync(() -> {
            // What dies beside the altar feeds it, but not now.
            org.bukkit.entity.Zombie zombie = world.spawn(at(1, 2), org.bukkit.entity.Zombie.class);
            zombie.damage(1000, ben.bukkit);
            return null;
        });
        goHome();
        returned();
        pause(10);
        check(sync(() -> ann.bukkit.getPotionEffect(PotionEffectType.NIGHT_VISION).getDuration()) > 1000, "her potion should be back");
        check(sync(ann::sight).equals(List.of("+night_vision", "+darkness", "-darkness", "-night_vision", "+night_vision")), "she should see again, was told " + sync(ann::sight));
        check(sync(() -> rites.returns().rite().altar().isComplete(centre)), "the altar should be whole");
    }

    private void died(String how) throws Exception {
        pause(4);
        check(sync(() -> ann.bukkit.isDead()), "she should be dead");
        check(sync(() -> ann.bukkit.getLocation().distance(centre.getLocation())) < 5, "at the altar");
        told(ann, how);
        check(displays() == 1, "only the sword should be left, got " + displays());
        check(sync(() -> world.getEntitiesByClass(ItemDisplay.class).stream().allMatch(item -> item.getItemStack().getEnchantments().isEmpty())), "and not be bound");
        returned();
        check(sync(() -> {
            ann.bukkit.spigot().respawn();
            return Bukkit.getPlayer("Ann").hasPotionEffect(PotionEffectType.NIGHT_VISION);
        }), "her new eyes should be woken too");
        pause(10);
        check(!sync(() -> Bukkit.getPlayer("Ann").hasPotionEffect(PotionEffectType.NIGHT_VISION)), "for a moment only");
        annComesBack();
    }

    private void returnTaken() throws Exception {
        dieHere();
        Location home = soul().home();
        // She stands where she lands, so they get her every time.
        await(1750, () -> ann.bukkit.isDead());
        check(sync(ann::lately).stream().anyMatch(said -> said.startsWith("It had you. One more")), "she should be warned, was told " + sync(ann::lately));
        check(home != null, "she should have had a body");
        died("Ann was taken.");
    }

    private void returnLate() throws Exception {
        dieHere();
        sync(() -> {
            hungry().forEach(Entity::remove);
            return null;
        });
        pause(1700);
        check(soul().isSoul(), "there should still be time");
        pause(130);
        died("Ann could not find the way back.");
    }

    private void returnHelp() throws Exception {
        dieHere();
        FakePlayer ben = join("Ben");
        sync(() -> {
            for (org.bukkit.entity.Vex vex : hungry()) {
                vex.damage(1000);
                check(vex.isValid(), "nothing but the living should hurt them");
                vex.setNoDamageTicks(0);
                vex.damage(1000, ben.bukkit);
            }
            return null;
        });
        pause(30);
        check(sync(this::hungry).isEmpty() && soul().isSoul(), "Ben should clear the way");
        check(sync(() -> world.getEntitiesByClass(Item.class).isEmpty()), "and find nothing on them");
        goHome();
        returned();
    }

    private void returnQuit() throws Exception {
        dieHere();
        sync(() -> {
            ann.bukkit.getInventory().setItem(3, new ItemStack(Material.EMERALD, 7));
            ann.leave();
            players.remove(ann);
            return null;
        });
        pause(6);
        check(dropped(Material.EMERALD) == 7, "she should drop what she had");
        check(sync(() -> world.getEntitiesByClass(Item.class).iterator().next().getLocation().distance(centre.getLocation())) < 6, "at the altar");
        returned();
        sync(() -> {
            ann = new FakePlayer("Ann", at(0, -2), true);
            players.add(ann);
            return null;
        });
        pause(4);
        check(sync(() -> ann.bukkit.isDead()) && count(Material.EMERALD) == 0, "leaving should not cheat death");
        sync(() -> {
            ann.bukkit.spigot().respawn();
            return null;
        });
        annComesBack();
    }

    private void returnReload() throws Exception {
        dieHere();
        sync(() -> {
            rites.reload();
            return null;
        });
        returned();
        check(sync(() -> !ann.bukkit.isDead() && ann.bukkit.getLocation().distance(centre.getLocation()) < 5), "she should be back in her body");
        check(displays() == 1, "the sword should lie where it was");
        for (int i = 0; i < 4; i++) {
            check(dropped(TIES[i]) + count(TIES[i]) == TIED[i], TIES[i] + " should come back");
        }
    }

    private void returnRefusals() throws Exception {
        grave();
        sync(() -> {
            world.setFullTime(24000 + 6000);
            pedestal(1).setType(Material.AIR);
            return null;
        });
        forget();
        begin(ann);
        for (String line : List.of("Missing Soul Lantern, 4 blocks east of the Sculk Catalyst.", "Nothing lies on the Sculk Catalyst. Use the piece on it.",
                "The north waits for 1 Name Tag.", "The south waits for 16 Ender Pearl.", "Still needed: night.", "Still needed: full moon.")) {
            told(ann, "- " + line);
        }
        grave();
        for (Material item : List.of(Material.DIRT, Material.DIAMOND, Material.BOOK)) {
            hand(ann, new ItemStack(item));
            pause(10);
            click(ann, centre);
            check(displays() == 0, item + " can't be bound");
        }
        for (Material item : List.of(Material.ELYTRA, Material.NETHERITE_PICKAXE, Material.BOW, Material.SHIELD, Material.IRON_BOOTS)) {
            check(com.drewburr.rites.enchant.Soulbound.get().canEnchantItem(new ItemStack(item)), item + " can be bound");
        }
        // Her bow never comes.
        sync(() -> {
            world.getEntitiesByClass(ItemDisplay.class).forEach(Entity::remove);
            ann.bukkit.getInventory().clear();
            return null;
        });
        lay(ann, Material.DIAMOND_SWORD);
        giveTies();
        pause(10);
        begin(ann);
        pause(620);
        told(ann, "The moment has passed. The rite is broken.");
        check(!sync(() -> ann.bukkit.isDead()) && displays() == 1, "that should cost the offerings, and nothing more");
    }

    private void beforeRestart() throws Exception {
        titheBreaks("Ann is hiding behind armor.", () -> ann.bukkit.getInventory().setHelmet(new ItemStack(Material.IRON_HELMET)));
        sync(() -> {
            clearDiamond();
            return null;
        });
        reset(false);
        lay(ann, Material.NETHERITE_CHESTPLATE);
        check(gear().size() == 1, "the chestplate should be laid");
    }

    private void afterRestart() throws Exception {
        about(bereft(ann), 15 * 60 / 2, "the loss should survive a restart");
        about(most(ann), 10, "so should what it does");
        check(gear().size() == 1, "boots should still be there");
        hand(ann, null);
        click(ann, centre);
        check(held(ann).getType() == Material.NETHERITE_CHESTPLATE, "should get them back");
        check(displays() == 0, "nothing should be left behind");
    }

    // Actions

    private void perform(FakePlayer caller) throws Exception {
        begin(caller);
        gifts(caller);
        walk(caller, 3, 1);
        stand(caller, 0, -1.6);
        bowAll(caller);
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

    /** Uses the book of the rite on the centre of its altar. */
    private void begin(FakePlayer player) throws Exception {
        String rite = sync(() -> switch (centre.getType()) {
            case LODESTONE -> "calling";
            case TINTED_GLASS -> "vigil";
            case CRYING_OBSIDIAN -> "tithe";
            case SCULK_CATALYST -> "return";
            default -> throw new IllegalStateException("no altar at " + centre);
        });
        useOnCentre(player, guide(rite));
    }

    /** Clicks the centre with this in the main hand, and then puts back what was there. */
    private void useOnCentre(FakePlayer player, ItemStack item) throws Exception {
        sync(() -> {
            ItemStack main = player.bukkit.getInventory().getItemInMainHand().clone();
            player.bukkit.getInventory().setItemInMainHand(item);
            player.click(centre);
            player.bukkit.getInventory().setItemInMainHand(main);
            return null;
        });
        pause(4);
    }

    /** Everyone bows for as long as The Calling wants, and stands up again. */
    private void bowAll(FakePlayer... bowing) throws Exception {
        sync(() -> {
            for (FakePlayer player : bowing) {
                bow(player);
            }
            return null;
        });
        pause(115);
        sync(() -> {
            for (FakePlayer player : bowing) {
                player.bukkit.setSneaking(false);
            }
            return null;
        });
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
        // Pieces of a soul glow, and lie on no altar.
        return sync(() -> (int) world.getEntitiesByClass(ItemDisplay.class).stream().filter(display -> !display.isGlowing()).count());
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
        reset(true);
    }

    private void reset(boolean forgive) throws Exception {
        sync(() -> {
            rites.reload();
            if (forgive) {
                forgetFates();
            }
            clearDiamond();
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
            for (int i = 0; i < 4; i++) {
                flame(i).setType(Material.AIR);
                pedestal(i).setType(Material.CHISELED_COPPER);
            }
            floor(Material.IRON_BLOCK);
            ann.clearReceived();
            ann.bukkit.getInventory().clear();
            ann.bukkit.setHealth(ann.bukkit.getAttribute(Attribute.MAX_HEALTH).getValue());
            ann.bukkit.setFireTicks(0);
            ann.bukkit.setNoDamageTicks(0);
            ann.bukkit.setFoodLevel(20);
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
