package com.novariscraft.crates;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

public class NovariCratesPlugin extends JavaPlugin {

    private static NovariCratesPlugin instance;
    private HologramManager hologramManager;
    private CrateManager crateManager;

    @Override
    public void onEnable() {
        instance = this;
        saveDefaultConfig();

        this.hologramManager = new HologramManager(this);
        this.crateManager = new CrateManager(this);
        this.crateManager.loadAll();

        PluginCommand cmd = getCommand("kasa");
        if (cmd != null) {
            CrateCommand executor = new CrateCommand(this);
            cmd.setExecutor(executor);
            cmd.setTabCompleter(executor);
        }

        Bukkit.getPluginManager().registerEvents(new CrateListener(this), this);
        getLogger().info("NovariCrates basariyla yuklendi!");
    }

    @Override
    public void onDisable() {
        if (crateManager != null) {
            crateManager.saveKeys();
        }
        if (hologramManager != null) {
            hologramManager.removeAll();
        }
    }

    public static NovariCratesPlugin getInstance() {
        return instance;
    }

    public HologramManager getHologramManager() {
        return hologramManager;
    }

    public CrateManager getCrateManager() {
        return crateManager;
    }

    public String color(String text) {
        return ChatColor.translateAlternateColorCodes('&', text == null ? "" : text);
    }

    public String getPrefix() {
        return color(getConfig().getString("prefix", "&6&lKASA &8» &7"));
    }
}
