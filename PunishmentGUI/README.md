# PunishmentGUI

Menu-based bans, mutes, kicks and warnings for Paper servers (1.21.x and newer, Java 21+).

## Install

1. Put `PunishmentGUI-1.3.0.jar` in the server's `plugins` folder and restart.
2. Give moderators `punishment.staff` and admins `punishment.admin`. Operators have both already.

## Commands

| Command | What it does | Permission |
| --- | --- | --- |
| `/punish <player>` | A player's punishment page | `punishment.use` |
| `/history <player>` | Past punishments and their proof | `punishment.history` |
| `/staffhist <player>` | Punishments that staff member issued | `punishment.staffhistory` |
| `/alts <player>` | Linked accounts, without IPs | `punishment.alts` |
| `/proof <id> <link>` | Add proof to an existing punishment | `punishment.proof.add` |
| `/ban`, `/mute <player> [duration] [reason] [proof link] [-p]` | Punish without the menu | `punishment.ban`, `.mute` |
| `/tempban`, `/tempmute` | The same, but a duration is required | `punishment.ban`, `.mute` |
| `/kick`, `/warn <player> [reason] [proof link] [-p]` | Punish without the menu | `punishment.kick`, `.warn` |
| `/unban`, `/unmute <player> [reason]` | Lift a punishment | `punishment.revoke` |
| `/report <player> [reason]` | Report a player to staff | `punishment.report` (everyone) |
| `/reports` | View and close open reports | `punishment.reports` |
| `/staffchat [message]`, `/sc` | Staff chat, or switch your chat to it | `punishment.staffchat` |
| `/adminchat [message]`, `/ac` | Admin chat, or switch your chat to it | `punishment.adminchat` |
| `/vanish`, `/v` | Hide from players, or show yourself | `punishment.vanish` |
| `/freeze <player>`, `/unfreeze <player>` | Hold a player in place, or release them | `punishment.freeze` |
| `/modmode`, `/mod` | Swap your items for staff tools, and back | `punishment.modmode` |
| `/inspect <player>` | Look at an online player's items and ender chest | `punishment.inspect` |
| `/punisheditor` | Edit reasons and durations | `punishment.editor` |
| `/punisheditor reload` | Reload the config files | `punishment.editor` |

`punishment.staff` covers the four punishment types, history, alts, adding proof, reports, staff chat,
notifications, vanish (and seeing vanished staff, `punishment.vanish.see`), freeze, mod mode and inspect.
`punishment.admin` adds lifting punishments, removing proof, one-off custom durations, admin chat,
staff history and the editor.
Each type also has its own node (`punishment.ban`, `.mute`, `.kick`, `.warn`).
Players with `punishment.exempt` cannot be punished; nobody has it by default.

## Staff tools

- **Vanish** hides staff from the player list, the server list count, mobs, and join and quit messages.
  It lasts through relogs. Right-clicking a chest shows a copy, so the lid does not move; sneak to open it.
- **Freeze** stops moving, commands, items and damage. What the player types goes to staff only. It lasts
  through relogs and restarts, staff are told if they log out, and it ends when they are kicked or banned.
- **Mod mode** keeps a player's items, game mode and position inside their own player data and hands out a
  hotbar of tools: jump, player list, random check, inspect, freeze, punish, reports, vanish and leave.
  Make sure nobody is in mod mode before removing the plugin, because only the plugin can give items back.

## Files in `plugins/PunishmentGUI`

- `config.yml`: proof rules, which punishments are announced, muted commands, report reasons and cooldown.
- `reasons.yml`, `durations.yml`: written by the in-game editor.
- `messages.yml`: every chat message and kick screen.
- `punishments.db`: the data (SQLite).
- `secret.key`: keeps connection fingerprints private. Do not share it. Losing it only resets alt links.

## Reasons and durations

A ban or mute reason can have one set duration, or several for repeat offences: "Griefing" could be
7 days, then 30 days, then permanent. `/punish` picks the right one from the player's record. A
punishment that staff lifted does not count. Offences are matched by the reason's text, so rewording a
reason starts its count again. If a reason has no set duration, or staff type a custom one, they
choose from the duration list next.

If `config.yml` has a `reasons` section from version 1.0, it is copied into `reasons.yml` once and not
used after that.

## Typed commands

`/ban Steve 7d Griefing https://imgur.com/a/proof` bans for 7 days with proof attached. Without a
duration, a reason from the list uses its own duration, and anything else is permanent. Punishments are
silent, so only staff see them, unless `-p` is added or `config.yml` announces that type.

If Essentials is installed, its own ban, mute, kick and IP ban commands are turned off, including names
such as `/eban`. Set `essentials.disable-punishments: false` in `config.yml` to keep them.

## Reports and staff chat

Staff with `punishment.reports` get a clickable alert for each report, and a reminder when they join.
They are never told about reports against themselves. Staff and admin chat also show in the console.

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
| `chat` | Staff and admin chat |
| `command` | Command handlers |
| `config` | The YAML files, including the reason and duration lists |
| `gui`, `gui.menu` | Menu framework, and one class per screen |
| `listener` | Login and mute enforcement |
| `model` | Plain data types |
| `prompt` | Typed answers in chat |
| `service` | Rules: punishing, proof, reports, alts, address fingerprints |
| `storage` | Database access |
| `util` | Small shared helpers |
