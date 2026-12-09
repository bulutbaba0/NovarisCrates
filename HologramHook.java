package com.novariscraft.crates;

import eu.decentsoftware.holograms.api.DHAPI;
import eu.decentsoftware.holograms.api.holograms.Hologram;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class HologramManager {

    private final NovariCratesPlugin plugin;
    private final boolean hookActive;
    private final Map<String, Hologram> holograms = new HashMap<>();

    public HologramManager(NovariCratesPlugin plugin) {
        this.plugin = plugin;
        this.hookActive = Bukkit.getPluginManager().isPluginEnabled("DecentHolograms");
    }

    public boolean isHookActive() {
        return hookActive;
    }

    public void createOrUpdate(CrateData crate) {
        if (!hookActive || crate.getHologramLocation() == null) {
            return;
        }
        String holoId = "novaricrate_" + crate.getId();
        Hologram old = DHAPI.getHologram(holoId);
        if (old != null) {
            old.delete();
        }
        List<String> lines = new ArrayList<>();
        for (String line : crate.getHologramLines()) {
            lines.add(plugin.color(line.replace("%anahtar%", "0")));
        }
        Hologram holo = DHAPI.createHologram(holoId, crate.getHologramLocation(), lines);
        holograms.put(crate.getId(), holo);
    }

    public void updatePlayerLines(Player player, CrateData crate) {
        if (!hookActive || crate.getHologramLocation() == null || player == null) {
            return;
        }
        Hologram holo = holograms.get(crate.getId());
        if (holo == null) {
            holo = DHAPI.getHologram("novaricrate_" + crate.getId());
        }
        if (holo == null || holo.getPage(0) == null) {
            return;
        }
        int keys = plugin.getCrateManager().getKeys(player.getUniqueId(), crate.getId());
        List<String> raw = crate.getHologramLines();
        for (int i = 0; i < raw.size(); i++) {
            String line = plugin.color(raw.get(i).replace("%anahtar%", String.valueOf(keys)));
            DHAPI.setHologramLine(holo.getPage(0), i, line);
        }
    }

    public void removeHologram(String crateId) {
        String id = crateId.toLowerCase();
        Hologram holo = holograms.remove(id);
        if (holo != null) {
            holo.delete();
        }
        Hologram found = DHAPI.getHologram("novaricrate_" + id);
        if (found != null) {
            found.delete();
        }
    }

    public void removeAll() {
        for (String id : new ArrayList<>(holograms.keySet())) {
            removeHologram(id);
        }
    }
}
