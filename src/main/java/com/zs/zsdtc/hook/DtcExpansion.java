package com.zs.zsdtc.hook;

import com.zs.zsdtc.ZSDtc;
import com.zs.zsdtc.manager.StatsManager;
import com.zs.zsdtc.model.Dtc;
import com.zs.zsdtc.util.Text;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.ChatColor;
import org.bukkit.OfflinePlayer;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Funciona con G-Holo, F-Holo y D-Holo (todos leen PlaceholderAPI).
 *
 * DTC (sin sufijo usa el primer DTC encendido; con sufijo _<dtc> uno puntual, ej: %zsdtc_health_evento1%):
 *   %zsdtc_name% %zsdtc_status% %zsdtc_time_left% %zsdtc_block% %zsdtc_next_start%
 *   %zsdtc_schedule% %zsdtc_reward% %zsdtc_health% %zsdtc_max_health%
 *   %zsdtc_health_percentage% %zsdtc_damage% %zsdtc_hp%
 *
 * Estado:
 *   %zsdtc_status%                   -> texto plano (ENCENDIDO / APAGADO / PAUSADO), sin colores
 *   %zsdtc_status_dtc_on_option_1%   -> formato configurable de "encendido" (vacío si está apagado)
 *   %zsdtc_status_dtc_off_option_1%  -> formato configurable de "apagado" (vacío si está encendido)
 *   %zsdtc_status_dtc_option_1%      -> el formato que corresponda según el estado actual
 *   (option_2, option_3... leen placeholders.status.options.<N> del config)
 *
 * Jugador:  %zsdtc_wins% %zsdtc_top_wins_position%
 * Ranking:  %zsdtc_top_wins_1_name% %zsdtc_top_wins_1_value% ... hasta el 10
 */
public class DtcExpansion extends PlaceholderExpansion {

    // El orden importa: los más largos primero (health_percentage antes que health).
    private static final String[] BASES = {"health_percentage", "max_health", "time_left", "next_start", "schedule",
            "reward", "status", "block", "damage", "health", "name", "hp"};

    private static final Pattern OPT = Pattern.compile("^status_dtc_(on_|off_)?option_(\\d+)(?:_(.+))?$", Pattern.CASE_INSENSITIVE);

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

        if (lp.equals("wins")) {
            return player == null ? "0" : String.valueOf(pl.stats().get(player.getUniqueId(), "wins"));
        }
        if (lp.startsWith("top_")) return top(player, lp);

        Matcher mo = OPT.matcher(params);
        if (mo.matches()) {
            int n;
            try {
                n = Integer.parseInt(mo.group(2));
            } catch (NumberFormatException e) {
                return null;
            }
            String kind = mo.group(1) == null ? "" : mo.group(1).toLowerCase();
            String rest = mo.group(3);
            Dtc d = rest == null ? defaultDtc() : pl.dtcs().get(rest);
            if (d == null) return "";
            return statusOption(d, kind, n);
        }

