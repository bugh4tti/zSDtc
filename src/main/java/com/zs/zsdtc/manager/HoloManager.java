package com.zs.zsdtc.manager;

import com.zs.zsdtc.ZSDtc;
import com.zs.zsdtc.model.Dtc;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.scheduler.BukkitTask;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Un holograma por DTC, creado en el primer plugin disponible según holograms.priority
 * (G-Holo > F-Holo > D-Holo). Cada 2 segundos se sincroniza: crea los que faltan,
 * mueve los que cambiaron de lugar y borra los de DTC eliminados. El estado se guarda
 * en data.yml (holograms.<dtc>) para no duplicar nada al reiniciar.
 */
public class HoloManager {

    private interface Provider {
        String id();

        boolean installed();

        boolean exists(String name);

        boolean create(String name, Location loc, List<String> lines);

        boolean move(String name, Location loc);

        boolean remove(String name);
    }

    private final ZSDtc pl;
    private final Map<String, Long> retry = new HashMap<>();
    private BukkitTask task;
    private Dh dh;
    private boolean warnedNone, warnedPapi;

    public HoloManager(ZSDtc pl) {
        this.pl = pl;
    }

    public void start() {
        task = Bukkit.getScheduler().runTaskTimer(pl, () -> syncAll(false), 60L, 40L);
    }

    public void stop() {
        if (task != null) task.cancel();
    }

    // ------------------------------------------------------------------ proveedores

    private boolean anyEnabled(String path) {
        for (String n : pl.getConfig().getStringList(path)) {
            if (Bukkit.getPluginManager().isPluginEnabled(n)) return true;
        }
        return false;
    }

    private static String fmt(double v) {
        return String.format(Locale.US, "%.2f", v);
    }

    /** DecentHolograms mediante su API (por reflexión, sin dependencia en compilación). */
    private class Dh implements Provider {
        private Class<?> holoClass;
        private Method create, remove, get, move;
        boolean ok;

        Dh() {
            try {
                Class<?> api = Class.forName("eu.decentsoftware.holograms.api.DHAPI");
                holoClass = Class.forName("eu.decentsoftware.holograms.api.holograms.Hologram");
                create = api.getMethod("createHologram", String.class, Location.class, boolean.class, List.class);
                remove = api.getMethod("removeHologram", String.class);
                get = api.getMethod("getHologram", String.class);
                move = api.getMethod("moveHologram", holoClass, Location.class);
                ok = true;
            } catch (Exception e) {
                ok = false;
            }
        }

        @Override
        public String id() {
            return "D-Holo";
        }

        @Override
        public boolean installed() {
            return ok && anyEnabled("holograms.providers.D-Holo.plugin-names");
        }

        @Override
        public boolean exists(String name) {
            try {
                return get.invoke(null, name) != null;
            } catch (Exception e) {
                return true;
            }
        }

        @Override
        public boolean create(String name, Location loc, List<String> lines) {
            try {
                if (get.invoke(null, name) != null) remove.invoke(null, name);
                create.invoke(null, name, loc, true, lines);
                return true;
            } catch (Exception e) {
                pl.getLogger().warning("D-Holo: no se pudo crear " + name + ": " + e);
                return false;
            }
        }

        @Override
        public boolean move(String name, Location loc) {
            try {
                Object h = get.invoke(null, name);
                if (h == null) return false;
                move.invoke(null, h, loc);
                return true;
            } catch (Exception e) {
                pl.getLogger().warning("D-Holo: no se pudo mover " + name + ": " + e);
                return false;
            }
        }

        @Override
        public boolean remove(String name) {
            try {
                remove.invoke(null, name);
                return true;
            } catch (Exception e) {
                return false;
            }
        }
    }

    /** G-Holo / F-Holo (o D-Holo en modo COMMAND): comandos de consola definidos en el config. */
    private class Cmd implements Provider {
        private final String id;
        private final String path;

        Cmd(String id) {
            this.id = id;
            this.path = "holograms.providers." + id + ".";
        }

        @Override
        public String id() {
            return id;
        }

        @Override
        public boolean installed() {
            return anyEnabled(path + "plugin-names");
        }

        @Override
        public boolean exists(String name) {
            return true; // sin API no se puede consultar: se confía en data.yml
        }

        @Override
        public boolean create(String name, Location loc, List<String> lines) {
            boolean ok = run("create", name, loc, null, 0);
            if (pl.getConfig().getBoolean(path + "move-after-create", false)) ok = run("move", name, loc, null, 0) && ok;
            int i = 1;
            for (String line : lines) ok = run("add-line", name, loc, line, i++) && ok;
            return ok;
        }

        @Override
        public boolean move(String name, Location loc) {
            return run("move", name, loc, null, 0);
        }

        @Override
        public boolean remove(String name) {
            return run("delete", name, null, null, 0);
        }

