package com.zs.zsdtc.manager;

import com.zs.zsdtc.ZSDtc;
import com.zs.zsdtc.util.IO;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class StatsManager {

    public static final String[] FIELDS = {"wins", "completed", "participations", "cores", "rewards"};

    private final ZSDtc pl;
    private final File file;
    private final YamlConfiguration yml;
    private final Map<UUID, Map<String, Integer>> map = new HashMap<>();
    private final Map<UUID, String> names = new HashMap<>();
    private final Map<String, List<UUID>> caches = new HashMap<>();
    private boolean dirty;

    public StatsManager(ZSDtc pl) {
        this.pl = pl;
        file = new File(pl.getDataFolder(), "stats.yml");
        yml = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection s = yml.getConfigurationSection("players");
        if (s == null) return;
        for (String k : s.getKeys(false)) {
            try {
                UUID u = UUID.fromString(k);
                Map<String, Integer> m = new HashMap<>();
                for (String f : FIELDS) m.put(f, s.getInt(k + "." + f));
                map.put(u, m);
                names.put(u, s.getString(k + ".name", "?"));
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    public synchronized void add(UUID u, String field, int n) {
        map.computeIfAbsent(u, x -> new HashMap<>()).merge(field, n, Integer::sum);
        String nm = Bukkit.getOfflinePlayer(u).getName();
        if (nm != null) names.put(u, nm);
        dirty = true;
        caches.clear();
    }

    public synchronized int get(UUID u, String field) {
        Map<String, Integer> m = map.get(u);
        return m == null ? 0 : m.getOrDefault(field, 0);
    }

    public String name(UUID u) {
        return names.getOrDefault(u, "?");
    }

    public String sortField() {
        return pl.getConfig().getString("ranking.sort-by", "wins");
    }

    /** Ranking completo ordenado de mayor a menor (se recalcula solo cuando cambian las estadísticas). */
    private synchronized List<UUID> ranking(String f) {
        List<UUID> cached = caches.get(f);
        if (cached != null) return cached;
        List<UUID> l = new ArrayList<>(map.keySet());
        l.removeIf(u -> get(u, f) <= 0);
        l.sort((a, b) -> {
            int c = Integer.compare(get(b, f), get(a, f));
            return c != 0 ? c : name(a).compareToIgnoreCase(name(b));
        });
        caches.put(f, l);
        return l;
    }

    public List<UUID> top(String field, int n) {
        List<UUID> r = ranking(field);
        return new ArrayList<>(r.subList(0, Math.min(n, r.size())));
    }

    public List<UUID> top(int n) {
        return top(sortField(), n);
    }

    /** Posición del jugador en el ranking (0 si no figura). */
    public int position(UUID u, String field) {
        int i = ranking(field).indexOf(u);
        return i < 0 ? 0 : i + 1;
    }

    public synchronized void reset(UUID u) {
        map.remove(u);
        dirty = true;
        caches.clear();
    }

    public synchronized void resetAll() {
        map.clear();
        dirty = true;
        caches.clear();
    }

    public void saveIfDirty() {
        if (dirty) save();
    }

    public synchronized void save() {
        yml.set("players", null);
        for (Map.Entry<UUID, Map<String, Integer>> e : map.entrySet()) {
            String p = "players." + e.getKey() + ".";
            yml.set(p + "name", name(e.getKey()));
            for (String f : FIELDS) yml.set(p + f, e.getValue().getOrDefault(f, 0));
        }
        dirty = false;
        IO.save(yml, file);
    }
}
