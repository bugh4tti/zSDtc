package com.zs.zsdtc.manager;

import com.zs.zsdtc.ZSDtc;
import com.zs.zsdtc.model.Dtc;
import com.zs.zsdtc.util.Text;
import org.bukkit.Bukkit;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

public class ScheduleManager {

    private static final Pattern HM = Pattern.compile("^([01]?\\d|2[0-3]):([0-5]\\d)$");

    private final ZSDtc pl;
    private final Map<String, String> fired = new HashMap<>();

    public ScheduleManager(ZSDtc pl) {
        this.pl = pl;
    }

    /** GMT-3 por defecto, sin importar la ubicación del servidor. */
    public ZoneOffset offset() {
        return ZoneOffset.ofHours(pl.getConfig().getInt("scheduler.utc-offset-hours", -3));
    }

    public static String normalize(String s) {
        if (s == null) return null;
        java.util.regex.Matcher m = HM.matcher(s.trim());
        if (!m.matches()) return null;
        return String.format("%02d:%s", Integer.parseInt(m.group(1)), m.group(2));
    }

    private static LocalTime parse(String s) {
        String n = normalize(s);
        return n == null ? null : LocalTime.parse(n);
    }

    public String add(Dtc d, String time) {
        String n = normalize(time);
        if (n == null) return "schedule-invalid";
        if (d.schedules.contains(n)) return "schedule-exists";
        d.schedules.add(n);
        Collections.sort(d.schedules);
        pl.dtcs().save(d);
        return null;
    }

    public boolean remove(Dtc d, String time) {
        boolean ok;
        if (time == null) {
            ok = !d.schedules.isEmpty();
            d.schedules.clear();
        } else {
            ok = d.schedules.remove(normalize(time));
        }
        if (ok) pl.dtcs().save(d);
        return ok;
    }

    public LocalDateTime next(Dtc d) {
        LocalDateTime now = LocalDateTime.now(offset());
        LocalDateTime best = null;
        for (String t : d.schedules) {
            LocalTime lt = parse(t);
            if (lt == null) continue;
            LocalDateTime c = now.toLocalDate().atTime(lt);
            if (!c.isAfter(now)) c = c.plusDays(1);
            if (best == null || c.isBefore(best)) best = c;
        }
        return best;
    }

    public String nextText(Dtc d) {
        LocalDateTime n = next(d);
        if (n == null) return Text.c(pl.getConfig().getString("placeholders.none", "-"));
        return n.format(DateTimeFormatter.ofPattern("dd/MM HH:mm"));
    }

    public void start() {
        Bukkit.getScheduler().runTaskTimer(pl, this::tick, 20L, 20L);
    }

    private void tick() {
        LocalDateTime now = LocalDateTime.now(offset());
        String date = now.toLocalDate().toString();
        List<Integer> pre = pl.getConfig().getIntegerList("announcements.pre-start.minutes");
        for (Dtc d : pl.dtcs().all()) {
            if (d.running) continue;
            for (String t : d.schedules) {
                LocalTime lt = parse(t);
                if (lt == null) continue;
                if (lt.getHour() == now.getHour() && lt.getMinute() == now.getMinute()) {
                    String k = d.name + "|" + t + "|0";
                    if (!date.equals(fired.get(k))) {
                        fired.put(k, date);
                        String err = pl.dtcs().start(d, "Scheduler");
                        if (err != null) pl.getLogger().warning("No se pudo iniciar " + d.name + " por horario: " + err);
                    }
                }
                for (int m : pre) {
                    LocalTime pt = lt.minusMinutes(m);
                    if (pt.getHour() == now.getHour() && pt.getMinute() == now.getMinute()) {
                        String k = d.name + "|" + t + "|" + m;
                        if (!date.equals(fired.get(k))) {
                            fired.put(k, date);
                            Map<String, String> ph = pl.dtcs().ph(d);
                            ph.put("minutes", String.valueOf(m));
                            pl.announce().fire("pre-start", d, ph);
                        }
                    }
                }
            }
        }
    }
            }
