package ru.scp106;

import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/** Настройки в config/scp106.properties (все значения в секундах). */
public final class Config {
    public static int grace = 300;
    public static int cooldown = 300;
    public static int tormentMin = 30;
    public static int tormentMax = 60;

    public static void load() {
        Path file = FabricLoader.getInstance().getConfigDir().resolve("scp106.properties");
        Properties p = new Properties();
        try {
            if (Files.exists(file)) {
                try (Reader r = Files.newBufferedReader(file)) {
                    p.load(r);
                }
                grace = read(p, "graceSeconds", grace);
                cooldown = read(p, "cooldownSeconds", cooldown);
                tormentMin = read(p, "tormentMinSeconds", tormentMin);
                tormentMax = Math.max(tormentMin, read(p, "tormentMaxSeconds", tormentMax));
            } else {
                p.setProperty("graceSeconds", "" + grace);
                p.setProperty("cooldownSeconds", "" + cooldown);
                p.setProperty("tormentMinSeconds", "" + tormentMin);
                p.setProperty("tormentMaxSeconds", "" + tormentMax);
                try (Writer w = Files.newBufferedWriter(file)) {
                    p.store(w, "SCP-106");
                }
            }
        } catch (IOException e) {
            System.err.println("[scp106] config error: " + e);
        }
    }

    private static int read(Properties p, String key, int def) {
        try {
            return Math.max(0, Integer.parseInt(p.getProperty(key, "" + def).trim()));
        } catch (NumberFormatException e) {
            return def;
        }
    }
}