        for (String b : BASES) {
            String rest = null;
            if (lp.equals(b)) rest = "";
            else if (lp.startsWith(b + "_")) rest = params.substring(b.length() + 1);
            if (rest == null) continue;
            Dtc d = rest.isEmpty() ? defaultDtc() : pl.dtcs().get(rest);
            if (d == null) return "";
            return value(b, d, player);
        }
        return null;
    }

    // ------------------------------------------------------------------ estado

    /** Texto plano: nunca lleva colores ni formato automático. */
    private String plainStatus(Dtc d) {
        String k = !d.running ? "off" : d.paused ? "paused" : "on";
        String def = k.equals("off") ? "APAGADO" : k.equals("paused") ? "PAUSADO" : "ENCENDIDO";
        String v = pl.getConfig().getString("placeholders.status.plain." + k, def);
        return ChatColor.stripColor(Text.c(v));
    }

    /** kind: "on_" | "off_" | "" (el que corresponda). */
    private String statusOption(Dtc d, String kind, int n) {
        String base = n == 1 ? "placeholders.status" : "placeholders.status.options." + n;
        String raw;
        if (kind.equals("on_")) {
            if (!d.running) return "";
            raw = onText(d, base);
        } else if (kind.equals("off_")) {
            if (d.running) return "";
            raw = pl.getConfig().getString(base + ".off", "");
        } else {
            raw = d.running ? onText(d, base) : pl.getConfig().getString(base + ".off", "");
        }
        return Text.c(raw);
    }

    private String onText(Dtc d, String base) {
        String on = pl.getConfig().getString(base + ".on", "");
        return d.paused ? pl.getConfig().getString(base + ".paused", on) : on;
    }

    // ------------------------------------------------------------------ ranking

    private String top(OfflinePlayer player, String lp) {
        String[] a = lp.split("_");
        StatsManager st = pl.stats();
        String field = st.sortField();
        int pi = 1;
        if (a.length > 1 && Arrays.asList(StatsManager.FIELDS).contains(a[1])) {
            field = a[1];
            pi = 2;
        }
        if (a.length <= pi) return null;

        if (a[pi].equals("position")) {
            String none = Text.c(pl.getConfig().getString("ranking.empty-position", "-"));
            if (player == null) return none;
            int pos = st.position(player.getUniqueId(), field);
            return pos == 0 ? none : String.valueOf(pos);
        }

        int pos;
        try {
            pos = Integer.parseInt(a[pi]);
        } catch (NumberFormatException e) {
            return null;
        }
        if (pos < 1 || pos > 10) return null;
        String mode = a.length > pi + 1 ? a[pi + 1] : "";

        List<UUID> top = st.top(field, 10);
        if (pos > top.size()) {
            if (mode.equals("name")) return Text.c(pl.getConfig().getString("ranking.empty-name", "-"));
            if (mode.equals("value")) return pl.getConfig().getString("ranking.empty-value", "0");
            return Text.c(pl.getConfig().getString("ranking.empty", "-"));
        }
        UUID u = top.get(pos - 1);
        String name = st.name(u);
        String value = String.valueOf(st.get(u, field));
        if (mode.equals("name")) return name;
        if (mode.equals("value")) return value;
        return Text.c(pl.getConfig().getString("ranking.placeholder-format", "{player} ({value})")
                .replace("{player}", name).replace("{value}", value).replace("{pos}", String.valueOf(pos)));
    }

    // ------------------------------------------------------------------ DTC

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

    private String value(String base, Dtc d, OfflinePlayer player) {
        int cur = d.running ? d.hp : d.health;
        switch (base) {
            case "name":
                return d.name;
            case "status":
                return plainStatus(d);
            case "time_left":
                return d.running ? pl.dtcs().fmt(d.remainingSeconds())
                        : Text.c(pl.getConfig().getString("placeholders.time-idle", "--:--"));
            case "block":
                return d.block.name();
            case "next_start":
                return pl.schedule().nextText(d);
            case "schedule":
                return d.schedules.isEmpty() ? Text.c(pl.getConfig().getString("placeholders.none", "-")) : String.join(", ", d.schedules);
            case "reward":
                return pl.dtcs().rewardMap(d).isEmpty() ? "-" : String.join(", ", pl.dtcs().rewardMap(d).keySet());
            case "health":
                return String.valueOf(cur);
            case "max_health":
                return String.valueOf(d.health);
            case "health_percentage": {
                int pct = d.health <= 0 ? 0 : (int) Math.round(100.0 * cur / d.health);
                return pct + pl.getConfig().getString("placeholders.percent-suffix", "%");
            }
            case "damage":
                return String.valueOf(d.running && player != null ? d.damage.getOrDefault(player.getUniqueId(), 0) : 0);
            case "hp":
                return d.running ? d.hp + "/" + d.health : "-";
            default:
                return "";
        }
    }
}
