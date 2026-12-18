package com.zs.zsdtc.hook;

import com.zs.zsdtc.ZSDtc;
import com.zs.zsdtc.model.Dtc;
import com.zs.zsdtc.util.Text;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;

import java.util.List;
import java.util.UUID;

/**
 * Funciona con G-Holo, F-Holo y D-Holo (todos leen PlaceholderAPI).
 * %zsdtc_name% %zsdtc_status% %zsdtc_time_left% %zsdtc_block% %zsdtc_next_start%
 * %zsdtc_schedule% %zsdtc_reward% %zsdtc_hp% %zsdtc_top_1% (top_1_name, top_1_value)
 * Para un DTC puntual: %zsdtc_status_<dtc>%, %zsdtc_time_left_<dtc>%, etc.
 */
public class DtcExpansion extends PlaceholderExpansion {

    private static final String[] BASES = {"time_left", "next_start", "schedule", "reward", "status", "block", "name", "hp"};

    private final ZSDtc pl;

    public DtcExpansion(ZSDtc pl) {
        this.pl = pl;
    }

    @Override
    public String getIdentifier() {
        return "zsdtc";
    }

    @Override
    public String getAuthor() {
        return "Bughatti";
    }

    @Override
    public String getVersion() {
        return pl.getDescription().getVersion();
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public String onRequest(OfflinePlayer player, String params) {
        String lp = params.toLowerCase();

        if (lp.startsWith("top_")) {
            String[] a = lp.split("_");
            int pos;
            try {
                pos = Integer.parseInt(a[1]);
            } catch (Exception e) {
                return null;
            }
            String mode = a.length > 2 ? a[2] : "";
            List<UUID> top = pl.stats().top(10);
            String empty = Text.c(pl.getConfig().getString("ranking.empty", "-"));
            if (pos < 1 || pos > top.size()) return empty;
            UUID u = top.get(pos - 1);
            String name = pl.stats().name(u);
            String value = String.valueOf(pl.stats().get(u, pl.stats().sortField()));
            if (mode.equals("name")) return name;
            if (mode.equals("value")) return value;
            return Text.c(pl.getConfig().getString("ranking.placeholder-format", "{player} ({value})")
                    .replace("{player}", name).replace("{value}", value).replace("{pos}", String.valueOf(pos)));
        }

        for (String b : BASES) {
            String rest = null;
            if (lp.equals(b)) rest = "";
            else if (lp.startsWith(b + "_")) rest = params.substring(b.length() + 1);
            if (rest == null) continue;
            Dtc d = rest.isEmpty() ? defaultDtc() : pl.dtcs().get(rest);
            if (d == null) return "";
            return value(b, d);
        }
        return null;
    }

    private Dtc defaultDtc() {
        String cfg = pl.getConfig().getString("placeholders.default-dtc", "");
        if (!cfg.isEmpty() && pl.dtcs().get(cfg) != null) return pl.dtcs().get(cfg);
        Dtc first = null;
        for (Dtc d : pl.dtcs().all()) {
            if (first == null) first = d;
            if (d.running) return d;
        }
        return first;
    }

    private String value(String base, Dtc d) {
        switch (base) {
            case "name":
                return d.name;
            case "status":
                return pl.dtcs().statusText(d);
            case "time_left":
                return d.running ? Text.time(d.remaining() / 1000) : Text.c(pl.getConfig().getString("placeholders.time-idle", "--:--"));
            case "block":
                return d.block.name();
            case "next_start":
                return pl.schedule().nextText(d);
            case "schedule":
                return d.schedules.isEmpty() ? Text.c(pl.getConfig().getString("placeholders.none", "-")) : String.join(", ", d.schedules);
            case "reward":
                return pl.dtcs().rewardMap(d).isEmpty() ? "-" : String.join(", ", pl.dtcs().rewardMap(d).keySet());
            case "hp":
                return d.running ? d.hp + "/" + d.health : "-";
            default:
                return "";
        }
    }
              }
