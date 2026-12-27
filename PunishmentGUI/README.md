# PunishmentGUI

Menu-based bans, mutes, kicks and warnings for Paper servers (1.21.x and newer, Java 21+).

## Install

1. Put `PunishmentGUI-1.1.0.jar` in the server's `plugins` folder and restart.
2. Give moderators `punishment.staff` and admins `punishment.admin`. Operators have both already.

## Commands

| Command | What it does | Permission |
| --- | --- | --- |
| `/punish [player]` | Punishment menu, or a list of online players | `punishment.use` |
| `/history <player>` | Past punishments and their proof | `punishment.history` |
| `/alts <player>` | Linked accounts, without IPs | `punishment.alts` |
| `/proof <id> <link>` | Add proof to an existing punishment | `punishment.proof.add` |
| `/unban`, `/unmute <player> [reason]` | Lift a punishment | `punishment.revoke` |
| `/punisheditor` | Edit reasons and durations | `punishment.editor` |
| `/punisheditor reload` | Reload the config files | `punishment.editor` |

`punishment.staff` covers the four punishment types, history, alts, adding proof and notifications.
`punishment.admin` adds lifting punishments, removing proof, one-off custom durations and the editor.
Each type also has its own node (`punishment.ban`, `.mute`, `.kick`, `.warn`).
Players with `punishment.exempt` cannot be punished; nobody has it by default.

## Files in `plugins/PunishmentGUI`

- `config.yml`: proof rules (required types, allowed sites), commands blocked while muted.
- `reasons.yml`, `durations.yml`: written by the in-game editor.
- `messages.yml`: every chat message and kick screen.
- `punishments.db`: the data (SQLite).
- `secret.key`: keeps connection fingerprints private. Do not share it. Losing it only resets alt links.

## Reasons and durations

A ban or mute reason can carry a set duration, such as "Use of hacked client" for 30 days. Picking it
in `/punish` goes straight to the confirm screen. If a reason has no set duration, or staff type a
custom one, they choose from the duration list next. If `config.yml` has a `reasons` section from
version 1.0, it is copied into `reasons.yml` once and not used after that.

## How alt checking protects IPs

At login the address is turned into a fingerprint using `secret.key`, and only the fingerprint is
stored. Staff see names, last login and ban/mute status. Accounts link from their first login after
the plugin is installed. People who share a network also match, so an alt is a lead, not proof.

This plugin cannot hide IPs that other places show, such as the server console or another plugin's
`/whois`. Local addresses are ignored by default, so testing alts on your own PC needs
`alts.ignore-local-addresses: false`. Behind Velocity or BungeeCord, turn on IP forwarding.

## Building

`mvn package` with JDK 21 or newer. The jar appears in `target/`.

## Code layout (`src/main/java/dev/d3sroz/punishment`)

| Package | Contents |
| --- | --- |
| `command` | Command handlers |
| `config` | The YAML files, including the reason and duration lists |
| `gui`, `gui.menu` | Menu framework, and one class per screen |
| `listener` | Login and mute enforcement |
| `model` | Plain data types |
| `prompt` | Typed answers in chat |
| `service` | Rules: punishing, proof, alts, address fingerprints |
| `storage` | Database access |
| `util` | Small shared helpers |
