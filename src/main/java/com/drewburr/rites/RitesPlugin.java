package com.drewburr.rites;

import com.drewburr.rites.enchant.MagnetTask;
import com.drewburr.rites.enchant.NightSightTask;
import com.drewburr.rites.rite.Relics;
import com.drewburr.rites.rite.Rite;
import com.drewburr.rites.rite.RiteLoader;
import com.drewburr.rites.rite.RiteManager;
import java.util.Map;
import org.bukkit.plugin.java.JavaPlugin;

public final class RitesPlugin extends JavaPlugin {
    private RiteManager rites;
    private MagnetTask magnet;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        Relics relics = new Relics(this);
        rites = new RiteManager(this, relics);
        magnet = new MagnetTask(this);
        load();
        relics.start(rites);
        getServer().getPluginManager().registerEvents(relics, this);
        getServer().getPluginManager().registerEvents(rites, this);
        magnet.runTaskTimer(this, 1, MagnetTask.PERIOD);
        new NightSightTask(this).runTaskTimer(this, 1, NightSightTask.PERIOD);
        RitesCommand.register(this);
    }

    @Override
    public void onDisable() {
        if (rites != null) {
            rites.cancelAll();
        }
    }

    public void reload() {
        rites.cancelAll();
        reloadConfig();
        load();
    }

    public Map<String, Rite> rites() {
        return rites.rites();
    }

    private void load() {
        if (ConfigUpdater.update(getConfig())) {
            saveConfig();
            getSLF4JLogger().info("Added the rites that are new in this version to config.yml");
        }
        rites.setRites(RiteLoader.load(getConfig().getConfigurationSection("rites"), getSLF4JLogger()));
        magnet.configure(getConfig());
    }
}
