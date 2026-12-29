package dev.vigil.core;

import java.util.UUID;

/** What the engine asks of the server. Called from network threads: implementations must hop to the right thread. */
public interface Platform {
    /** Shows staff a message about this player. */
    void alert(String message, String player);

    void runCommand(String command);

    void setback(UUID player, double x, double y, double z);

    void log(String message);
}
