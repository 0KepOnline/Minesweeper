package net.scenariopla.minesweeper.agent;

import net.minecraft.server.v1_5_R3.PlayerConnection;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.io.IOException;
import java.io.InputStream;
import java.util.function.BiConsumer;

@SuppressWarnings("unused") // used by detours
public final class GuardState {

    public static class LimitExceeded extends RuntimeException {
        public LimitExceeded(String message) {
            super(message);
        }
    }
    public static class InflateLimitExceeded extends LimitExceeded {
        public InflateLimitExceeded(String message) {
            super(message);
        }
    }

    private static final class PacketState {
        int packetDepth;
        int nestedDepth;
        long declaredListElements;
    }


    private static volatile int maxNestedDepth;
    private static volatile int maxInflatedBytes;
    private static volatile int maxByteArrayLength;
    private static volatile BiConsumer<Player, String> kickHandler;

    private static final ThreadLocal<PacketState> PACKET_STATE = new ThreadLocal<>();
    private static final ThreadLocal<Boolean> READING_STOPPED = new ThreadLocal<>();


    private GuardState() { }

    public static void configure(int maxListDepth, int maxInflatedBytes, int maxByteArrayLength) {
        if (maxListDepth <= 0 || maxInflatedBytes <= 0 || maxByteArrayLength <= 0) {
            throw new IllegalArgumentException("Limits must be greated than 0");
        }

        GuardState.maxNestedDepth = maxListDepth;
        GuardState.maxInflatedBytes = maxInflatedBytes;
        GuardState.maxByteArrayLength = maxByteArrayLength;
    }



    public static void beginPacket() {
        PacketState packetState = PACKET_STATE.get();
        if (packetState == null) {
            packetState = new PacketState();
            PACKET_STATE.set(packetState);
        }
        packetState.packetDepth++;
    }

    public static void endPacket() {
        PacketState packetState = PACKET_STATE.get();
        if (packetState == null || --packetState.packetDepth <= 0) {
            PACKET_STATE.remove();
        }
    }

    public static int checkByteArrayLength(int byteArrayLength) {
        if (PACKET_STATE.get() != null && (byteArrayLength < 0 || byteArrayLength > maxByteArrayLength)) {
            throw new LimitExceeded("NBT ByteArray length exceeded: " + byteArrayLength);
        }
        return byteArrayLength;
    }

    public static int checkListLength(int listLength) {
        PacketState packetState = PACKET_STATE.get();
        if (packetState != null && listLength > 0) {
            packetState.declaredListElements += listLength;
            if (packetState.declaredListElements > maxInflatedBytes) {
                throw new LimitExceeded("NBT list elements exceeded: " + packetState.declaredListElements);
            }
        }
        return listLength;
    }

    public static void enterNested() {
        PacketState packetState = PACKET_STATE.get();
        if (packetState == null) {
            return;
        }
        // the patched method has not entered its try block yet, so a failed check must leave the depth as it is
        int nextNestedDepth = packetState.nestedDepth + 1;
        if (nextNestedDepth > maxNestedDepth) {
            throw new LimitExceeded("NBT nested depth exceeded: " + nextNestedDepth);
        }
        packetState.nestedDepth = nextNestedDepth;
    }

    public static void exitNested() {
        PacketState packetState = PACKET_STATE.get();
        if (packetState != null && packetState.nestedDepth > 0) {
            packetState.nestedDepth--;
        }
    }

    public static void drain(InputStream inputStream) throws IOException {
        byte[] drainBuffer = new byte[8192];
        int readBytes;
        do {
            readBytes = inputStream.read(drainBuffer);
        } while (readBytes != -1);
    }

    public static boolean onReadFailure(Object connection, Exception exception) {
        BiConsumer<Player, String> handler = kickHandler;
        if (handler == null
                || !(exception instanceof LimitExceeded)
                || !(connection instanceof PlayerConnection)) {
            return false;
        }
        Player player = ((PlayerConnection) connection).getPlayer();
        Bukkit.getLogger().warning("Protected from " + player.getName() + ": " + exception.getMessage());
        handler.accept(player, exception instanceof InflateLimitExceeded ? "gzip" : "nbt");
        // the packet is half read, so everything after it can be dropped
        READING_STOPPED.set(Boolean.TRUE);
        return true;
    }


    public static int getMaxInflatedBytes() {
        return maxInflatedBytes;
    }

    public static boolean isReadingStopped() {
        return READING_STOPPED.get() != null;
    }

    public static void setKickHandler(BiConsumer<Player, String> handler) {
        kickHandler = handler;
    }
}
