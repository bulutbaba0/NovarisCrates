package com.novariscraft.crates;

import eu.decentsoftware.holograms.api.DHAPI;
import eu.decentsoftware.holograms.api.holograms.Hologram;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class HologramHook {

    private final NovariCratesPlugin plugin;
    private final boolean enabled;
    private final Map<String, Hologram> activeHolograms = new HashMap<>();

    public HologramHook(NovariCratesPlugin plugin) {
        this.plugin = plugin;
        this.enabled = Bukkit.getPluginManager().isPluginEnabled("DecentHolograms");
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void createOrUpdate(CrateData crate) {
        if (!enabled || crate.getHologramLocation() == null) {
            return;
        }
        String holoName = "novaricrate_" + crate.getId();
        Hologram existing = DHAPI.getHologram(holoName);
        if (existing != null) {
            existing.delete();
        }
        List<String> lines = new ArrayList<>();
        for (String line : crate.getHologramLines()) {
            lines.add(plugin.color(line));
        }
        Hologram holo = DHAPI.createHologram(holoName, crate.getHologramLocation(), lines);
        activeHolograms.put(crate.getId(), holo);
    }

    public void updateForPlayer(Player player, CrateData crate) {
        if (!enabled || crate.getHologramLocation() == null) {
            return;
        }
        Hologram holo = activeHolograms.get(crate.getId());
        if (holo == null) {
            holo = DHAPI.getHologram("novaricrate_" + crate.getId());
        }
        if (holo == null || holo.getPage(0) == null) {
            return;
        }
        int keys = plugin.getCrateManager().getKeys(player.getUniqueId(), crate.getId());
        List<String> rawLines = crate.getHologramLines();
        for (int i = 0; i < rawLines.size(); i++) {
            String formatted = plugin.color(rawLines.get(i).replace("%anahtar%", String.valueOf(keys)));
            DHAPI.setHologramLine(holo.getPage(0), i, formatted);
        }
    }

    public void removeHologram(String crateId) {
        Hologram holo = activeHolograms.remove(crateId.toLowerCase());
        if (holo != null) {
            holo.delete();
            return;
        }
        Hologram byApi = DHAPI.getHologram("novaricrate_" + crateId.toLowerCase());
        if (byApi != null) {
            byApi.delete();
        }
    }

    public void removeAll() {
        for (String key : new ArrayList<>(activeHolograms.keySet())) {
            removeHologram(key);
        }
    }
}
