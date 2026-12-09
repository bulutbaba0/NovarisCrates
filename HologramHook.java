package com.novariscraft.crates;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class HologramManager {

    private final NovariCratesPlugin plugin;
    private final boolean hookActive;
    private final Set<String> createdHolograms = new HashSet<>();

    private Class<?> dhApiClass;
    private Method getHologramMethod;
    private Method createHologramMethod;
    private Method setHologramLineMethod;
    private Method deleteHologramMethod;
    private Method getPageMethod;

    public HologramManager(NovariCratesPlugin plugin) {
        this.plugin = plugin;
        boolean enabled = Bukkit.getPluginManager().isPluginEnabled("DecentHolograms");
        boolean reflectionReady = false;

        if (enabled) {
            try {
                this.dhApiClass = Class.forName("eu.decentsoftware.holograms.api.DHAPI");
                Class<?> hologramClass = Class.forName("eu.decentsoftware.holograms.api.holograms.Hologram");
                Class<?> hologramPageClass = Class.forName("eu.decentsoftware.holograms.api.holograms.HologramPage");

                this.getHologramMethod = dhApiClass.getMethod("getHologram", String.class);
                this.createHologramMethod = dhApiClass.getMethod("createHologram", String.class, Location.class, List.class);
                this.setHologramLineMethod = dhApiClass.getMethod("setHologramLine", hologramPageClass, int.class, String.class);
                this.deleteHologramMethod = hologramClass.getMethod("delete");
                this.getPageMethod = hologramClass.getMethod("getPage", int.class);
                reflectionReady = true;
            } catch (Exception e) {
                plugin.getLogger().warning("DecentHolograms API baglantisi kurulamadi: " + e.getMessage());
            }
        }

        this.hookActive = enabled && reflectionReady;
    }

    public boolean isHookActive() {
        return hookActive;
    }

    public void createOrUpdate(CrateData crate) {
        if (!hookActive || crate.getHologramLocation() == null) {
            return;
        }
        String holoId = "novaricrate_" + crate.getId();
        try {
            Object old = getHologramMethod.invoke(null, holoId);
            if (old != null) {
                deleteHologramMethod.invoke(old);
            }
            List<String> lines = new ArrayList<>();
            for (String line : crate.getHologramLines()) {
                lines.add(plugin.color(line.replace("%anahtar%", "0")));
            }
            createHologramMethod.invoke(null, holoId, crate.getHologramLocation(), lines);
            createdHolograms.add(crate.getId());
        } catch (Exception e) {
            plugin.getLogger().warning("Hologram olusturulurken hata: " + e.getMessage());
        }
    }

    public void updatePlayerLines(Player player, CrateData crate) {
        if (!hookActive || crate.getHologramLocation() == null || player == null) {
            return;
        }
        String holoId = "novaricrate_" + crate.getId();
        try {
            Object holo = getHologramMethod.invoke(null, holoId);
            if (holo == null) {
                return;
            }
            Object page = getPageMethod.invoke(holo, 0);
            if (page == null) {
                return;
            }
            int keys = plugin.getCrateManager().getKeys(player.getUniqueId(), crate.getId());
            List<String> raw = crate.getHologramLines();
            for (int i = 0; i < raw.size(); i++) {
                String line = plugin.color(raw.get(i).replace("%anahtar%", String.valueOf(keys)));
                setHologramLineMethod.invoke(null, page, i, line);
            }
        } catch (Exception ignored) {
        }
    }

    public void removeHologram(String crateId) {
        String id = crateId.toLowerCase();
        createdHolograms.remove(id);
        if (!hookActive) {
            return;
        }
        String holoId = "novaricrate_" + id;
        try {
            Object found = getHologramMethod.invoke(null, holoId);
            if (found != null) {
                deleteHologramMethod.invoke(found);
            }
        } catch (Exception ignored) {
        }
    }

    public void removeAll() {
        for (String id : new ArrayList<>(createdHolograms)) {
            removeHologram(id);
        }
    }
}
