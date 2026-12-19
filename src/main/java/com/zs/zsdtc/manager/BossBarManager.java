package com.zs.zsdtc.manager;

import com.zs.zsdtc.ZSDtc;
import com.zs.zsdtc.model.Dtc;
import com.zs.zsdtc.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

import java.util.HashMap;
import java.util.Map;

public class BossBarManager {

    private final ZSDtc pl;
    private final Map<String, BossBar> bars = new HashMap<>();

    public BossBarManager(ZSDtc pl) {
        this.pl = pl;
    }

    /** Lee primero la config del DTC y si no existe usa la global "bossbar". */
    public String get(Dtc d, String k, String def) {
        FileConfiguration c = pl.getConfig();
        return c.getString("dtcs." + d.name + ".bossbar." + k, c.getString("bossbar." + k, def));
    }

    public void set(Dtc d, String k, Object v) {
        pl.getConfig().set("dtcs." + d.name + ".bossbar." + k, v);
        pl.saveConfig();
    }

    public boolean enabled(Dtc d) {
        return Boolean.parseBoolean(get(d, "enabled", "true"));
    }

    private static <E extends Enum<E>> E en(Class<E> c, String s, E def) {
        try {
            return Enum.valueOf(c, s.toUpperCase());
        } catch (Exception e) {
            return def;
        }
    }

    public void create(Dtc d) {
        remove(d);
        BossBar b = Bukkit.createBossBar("", BarColor.RED, BarStyle.SOLID);
        bars.put(d.name.toLowerCase(), b);
        update(d);
    }

    public void remove(Dtc d) {
        BossBar b = bars.remove(d.name.toLowerCase());
        if (b != null) b.removeAll();
    }

    public void update(Dtc d) {
        BossBar b = bars.get(d.name.toLowerCase());
        if (b == null) return;
        if (!enabled(d)) {
            b.removeAll();
            return;
        }
        b.setColor(en(BarColor.class, get(d, "color", "RED"), BarColor.RED));
        b.setStyle(en(BarStyle.class, get(d, "style", "SOLID"), BarStyle.SOLID));
        double prog;
        if ("HEALTH".equalsIgnoreCase(get(d, "progress", "TIME"))) {
            prog = d.health <= 0 ? 0 : (double) d.hp / d.health;
        } else {
            prog = d.totalMillis <= 0 ? 0 : d.remaining() / (double) d.totalMillis;
        }
        b.setProgress(Math.max(0, Math.min(1, prog)));

        // En la BossBar {time} siempre es el tiempo RESTANTE (igual que {left}).
        Map<String, String> ph = pl.dtcs().ph(d);
        ph.put("time", ph.get("left"));
        b.setTitle(Text.c(Text.rep(get(d, "title", "{name} {left}"), ph)));

        String mode = get(d, "visible-to", "ALL").toUpperCase();
        double radius = 100;
        try {
            radius = Double.parseDouble(get(d, "radius", "100"));
        } catch (NumberFormatException ignored) {
        }
        Location c = d.center();
        for (Player p : Bukkit.getOnlinePlayers()) {
            boolean show = visible(p, d, mode, radius, c);
            boolean has = b.getPlayers().contains(p);
            if (show && !has) b.addPlayer(p);
            else if (!show && has) b.removePlayer(p);
        }
    }

    private boolean visible(Player p, Dtc d, String mode, double radius, Location c) {
        switch (mode) {
            case "PERMISSION":
                return p.hasPermission("zsdtc.bossbar.view." + d.name.toLowerCase());
            case "WORLD":
                return p.hasPermission("zsdtc.bossbar.view") && p.getWorld().getName().equals(d.world);
            case "RADIUS":
                return p.hasPermission("zsdtc.bossbar.view") && c != null
                        && p.getWorld().equals(c.getWorld())
                        && p.getLocation().distanceSquared(c) <= radius * radius;
            default:
                return p.hasPermission("zsdtc.bossbar.view");
        }
    }
}
