package com.zs.zsdtc.manager;

import com.zs.zsdtc.ZSDtc;
import com.zs.zsdtc.model.Dtc;
import com.zs.zsdtc.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class ScheduleManager {

    private static final Pattern HM = Pattern.compile("^([01]?\\d|2[0-3]):([0-5]\\d)$");
    private static final String DEFAULT_ZONE = "America/Argentina/Buenos_Aires";

    private final ZSDtc pl;
    private final Map<String, String> firedPre = new HashMap<>();

    public ScheduleManager(ZSDtc pl) {
        this.pl = pl;
    }

    /** Zona horaria de TODOS los horarios (por defecto America/Argentina/Buenos_Aires). */
    public ZoneId zone() {
        try {
            return ZoneId.of(pl.getConfig().getString("scheduler.timezone", DEFAULT_ZONE));
        } catch (Exception e) {
            return ZoneId.of(DEFAULT_ZONE);
        }
    }

    public static String normalize(String s) {
        if (s == null) return null;
        Matcher m = HM.matcher(s.trim());
        if (!m.matches()) return null;
        return String.format("%02d:%s", Integer.parseInt(m.group(1)), m.group(2));
    }

    private static LocalTime parse(String s) {
        String n = normalize(s);
        return n == null ? null : LocalTime.parse(n);
    }

    // ------------------------------------------------------------------ administración

    public List<String> list(Dtc d) {
        List<String> l = new ArrayList<>(d.schedules);
        Collections.sort(l);
        return l;
    }

    /** @return null si salió bien, o la clave del mensaje de error. */
    public String add(Dtc d, String time) {
        String n = normalize(time);
        if (n == null) return "schedule-invalid";
        if (d.schedules.contains(n)) return "schedule-exists";
        d.schedules.add(n);
        Collections.sort(d.schedules);
        pl.dtcs().save(d);
        return null;
    }

    /** time == null borra todos. */
    public boolean remove(Dtc d, String time) {
        boolean ok;
        if (time == null) {
            ok = !d.schedules.isEmpty();
            d.schedules.clear();
        } else {
            String n = normalize(time);
            ok = n != null && d.schedules.remove(n);
        }
        if (ok) pl.dtcs().save(d);
        return ok;
    }

    public String edit(Dtc d, String oldTime, String newTime) {
        String o = normalize(oldTime);
        String n = normalize(newTime);
        if (n == null) return "schedule-invalid";
        if (o == null || !d.schedules.contains(o)) return "schedule-not-found";
        if (!o.equals(n) && d.schedules.contains(n)) return "schedule-exists";
        d.schedules.remove(o);
        d.schedules.add(n);
        Collections.sort(d.schedules);
        pl.dtcs().save(d);
        return null;
    }

    /**
     * Acepta la clave "schedule:" (como en el ejemplo) además de "schedules:", normaliza las horas
     * (9:00 -> 09:00), descarta las inválidas y quita duplicados. Se ejecuta antes de cargar los DTC.
     */
    public void migrate() {
        ConfigurationSection sec = pl.getConfig().getConfigurationSection("dtcs");
        if (sec == null) return;
        boolean changed = false;
        for (String n : new ArrayList<>(sec.getKeys(false))) {
            ConfigurationSection s = sec.getConfigurationSection(n);
            if (s == null) continue;
            List<String> raw = new ArrayList<>(s.getStringList("schedules"));
            Object one = s.get("schedule");
            if (one instanceof List<?> l) {
                for (Object o : l) raw.add(String.valueOf(o));
            } else if (one != null) {
                raw.add(String.valueOf(one));
            }
            TreeSet<String> set = new TreeSet<>();
            for (String r : raw) {
                String nn = normalize(r);
                if (nn != null) set.add(nn);
                else pl.getLogger().warning("Horario inválido ignorado en " + n + ": '" + r + "' (usá comillas: \"10:00\")");
            }
            List<String> out = new ArrayList<>(set);
            if (!out.equals(s.getStringList("schedules")) || one != null) {
                s.set("schedules", out);
                s.set("schedule", null);
                changed = true;
            }
        }
        if (changed) pl.saveConfig();
    }

    // ------------------------------------------------------------------ próxima activación

    public LocalDateTime next(Dtc d) {
        LocalDateTime now = LocalDateTime.now(zone());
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

    // ------------------------------------------------------------------ ejecución

    public void start() {
        Bukkit.getScheduler().runTaskTimer(pl, this::tick, 20L, 20L);
    }

    /**
     * Cada horario es independiente y se dispara UNA vez por día: la fecha del último disparo se guarda
     * en data.yml, así un reinicio dentro del mismo minuto no lo activa de nuevo.
     */
    private void tick() {
        LocalDateTime now = LocalDateTime.now(zone());
        String date = now.toLocalDate().toString();
        List<Integer> pre = pl.getConfig().getIntegerList("announcements.pre-start.minutes");
        for (Dtc d : new ArrayList<>(pl.dtcs().all())) {
            if (d.running) continue;
            for (String t : new ArrayList<>(d.schedules)) {
                LocalTime lt = parse(t);
                if (lt == null) continue;

                if (lt.getHour() == now.getHour() && lt.getMinute() == now.getMinute()) {
                    String key = "fired." + d.name.toLowerCase() + "." + t.replace(":", "");
                    if (!date.equals(pl.data().getString(key))) {
                        pl.data().set(key, date);
                        pl.markDirty();
                        String err = pl.dtcs().start(d, "Scheduler");
                        if (err != null) pl.getLogger().warning("No se pudo iniciar " + d.name + " por horario " + t + ": " + err);
                    }
                }

                for (int m : pre) {
                    LocalTime pt = lt.minusMinutes(m);
                    if (pt.getHour() == now.getHour() && pt.getMinute() == now.getMinute()) {
                        String k = d.name + "|" + t + "|" + m;
                        if (!date.equals(firedPre.get(k))) {
                            firedPre.put(k, date);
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
