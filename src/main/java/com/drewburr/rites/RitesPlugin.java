package com.drewburr.rites;

import com.drewburr.rites.enchant.MagnetTask;
import com.drewburr.rites.enchant.NightSightTask;
import com.drewburr.rites.rite.Guide;
import com.drewburr.rites.rite.Relics;
import com.drewburr.rites.rite.Rite;
import com.drewburr.rites.rite.RiteLoader;
import com.drewburr.rites.rite.RiteManager;
import com.drewburr.rites.tithe.Fates;
import com.drewburr.rites.tithe.TitheLoader;
import com.drewburr.rites.tithe.TitheManager;
import java.util.LinkedHashMap;
import java.util.Map;
import org.bukkit.plugin.java.JavaPlugin;

public final class RitesPlugin extends JavaPlugin {
    private RiteManager rites;
    private TitheManager tithes;
    private Fates fates;
    private MagnetTask magnet;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        Relics relics = new Relics(this);
        rites = new RiteManager(this, relics);
        fates = new Fates(this);
        tithes = new TitheManager(this, fates, relics);
        magnet = new MagnetTask(this);
        load();
        relics.start(rites);
        getServer().getPluginManager().registerEvents(relics, this);
        getServer().getPluginManager().registerEvents(rites, this);
        getServer().getPluginManager().registerEvents(tithes, this);
        getServer().getPluginManager().registerEvents(fates, this);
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
        if (fates != null) {
            fates.close();
        }
    }

    public void reload() {
        rites.cancelAll();
        tithes.cancelAll();
        reloadConfig();
        load();
    }

    public Map<String, Rite> rites() {
        return rites.rites();
    }

    public Fates fates() {
        return fates;
    }

    /** Everything a player can read about: the rites, and the tithe if it is configured. */
    public Map<String, Guide> guides() {
        Map<String, Guide> guides = new LinkedHashMap<>(rites.rites());
        if (tithes.tithe() != null) {
            guides.put("tithe", tithes.tithe());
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
        fates.configure(tithes.tithe());
        magnet.configure(getConfig());
    }
}
