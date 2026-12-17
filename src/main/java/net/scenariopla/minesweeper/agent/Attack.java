package net.scenariopla.minesweeper.agent;

import org.bukkit.Bukkit;

import java.net.InetAddress;
import java.util.Locale;
import java.util.Objects;

public final class Attack {
    private final InetAddress ipAddress;
    private final String kind;

    public Attack(InetAddress ipAddress, String kind) {
        this.ipAddress = ipAddress;
        this.kind = kind;

        Bukkit.getLogger().warning("Catched " + kind.toUpperCase(Locale.ROOT) + " bomb attack from "
                                       + ipAddress.getHostAddress());
    }



    @Override
    public boolean equals(Object object) {
        if (this == object) {
            return true;
        }
        if (!(object instanceof Attack)) {
            return false;
        }
        Attack other = (Attack) object;
        return ipAddress.equals(other.ipAddress) && kind.equals(other.kind);
    }

    @Override
    public int hashCode() {
        return Objects.hash(ipAddress, kind);
    }


    public InetAddress getIpAddress() {
        return ipAddress;
    }

    public String getKind() {
        return kind;
    }
}
