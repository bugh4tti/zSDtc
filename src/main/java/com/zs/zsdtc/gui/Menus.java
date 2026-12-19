package com.zs.zsdtc.gui;

import com.zs.zsdtc.ZSDtc;
import com.zs.zsdtc.fx.FxManager;
import com.zs.zsdtc.manager.StatsManager;
import com.zs.zsdtc.model.Dtc;
import com.zs.zsdtc.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class Menus implements Listener {

    public static class Holder implements InventoryHolder {
        public final String type;
        public String dtc = "", phase = "";
        public int page;
        public final Map<Integer, String> act = new HashMap<>();
        public Inventory inv;

        public Holder(String type) {
            this.type = type;
        }

        @Override
        public Inventory getInventory() {
            return inv;
        }
    }

    private static class Prompt {
        final String type, dtc;

        Prompt(String type, String dtc) {
            this.type = type;
            this.dtc = dtc;
        }
    }

    private static class Session {
        final String dtc, phase;
        FxManager.Phase ph;
        String filter = "";

        Session(String dtc, String phase, FxManager.Phase ph) {
            this.dtc = dtc;
            this.phase = phase;
            this.ph = ph;
        }
    }

    private static final String[] COLORS = {"RED", "BLUE", "GREEN", "YELLOW", "PURPLE", "PINK", "WHITE"};
    private static final String[] STYLES = {"SOLID", "SEGMENTED_6", "SEGMENTED_10", "SEGMENTED_12", "SEGMENTED_20"};
    private static final String[] VIEWS = {"ALL", "WORLD", "RADIUS", "PERMISSION"};
    private static final String[] PROGRESS = {"TIME", "HEALTH"};
    private static final String[] AUD = {"ALL", "WORLD", "NEARBY", "WINNER"};

    private final ZSDtc pl;
    private final Map<UUID, Prompt> prompts = new HashMap<>();
    private final Map<UUID, Session> sessions = new HashMap<>();

    public Menus(ZSDtc pl) {
        this.pl = pl;
        Bukkit.getPluginManager().registerEvents(this, pl);
    }

    public void clear(UUID u) {
        prompts.remove(u);
        sessions.remove(u);
    }

    // ------------------------------------------------------------------ helpers

    private void later(Runnable r) {
        Bukkit.getScheduler().runTask(pl, r);
    }

    private static Map<String, String> with(Map<String, String> base, String k, String v) {
        Map<String, String> m = new HashMap<>(base);
        m.put(k, v);
        return m;
    }

    private static String cycle(String[] arr, String cur) {
        for (int i = 0; i < arr.length; i++) if (arr[i].equalsIgnoreCase(cur)) return arr[(i + 1) % arr.length];
        return arr[0];
    }

    private ItemStack item(String key, Map<String, String> ph, String mat, List<String> extra) {
        ConfigurationSection s = pl.getConfig().getConfigurationSection("gui.items." + key);
        String ms = mat != null ? mat : (s != null ? s.getString("material", "STONE") : "STONE");
        Material m = Material.matchMaterial(ms);
        if (m == null || !m.isItem()) m = Material.STONE;
        ItemStack it = new ItemStack(m);
        ItemMeta im = it.getItemMeta();
        if (im != null) {
            im.setDisplayName(Text.c(Text.rep(s != null ? s.getString("name", "&f" + key) : "&f" + key, ph)));
            List<String> lore = new ArrayList<>();
            if (s != null) for (String l : s.getStringList("lore")) lore.add(Text.c(Text.rep(l, ph)));
            if (extra != null) lore.addAll(extra);
            im.setLore(lore);
            im.addItemFlags(ItemFlag.values());
            it.setItemMeta(im);
        }
        return it;
    }

    private void put(Holder h, String key, String action, Map<String, String> ph) {
        put(h, key, action, ph, null);
    }

    private void put(Holder h, String key, String action, Map<String, String> ph, String mat) {
        int sl = pl.getConfig().getInt("gui.items." + key + ".slot", 0);
        if (sl >= h.inv.getSize()) return;
        h.inv.setItem(sl, item(key, ph, mat, null));
        if (action != null) h.act.put(sl, action);
    }

    private Holder holder(String type, String titleKey, int size, Map<String, String> ph) {
        Holder h = new Holder(type);
        h.inv = Bukkit.createInventory(h, size, Text.c(Text.rep(pl.getConfig().getString("gui.titles." + titleKey, "zSDtc"), ph)));
        return h;
    }

    // ------------------------------------------------------------------ MAIN

    public void openMain(Player p) {
        Map<String, String> ph = new HashMap<>();
        Holder h = holder("MAIN", "main", 54, ph);
        int i = 0;
        for (Dtc d : pl.dtcs().all()) {
            if (i >= 45) break;
            Map<String, String> dph = pl.dtcs().ph(d);
            String mat = pl.getConfig().getString(d.running ? "gui.dtc-icon.material-on" : "gui.dtc-icon.material-off", "STONE");
            Material m = Material.matchMaterial(mat);
            ItemStack it = new ItemStack(m == null ? Material.STONE : m);
            ItemMeta im = it.getItemMeta();
            if (im != null) {
                im.setDisplayName(Text.c(Text.rep(pl.getConfig().getString("gui.dtc-icon.name", "{name}"), dph)));
                List<String> lore = new ArrayList<>();
                for (String l : pl.getConfig().getStringList("gui.dtc-icon.lore")) lore.add(Text.c(Text.rep(l, dph)));
                im.setLore(lore);
                im.addItemFlags(ItemFlag.values());
                it.setItemMeta(im);
            }
            h.inv.setItem(i, it);
            h.act.put(i, "dtc:" + d.name);
            i++;
        }
        put(h, "main-wand", "wand", ph);
        put(h, "main-create", "create", ph);
        put(h, "main-defhealth", "defhealth", with(ph, "value", String.valueOf(pl.getConfig().getInt("defaults.health", 100))));
        put(h, "main-top", "top", ph);
        put(h, "main-close", "close", ph);

        // Mis estadísticas (solo informativo)
        StatsManager st = pl.stats();
        UUID u = p.getUniqueId();
        Map<String, String> sph = new HashMap<>();
        sph.put("player", p.getName());
        sph.put("wins", String.valueOf(st.get(u, "wins")));
        sph.put("completed", String.valueOf(st.get(u, "completed")));
        sph.put("participations", String.valueOf(st.get(u, "participations")));
        sph.put("cores", String.valueOf(st.get(u, "cores")));
        sph.put("rewards", String.valueOf(st.get(u, "rewards")));
        int pos = st.position(u, "wins");
        sph.put("position", pos == 0 ? Text.c(pl.getConfig().getString("ranking.empty-position", "-")) : String.valueOf(pos));
        ItemStack ms = item("main-mystats", sph, "PLAYER_HEAD", null);
        if (ms.getItemMeta() instanceof SkullMeta sm) {
            sm.setOwningPlayer(p);
            ms.setItemMeta(sm);
        }
        int msl = pl.getConfig().getInt("gui.items.main-mystats.slot", 48);
        if (msl < 54) h.inv.setItem(msl, ms);

        p.openInventory(h.inv);
    }

    // ------------------------------------------------------------------ INFO

    public void openInfo(Player p, Dtc d) {
        Map<String, String> ph = pl.dtcs().ph(d);
        Holder h = holder("INFO", "info", pl.getConfig().getInt("gui.sizes.info", 36), ph);
        h.dtc = d.name;
        put(h, "info-item", null, ph);
        if (d.running) put(h, "info-stop", "stop", ph);
        else put(h, "info-start", "start", ph);
        if (d.running && d.paused) put(h, "info-resume", "resume", ph);
        else put(h, "info-pause", "pause", ph);
        put(h, "info-block", "setblock", ph, d.block.isItem() ? d.block.name() : null);
        put(h, "info-time-minus", "time-", ph);
        put(h, "info-time-plus", "time+", ph);
        put(h, "info-rewards", "rewards", ph);
        put(h, "info-bossbar", "bossbar", ph);
        put(h, "info-effects", "effects", ph);
        put(h, "info-schedule", "schedule", ph);
        put(h, "info-givestart", "givestart", ph);
        put(h, "info-health", "health", ph);
        put(h, "info-delete", "delete", ph);
        put(h, "info-back", "back", ph);
        p.openInventory(h.inv);
    }

    // ------------------------------------------------------------------ REWARDS

    public void openRewards(Player p, Dtc d) {
        Map<String, String> ph = pl.dtcs().ph(d);
        Holder h = holder("REWARDS", "rewards", 54, ph);
        h.dtc = d.name;
        int i = 0;
        for (Map.Entry<String, ItemStack> e : pl.dtcs().rewardMap(d).entrySet()) {
            if (i >= 45) break;
            ItemStack show = e.getValue().clone();
            ItemMeta im = show.getItemMeta();
            if (im != null) {
                List<String> lore = im.hasLore() && im.getLore() != null ? new ArrayList<>(im.getLore()) : new ArrayList<>();
                for (String l : pl.getConfig().getStringList("gui.reward-lore")) lore.add(Text.c(l.replace("{id}", e.getKey())));
                im.setLore(lore);
                show.setItemMeta(im);
            }
            h.inv.setItem(i, show);
            h.act.put(i, "reward:" + e.getKey());
            i++;
        }
        put(h, "rewards-add", "add", ph);
        put(h, "rewards-back", "back", ph);
        p.openInventory(h.inv);
    }

    // ------------------------------------------------------------------ BOSSBAR

    public void openBossBar(Player p, Dtc d) {
        Map<String, String> ph = pl.dtcs().ph(d);
        Holder h = holder("BOSSBAR", "bossbar", 27, ph);
        h.dtc = d.name;
        var b = pl.bars();
        put(h, "bb-toggle", "toggle", with(ph, "value", String.valueOf(b.enabled(d))));
        put(h, "bb-color", "color", with(ph, "value", b.get(d, "color", "RED")));
        put(h, "bb-style", "style", with(ph, "value", b.get(d, "style", "SOLID")));
        put(h, "bb-title", "title", with(ph, "value", b.get(d, "title", "")));
        put(h, "bb-view", "view", with(ph, "value", b.get(d, "visible-to", "ALL")));
        put(h, "bb-progress", "progress", with(ph, "value", b.get(d, "progress", "TIME")));
        put(h, "bb-radius", "radius", with(ph, "value", b.get(d, "radius", "100")));
        put(h, "bb-back", "back", ph);
        p.openInventory(h.inv);
    }

    // ------------------------------------------------------------------ EFECTOS

    public void openFxPhases(Player p, Dtc d) {
        Map<String, String> ph = pl.dtcs().ph(d);
        Holder h = holder("FX", "fx", 27, ph);
        h.dtc = d.name;
        int base = pl.getConfig().getInt("gui.items.fx-phase.slot", 10);
        for (int i = 0; i < FxManager.PHASES.length; i++) {
            String phase = FxManager.PHASES[i];
            int sl = base + i;
            h.inv.setItem(sl, item("fx-phase", with(ph, "phase", phase.toUpperCase()), null, null));
            h.act.put(sl, "phase:" + phase);
        }
        put(h, "fxp-back", "back", ph);
        p.openInventory(h.inv);
    }

    private void openFxEdit(Player p, Dtc d, Session s) {
        Map<String, String> ph = with(pl.dtcs().ph(d), "phase", s.phase.toUpperCase());
        Holder h = holder("FX_EDIT", "fx-edit", 54, ph);
        h.dtc = d.name;
        h.phase = s.phase;
        FxManager.ParticleSpec ps = s.ph.particle;
        FxManager.SoundSpec so = s.ph.sound;
        put(h, "fx-p-pick", "pp", with(ph, "value", ps.type.name()));
        put(h, "fx-p-toggle", "p:toggle", with(ph, "value", String.valueOf(ps.enabled)));
        put(h, "fx-p-count", "p:count", with(ph, "value", String.valueOf(ps.count)));
        put(h, "fx-p-speed", "p:speed", with(ph, "value", String.valueOf(ps.speed)));
        put(h, "fx-p-ox", "p:ox", with(ph, "value", String.valueOf(ps.ox)));
        put(h, "fx-p-oy", "p:oy", with(ph, "value", String.valueOf(ps.oy)));
        put(h, "fx-p-oz", "p:oz", with(ph, "value", String.valueOf(ps.oz)));
        put(h, "fx-p-radius", "p:radius", with(ph, "value", String.valueOf(ps.radius)));
        put(h, "fx-p-freq", "p:freq", with(ph, "value", String.valueOf(ps.frequency)));
        put(h, "fx-p-duration", "p:duration", with(ph, "value", String.valueOf(ps.duration)));
        put(h, "fx-p-loc", "p:loc", with(ph, "value", ps.location));
        put(h, "fx-s-pick", "sp", with(ph, "value", so.key));
        put(h, "fx-s-toggle", "s:toggle", with(ph, "value", String.valueOf(so.enabled)));
        put(h, "fx-s-vol", "s:vol", with(ph, "value", String.valueOf(so.volume)));
        put(h, "fx-s-pitch", "s:pitch", with(ph, "value", String.valueOf(so.pitch)));
        put(h, "fx-s-aud", "s:aud", with(ph, "value", so.audience));
        put(h, "fx-s-radius", "s:radius", with(ph, "value", String.valueOf(so.radius)));
        put(h, "fx-preview", "preview", ph);
        put(h, "fx-reset", "reset", ph);
        put(h, "fx-save", "save", ph);
        put(h, "fx-cancel", "cancel", ph);
        p.openInventory(h.inv);
    }

    private void openPick(Player p, Session s, String kind, int page) {
        List<String> all = new ArrayList<>();
        if (kind.equals("PARTICLE")) for (Particle x : FxManager.particles()) all.add(x.name());
        else all.addAll(FxManager.soundKeys());
        String f = s.filter.toLowerCase();
        List<String> list = new ArrayList<>();
        for (String x : all) if (f.isEmpty() || x.toLowerCase().contains(f)) list.add(x);
        int pages = Math.max(1, (list.size() + 44) / 45);
        page = Math.max(0, Math.min(page, pages - 1));
        Map<String, String> ph = new HashMap<>();
        ph.put("kind", kind.equals("PARTICLE") ? "Partículas" : "Sonidos");
        ph.put("page", String.valueOf(page + 1));
        ph.put("pages", String.valueOf(pages));
        ph.put("filter", s.filter.isEmpty() ? "-" : s.filter);
        Holder h = holder("PICK_" + kind, "pick", 54, ph);
        h.dtc = s.dtc;
        h.phase = s.phase;
        h.page = page;
        String mat = kind.equals("PARTICLE") ? "FIREWORK_STAR" : "NOTE_BLOCK";
        for (int i = 0; i < 45; i++) {
            int idx = page * 45 + i;
            if (idx >= list.size()) break;
            String v = list.get(idx);
            h.inv.setItem(i, item("pick-entry", with(ph, "value", v), mat, null));
            h.act.put(i, "pick:" + v);
        }
        put(h, "pick-prev", "prev", ph);
        put(h, "pick-search", "search", ph);
        put(h, "pick-back", "pickback", ph);
        put(h, "pick-clear", "clear", ph);
        put(h, "pick-next", "next", ph);
        p.openInventory(h.inv);
    }

    // ------------------------------------------------------------------ TOP

    public void openTop(Player p) {
        Map<String, String> ph = new HashMap<>();
        Holder h = holder("TOP", "top", pl.getConfig().getInt("gui.sizes.top", 36), ph);
        StatsManager st = pl.stats();
        List<UUID> top = st.top(10);
        List<Integer> slots = pl.getConfig().getIntegerList("gui.top-slots");
        for (int i = 0; i < top.size() && i < slots.size(); i++) {
            UUID u = top.get(i);
            Map<String, String> eph = new HashMap<>();
            eph.put("pos", String.valueOf(i + 1));
            eph.put("player", st.name(u));
            eph.put("value", String.valueOf(st.get(u, st.sortField())));
            ItemStack it = item("top-entry", eph, "PLAYER_HEAD", null);
            if (it.getItemMeta() instanceof SkullMeta sm) {
                sm.setOwningPlayer(Bukkit.getOfflinePlayer(u));
                it.setItemMeta(sm);
            }
            if (slots.get(i) < h.inv.getSize()) h.inv.setItem(slots.get(i), it);
        }
        if (p.hasPermission("zsdtc.ranking.reset")) put(h, "top-reset", "reset", ph);
        put(h, "top-back", "back", ph);
        p.openInventory(h.inv);
    }

    // ------------------------------------------------------------------ eventos

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof Holder h)) return;
        e.setCancelled(true);
        if (e.getClickedInventory() != e.getInventory()) return;
        if (!(e.getWhoClicked() instanceof Player p)) return;
        String a = h.act.get(e.getSlot());
        if (a == null) return;
        handle(p, h, a, e.getClick());
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof Holder) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncPlayerChatEvent e) {
        Prompt pr = prompts.get(e.getPlayer().getUniqueId());
        if (pr == null) return;
        e.setCancelled(true);
        prompts.remove(e.getPlayer().getUniqueId());
        String msg = e.getMessage();
        Player p = e.getPlayer();
        later(() -> prompt(p, pr, msg));
    }

    private void ask(Player p, String type, String dtc, String msgKey) {
        p.closeInventory();
        prompts.put(p.getUniqueId(), new Prompt(type, dtc));
        pl.msg(p, msgKey);
    }

    private void prompt(Player p, Prompt pr, String msg) {
        if (msg.equalsIgnoreCase("cancel") || msg.equalsIgnoreCase("cancelar")) {
            pl.msg(p, "prompt-cancelled");
            return;
        }
        Dtc d = pr.dtc.isEmpty() ? null : pl.dtcs().get(pr.dtc);
        switch (pr.type) {
            case "CREATE" -> {
                String err = pl.dtcs().create(p, msg.trim());
                if (err != null) pl.msg(p, err);
                else pl.msg(p, "created", "dtc", msg.trim());
                openMain(p);
            }
            case "TITLE" -> {
                if (d == null) return;
                pl.bars().set(d, "title", msg);
                pl.bars().update(d);
                openBossBar(p, d);
            }
            case "SCHEDULE" -> {
                if (d == null) return;
                String err = pl.schedule().add(d, msg.trim());
                if (err != null) pl.msg(p, err);
                openInfo(p, d);
            }
            case "SEARCH_PARTICLE", "SEARCH_SOUND" -> {
                Session s = sessions.get(p.getUniqueId());
                if (s == null) return;
                s.filter = msg.trim();
                openPick(p, s, pr.type.equals("SEARCH_PARTICLE") ? "PARTICLE" : "SOUND", 0);
            }
            default -> {
            }
        }
    }

    // ------------------------------------------------------------------ manejo de clics

    private void handle(Player p, Holder h, String a, ClickType ct) {
        if (a.equals("close")) {
            p.closeInventory();
            return;
        }
        Dtc d = h.dtc.isEmpty() ? null : pl.dtcs().get(h.dtc);
        switch (h.type) {
            case "MAIN" -> {
                if (a.equals("wand")) {
                    if (!pl.need(p, "zsdtc.manage")) return;
                    p.getInventory().addItem(pl.items().wand());
                    pl.msg(p, "wand-given");
                } else if (a.equals("create")) {
                    if (!pl.need(p, "zsdtc.manage")) return;
                    ask(p, "CREATE", "", "prompt-create");
                } else if (a.equals("defhealth")) {
                    if (!pl.need(p, "zsdtc.config")) return;
                    int step = ct.isShiftClick() ? 100 : 10;
                    int cur = pl.getConfig().getInt("defaults.health", 100);
                    int nv = Math.max(1, cur + (ct.isLeftClick() ? step : -step));
                    pl.getConfig().set("defaults.health", nv);
                    pl.saveConfig();
                    later(() -> openMain(p));
                } else if (a.equals("top")) {
                    if (pl.need(p, "zsdtc.ranking")) later(() -> openTop(p));
                } else if (a.startsWith("dtc:")) {
                    Dtc t = pl.dtcs().get(a.substring(4));
                    if (t != null) later(() -> openInfo(p, t));
                }
            }
            case "TOP" -> {
                if (a.equals("back")) {
                    later(() -> openMain(p));
                } else if (a.equals("reset")) {
                    if (!pl.need(p, "zsdtc.ranking.reset")) return;
                    if (!ct.isShiftClick()) {
                        pl.msg(p, "confirm-reset");
                        return;
                    }
                    pl.stats().resetAll();
                    pl.stats().save();
                    pl.msg(p, "stats-reset-all");
                    later(() -> openTop(p));
                }
            }
            case "INFO" -> {
                if (d != null) info(p, d, a, ct);
            }
            case "REWARDS" -> {
                if (d != null) rewards(p, d, a, ct);
            }
            case "BOSSBAR" -> {
                if (d != null) bossbar(p, d, a, ct);
            }
            case "FX" -> {
                if (d == null) return;
                if (a.equals("back")) later(() -> openInfo(p, d));
                else if (a.startsWith("phase:")) {
                    if (!pl.need(p, "zsdtc.effects")) return;
                    String phase = a.substring(6);
                    Session s = new Session(d.name, phase, pl.fx().get(d, phase).copy());
                    sessions.put(p.getUniqueId(), s);
                    later(() -> openFxEdit(p, d, s));
                }
            }
            case "FX_EDIT" -> {
                if (d != null) fxEdit(p, d, h, a, ct);
            }
            case "PICK_PARTICLE", "PICK_SOUND" -> {
                if (d != null) pick(p, d, h, a, ct);
            }
            default -> {
            }
        }
    }

    private void info(Player p, Dtc d, String a, ClickType ct) {
        switch (a) {
            case "start" -> {
                if (!pl.need(p, "zsdtc.manage")) return;
                String err = pl.dtcs().start(d, p.getName());
                if (err != null) pl.msg(p, err, "dtc", d.name);
                later(() -> openInfo(p, d));
            }
            case "stop" -> {
                if (!pl.need(p, "zsdtc.manage")) return;
                pl.dtcs().stop(d);
                later(() -> openInfo(p, d));
            }
            case "pause" -> {
                if (!pl.need(p, "zsdtc.manage")) return;
                pl.dtcs().pause(d);
                later(() -> openInfo(p, d));
            }
            case "resume" -> {
                if (!pl.need(p, "zsdtc.manage")) return;
                pl.dtcs().resume(d);
                later(() -> openInfo(p, d));
            }
            case "setblock" -> {
                if (!pl.need(p, "zsdtc.config")) return;
                Material hand = p.getInventory().getItemInMainHand().getType();
                String err = pl.dtcs().setBlock(d, hand);
                if (err != null) pl.msg(p, err.equals("invalid-block") ? "need-block-hand" : err);
                later(() -> openInfo(p, d));
            }
            case "time-", "time+" -> {
                if (!pl.need(p, "zsdtc.config")) return;
                int step = ct.isShiftClick() ? 600 : 60;
                pl.dtcs().setTime(d, Math.max(10, d.time + (a.equals("time+") ? step : -step)));
                later(() -> openInfo(p, d));
            }
            case "health" -> {
                if (!pl.need(p, "zsdtc.config")) return;
                int step = ct.isShiftClick() ? 100 : 10;
                int nv = Math.max(1, d.health + (ct.isLeftClick() ? step : -step));
                String err = pl.dtcs().setHealth(d, nv);
                if (err != null) pl.msg(p, err);
                later(() -> openInfo(p, d));
            }
            case "rewards" -> later(() -> openRewards(p, d));
            case "bossbar" -> {
                if (pl.need(p, "zsdtc.config")) later(() -> openBossBar(p, d));
            }
            case "effects" -> {
                if (pl.need(p, "zsdtc.effects")) later(() -> openFxPhases(p, d));
            }
            case "schedule" -> {
                if (!pl.need(p, "zsdtc.scheduler")) return;
                if (ct == ClickType.SHIFT_RIGHT) {
                    pl.schedule().remove(d, null);
                    later(() -> openInfo(p, d));
                } else {
                    ask(p, "SCHEDULE", d.name, "prompt-schedule");
                }
            }
            case "givestart" -> {
                if (!pl.need(p, "zsdtc.manage")) return;
                p.getInventory().addItem(pl.items().startItem(d)).values()
                        .forEach(r -> p.getWorld().dropItemNaturally(p.getLocation(), r));
                pl.msg(p, "givestart", "dtc", d.name);
            }
            case "delete" -> {
                if (!pl.need(p, "zsdtc.manage")) return;
                if (!ct.isShiftClick()) {
                    pl.msg(p, "confirm-delete");
                    return;
                }
                pl.dtcs().delete(d);
                pl.msg(p, "deleted", "dtc", d.name);
                later(() -> openMain(p));
            }
            case "back" -> later(() -> openMain(p));
            default -> {
            }
        }
    }

    private void rewards(Player p, Dtc d, String a, ClickType ct) {
        if (a.equals("back")) {
            later(() -> openInfo(p, d));
        } else if (a.equals("add")) {
            if (!pl.need(p, "zsdtc.rewards")) return;
            int n = 1;
            while (pl.dtcs().rewardMap(d).containsKey("reward-" + n)) n++;
            String err = pl.dtcs().addReward(d, "reward-" + n, p.getInventory().getItemInMainHand());
            if (err != null) pl.msg(p, err);
            later(() -> openRewards(p, d));
        } else if (a.startsWith("reward:") && ct == ClickType.SHIFT_RIGHT) {
            if (!pl.need(p, "zsdtc.rewards")) return;
            pl.dtcs().removeReward(d, a.substring(7));
            later(() -> openRewards(p, d));
        }
    }

    private void bossbar(Player p, Dtc d, String a, ClickType ct) {
        var b = pl.bars();
        switch (a) {
            case "toggle" -> b.set(d, "enabled", !b.enabled(d));
            case "color" -> b.set(d, "color", cycle(COLORS, b.get(d, "color", "RED")));
            case "style" -> b.set(d, "style", cycle(STYLES, b.get(d, "style", "SOLID")));
            case "view" -> b.set(d, "visible-to", cycle(VIEWS, b.get(d, "visible-to", "ALL")));
            case "progress" -> b.set(d, "progress", cycle(PROGRESS, b.get(d, "progress", "TIME")));
            case "radius" -> {
                int r = 100;
                try {
                    r = (int) Double.parseDouble(b.get(d, "radius", "100"));
                } catch (NumberFormatException ignored) {
                }
                b.set(d, "radius", Math.max(5, r + (ct.isLeftClick() ? 10 : -10)));
            }
            case "title" -> {
                ask(p, "TITLE", d.name, "prompt-title");
                return;
            }
            case "back" -> {
                later(() -> openInfo(p, d));
                return;
            }
            default -> {
                return;
            }
        }
        b.update(d);
        later(() -> openBossBar(p, d));
    }

    private static double r2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    private void fxEdit(Player p, Dtc d, Holder h, String a, ClickType ct) {
        Session s = sessions.get(p.getUniqueId());
        if (s == null) {
            p.closeInventory();
            return;
        }
        FxManager.ParticleSpec ps = s.ph.particle;
        FxManager.SoundSpec so = s.ph.sound;
        int sign = ct.isLeftClick() ? 1 : -1;
        double mul = ct.isShiftClick() ? 10 : 1;
        switch (a) {
            case "pp" -> {
                later(() -> openPick(p, s, "PARTICLE", 0));
                return;
            }
            case "sp" -> {
                later(() -> openPick(p, s, "SOUND", 0));
                return;
            }
            case "preview" -> {
                pl.fx().preview(p, s.ph);
                return;
            }
            case "save" -> {
                pl.fx().saveOverride(d, s.phase, s.ph);
                sessions.remove(p.getUniqueId());
                pl.msg(p, "fx-saved");
                if (d.running) pl.fx().startDuring(d);
                later(() -> openFxPhases(p, d));
                return;
            }
            case "cancel" -> {
                sessions.remove(p.getUniqueId());
                pl.msg(p, "fx-cancelled");
                later(() -> openFxPhases(p, d));
                return;
            }
            case "reset" -> {
                pl.fx().resetOverride(d, s.phase);
                s.ph = pl.fx().defaults(s.phase);
                pl.msg(p, "fx-reset");
            }
            case "p:toggle" -> ps.enabled = !ps.enabled;
            case "p:count" -> ps.count = Math.max(1, ps.count + (int) (sign * mul));
            case "p:speed" -> ps.speed = Math.max(0, r2(ps.speed + sign * 0.01 * mul));
            case "p:ox" -> ps.ox = Math.max(0, r2(ps.ox + sign * 0.1 * mul));
            case "p:oy" -> ps.oy = Math.max(0, r2(ps.oy + sign * 0.1 * mul));
            case "p:oz" -> ps.oz = Math.max(0, r2(ps.oz + sign * 0.1 * mul));
            case "p:radius" -> ps.radius = Math.max(0, r2(ps.radius + sign * 0.5 * mul));
            case "p:freq" -> ps.frequency = Math.max(1, ps.frequency + (int) (sign * mul));
            case "p:duration" -> ps.duration = Math.max(0, ps.duration + (int) (sign * 5 * mul));
            case "p:loc" -> ps.location = ps.location.equals("CORE") ? "CENTER" : "CORE";
            case "s:toggle" -> so.enabled = !so.enabled;
            case "s:vol" -> so.volume = (float) Math.max(0, Math.min(10, r2(so.volume + sign * 0.1 * mul)));
            case "s:pitch" -> so.pitch = (float) Math.max(0.5, Math.min(2, r2(so.pitch + sign * 0.1 * mul)));
            case "s:aud" -> so.audience = cycle(AUD, so.audience);
            case "s:radius" -> so.radius = Math.max(1, so.radius + sign * 5 * mul);
            default -> {
                return;
            }
        }
        later(() -> openFxEdit(p, d, s));
    }

    private void pick(Player p, Dtc d, Holder h, String a, ClickType ct) {
        Session s = sessions.get(p.getUniqueId());
        if (s == null) {
            p.closeInventory();
            return;
        }
        boolean particle = h.type.equals("PICK_PARTICLE");
        String kind = particle ? "PARTICLE" : "SOUND";
        switch (a) {
            case "prev" -> later(() -> openPick(p, s, kind, h.page - 1));
            case "next" -> later(() -> openPick(p, s, kind, h.page + 1));
            case "pickback" -> later(() -> openFxEdit(p, d, s));
            case "clear" -> {
                s.filter = "";
                later(() -> openPick(p, s, kind, 0));
            }
            case "search" -> ask(p, particle ? "SEARCH_PARTICLE" : "SEARCH_SOUND", d.name, "prompt-search");
            default -> {
                if (!a.startsWith("pick:")) return;
                String v = a.substring(5);
                if (ct.isRightClick()) {
                    FxManager.Phase tmp = s.ph.copy();
                    if (particle) {
                        tmp.particle.type = Particle.valueOf(v);
                        tmp.particle.enabled = true;
                        tmp.sound.enabled = false;
                    } else {
                        tmp.sound.key = v;
                        tmp.sound.enabled = true;
                        tmp.particle.enabled = false;
                    }
                    pl.fx().preview(p, tmp);
                    return;
                }
                if (particle) s.ph.particle.type = Particle.valueOf(v);
                else s.ph.sound.key = v;
                later(() -> openFxEdit(p, d, s));
            }
        }
    }
}
