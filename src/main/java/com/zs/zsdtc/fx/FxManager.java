package com.zs.zsdtc.fx;

import com.zs.zsdtc.ZSDtc;
import com.zs.zsdtc.model.Dtc;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Registry;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class FxManager {

    public static final String[] PHASES = {"start", "during", "end", "destroy", "reward"};
    private static final Object UNSUPPORTED = new Object();
    private static List<Particle> PARTICLES;
    private static List<String> SOUNDS;

    // ------------------------------------------------------------------ specs

    public static class ParticleSpec {
        public boolean enabled = true;
        public Particle type = Particle.FLAME;
        public int count = 20, frequency = 10, duration = 40;
        public double speed = 0.05, ox = 0.3, oy = 0.3, oz = 0.3, radius = 1.5;
        public String location = "CORE";

        public static ParticleSpec load(ConfigurationSection s) {
            ParticleSpec p = new ParticleSpec();
            if (s == null) return p;
            p.enabled = s.getBoolean("enabled", true);
            try {
                p.type = Particle.valueOf(s.getString("type", "FLAME").toUpperCase());
            } catch (Exception ignored) {
            }
            p.count = Math.max(1, s.getInt("count", 20));
            p.speed = s.getDouble("speed", 0.05);
            p.ox = s.getDouble("offset-x", 0.3);
            p.oy = s.getDouble("offset-y", 0.3);
            p.oz = s.getDouble("offset-z", 0.3);
            p.radius = Math.max(0, s.getDouble("radius", 1.5));
            p.frequency = Math.max(1, s.getInt("frequency", 10));
            p.duration = Math.max(0, s.getInt("duration", 40));
            p.location = s.getString("location", "CORE").toUpperCase();
            return p;
        }

        public void save(ConfigurationSection s) {
            s.set("enabled", enabled);
            s.set("type", type.name());
            s.set("count", count);
            s.set("speed", speed);
            s.set("offset-x", ox);
            s.set("offset-y", oy);
            s.set("offset-z", oz);
            s.set("radius", radius);
            s.set("frequency", frequency);
            s.set("duration", duration);
            s.set("location", location);
        }

        public ParticleSpec copy() {
            ParticleSpec c = new ParticleSpec();
            c.enabled = enabled;
            c.type = type;
            c.count = count;
            c.frequency = frequency;
            c.duration = duration;
            c.speed = speed;
            c.ox = ox;
            c.oy = oy;
            c.oz = oz;
            c.radius = radius;
            c.location = location;
            return c;
        }
    }

    public static class SoundSpec {
        public boolean enabled = true;
        public String key = "entity.player.levelup";
        public float volume = 1f, pitch = 1f;
        public String audience = "ALL";
        public double radius = 50;

        public static SoundSpec load(ConfigurationSection s) {
            SoundSpec p = new SoundSpec();
            if (s == null) return p;
            p.enabled = s.getBoolean("enabled", true);
            p.key = s.getString("key", p.key);
            p.volume = (float) s.getDouble("volume", 1.0);
            p.pitch = (float) s.getDouble("pitch", 1.0);
            p.audience = s.getString("audience", "ALL").toUpperCase();
            p.radius = s.getDouble("radius", 50);
            return p;
        }

        public void save(ConfigurationSection s) {
            s.set("enabled", enabled);
            s.set("key", key);
            s.set("volume", (double) volume);
            s.set("pitch", (double) pitch);
            s.set("audience", audience);
            s.set("radius", radius);
        }

        public SoundSpec copy() {
            SoundSpec c = new SoundSpec();
            c.enabled = enabled;
            c.key = key;
            c.volume = volume;
            c.pitch = pitch;
            c.audience = audience;
            c.radius = radius;
            return c;
        }
    }

    public static class Phase {
        public ParticleSpec particle = new ParticleSpec();
        public SoundSpec sound = new SoundSpec();

        public Phase copy() {
            Phase p = new Phase();
            p.particle = particle.copy();
            p.sound = sound.copy();
            return p;
        }
    }

    // ------------------------------------------------------------------ listas (todas las de la API)

    public static Object data(Particle p) {
        Class<?> t = p.getDataType();
        if (t == Void.class) return null;
        if (t == Particle.DustOptions.class) return new Particle.DustOptions(Color.fromRGB(255, 60, 60), 1.5f);
        if (t == Particle.DustTransition.class) return new Particle.DustTransition(Color.fromRGB(255, 60, 60), Color.fromRGB(255, 200, 0), 1.5f);
        if (t == BlockData.class) return Material.OBSIDIAN.createBlockData();
        if (t == ItemStack.class) return new ItemStack(Material.DIAMOND);
        if (t == Color.class) return Color.fromRGB(255, 140, 0);
        if (t == Float.class) return 0f;
        if (t == Integer.class) return 0;
        return UNSUPPORTED;
    }

    public static synchronized List<Particle> particles() {
        if (PARTICLES == null) {
            List<Particle> l = new ArrayList<>();
            for (Particle p : Particle.values()) {
                if (p.name().startsWith("LEGACY")) continue;
                if (data(p) == UNSUPPORTED) continue;
                l.add(p);
            }
            l.sort((a, b) -> a.name().compareTo(b.name()));
            PARTICLES = l;
        }
        return PARTICLES;
    }

    public static synchronized List<String> soundKeys() {
        if (SOUNDS == null) {
            List<String> l = new ArrayList<>();
            for (Sound s : Registry.SOUNDS) l.add(s.getKey().getKey());
            Collections.sort(l);
            SOUNDS = l;
        }
        return SOUNDS;
    }

    // ------------------------------------------------------------------ config

    private final ZSDtc pl;
    private final Map<String, BukkitTask> during = new HashMap<>();

    public FxManager(ZSDtc pl) {
        this.pl = pl;
    }

    private static Phase read(ConfigurationSection s) {
        Phase ph = new Phase();
        if (s != null) {
            ph.particle = ParticleSpec.load(s.getConfigurationSection("particle"));
            ph.sound = SoundSpec.load(s.getConfigurationSection("sound"));
        }
        return ph;
    }

    public Phase get(Dtc d, String phase) {
        FileConfiguration c = pl.getConfig();
        ConfigurationSection s = c.getConfigurationSection("dtcs." + d.name + ".effects." + phase);
        if (s == null) s = c.getConfigurationSection("effects-defaults." + phase);
        return read(s);
    }

    public Phase defaults(String phase) {
        return read(pl.getConfig().getConfigurationSection("effects-defaults." + phase));
    }

    public void saveOverride(Dtc d, String phase, Phase ph) {
        String p = "dtcs." + d.name + ".effects." + phase;
        pl.getConfig().set(p, null);
        ph.particle.save(pl.getConfig().createSection(p + ".particle"));
        ph.sound.save(pl.getConfig().createSection(p + ".sound"));
        pl.saveConfig();
    }

    public void resetOverride(Dtc d, String phase) {
        pl.getConfig().set("dtcs." + d.name + ".effects." + phase, null);
        pl.saveConfig();
    }

    // ------------------------------------------------------------------ reproducción

    public void play(Dtc d, String phase, Player winner) {
        Phase ph = get(d, phase);
        if (ph.particle.enabled && !phase.equals("during")) {
            burst(d, ph.particle, phase.equals("reward") ? winner : null);
        }
        if (ph.sound.enabled) sound(d, ph.sound, winner);
    }

    private void burst(Dtc d, ParticleSpec ps, Player at) {
        final int f = Math.max(1, ps.frequency);
        if (ps.duration <= 0) {
            spawn(d, ps, at);
            return;
        }
        new BukkitRunnable() {
            int t = 0;

            @Override
            public void run() {
                spawn(d, ps, at);
                t += f;
                if (t >= ps.duration) cancel();
            }
        }.runTaskTimer(pl, 0L, f);
    }

    public void startDuring(Dtc d) {
        stopDuring(d);
        Phase ph = get(d, "during");
        if (!ph.particle.enabled && !ph.sound.enabled) return;
        long f = Math.max(1, ph.particle.frequency);
        during.put(d.name.toLowerCase(), Bukkit.getScheduler().runTaskTimer(pl, () -> {
            if (!d.running || d.paused) return;
            if (ph.particle.enabled) spawn(d, ph.particle, null);
            if (ph.sound.enabled) sound(d, ph.sound, null);
        }, 0L, f));
    }

    public void stopDuring(Dtc d) {
        BukkitTask t = during.remove(d.name.toLowerCase());
        if (t != null) t.cancel();
    }

    public void stopAll() {
        for (BukkitTask t : during.values()) t.cancel();
        during.clear();
    }

    private List<Location> centers(Dtc d, ParticleSpec ps, Player at) {
        List<Location> out = new ArrayList<>();
        if (at != null) {
            out.add(at.getLocation().add(0, 1, 0));
        } else if ("CENTER".equals(ps.location)) {
            Location c = d.center();
            if (c != null) out.add(c);
        } else {
            int n = 0;
            for (Location l : d.cores) {
                out.add(l.clone().add(0.5, 0.5, 0.5));
                if (++n >= 8) break;
            }
        }
        return out;
    }

    public void spawn(Dtc d, ParticleSpec ps, Player at) {
        Object data = data(ps.type);
        if (data == UNSUPPORTED) return;
        for (Location c : centers(d, ps, at)) {
            World w = c.getWorld();
            if (w == null) continue;
            try {
                emit(w, null, ps, c, data);
            } catch (Exception ignored) {
            }
        }
    }

    /** Vista previa solo para un jugador. */
    public void preview(Player p, Phase ph) {
        Location base = p.getLocation().add(p.getLocation().getDirection().multiply(3)).add(0, 1, 0);
        Object data = data(ph.particle.type);
        if (ph.particle.enabled && data != UNSUPPORTED) {
            try {
                emit(null, p, ph.particle, base, data);
            } catch (Exception ignored) {
            }
        }
        if (ph.sound.enabled) p.playSound(p.getLocation(), ph.sound.key, ph.sound.volume, ph.sound.pitch);
    }

    private void emit(World w, Player only, ParticleSpec ps, Location c, Object data) {
        if (ps.radius <= 0) {
            if (only != null) only.spawnParticle(ps.type, c, ps.count, ps.ox, ps.oy, ps.oz, ps.speed, data);
            else w.spawnParticle(ps.type, c, ps.count, ps.ox, ps.oy, ps.oz, ps.speed, data);
            return;
        }
        int pts = Math.max(8, (int) (ps.radius * 8));
        int per = Math.max(1, ps.count / pts);
        for (int i = 0; i < pts; i++) {
            double a = 2 * Math.PI * i / pts;
            Location l = c.clone().add(Math.cos(a) * ps.radius, 0, Math.sin(a) * ps.radius);
            if (only != null) only.spawnParticle(ps.type, l, per, ps.ox, ps.oy, ps.oz, ps.speed, data);
            else w.spawnParticle(ps.type, l, per, ps.ox, ps.oy, ps.oz, ps.speed, data);
        }
    }

    public void sound(Dtc d, SoundSpec s, Player winner) {
        if (s.key == null || s.key.isEmpty()) return;
        List<Player> targets = new ArrayList<>();
        Location c = d.center();
        if ("WINNER".equals(s.audience) && winner != null) {
            targets.add(winner);
        } else if ("WORLD".equals(s.audience)) {
            World w = Bukkit.getWorld(d.world);
            if (w != null) targets.addAll(w.getPlayers());
        } else if ("NEARBY".equals(s.audience)) {
            if (c != null) {
                for (Player p : Bukkit.getOnlinePlayers()) {
                    if (p.getWorld().equals(c.getWorld()) && p.getLocation().distanceSquared(c) <= s.radius * s.radius) targets.add(p);
                }
            }
        } else {
            targets.addAll(Bukkit.getOnlinePlayers());
        }
        for (Player p : targets) p.playSound(p.getLocation(), s.key, s.volume, s.pitch);
    }
      }
