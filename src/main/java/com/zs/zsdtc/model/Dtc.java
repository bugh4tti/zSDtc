package com.zs.zsdtc.model;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class Dtc {

    public final String name;
    public String world = "";
    public int minX, minY, minZ, maxX, maxY, maxZ;
    public Material block = Material.OBSIDIAN;
    public int time = 600;
    public int health = 100;
    public final List<String> schedules = new ArrayList<>();

    // Estado en ejecución
    public boolean running, paused;
    public long endMillis, pausedRemaining, totalMillis;
    public String runId = "", lastRun = "";
    public int hp;
    public int alertLevel;        // umbrales de vida ya avisados en esta ejecución
    public long lastSec = -1;     // último segundo mostrado (para refrescar BossBar solo al cambiar)
    public UUID lastHitter;
    public final Map<UUID, Integer> damage = new LinkedHashMap<>();
    public List<Location> cores = new ArrayList<>();

    public Dtc(String name) {
        this.name = name;
    }

    public Location center() {
        World w = Bukkit.getWorld(world);
        if (w == null) return null;
        return new Location(w, (minX + maxX + 1) / 2.0, (minY + maxY + 1) / 2.0, (minZ + maxZ + 1) / 2.0);
    }

    public boolean overlaps(Dtc o) {
        return world.equals(o.world)
                && minX <= o.maxX && maxX >= o.minX
                && minY <= o.maxY && maxY >= o.minY
                && minZ <= o.maxZ && maxZ >= o.minZ;
    }

    /** Milisegundos reales restantes (referencia: reloj del sistema). */
    public long remaining() {
        return paused ? pausedRemaining : Math.max(0, endMillis - System.currentTimeMillis());
    }

    /** Segundos restantes redondeados hacia arriba: 10:00, 09:59 ... 00:01, y al llegar a 0 termina. */
    public long remainingSeconds() {
        return (remaining() + 999) / 1000;
    }
}
