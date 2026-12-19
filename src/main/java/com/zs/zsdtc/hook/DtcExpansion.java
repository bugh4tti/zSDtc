package com.zs.zsdtc.hook;

import com.zs.zsdtc.ZSDtc;
import com.zs.zsdtc.manager.StatsManager;
import com.zs.zsdtc.model.Dtc;
import com.zs.zsdtc.util.Text;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/**
 * Funciona con G-Holo, F-Holo y D-Holo (todos leen PlaceholderAPI).
 *
 * DTC (sin sufijo usa el primer DTC encendido; con sufijo _<dtc> uno puntual):
 *   %zsdtc_name% %zsdtc_status% %zsdtc_time_left% %zsdtc_block% %zsdtc_next_start%
 *   %zsdtc_schedule% %zsdtc_reward% %zsdtc_health% %zsdtc_max_health%
 *   %zsdtc_health_percentage% %zsdtc_damage% %zsdtc_hp%
 * Jugador:
 *   %zsdtc_wins% %zsdtc_top_wins_position%
 * Ranking:
 *   %zsdtc_top_wins_1_name% %zsdtc_top_wins_1_value% ... hasta el 10
 *   (también %zsdtc_top_<campo>_N_name|value y %zsdtc_top_N según ranking.sort-by)
 */
public class DtcExpansion extends PlaceholderExpansion {

    // El orden importa: los más largos primero (health_percentage antes que health).
    private static final String[] BASES = {"health_percentage", "max_health", "time_left", "next_start", "schedule",
            "reward", "status", "block", "damage", "health", "name", "hp"};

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
                return pl.dtcs().statusText(d);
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
