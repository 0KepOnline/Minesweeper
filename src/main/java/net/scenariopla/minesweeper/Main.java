package net.scenariopla.minesweeper;

import net.scenariopla.minesweeper.agent.Attack;
import net.scenariopla.minesweeper.agent.GuardState;
import net.scenariopla.minesweeper.agent.MinesweeperDetours;

import com.mageddo.jvm.attach.JvmAttach;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.v1_5_R3.entity.CraftPlayer;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.InputStream;
import java.net.URL;
import java.util.function.BiConsumer;
import java.util.logging.Level;

@SuppressWarnings("unused")
public final class Main extends JavaPlugin {
    private MinesweeperReference strings;



    @Override
    public void onEnable() {
        try {
            if (!getDataFolder().isDirectory() && !getDataFolder().mkdirs()) {
                throw new IllegalStateException(getDataFolder().getPath());
            }
            strings = MinesweeperReference.load(this);
            strings.addAgentSettings();
            // attach this jar as agent
            URL thisLocation = Main.class.getProtectionDomain().getCodeSource().getLocation();
            try (InputStream thisInputStream = thisLocation.openStream()) {
                JvmAttach.loadJar(JvmAttach.getCurrentPid(), thisInputStream);
            } finally {
                System.clearProperty(MinesweeperReference.PROPERTY_KEY);
            }
            setKickHandler((player, kind) -> getServer().getScheduler().runTask(this, () -> kick(player, kind)));
            if (!isInstalled()) {
                throw new IllegalStateException("The agent failed to start");
            }
        } catch (Exception | LinkageError exception) {
            // the server should never end up reaching here and keep working cheek-spread
            getLogger().log(Level.SEVERE, "Unable to turn the protection on", exception);
            Bukkit.shutdown();
        }
    }

    @Override
    public void onDisable() {
        try {
            setKickHandler(null);
        } catch (ReflectiveOperationException ignored) { }
    }


    private void kick(Player player, String kind) {
        if (!player.isOnline()) {
            return;
        }
        Attack attack = new Attack(player.getAddress().getAddress(), kind);
        player.kickPlayer(strings.getKickMessage(attack));
        if (player.isOnline()) {
            // another plugin has cancelled the kick
            ((CraftPlayer) player).getHandle().playerConnection.networkManager.a("disconnect.genericReason",
                                                                                 strings.get("kicks.fallback-reason",
                                                                                             "NBT limit exceeded"));
        }
    }

    private static void setKickHandler(BiConsumer<Player, String> handler) throws ReflectiveOperationException {
        // the agent's copy of the class lives in the system class loader, not in the plugin's one
        Class.forName(GuardState.class.getName(), true, ClassLoader.getSystemClassLoader())
                .getMethod("setKickHandler", BiConsumer.class).invoke(null, handler);
    }

    private static boolean isInstalled() throws ReflectiveOperationException {
        // the agent's copy of the class lives in the system class loader, not in the plugin's one
        return (Boolean) Class.forName(MinesweeperDetours.class.getName(), true, ClassLoader.getSystemClassLoader())
                .getMethod("isInstalled").invoke(null);
    }
}
