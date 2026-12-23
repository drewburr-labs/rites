package com.drewburr.rites;

import com.drewburr.rites.enchant.Magnet;
import com.drewburr.rites.enchant.NightSight;
import com.drewburr.rites.enchant.Soulbound;
import io.papermc.paper.plugin.bootstrap.BootstrapContext;
import io.papermc.paper.plugin.bootstrap.PluginBootstrap;

/** Enchantments have to be registered before the server's registries freeze, long before onEnable. */
@SuppressWarnings("UnstableApiUsage")
public final class RitesBootstrap implements PluginBootstrap {
    @Override
    public void bootstrap(BootstrapContext context) {
        Magnet.register(context);
        NightSight.register(context);
        Soulbound.register(context);
    }
}
