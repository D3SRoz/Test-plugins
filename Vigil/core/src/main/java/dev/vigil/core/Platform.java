package dev.vigil.core;

import java.util.UUID;

/** What the engine asks of the server. Called from network threads: implementations must hop to the right thread. */
public interface Platform {
    void alert(String message);

    void runCommand(String command);

    void setback(UUID player, double x, double y, double z);

    void log(String message);
}
