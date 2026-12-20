package com.zs.zsdtc.manager;

import com.zs.zsdtc.ZSDtc;
import com.zs.zsdtc.model.Dtc;
import com.zs.zsdtc.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.World;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Display;
import org.bukkit.entity.TextDisplay;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Hologramas propios de zSDtc (no dependen de G-Holo, F-Holo ni D-Holo).
 * Un TextDisplay por DTC, no persistente: se vuelve a crear solo después de reiniciar
 * o de que se cargue el chunk, así nunca quedan duplicados.
 */
public class HoloManager {

    private static final String TAG = "zsdtc_holo";

    private final ZSDtc pl;
    private final Map<String, TextDisplay> holos = new HashMap<>();
    private final Map<String, String> lastText = new HashMap<>();
    private BukkitTask task;

    public HoloManager(ZSDtc pl) {
        this.pl = pl;
    }

    public void start() {
        pl.data().set("holograms", null); // restos de la versión que usaba otros plugins
        pl.markDirty();
        Bukkit.getScheduler().runTaskLater(pl, this::cleanOrphans, 20L);
        task = Bukkit.getScheduler().runTaskTimer(pl, () -> syncAll(false), 40L, 20L);
    }

    public void stop() {
        if (task != null) task.cancel();
        removeAll();
    }

    private void cleanOrphans() {
        for (World w : Bukkit.getWorlds()) {
            for (TextDisplay td : w.getEntitiesByClass(TextDisplay.class)) {
                if (td.getScoreboardTags().contains(TAG) && !holos.containsValue(td)) td.remove();
            }
        }
    }

    private void removeAll() {
        for (TextDisplay td : holos.values()) td.remove();
        holos.clear();
        lastText.clear();
    }

    // ------------------------------------------------------------------ sincronización

    /** @return false si algún holograma no se pudo crear. */
    public boolean syncAll(boolean force) {
        if (!pl.getConfig().getBoolean("holograms.enabled", true)) {
            removeAll();
            return false;
        }
        Set<String> alive = new HashSet<>();
        boolean ok = true;
        for (Dtc d : pl.dtcs().all()) {
            alive.add(d.name.toLowerCase());
            if (!sync(d, force)) ok = false;
        }
        for (Iterator<Map.Entry<String, TextDisplay>> it = holos.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<String, TextDisplay> e = it.next();
            if (!alive.contains(e.getKey())) {
                e.getValue().remove();
                lastText.remove(e.getKey());
                it.remove();
            }
        }
        return ok;
    }

    public boolean refresh(Dtc d) {
        if (!pl.getConfig().getBoolean("holograms.enabled", true)) return false;
        return sync(d, true);
    }

    private boolean sync(Dtc d, boolean force) {
        String lk = d.name.toLowerCase();
        Location want = location(d);
        if (want == null) return false;
        World w = want.getWorld();

        TextDisplay td = holos.get(lk);
        if (td != null && (force || !td.isValid() || !td.getWorld().equals(w))) {
            td.remove();
            holos.remove(lk);
            lastText.remove(lk);
            td = null;
        }

        if (td == null) {
            if (!w.isChunkLoaded(want.getBlockX() >> 4, want.getBlockZ() >> 4)) return true; // se crea al cargar el chunk
            td = w.spawn(want, TextDisplay.class);
            td.setPersistent(false);
            td.setInvulnerable(true);
            td.addScoreboardTag(TAG);
            style(td);
            holos.put(lk, td);
        } else if (td.getLocation().distanceSquared(want) > 0.0001) {
            td.teleport(want);
        }

        String text = render(d);
        if (!text.equals(lastText.get(lk))) {
            td.setText(text);
            lastText.put(lk, text);
        }
        return true;
    }

    private void style(TextDisplay td) {
        FileConfiguration c = pl.getConfig();
        td.setBillboard(Display.Billboard.CENTER);
        td.setAlignment(TextDisplay.TextAlignment.CENTER);
        td.setShadowed(c.getBoolean("holograms.shadow", true));
        td.setSeeThrough(false);
        td.setDefaultBackground(false);
        td.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
        td.setLineWidth(c.getInt("holograms.line-width", 300));
        td.setViewRange((float) c.getDouble("holograms.view-range", 1.0));
    }

    // ------------------------------------------------------------------ texto

    /** Aislado para no cargar PlaceholderAPI si no está instalado. */
    private static class Papi {
        static String set(String s) {
            return me.clip.placeholderapi.PlaceholderAPI.setPlaceholders((OfflinePlayer) null, s);
        }
    }

    private String render(Dtc d) {
        Map<String, String> ph = new HashMap<>(pl.dtcs().ph(d));
        ph.put("timer", d.running
                ? pl.dtcs().fmt(d.remainingSeconds())
                : pl.getConfig().getString("placeholders.time-idle", "--:--"));
        boolean papi = Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI");
        List<String> out = new ArrayList<>();
        for (String l : pl.getConfig().getStringList("holograms.lines")) {
            String s = Text.rep(l, ph);
            if (papi && s.indexOf('%') >= 0) s = Papi.set(s); // por si dejás %zsdtc_...% en las líneas
            out.add(Text.c(s));
        }
        return String.join("\n", out);
    }

    /** Encima del primer bloque núcleo; si todavía no hay, encima del centro de la región. */
    private Location location(Dtc d) {
        World w = Bukkit.getWorld(d.world);
        if (w == null) return null;
        double off = pl.getConfig().getDouble("holograms.y-offset", 2.2);
        if (!d.cores.isEmpty()) {
            Location c = d.cores.get(0);
            return new Location(w, c.getBlockX() + 0.5, c.getBlockY() + 1 + off, c.getBlockZ() + 0.5);
        }
        return new Location(w, (d.minX + d.maxX + 1) / 2.0, d.maxY + 1 + off, (d.minZ + d.maxZ + 1) / 2.0);
    }
}
