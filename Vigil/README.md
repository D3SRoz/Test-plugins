# Vigil

Packet-level PvP anticheat. One jar for Spigot, Paper and Folia (1.8.8 to 26.3).

## Install

1. Put [PacketEvents](https://modrinth.com/plugin/packetevents) 2.13 or newer (2.14 or newer on 26.3) in `plugins/`. 2.15.1 is what Vigil is written for.
2. Add the Vigil jar and start the server.
3. Watch the alerts for a few days, then set `punish.enabled=true` in `vigil.properties`.

Older or newer clients can join through ViaVersion, ViaBackwards and ViaRewind. Checks adapt to each client's own version. Bedrock players from Floodgate are skipped.

Do not run Vigil next to another anticheat with setbacks on: they will fight over the player's position.

## Commands and permissions

| Command | Does |
| --- | --- |
| `/vigil alerts` | Turn your own alerts on or off |
| `/vigil info <player>` | Brand, ping, score and violations |
| `/logs <player>` | Open a menu of every check a player has ever failed: how often, when last, and the recent flags with their data. Works for offline players. The console gets a text list |
| `/vigil spectate <player>` | Watch a player in spectator mode. Clicking an alert does the same |
| `/vigil spectate` | Go back to where you were, in the game mode you had. Leaving the server does this too |
| `/vigil checks` | List every check |
| `/vigil reload` | Reload `vigil.properties` |

If another plugin already owns `/logs`, use `/vigil logs <player>`. Flags are kept in `plugins/Vigil/flags.tsv` and saved every 30 seconds; delete the file while the server is stopped to clear them.

Staff also get an alert when a player mines a vein of diamonds or ancient debris, such as "Steve mined 4x diamond ore". Choose the ores with `alerts.ores` in `vigil.properties`; add that line yourself if your file is older.

`vigil.admin` and `vigil.alerts` default to operators. `vigil.bypass` defaults to nobody.

## How it decides

- Pings are placed around knockback, teleports and entity movement, so a check knows what the player had seen when they acted.
- A client that plays on for seconds without answering pings is flagged and loses its hits, and the pings are treated as answered.
- Setbacks only go to positions the server itself accepted.
- Every violation adds to one score, weighted by how strong that evidence is. The score decays over time.
- A punishment needs the score **and** two different checks. One faulty check cannot punish anyone.

## Known limits

- In the open, movement is compared with exactly what a vanilla client could do, and small gains add up to a flag. Next to walls, water and ice there is only an upper bound, so gains of a few percent can pass there.
- How fast a horse or another mount runs is not judged, only that it falls. Boats are judged on both. With an elytra, a burning rocket only sets a top speed.
- Before 1.9 the server moves boats and horses, so `vehicle` has nothing to check there.
- Movement is not judged next to slime, beds, pistons and shulker boxes, or falling and rising next to webs, honey and bubble columns.
- 1.9 to 1.21.1 clients send nothing while idle, so blink, multi-target and inventory checks do not run for them. The same goes for newer clients whose end-of-tick packet does not reach the server.
- Steering in the air and sprint direction are only judged in the open, away from walls, liquids and other players.
- Ore alerts only say what was mined. They are no proof of x-ray, add no score and are not kept in `/logs`. Use Paper's built-in anti-xray as well.
- `inventory-steal` may flag honest players with inventory sorting mods.
- ESP and other display-only cheats send no unusual packets.
- Client brands are trivially faked. Treat them as a hint.

## Build

JDK 25. `bash ./gradlew build`. The jar lands in `bukkit/build/libs`. Pushing to GitHub also builds it under the Actions tab.

`./gradlew :core:check` runs simulated players and cheaters through every check. If you change a threshold, run it.

## Where things are

| Folder | Holds |
| --- | --- |
| `core` | Everything that decides. No dependencies |
| `core/.../check` | One class per group of checks, the list of all checks (`CheckType`), and per player: state (`PlayerData`), score and punishment (`Violations`), `Setback` |
| `core/.../latency` | What a player's client has seen so far: pings and entity positions |
| `core/.../world` | Blocks and effects around a player |
| `core/.../log` | The saved flags, and what `/logs` shows of them |
| `packets` | Turns PacketEvents packets into calls to `core`. |
| `bukkit` | The Spigot, Paper and Folia plugin: startup, commands, menu, reading the world |

To add a check, add it to `CheckType`, flag it from a class in `check`, and give it a cheating scenario in `core/src/test/.../check/Cheats.java`. It then shows up in the settings, `/vigil checks` and `/logs` by itself.

## License

GPL-3.0-or-later, the same as PacketEvents.
