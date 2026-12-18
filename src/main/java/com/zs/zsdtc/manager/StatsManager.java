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
    private boolean dirty;
    private List<UUID> cache;
    private String cacheField = "";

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

    public void add(UUID u, String field, int n) {
        map.computeIfAbsent(u, x -> new HashMap<>()).merge(field, n, Integer::sum);
        String nm = Bukkit.getOfflinePlayer(u).getName();
        if (nm != null) names.put(u, nm);
        dirty = true;
        cache = null;
    }

    public int get(UUID u, String field) {
        Map<String, Integer> m = map.get(u);
        return m == null ? 0 : m.getOrDefault(field, 0);
    }

    public String name(UUID u) {
        return names.getOrDefault(u, "?");
    }

    public List<UUID> top(int n) {
        String f = pl.getConfig().getString("ranking.sort-by", "wins");
        if (cache == null || !f.equals(cacheField)) {
            cacheField = f;
            cache = new ArrayList<>(map.keySet());
            cache.removeIf(u -> get(u, f) <= 0);
            cache.sort((a, b) -> {
                int c = Integer.compare(get(b, f), get(a, f));
                return c != 0 ? c : name(a).compareToIgnoreCase(name(b));
            });
        }
        return new ArrayList<>(cache.subList(0, Math.min(n, cache.size())));
    }

    public String sortField() {
        return pl.getConfig().getString("ranking.sort-by", "wins");
    }

    public void reset(UUID u) {
        map.remove(u);
        dirty = true;
        cache = null;
    }

    public void resetAll() {
        map.clear();
        dirty = true;
        cache = null;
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
