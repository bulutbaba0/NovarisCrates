package com.novariscraft.crates;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

public class CrateData {

    private final String id;
    private final String displayName;
    private final Material guiMaterial;
    private final int guiSlot;
    private final List<String> hologramLines;
    private Location hologramLocation;
    private final List<RewardItem> rewards;

    public CrateData(String id, String displayName, Material guiMaterial, int guiSlot,
                     List<String> hologramLines, Location hologramLocation, List<RewardItem> rewards) {
        this.id = id.toLowerCase();
        this.displayName = displayName;
        this.guiMaterial = guiMaterial;
        this.guiSlot = guiSlot;
        this.hologramLines = hologramLines == null ? new ArrayList<>() : hologramLines;
        this.hologramLocation = hologramLocation;
        this.rewards = rewards == null ? new ArrayList<>() : rewards;
    }

    public String getId() {
        return id;
    }

    public String getDisplayName() {
        return displayName;
    }

    public Material getGuiMaterial() {
        return guiMaterial;
    }

    public int getGuiSlot() {
        return guiSlot;
    }

    public List<String> getHologramLines() {
        return hologramLines;
    }

    public Location getHologramLocation() {
        return hologramLocation;
    }

    public void setHologramLocation(Location hologramLocation) {
        this.hologramLocation = hologramLocation;
    }

    public List<RewardItem> getRewards() {
        return rewards;
    }

    public ItemStack buildMenuIcon(NovariCratesPlugin plugin, int keyCount) {
        ItemStack item = new ItemStack(guiMaterial, 1);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(plugin.color(displayName));
            List<String> lore = new ArrayList<>();
            lore.add("");
            lore.add(plugin.color("&7Anahtarın: &e" + keyCount));
            lore.add(plugin.color("&7Toplam Ödül: &a" + rewards.size()));
            lore.add("");
            lore.add(plugin.color("&aSol Tık &8» &fKasayı Aç"));
            lore.add(plugin.color("&eSağ Tık &8» &fÖdülleri Gör"));
            meta.setLore(lore);
            item.setItemMeta(meta);
        }
        return item;
    }
}