        private boolean run(String key, String name, Location l, String line, int index) {
            String t = pl.getConfig().getString(path + key, "");
            if (t.isEmpty()) return true;
            String cmd = t.replace("{name}", name).replace("{line}", line == null ? "" : line)
                    .replace("{index}", String.valueOf(index));
            if (l != null && l.getWorld() != null) {
                cmd = cmd.replace("{world}", l.getWorld().getName()).replace("{x}", fmt(l.getX()))
                        .replace("{y}", fmt(l.getY())).replace("{z}", fmt(l.getZ()));
            }
            try {
                return Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd);
            } catch (Exception e) {
                pl.getLogger().warning(id + ": error ejecutando '" + cmd + "': " + e);
                return false;
            }
        }
    }

    private Provider provider(String id) {
        if (id == null) return null;
        if (id.equalsIgnoreCase("D-Holo")
                && "API".equalsIgnoreCase(pl.getConfig().getString("holograms.providers.D-Holo.mode", "API"))) {
            if (dh == null || !dh.ok) dh = new Dh();
            return dh;
        }
        return new Cmd(id);
    }

    private Provider detect() {
        for (String id : pl.getConfig().getStringList("holograms.priority")) {
            Provider p = provider(id);
            if (p != null && p.installed()) return p;
        }
        return null;
    }

    // ------------------------------------------------------------------ sincronización

    /** @return false si no hay plugin de hologramas compatible (o falta PlaceholderAPI). */
    public boolean syncAll(boolean force) {
        if (!pl.getConfig().getBoolean("holograms.enabled", true)) return false;

        ConfigurationSection tracked = pl.data().getConfigurationSection("holograms");
        if (tracked != null) {
            for (String k : new ArrayList<>(tracked.getKeys(false))) {
                if (pl.dtcs().get(k) == null) dropTracked(k);
            }
        }

        Provider p = detect();
        if (p == null) {
            if (!warnedNone && !pl.dtcs().all().isEmpty()) {
                pl.getLogger().warning("No hay ningún plugin de hologramas compatible (G-Holo, F-Holo o D-Holo).");
                warnedNone = true;
            }
            return false;
        }
        if (pl.getConfig().getBoolean("holograms.require-papi", true)
                && !Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            if (!warnedPapi) {
                pl.getLogger().warning("PlaceholderAPI es necesario para los hologramas: sin él los placeholders no se reemplazan.");
                warnedPapi = true;
            }
            return false;
        }
        if (force) retry.clear();
        for (Dtc d : pl.dtcs().all()) sync(d, p, force);
        return true;
    }

    public boolean refresh(Dtc d) {
        Provider p = detect();
        if (p == null) return false;
        retry.remove(d.name.toLowerCase());
        sync(d, p, true);
        return true;
    }

    private void sync(Dtc d, Provider p, boolean force) {
        Location want = location(d);
        if (want == null) return;
        String lk = d.name.toLowerCase();
        String path = "holograms." + lk + ".";
        String name = pl.getConfig().getString("holograms.name-prefix", "zsdtc_") + d.name;
        String have = pl.data().getString(path + "provider");

        if (have != null && !have.equals(p.id())) {
            dropTracked(lk);
            have = null;
        }
        if (have != null && (force || !p.exists(name))) {
            p.remove(name);
            pl.data().set("holograms." + lk, null);
            pl.markDirty();
            have = null;
        }

        String wantLoc = key(want);
        if (have == null) {
            Long until = retry.get(lk);
            if (until != null && System.currentTimeMillis() < until) return;
            if (until != null) p.remove(name); // reintento: limpia restos de un intento fallido
            if (p.create(name, want, lines(d))) {
                retry.remove(lk);
                pl.data().set(path + "provider", p.id());
                pl.data().set(path + "name", name);
                pl.data().set(path + "loc", wantLoc);
                pl.markDirty();
            } else {
                retry.put(lk, System.currentTimeMillis() + 60000L);
                pl.getLogger().warning("No se pudo crear el holograma de " + d.name + " con " + p.id()
                        + ". Revisá holograms.providers." + p.id() + " en config.yml. Reintento en 60s.");
            }
        } else if (!wantLoc.equals(pl.data().getString(path + "loc"))) {
            if (p.move(name, want)) {
                pl.data().set(path + "loc", wantLoc);
                pl.markDirty();
            }
        }
    }

    private void dropTracked(String lk) {
        String path = "holograms." + lk + ".";
        String pid = pl.data().getString(path + "provider");
        String name = pl.data().getString(path + "name");
        Provider old = provider(pid);
        if (old != null && name != null && old.installed()) old.remove(name);
        pl.data().set("holograms." + lk, null);
        pl.markDirty();
    }

    private List<String> lines(Dtc d) {
        List<String> out = new ArrayList<>();
        for (String l : pl.getConfig().getStringList("holograms.lines")) {
            out.add(l.replace("{dtc}", d.name).replace("{name}", d.name));
        }
        return out;
    }

    /** Encima del primer bloque núcleo; si todavía no hay, encima del centro de la región. */
    private Location location(Dtc d) {
        World w = Bukkit.getWorld(d.world);
        if (w == null) return null;
        double off = pl.getConfig().getDouble("holograms.y-offset", 2.7);
        if (!d.cores.isEmpty()) {
            Location c = d.cores.get(0);
            return new Location(w, c.getBlockX() + 0.5, c.getBlockY() + 1 + off, c.getBlockZ() + 0.5);
        }
        return new Location(w, (d.minX + d.maxX + 1) / 2.0, d.maxY + 1 + off, (d.minZ + d.maxZ + 1) / 2.0);
    }

    private static String key(Location l) {
        return l.getWorld().getName() + ";" + fmt(l.getX()) + ";" + fmt(l.getY()) + ";" + fmt(l.getZ());
    }
}
