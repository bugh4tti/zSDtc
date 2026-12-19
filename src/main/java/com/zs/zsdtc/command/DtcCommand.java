package com.zs.zsdtc.command;

import com.zs.zsdtc.ZSDtc;
import com.zs.zsdtc.manager.DtcManager;
import com.zs.zsdtc.manager.ScheduleManager;
import com.zs.zsdtc.manager.StatsManager;
import com.zs.zsdtc.model.Dtc;
import com.zs.zsdtc.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class DtcCommand implements CommandExecutor, TabCompleter {

    private static final Map<String, String> PERMS = new HashMap<>();
    private static final List<String> BLOCKS = Arrays.stream(Material.values())
            .filter(m -> !m.isLegacy() && m.isBlock() && !m.isAir())
            .map(m -> m.name().toLowerCase()).sorted().toList();

    static {
        for (String s : new String[]{"wand", "create", "delete", "start", "stop", "forcestop", "pause", "resume", "givestart", "hologram"}) PERMS.put(s, "zsdtc.manage");
        PERMS.put("setblock", "zsdtc.config");
        PERMS.put("settime", "zsdtc.config");
        PERMS.put("sethealth", "zsdtc.config");
        PERMS.put("reload", "zsdtc.config");
        PERMS.put("reward", "zsdtc.rewards");
        PERMS.put("schedule", "zsdtc.scheduler");
        PERMS.put("gui", "zsdtc.gui");
        PERMS.put("effects", "zsdtc.effects");
        PERMS.put("info", "zsdtc.info");
        PERMS.put("list", "zsdtc.info");
        PERMS.put("top", "zsdtc.ranking");
        PERMS.put("stats", "zsdtc.ranking");
    }

    private final ZSDtc pl;
    private final DtcManager m;

    public DtcCommand(ZSDtc pl) {
        this.pl = pl;
        this.m = pl.dtcs();
    }

    private Player player(CommandSender s) {
        if (s instanceof Player p) return p;
        pl.msg(s, "players-only");
        return null;
    }

    private Dtc dtc(CommandSender s, String[] a, int i) {
        if (a.length <= i) {
            pl.msg(s, "usage", "usage", "/dtc " + a[0] + " <dtc>");
            return null;
        }
        Dtc d = m.get(a[i]);
        if (d == null) pl.msg(s, "not-found");
        return d;
    }

    private void usage(CommandSender s, String u) {
        pl.msg(s, "usage", "usage", u);
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
        if (a.length == 0) {
            for (String l : pl.getConfig().getStringList("messages.help")) s.sendMessage(Text.c(l));
            return true;
        }
        String sub = a[0].toLowerCase();
        String perm = PERMS.get(sub);
        if (perm == null) {
            for (String l : pl.getConfig().getStringList("messages.help")) s.sendMessage(Text.c(l));
            return true;
        }
        if (!pl.need(s, perm)) return true;

        switch (sub) {
            case "wand" -> {
                Player p = player(s);
                if (p == null) return true;
                p.getInventory().addItem(pl.items().wand());
                pl.msg(s, "wand-given");
            }
            case "create" -> {
                Player p = player(s);
                if (p == null) return true;
                if (a.length < 2) {
                    usage(s, "/dtc create <nombre>");
                    return true;
                }
                String err = m.create(p, a[1]);
                if (err != null) pl.msg(s, err);
                else pl.msg(s, "created", "dtc", a[1]);
            }
            case "delete" -> {
                Dtc d = dtc(s, a, 1);
                if (d == null) return true;
                m.delete(d);
                pl.msg(s, "deleted", "dtc", d.name);
            }
            case "start" -> {
                Dtc d = dtc(s, a, 1);
                if (d == null) return true;
                String err = m.start(d, s.getName());
                if (err != null) pl.msg(s, err, "dtc", d.name);
                else pl.msg(s, "started", "dtc", d.name);
            }
            case "stop" -> {
                Dtc d = dtc(s, a, 1);
                if (d == null) return true;
                if (m.stop(d)) pl.msg(s, "stopped", "dtc", d.name);
                else pl.msg(s, "not-running", "dtc", d.name);
            }
            case "forcestop" -> {
                Dtc d = dtc(s, a, 1);
                if (d == null) return true;
                if (m.forceStop(d)) pl.msg(s, "forcestopped", "dtc", d.name);
                else pl.msg(s, "not-running", "dtc", d.name);
            }
            case "pause" -> {
                Dtc d = dtc(s, a, 1);
                if (d == null) return true;
                if (m.pause(d)) pl.msg(s, "paused", "dtc", d.name);
                else pl.msg(s, "not-running", "dtc", d.name);
            }
            case "resume" -> {
                Dtc d = dtc(s, a, 1);
                if (d == null) return true;
                if (m.resume(d)) pl.msg(s, "resumed", "dtc", d.name);
                else pl.msg(s, "not-paused");
            }
            case "setblock" -> {
                Dtc d = dtc(s, a, 1);
                if (d == null) return true;
                if (a.length < 3) {
                    usage(s, "/dtc setblock <dtc> <bloque>");
                    return true;
                }
                String err = m.setBlock(d, Material.matchMaterial(a[2]));
                if (err != null) pl.msg(s, err);
                else pl.msg(s, "block-set", "dtc", d.name, "block", d.block.name());
            }
            case "settime" -> {
                Dtc d = dtc(s, a, 1);
                if (d == null) return true;
                if (a.length < 3) {
                    usage(s, "/dtc settime <dtc> <tiempo>");
                    return true;
                }
                long sec = Text.parseTime(a[2]);
                if (sec < 1 || sec > Integer.MAX_VALUE) {
                    pl.msg(s, "invalid-time");
                    return true;
                }
                m.setTime(d, (int) sec);
                pl.msg(s, "time-set", "dtc", d.name, "time", m.fmt(sec));
            }
            case "sethealth" -> {
                Dtc d = dtc(s, a, 1);
                if (d == null) return true;
                if (a.length < 3) {
                    usage(s, "/dtc sethealth <dtc> <vida>");
                    return true;
                }
                int v;
                try {
                    v = Integer.parseInt(a[2]);
                } catch (NumberFormatException ex) {
                    pl.msg(s, "invalid-health");
                    return true;
                }
                String err = m.setHealth(d, v);
                if (err != null) pl.msg(s, err);
                else pl.msg(s, "health-set", "dtc", d.name, "health", String.valueOf(v));
            }
            case "givestart" -> {
                Dtc d = dtc(s, a, 1);
                if (d == null) return true;
                Player target = a.length >= 3 ? Bukkit.getPlayerExact(a[2]) : (s instanceof Player pp ? pp : null);
                if (target == null) {
                    pl.msg(s, "player-not-found");
                    return true;
                }
                target.getInventory().addItem(pl.items().startItem(d)).values()
                        .forEach(r -> target.getWorld().dropItemNaturally(target.getLocation(), r));
                pl.msg(target, "givestart", "dtc", d.name);
            }
            case "reward" -> reward(s, a);
            case "schedule" -> schedule(s, a);
            case "hologram" -> {
                boolean ok;
                if (a.length >= 2) {
                    Dtc d = dtc(s, a, 1);
                    if (d == null) return true;
                    ok = pl.holos().refresh(d);
                } else {
                    ok = pl.holos().syncAll(true);
                }
                pl.msg(s, ok ? "hologram-refreshed" : "hologram-none");
            }
            case "gui" -> {
                Player p = player(s);
                if (p == null) return true;
                pl.menus().openMain(p);
            }
            case "effects" -> {
                Player p = player(s);
                if (p == null) return true;
                Dtc d = dtc(s, a, 1);
                if (d == null) return true;
                pl.menus().openFxPhases(p, d);
            }
            case "reload" -> {
                pl.reloadConfig();
                pl.schedule().migrate();
                m.load();
                pl.holos().syncAll(true);
                pl.msg(s, "reloaded");
            }
            case "info" -> {
                Dtc d = dtc(s, a, 1);
                if (d == null) return true;
                Map<String, String> ph = m.ph(d);
                for (String l : pl.getConfig().getStringList("messages.info")) s.sendMessage(Text.c(Text.rep(l, ph)));
            }
            case "list" -> {
                if (m.all().isEmpty()) {
                    pl.msg(s, "list-empty");
                    return true;
                }
                s.sendMessage(pl.raw("list-header"));
                for (Dtc d : m.all()) {
                    s.sendMessage(pl.raw("list-line", "dtc", d.name, "status", m.statusText(d), "block", d.block.name(), "time", m.fmt(d.time)));
                }
            }
            case "top" -> top(s);
            case "stats" -> stats(s, a);
            default -> {
            }
        }
        return true;
    }

    private void reward(CommandSender s, String[] a) {
        if (a.length >= 2 && a[1].equalsIgnoreCase("remove")) {
            if (a.length < 4) {
                usage(s, "/dtc reward remove <dtc> <reward>");
                return;
            }
            Dtc d = m.get(a[2]);
            if (d == null) {
                pl.msg(s, "not-found");
                return;
            }
            if (m.removeReward(d, a[3])) pl.msg(s, "reward-removed", "reward", a[3]);
            else pl.msg(s, "reward-not-found");
            return;
        }
        if (a.length >= 2 && a[1].equalsIgnoreCase("list")) {
            if (a.length < 3) {
                usage(s, "/dtc reward list <dtc>");
                return;
            }
            Dtc d = m.get(a[2]);
            if (d == null) {
                pl.msg(s, "not-found");
                return;
            }
            s.sendMessage(pl.raw("reward-header", "dtc", d.name));
            for (Map.Entry<String, ItemStack> e : m.rewardMap(d).entrySet()) {
                s.sendMessage(pl.raw("reward-line", "reward", e.getKey(), "amount", String.valueOf(e.getValue().getAmount()),
                        "material", e.getValue().getType().name()));
            }
            return;
        }
        Player p = player(s);
        if (p == null) return;
        if (a.length < 3) {
            usage(s, "/dtc reward <dtc> <nombre>  (con el ítem en la mano)");
            return;
        }
        Dtc d = m.get(a[1]);
        if (d == null) {
            pl.msg(s, "not-found");
            return;
        }
        String err = m.addReward(d, a[2], p.getInventory().getItemInMainHand());
        if (err != null) pl.msg(s, err);
        else pl.msg(s, "reward-added", "reward", a[2], "dtc", d.name);
    }

    private void schedule(CommandSender s, String[] a) {
        ScheduleManager sm = pl.schedule();
        String zone = sm.zone().getId();
        String f = a.length >= 2 ? a[1].toLowerCase() : "";

        switch (f) {
            case "add" -> {
                if (a.length < 4) {
                    usage(s, "/dtc schedule add <dtc> <HH:mm>");
                    return;
                }
                addSchedule(s, a[2], a[3]);
            }
            case "remove" -> {
                if (a.length < 3) {
                    usage(s, "/dtc schedule remove <dtc> [HH:mm]");
                    return;
                }
                Dtc d = m.get(a[2]);
                if (d == null) {
                    pl.msg(s, "not-found");
                    return;
                }
                if (sm.remove(d, a.length >= 4 ? a[3] : null)) pl.msg(s, "schedule-removed", "dtc", d.name);
                else pl.msg(s, a.length >= 4 ? "schedule-not-found" : "schedule-none", "dtc", d.name);
            }
            case "edit" -> {
                if (a.length < 5) {
                    usage(s, "/dtc schedule edit <dtc> <horario-actual> <horario-nuevo>");
                    return;
                }
                Dtc d = m.get(a[2]);
                if (d == null) {
                    pl.msg(s, "not-found");
                    return;
                }
                String err = sm.edit(d, a[3], a[4]);
                if (err != null) pl.msg(s, err, "dtc", d.name);
                else pl.msg(s, "schedule-edited", "dtc", d.name, "old", ScheduleManager.normalize(a[3]), "time", ScheduleManager.normalize(a[4]));
            }
            case "list" -> {
                List<Dtc> targets = new ArrayList<>();
                if (a.length >= 3) {
                    Dtc d = m.get(a[2]);
                    if (d == null) {
                        pl.msg(s, "not-found");
                        return;
                    }
                    targets.add(d);
                } else {
                    targets.addAll(m.all());
                }
                if (targets.isEmpty()) {
                    pl.msg(s, "list-empty");
                    return;
                }
                for (Dtc d : targets) {
                    List<String> l = sm.list(d);
                    if (l.isEmpty()) {
                        pl.msg(s, "schedule-none", "dtc", d.name);
                        continue;
                    }
                    s.sendMessage(pl.raw("schedule-list-header", "dtc", d.name, "zone", zone));
                    for (String t : l) s.sendMessage(pl.raw("schedule-list-line", "time", t));
                }
            }
            default -> {
                // Forma anterior: /dtc schedule <dtc> <HH:mm>
                if (a.length < 3) {
                    usage(s, "/dtc schedule add|remove|list|edit <dtc> [HH:mm]");
                    return;
                }
                addSchedule(s, a[1], a[2]);
            }
        }
    }

    private void addSchedule(CommandSender s, String dtcName, String time) {
        Dtc d = m.get(dtcName);
        if (d == null) {
            pl.msg(s, "not-found");
            return;
        }
        String err = pl.schedule().add(d, time);
        if (err != null) pl.msg(s, err, "dtc", d.name);
        else pl.msg(s, "schedule-added", "dtc", d.name, "time", ScheduleManager.normalize(time));
    }

    private void top(CommandSender s) {
        StatsManager st = pl.stats();
        List<UUID> top = st.top(10);
        if (top.isEmpty()) {
            pl.msg(s, "top-empty");
            return;
        }
        s.sendMessage(pl.raw("top-header", "field", st.sortField()));
        String fmt = pl.getConfig().getString("ranking.format", "#{pos} {player} - {value}");
        int i = 1;
        for (UUID u : top) {
            s.sendMessage(Text.c(fmt.replace("{pos}", String.valueOf(i++)).replace("{player}", st.name(u))
                    .replace("{value}", String.valueOf(st.get(u, st.sortField())))));
        }
    }

    private void stats(CommandSender s, String[] a) {
        StatsManager st = pl.stats();
        if (a.length >= 2 && a[1].equalsIgnoreCase("reset")) {
            if (!pl.need(s, "zsdtc.ranking.reset")) return;
            if (a.length < 3) {
                usage(s, "/dtc stats reset <jugador|all>");
                return;
            }
            if (a[2].equalsIgnoreCase("all")) {
                st.resetAll();
                pl.msg(s, "stats-reset-all");
                return;
            }
            OfflinePlayer op = Bukkit.getOfflinePlayer(a[2]);
            st.reset(op.getUniqueId());
            pl.msg(s, "stats-reset", "player", a[2]);
            return;
        }
        OfflinePlayer op;
        if (a.length >= 2) op = Bukkit.getOfflinePlayer(a[1]);
        else if (s instanceof Player p) op = p;
        else {
            usage(s, "/dtc stats <jugador>");
            return;
        }
        UUID u = op.getUniqueId();
        String name = op.getName() == null ? a[1] : op.getName();
        for (String l : pl.getConfig().getStringList("messages.stats")) {
            s.sendMessage(Text.c(l.replace("{player}", name)
                    .replace("{wins}", String.valueOf(st.get(u, "wins")))
                    .replace("{completed}", String.valueOf(st.get(u, "completed")))
                    .replace("{participations}", String.valueOf(st.get(u, "participations")))
                    .replace("{cores}", String.valueOf(st.get(u, "cores")))
                    .replace("{rewards}", String.valueOf(st.get(u, "rewards")))));
        }
    }

    // ------------------------------------------------------------------ tab completer

    private List<String> filter(List<String> src, String prefix) {
        String p = prefix.toLowerCase();
        List<String> out = new ArrayList<>();
        for (String x : src) if (x.toLowerCase().startsWith(p)) out.add(x);
        return out;
    }

    private List<String> players() {
        List<String> l = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) l.add(p.getName());
        return l;
    }

    private List<String> hours() {
        List<String> l = new ArrayList<>();
        for (int i = 0; i < 24; i++) {
            l.add(String.format("%02d:00", i));
            l.add(String.format("%02d:30", i));
        }
        return l;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String label, String[] a) {
        List<String> dn = m.names();
        if (a.length == 1) {
            List<String> subs = new ArrayList<>();
            for (Map.Entry<String, String> e : PERMS.entrySet()) if (s.hasPermission(e.getValue())) subs.add(e.getKey());
            subs.sort(String::compareTo);
            return filter(subs, a[0]);
        }
        String sub = a[0].toLowerCase();
        String perm = PERMS.get(sub);
        if (perm == null || !s.hasPermission(perm)) return List.of();

        if (a.length == 2) {
            switch (sub) {
                case "delete", "start", "stop", "forcestop", "pause", "resume", "setblock", "settime", "sethealth", "givestart", "info", "effects", "hologram":
                    return filter(dn, a[1]);
                case "create":
                    return List.of("<nombre>");
                case "reward": {
                    List<String> l = new ArrayList<>(dn);
                    l.add("remove");
                    l.add("list");
                    return filter(l, a[1]);
                }
                case "schedule": {
                    List<String> l = new ArrayList<>(List.of("add", "remove", "list", "edit"));
                    l.addAll(dn);
                    return filter(l, a[1]);
                }
                case "stats": {
                    List<String> l = players();
                    if (s.hasPermission("zsdtc.ranking.reset")) l.add("reset");
                    return filter(l, a[1]);
                }
                default:
                    return List.of();
            }
        }
        if (a.length == 3) {
            switch (sub) {
                case "setblock":
                    return filter(BLOCKS, a[2]);
                case "settime":
                    return filter(List.of("30s", "5m", "10m", "15m", "30m", "1h"), a[2]);
                case "sethealth":
                    return filter(List.of("50", "100", "200", "500", "1000"), a[2]);
                case "givestart":
                    return filter(players(), a[2]);
                case "schedule": {
                    String f = a[1].toLowerCase();
                    if (f.equals("add") || f.equals("remove") || f.equals("list") || f.equals("edit")) return filter(dn, a[2]);
                    return filter(hours(), a[2]);
                }
                case "reward":
                    if (a[1].equalsIgnoreCase("remove") || a[1].equalsIgnoreCase("list")) return filter(dn, a[2]);
                    return List.of("<nombre-reward>");
                case "stats": {
                    if (!a[1].equalsIgnoreCase("reset")) return List.of();
                    List<String> l = players();
                    l.add("all");
                    return filter(l, a[2]);
                }
                default:
                    return List.of();
            }
        }
        if (a.length == 4) {
            Dtc d = m.get(a[2]);
            if (sub.equals("schedule")) {
                String f = a[1].toLowerCase();
                if (f.equals("add")) return filter(hours(), a[3]);
                if (d == null) return List.of();
                if (f.equals("remove") || f.equals("edit")) return filter(pl.schedule().list(d), a[3]);
                return List.of();
            }
            if (d == null) return List.of();
            if (sub.equals("reward") && a[1].equalsIgnoreCase("remove")) return filter(new ArrayList<>(m.rewardMap(d).keySet()), a[3]);
        }
        if (a.length == 5 && sub.equals("schedule") && a[1].equalsIgnoreCase("edit")) {
            return filter(hours(), a[4]);
        }
        return List.of();
    }
}
