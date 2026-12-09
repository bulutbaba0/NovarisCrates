package com.novariscraft.crates;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

public class RewardItem {

    private final String id;
    private final String displayName;
    private final Material material;
    private final int amount;
    private final double chance;
    private final List<String> commands;

    public RewardItem(String id, String displayName, Material material, int amount, double chance, List<String> commands) {
        this.id = id;
        this.displayName = displayName;
        this.material = material;
        this.amount = Math.max(1, amount);
        this.chance = Math.max(0.01, chance);
        this.commands = commands == null ? new ArrayList<>() : commands;
    }

    public String getId() {
        return id;
    }

    public String getDisplayName() {
        return displayName;
    }

    public Material getMaterial() {
        return material;
    }

    public int getAmount() {
        return amount;
    }

    public double getChance() {
        return chance;
    }

    public List<String> getCommands() {
        return commands;
    }

    public ItemStack buildDisplayItem(NovariCratesPlugin plugin) {
        ItemStack item = new ItemStack(material, Math.min(64, amount));
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(plugin.color(displayName));
            List<String> lore = new ArrayList<>();
            lore.add(plugin.color("&7Adet: &e" + amount));
            lore.add(plugin.color("&7Şans: &a%" + chance));
            if (!commands.isEmpty()) {
                lore.add(plugin.color("&7Tür: &dKomut / Ödül"));
            } else {
                lore.add(plugin.color("&7Tür: &bEşya"));
            }
            meta.setLore(lore);
            item.setItemMeta(meta);
        }
        return item;
    }

    public ItemStack buildGiveItem(NovariCratesPlugin plugin) {
        ItemStack item = new ItemStack(material, Math.min(64, amount));
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(plugin.color(displayName));
            item.setItemMeta(meta);
        }
        return item;
    }
}
