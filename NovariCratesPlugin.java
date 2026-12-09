package com.novariscraft.crates;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

public class NovariCratesPlugin extends JavaPlugin {

    private static NovariCratesPlugin instance;
    private CrateManager crateManager;
    private HologramHook hologramHook;

    @Override
    public void onEnable() {
        instance = this;
        saveDefaultConfig();
        this.hologramHook = new HologramHook(this);
        this.crateManager = new CrateManager(this);
        this.crateManager.loadAll();

        PluginCommand cmd = getCommand("kasa");
        if (cmd != null) {
            CrateCommand crateCommand = new CrateCommand(this);
            cmd.setExecutor(crateCommand);
            cmd.setTabCompleter(crateCommand);
        }

        Bukkit.getPluginManager().registerEvents(new CrateGuiListener(this), this);
        getLogger().info("NovariCrates aktif edildi!");
    }

    @Override
    public void onDisable() {
        if (hologramHook != null) {
            hologramHook.removeAll();
        }
        if (crateManager != null) {
            crateManager.saveKeys();
        }
    }

    public static NovariCratesPlugin getInstance() {
        return instance;
    }

    public CrateManager getCrateManager() {
        return crateManager;
    }

    public HologramHook getHologramHook() {
        return hologramHook;
    }

    public String color(String text) {
        return ChatColor.translateAlternateColorCodes('&', text == null ? "" : text);
    }

    public String getPrefix() {
        return color(getConfig().getString("prefix", "&6&lNOVARIS KASA &8» &7"));
    }
}
