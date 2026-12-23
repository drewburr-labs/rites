package com.drewburr.rites;

import com.drewburr.rites.enchant.MagnetTask;
import com.drewburr.rites.enchant.NightSightTask;
import com.drewburr.rites.enchant.Soulbound;
import com.drewburr.rites.page.PageLoader;
import com.drewburr.rites.page.ReadingManager;
import com.drewburr.rites.rite.Guide;
import com.drewburr.rites.rite.Relics;
import com.drewburr.rites.rite.Rite;
import com.drewburr.rites.rite.RiteLoader;
import com.drewburr.rites.rite.RiteManager;
import com.drewburr.rites.show.Stage;
import com.drewburr.rites.soul.Return;
import com.drewburr.rites.soul.ReturnLoader;
import com.drewburr.rites.soul.ReturnManager;
import com.drewburr.rites.tithe.Fates;
import com.drewburr.rites.tithe.Tithe;
import com.drewburr.rites.tithe.TitheLoader;
import com.drewburr.rites.tithe.TitheManager;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import org.bukkit.plugin.java.JavaPlugin;

public final class RitesPlugin extends JavaPlugin {
    private RiteManager rites;
    private TitheManager tithes;
    private Fates fates;
    private ReadingManager readings;
    private ReturnManager returns;
    private Stage stage;
    private MagnetTask magnet;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        Relics relics = new Relics(this);
        stage = new Stage(this);
        rites = new RiteManager(this, relics, stage);
        fates = new Fates(this);
        tithes = new TitheManager(this, fates, relics, stage);
        returns = new ReturnManager(this, relics, stage);
        readings = new ReadingManager(this, relics, stage, this::guides);
        magnet = new MagnetTask(this);
        load();
        relics.start(rites);
        getServer().getPluginManager().registerEvents(relics, this);
        getServer().getPluginManager().registerEvents(rites, this);
        getServer().getPluginManager().registerEvents(tithes, this);
        getServer().getPluginManager().registerEvents(fates, this);
        getServer().getPluginManager().registerEvents(readings, this);
        getServer().getPluginManager().registerEvents(returns, this);
        getServer().getPluginManager().registerEvents(new Soulbound(), this);
        magnet.runTaskTimer(this, 1, MagnetTask.PERIOD);
        new NightSightTask(this).runTaskTimer(this, 1, NightSightTask.PERIOD);
        RitesCommand.register(this);
    }

    @Override
    public void onDisable() {
        if (rites != null) {
            rites.cancelAll();
        }
        if (tithes != null) {
            tithes.cancelAll();
        }
        if (returns != null) {
            returns.cancelAll();
        }
        if (readings != null) {
            readings.cancelAll();
        }
        if (stage != null) {
            stage.clear();
        }
        if (fates != null) {
            fates.close();
        }
    }

    public void reload() {
        rites.cancelAll();
        tithes.cancelAll();
        returns.cancelAll();
        readings.cancelAll();
        stage.clear();
        reloadConfig();
        load();
    }

    public Map<String, Rite> rites() {
        return rites.rites();
    }

    public Fates fates() {
        return fates;
    }

    public ReturnManager returns() {
        return returns;
    }

    public Stage stage() {
        return stage;
    }

    public ReadingManager readings() {
        return readings;
    }

    /** Everything a player can read about: the rites, and the tithe and the return if they are configured. */
    public Map<String, Guide> guides() {
        Map<String, Guide> guides = new LinkedHashMap<>(rites.rites());
        if (tithes.tithe() != null) {
            guides.put(Tithe.ID, tithes.tithe());
        }
        if (returns.rite() != null) {
            guides.put(Return.ID, returns.rite());
        }
        return guides;
    }

    private void load() {
        if (ConfigUpdater.update(getConfig())) {
            saveConfig();
            getSLF4JLogger().info("Added the rites that are new in this version to config.yml");
        }
        rites.setRites(RiteLoader.load(getConfig().getConfigurationSection("rites"), getSLF4JLogger()));
        tithes.setTithe(TitheLoader.load(getConfig().getConfigurationSection("tithe"), getSLF4JLogger()));
        returns.setRite(ReturnLoader.load(getConfig().getConfigurationSection("return"), getSLF4JLogger()));
        readings.setPages(PageLoader.load(getConfig().getConfigurationSection("pages"), getSLF4JLogger()));
        Map<String, String> words = new HashMap<>();
        readings.pages().forEach((rite, page) -> words.put(rite, page.words()));
        stage.configure(Stage.Detail.parse(getConfig().getString("effects", "full")), words);
        fates.configure(tithes.tithe());
        magnet.configure(getConfig());
    }
}
