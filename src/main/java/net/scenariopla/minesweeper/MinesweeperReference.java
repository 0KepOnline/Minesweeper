package net.scenariopla.minesweeper;

import net.scenariopla.minesweeper.agent.Attack;

import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

public final class MinesweeperReference {

    private static final class KickReason {
        static int REPEAT_MIN = 1; // kicks.repeat-reason.min
        static int REPEAT_MAX = 1; // kicks.repeat-reason.max

        private final String message;
        private int left;

        private KickReason(String message, int left) {
            this.message = message;
            this.left = left;
        }
    }


    public static final String CONFIG_FILE = "config.yml";
    public static final String PROPERTY_KEY = "net.scenariopla.minesweeper";
    public static final int MAX_KICK_REASONS_STORED = 128;


    private final YamlConfiguration values;

    private final Map<Attack, KickReason> kickReasonMap =
            new LinkedHashMap<Attack, KickReason>(1, 0.85f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Attack, KickReason> eldest) {
            return size() > MAX_KICK_REASONS_STORED;
        }
    };

    private MinesweeperReference(YamlConfiguration values) {
        this.values = values;

        getInt("limits.max-nested-depth");
        getInt("limits.max-inflated-bytes");
        getInt("limits.max-byte-array-length");
        for (String kind : new String[] {"nbt", "gzip"}) {
            get("kicks." + kind + ".header");
            if (values.getStringList("kicks." + kind + ".reasons").isEmpty()) {
                throw new IllegalStateException("Missing key in " + CONFIG_FILE + ": kicks." + kind + ".reasons");
            }
        }
        KickReason.REPEAT_MIN = Math.max(getInt("kicks.repeat-reason.min", 1), 1);
        KickReason.REPEAT_MAX = Math.max(getInt("kicks.repeat-reason.max", 1), KickReason.REPEAT_MIN);
    }



    public static MinesweeperReference load(JavaPlugin plugin) {
        File stringsFile = new File(plugin.getDataFolder(), CONFIG_FILE);
        if (!stringsFile.isFile()) {
            plugin.saveResource(CONFIG_FILE, false);
        }
        YamlConfiguration values = new YamlConfiguration();
        try {
            String contents = new String(Files.readAllBytes(stringsFile.toPath()), StandardCharsets.UTF_8);
            values.loadFromString(contents);
        } catch (IOException | InvalidConfigurationException exception) {
            throw new IllegalStateException("Unable to read " + CONFIG_FILE + ": " + exception.getMessage(), exception);
        }
        return new MinesweeperReference(values);
    }

    //public void save(File file) throws IOException {
    //    Files.write(file.toPath(), values.saveToString().getBytes(StandardCharsets.UTF_8));
    //}


    public String get(String key, String fallback) {
        return values.getString(key, fallback);
    }

    public String get(String key) {
        String value = values.getString(key);
        if (value == null) {
            throw new IllegalStateException("Missing key in " + CONFIG_FILE + ": " + key);
        }
        return value;
    }

    public int getInt(String key, int fallback) {
        try {
            return getInt(key);
        } catch (IllegalStateException exception) {
            return fallback;
        }
    }

    public int getInt(String key) {
        if (!values.contains(key)) {
            throw new IllegalStateException("Missing key in " + CONFIG_FILE + ": " + key);
        }
        return values.getInt(key);
    }


    //public void set(String key, String value) {
    //    values.set(key, value);
    //}

    public void addAgentSettings() {
        System.setProperty(PROPERTY_KEY,
                           getInt("limits.max-nested-depth") + ","
                               + getInt("limits.max-inflated-bytes") + ","
                               + getInt("limits.max-byte-array-length"));
    }

    private String getRandomKickMessage(String kind) {
        List<String> reasons = values.getStringList("kicks." + kind + ".reasons");
        String reason = reasons.get(ThreadLocalRandom.current().nextInt(reasons.size()));
        return get("kicks." + kind + ".header") + "\n" + reason;
    }

    public String getKickMessage(Attack attack) {
        KickReason kickReason = kickReasonMap.get(attack);
        if (kickReason == null) {
            int repeatTimes = ThreadLocalRandom.current()
                    .nextInt(KickReason.REPEAT_MIN, KickReason.REPEAT_MAX + 1);
            kickReason = new KickReason(getRandomKickMessage(attack.getKind()), repeatTimes);
            kickReasonMap.put(attack, kickReason);
        }
        if (--kickReason.left == 0) {
            kickReasonMap.remove(attack);
        }
        return kickReason.message;
    }
}
