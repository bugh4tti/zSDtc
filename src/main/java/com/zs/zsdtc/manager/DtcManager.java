package com.zs.zsdtc.manager;

import com.zs.zsdtc.ZSDtc;
import com.zs.zsdtc.model.Dtc;
import com.zs.zsdtc.util.Text;
import net.md_5.bungee.api.ChatMessageType;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class DtcManager {

    public enum Reason { DESTROYED, EXPIRED, MANUAL, FORCE }

    private final ZSDtc pl;
    private final Map<String, Dtc> dtcs = new LinkedHashMap<>();
    private final Map<String, Map<Long, Dtc>> index = new HashMap<>();
    private final Map<UUID, Long> hitCd = new HashMap<>();
    private final Map<UUID, Location[]> sel = new HashMap<>();
    private BukkitTask ticker;
    private int tickCount;

    public DtcManager(ZSDtc pl) {
        this.pl = pl;
    }

    public static long key(int x, int y, int z) {
        return ((long) (x & 0x3FFFFFF) << 38) | ((long) (z & 0x3FFFFFF) << 12) | (long) (y & 0xFFF);
    }

    // ------------------------------------------------------------------ carga / guardado

    public void load() {
        FileConfiguration c = pl.getConfig();
        ConfigurationSection sec = c.getConfigurationSection("dtcs");
        Set<String> seen = new HashSet<>();
        if (sec != null) {
            for (String n : sec.getKeys(false)) {
                ConfigurationSection s = sec.getConfigurationSection(n);
                if (s == null) continue;
                String lk = n.toLowerCase();
                seen.add(lk);
                Dtc d = dtcs.computeIfAbsent(lk, k -> new Dtc(n));
                d.world = s.getString("world", "");
                d.minX = s.getInt("min.x");
                d.minY = s.getInt("min.y");
                d.minZ = s.getInt("min.z");
                d.maxX = s.getInt("max.x");
                d.maxY = s.getInt("max.y");
                d.maxZ = s.getInt("max.z");
                Material mt = Material.matchMaterial(s.getString("block", "OBSIDIAN"));
                d.block = (mt != null && mt.isBlock() && !mt.isAir()) ? mt : Material.OBSIDIAN;
                d.time = Math.max(1, s.getInt("time", c.getInt("defaults.time", 600)));
                d.health = Math.max(1, s.getInt("health", c.getInt("defaults.health", 100)));
                d.schedules.clear();
                d.schedules.addAll(s.getStringList("schedules"));
            }
        }
        for (Iterator<Map.Entry<String, Dtc>> it = dtcs.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<String, Dtc> e = it.next();
            if (!seen.contains(e.getKey())) {
                finish(e.getValue(), Reason.FORCE, null);
                it.remove();
            }
        }
        loadSelections();
    }

    public void save(Dtc d) {
        FileConfiguration c = pl.getConfig();
        String p = "dtcs." + d.name + ".";
        c.set(p + "world", d.world);
        c.set(p + "min.x", d.minX);
        c.set(p + "min.y", d.minY);
        c.set(p + "min.z", d.minZ);
        c.set(p + "max.x", d.maxX);
        c.set(p + "max.y", d.maxY);
        c.set(p + "max.z", d.maxZ);
        c.set(p + "block", d.block.name());
        c.set(p + "time", d.time);
        c.set(p + "health", d.health);
        c.set(p + "schedules", d.schedules);
        pl.saveConfig();
    }

    private void loadSelections() {
        sel.clear();
        ConfigurationSection s = pl.data().getConfigurationSection("selections");
        if (s == null) return;
        for (String k : s.getKeys(false)) {
            try {
                UUID u = UUID.fromString(k);
                sel.put(u, new Location[]{parseLoc(s.getString(k + ".pos1")), parseLoc(s.getString(k + ".pos2"))});
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    private Location parseLoc(String str) {
        if (str == null) return null;
        String[] p = str.split(",");
        if (p.length < 4) return null;
        World w = Bukkit.getWorld(p[0]);
        if (w == null) return null;
        return new Location(w, Integer.parseInt(p[1]), Integer.parseInt(p[2]), Integer.parseInt(p[3]));
    }

    public void setPos(Player p, int n, Location l) {
        Location[] s = sel.computeIfAbsent(p.getUniqueId(), k -> new Location[2]);
        s[n - 1] = l.getBlock().getLocation();
        pl.data().set("selections." + p.getUniqueId() + ".pos" + n,
                l.getWorld().getName() + "," + l.getBlockX() + "," + l.getBlockY() + "," + l.getBlockZ());
        pl.markDirty();
    }

    // ------------------------------------------------------------------ acceso

    public Dtc get(String name) {
        return name == null ? null : dtcs.get(name.toLowerCase());
    }

    public Collection<Dtc> all() {
        return dtcs.values();
    }

    public List<String> names() {
        List<String> l = new ArrayList<>();
        for (Dtc d : dtcs.values()) l.add(d.name);
        return l;
    }

    // ------------------------------------------------------------------ CRUD

    public String create(Player p, String name) {
        if (!name.matches("[A-Za-z0-9_-]{1,32}")) return "invalid-name";
        if (get(name) != null) return "exists";
        Location[] s = sel.get(p.getUniqueId());
        if (s == null || s[0] == null || s[1] == null) return "no-selection";
        if (!s[0].getWorld().equals(s[1].getWorld())) return "diff-world";
        Dtc d = new Dtc(name);
        d.world = s[0].getWorld().getName();
        d.minX = Math.min(s[0].getBlockX(), s[1].getBlockX());
        d.minY = Math.min(s[0].getBlockY(), s[1].getBlockY());
        d.minZ = Math.min(s[0].getBlockZ(), s[1].getBlockZ());
        d.maxX = Math.max(s[0].getBlockX(), s[1].getBlockX());
        d.maxY = Math.max(s[0].getBlockY(), s[1].getBlockY());
        d.maxZ = Math.max(s[0].getBlockZ(), s[1].getBlockZ());
        long vol = (long) (d.maxX - d.minX + 1) * (d.maxY - d.minY + 1) * (d.maxZ - d.minZ + 1);
        if (vol > pl.getConfig().getLong("defaults.max-region-volume", 1000000)) return "too-big";
        if (!pl.getConfig().getBoolean("defaults.allow-overlap", false)) {
            for (Dtc o : dtcs.values()) if (d.overlaps(o)) return "overlap";
        }
        Material mt = Material.matchMaterial(pl.getConfig().getString("defaults.block", "OBSIDIAN"));
        d.block = mt != null && mt.isBlock() ? mt : Material.OBSIDIAN;
        d.time = pl.getConfig().getInt("defaults.time", 600);
        d.health = pl.getConfig().getInt("defaults.health", 100);
        dtcs.put(name.toLowerCase(), d);
        save(d);
        return null;
    }

    public void delete(Dtc d) {
        finish(d, Reason.FORCE, null);
        dtcs.remove(d.name.toLowerCase());
        pl.getConfig().set("dtcs." + d.name, null);
        pl.saveConfig();
        pl.items().purge(d.name);
        pl.data().set("runtime." + d.name.toLowerCase(), null);
        pl.saveData();
    }

    public String setBlock(Dtc d, Material m) {
        if (m == null || !m.isBlock() || m.isAir()) return "invalid-block";
        d.block = m;
        save(d);
        return null;
    }

    public void setTime(Dtc d, int seconds) {
        d.time = Math.max(1, seconds);
        save(d);
    }

    // ------------------------------------------------------------------ índice de núcleos / protección

    private List<Location> scan(Dtc d, World w) {
        List<Location> out = new ArrayList<>();
        int max = pl.getConfig().getInt("defaults.max-cores", 256);
        int y1 = Math.max(d.minY, w.getMinHeight());
        int y2 = Math.min(d.maxY, w.getMaxHeight() - 1);
        for (int x = d.minX; x <= d.maxX; x++) {
            for (int y = y1; y <= y2; y++) {
                for (int z = d.minZ; z <= d.maxZ; z++) {
                    if (w.getBlockAt(x, y, z).getType() == d.block) {
                        out.add(new Location(w, x, y, z));
                        if (out.size() > max) return out;
                    }
                }
            }
        }
        return out;
    }

    private void index(Dtc d) {
        Map<Long, Dtc> m = index.computeIfAbsent(d.world, k -> new HashMap<>());
        for (Location l : d.cores) m.put(key(l.getBlockX(), l.getBlockY(), l.getBlockZ()), d);
    }

    private void unindex(Dtc d) {
        Map<Long, Dtc> m = index.get(d.world);
        if (m == null) return;
        for (Location l : d.cores) m.remove(key(l.getBlockX(), l.getBlockY(), l.getBlockZ()));
    }

    public Dtc coreAt(Block b) {
        Map<Long, Dtc> m = index.get(b.getWorld().getName());
        if (m == null) return null;
        return m.get(key(b.getX(), b.getY(), b.getZ()));
    }

    public boolean isCore(Block b) {
        return coreAt(b) != null;
    }

    // ------------------------------------------------------------------ ciclo de vida

    public String start(Dtc d, String by) {
        if (d.running) return "already-running";
        World w = Bukkit.getWorld(d.world);
        if (w == null) return "world-missing";
        List<Location> cores = scan(d, w);
        if (cores.isEmpty()) return "no-core";
        if (cores.size() > pl.getConfig().getInt("defaults.max-cores", 256)) return "too-many-cores";
        if (!d.lastRun.isEmpty()) pl.data().set("delivered." + d.lastRun, null);
        d.running = true;
        d.paused = false;
        d.runId = UUID.randomUUID().toString();
        d.lastRun = d.runId;
        d.hp = d.health;
        d.damage.clear();
        d.lastHitter = null;
        d.totalMillis = d.time * 1000L;
        d.endMillis = System.currentTimeMillis() + d.totalMillis;
        d.cores = cores;
        index(d);
        persist(d);
        pl.bars().create(d);
        Map<String, String> ph = ph(d);
        ph.put("by", by == null ? "-" : by);
        pl.announce().fire("start", d, ph);
        pl.fx().play(d, "start", null);
        pl.fx().startDuring(d);
        pl.saveData();
        return null;
    }

    public boolean stop(Dtc d) {
        if (!d.running) return false;
        finish(d, Reason.MANUAL, null);
        return true;
    }

    public boolean forceStop(Dtc d) {
        if (!d.running) return false;
        finish(d, Reason.FORCE, null);
        return true;
    }

    public boolean pause(Dtc d) {
        if (!d.running || d.paused) return false;
        d.pausedRemaining = d.remaining();
        d.paused = true;
        pl.fx().stopDuring(d);
        persist(d);
        pl.saveData();
        return true;
    }

    public boolean resume(Dtc d) {
        if (!d.running || !d.paused) return false;
        d.endMillis = System.currentTimeMillis() + d.pausedRemaining;
        d.paused = false;
        pl.fx().startDuring(d);
        persist(d);
        pl.saveData();
        return true;
    }

    public void finish(Dtc d, Reason r, UUID unused) {
        if (!d.running) return;
        d.running = false;
        d.paused = false;
        unindex(d);
        pl.bars().remove(d);
        pl.fx().stopDuring(d);
        Map<String, String> ph = ph(d);
        switch (r) {
            case DESTROYED -> destroyed(d, ph);
            case EXPIRED -> {
                pl.announce().fire("end", d, ph);
                pl.fx().play(d, "end", null);
            }
            case MANUAL -> {
                pl.announce().fire("manual-stop", d, ph);
                pl.fx().play(d, "end", null);
            }
            default -> {
            }
        }
        d.damage.clear();
        d.lastHitter = null;
        pl.data().set("runtime." + d.name.toLowerCase(), null);
        pl.data().set("last-run." + d.name.toLowerCase(), d.lastRun);
        pl.saveData();
    }

    private void destroyed(Dtc d, Map<String, String> ph) {
        UUID last = d.lastHitter;
        UUID win = last;
        if ("TOP_DAMAGE".equalsIgnoreCase(pl.getConfig().getString("core.reward-mode", "LAST_HIT"))) {
            int best = -1;
            for (Map.Entry<UUID, Integer> e : d.damage.entrySet()) {
                if (e.getValue() > best) {
                    best = e.getValue();
                    win = e.getKey();
                }
            }
        }
        for (UUID u : d.damage.keySet()) pl.stats().add(u, "completed", 1);
        if (last != null) pl.stats().add(last, "cores", 1);
        if (win != null) pl.stats().add(win, "wins", 1);
        String wn = win == null ? "-" : name(win);
        ph.put("winner", wn);
        pl.announce().fire("destroyed", d, ph);
        Player wp = win == null ? null : Bukkit.getPlayer(win);
        pl.fx().play(d, "destroy", wp);
        if (win != null) {
            int n = giveRewards(d, win, d.runId);
            if (n > 0) {
                ph.put("rewards", String.valueOf(n));
                pl.announce().fire("rewards", d, ph);
                pl.fx().play(d, "reward", wp);
            }
        }
    }

    private String name(UUID u) {
        String n = Bukkit.getOfflinePlayer(u).getName();
        return n == null ? "?" : n;
    }

    // ------------------------------------------------------------------ golpes al núcleo

    public void hit(Player p, Dtc d) {
        if (!d.running) return;
        if (d.paused) {
            pl.msg(p, "core-paused");
            return;
        }
        GameMode gm = p.getGameMode();
        if ((gm == GameMode.CREATIVE && !pl.getConfig().getBoolean("core.allow-creative", false)) || gm == GameMode.SPECTATOR) return;
        long now = System.currentTimeMillis();
        Long last = hitCd.get(p.getUniqueId());
        if (last != null && now - last < pl.getConfig().getLong("core.hit-cooldown-ms", 250)) return;
        hitCd.put(p.getUniqueId(), now);
        int dmg = Math.max(1, pl.getConfig().getInt("core.hit-damage", 1));
        UUID u = p.getUniqueId();
        if (!d.damage.containsKey(u)) pl.stats().add(u, "participations", 1);
        d.damage.merge(u, dmg, Integer::sum);
        d.lastHitter = u;
        d.hp = Math.max(0, d.hp - dmg);
        if (d.hp <= 0) {
            finish(d, Reason.DESTROYED, null);
            return;
        }
        persist(d);
        String bar = pl.getConfig().getString("core.hit-actionbar", "");
        if (!bar.isEmpty()) {
            p.spigot().sendMessage(ChatMessageType.ACTION_BAR,
                    TextComponent.fromLegacyText(Text.c(Text.rep(bar, ph(d)))));
        }
        String sk = pl.getConfig().getString("core.hit-sound.key", "");
        if (!sk.isEmpty()) {
            p.playSound(p.getLocation(), sk,
                    (float) pl.getConfig().getDouble("core.hit-sound.volume", 1.0),
                    (float) pl.getConfig().getDouble("core.hit-sound.pitch", 1.0));
        }
    }

    public void quit(UUID u) {
        hitCd.remove(u);
    }

    // ------------------------------------------------------------------ rewards

    public Map<String, ItemStack> rewardMap(Dtc d) {
        Map<String, ItemStack> out = new LinkedHashMap<>();
        ConfigurationSection s = pl.getConfig().getConfigurationSection("dtcs." + d.name + ".rewards");
        if (s == null) return out;
        for (String k : s.getKeys(false)) {
            ItemStack it = s.getItemStack(k);
            if (it != null && !it.getType().isAir()) out.put(k, it.clone());
        }
        return out;
    }

    public String addReward(Dtc d, String name, ItemStack hand) {
        if (!name.matches("[A-Za-z0-9_-]{1,32}")) return "invalid-reward-name";
        if (hand == null || hand.getType().isAir()) return "no-item";
        if (rewardMap(d).containsKey(name)) return "reward-exists";
        pl.getConfig().set("dtcs." + d.name + ".rewards." + name, hand.clone());
        pl.saveConfig();
        return null;
    }

    public boolean removeReward(Dtc d, String name) {
        if (!rewardMap(d).containsKey(name)) return false;
        pl.getConfig().set("dtcs." + d.name + ".rewards." + name, null);
        pl.saveConfig();
        return true;
    }

    /** AntiDupe: se marca como entregado y se persiste ANTES de entregar. */
    public int giveRewards(Dtc d, UUID uuid, String runId) {
        List<ItemStack> list = new ArrayList<>(rewardMap(d).values());
        if (list.isEmpty()) return 0;
        String key = "delivered." + runId + "." + uuid;
        if (pl.data().getBoolean(key)) return 0;
        pl.data().set(key, true);
        Player p = Bukkit.getPlayer(uuid);
        if (p == null) {
            for (ItemStack it : list) pl.data().set("pending." + uuid + "." + UUID.randomUUID(), it);
        }
        pl.saveData();
        if (p != null) giveItems(p, list);
        return list.size();
    }

    private void giveItems(Player p, List<ItemStack> items) {
        for (ItemStack it : items) {
            Map<Integer, ItemStack> left = p.getInventory().addItem(it.clone());
            for (ItemStack rest : left.values()) p.getWorld().dropItemNaturally(p.getLocation(), rest);
            pl.stats().add(p.getUniqueId(), "rewards", 1);
        }
    }

    public void deliverPending(Player p) {
        String path = "pending." + p.getUniqueId();
        ConfigurationSection s = pl.data().getConfigurationSection(path);
        if (s == null) return;
        List<ItemStack> out = new ArrayList<>();
        for (String k : s.getKeys(false)) {
            ItemStack it = s.getItemStack(k);
            if (it != null) out.add(it);
        }
        pl.data().set(path, null);
        pl.saveData();
        if (out.isEmpty()) return;
        giveItems(p, out);
        pl.msg(p, "pending-delivered");
    }

    // ------------------------------------------------------------------ runtime / ticker

    private void persist(Dtc d) {
        String lk = d.name.toLowerCase();
        String p = "runtime." + lk + ".";
        if (!d.running) {
            pl.data().set("runtime." + lk, null);
        } else {
            pl.data().set(p + "running", true);
            pl.data().set(p + "paused", d.paused);
            pl.data().set(p + "end", d.endMillis);
            pl.data().set(p + "remaining", d.pausedRemaining);
            pl.data().set(p + "total", d.totalMillis);
            pl.data().set(p + "run-id", d.runId);
            pl.data().set(p + "hp", d.hp);
            pl.data().set(p + "last-hitter", d.lastHitter == null ? null : d.lastHitter.toString());
            pl.data().set(p + "damage", null);
            for (Map.Entry<UUID, Integer> e : d.damage.entrySet()) pl.data().set(p + "damage." + e.getKey(), e.getValue());
        }
        pl.data().set("last-run." + lk, d.lastRun);
        pl.markDirty();
    }

    public void restore() {
        for (Dtc d : dtcs.values()) {
            String lk = d.name.toLowerCase();
            d.lastRun = pl.data().getString("last-run." + lk, "");
            ConfigurationSection r = pl.data().getConfigurationSection("runtime." + lk);
            if (r == null || !r.getBoolean("running")) continue;
            World w = Bukkit.getWorld(d.world);
            List<Location> cores = w == null ? new ArrayList<>() : scan(d, w);
            if (cores.isEmpty()) {
                pl.data().set("runtime." + lk, null);
                continue;
            }
            d.running = true;
            d.paused = r.getBoolean("paused");
            d.endMillis = r.getLong("end");
            d.pausedRemaining = r.getLong("remaining");
            d.totalMillis = r.getLong("total", d.time * 1000L);
            d.runId = r.getString("run-id", UUID.randomUUID().toString());
            d.lastRun = d.runId;
            d.hp = r.getInt("hp", d.health);
            d.damage.clear();
            try {
                String lh = r.getString("last-hitter");
                d.lastHitter = lh == null ? null : UUID.fromString(lh);
                ConfigurationSection ds = r.getConfigurationSection("damage");
                if (ds != null) for (String k : ds.getKeys(false)) d.damage.put(UUID.fromString(k), ds.getInt(k));
            } catch (IllegalArgumentException ignored) {
            }
            d.cores = cores;
            index(d);
            pl.bars().create(d);
            pl.fx().startDuring(d);
            if (!d.paused && d.endMillis <= System.currentTimeMillis()) finish(d, Reason.EXPIRED, null);
        }
    }

    public void startTicker() {
        ticker = Bukkit.getScheduler().runTaskTimer(pl, () -> {
            long now = System.currentTimeMillis();
            tickCount++;
            for (Dtc d : new ArrayList<>(dtcs.values())) {
                if (!d.running) continue;
                if (!d.paused && d.endMillis <= now) {
                    finish(d, Reason.EXPIRED, null);
                    continue;
                }
                pl.bars().update(d);
                if (tickCount % 5 == 0) persist(d);
            }
        }, 20L, 20L);
    }

    public void shutdown() {
        if (ticker != null) ticker.cancel();
        for (Dtc d : dtcs.values()) {
            if (d.running) persist(d);
            pl.bars().remove(d);
        }
        pl.saveData();
    }

    // ------------------------------------------------------------------ placeholders internos

    public String statusText(Dtc d) {
        if (!d.running) return Text.c(pl.getConfig().getString("placeholders.status-off", "OFF"));
        if (d.paused) return Text.c(pl.getConfig().getString("placeholders.status-paused", "PAUSED"));
        return Text.c(pl.getConfig().getString("placeholders.status-on", "ON"));
    }

    public Map<String, String> ph(Dtc d) {
        Map<String, String> m = new HashMap<>();
        m.put("dtc", d.name);
        m.put("name", d.name);
        m.put("block", d.block.name());
        m.put("time", Text.time(d.time));
        m.put("left", Text.time(d.running ? d.remaining() / 1000 : d.time));
        m.put("hp", String.valueOf(d.running ? d.hp : d.health));
        m.put("max", String.valueOf(d.health));
        m.put("percent", String.valueOf(d.health <= 0 ? 0 : (int) (100.0 * (d.running ? d.hp : d.health) / d.health)));
        m.put("next", pl.schedule().nextText(d));
        m.put("rewards", String.valueOf(rewardMap(d).size()));
        m.put("status", statusText(d));
        m.put("schedule", d.schedules.isEmpty() ? Text.c(pl.getConfig().getString("placeholders.none", "-")) : String.join(", ", d.schedules));
        return m;
    }
                           }
