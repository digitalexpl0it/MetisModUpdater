# Metis Mod Updater

Metis Mod Updater syncs a Minecraft server's mods to every player. Put one jar on the server and on each client. Players join, accept the pack, restart once, and they are on the same mods as the server.

This project is an unofficial fork of [AutoModpack](https://github.com/Skidamek/AutoModpack) by [Skidam](https://modrinth.com/mod/automodpack). AutoModpack is the original work. This fork keeps that credit, keeps the LGPL-3.0-or-later license, and adds the changes listed below.

The in-game mod id stays `automodpack`, so folders, commands, and the join protocol still use the AutoModpack names.

## What this fork is for

This build is for **Minecraft 1.21.1** with **NeoForge 21.1.x**. Current version: `5.0.0-metis.1`.

It starts from AutoModpack `5.0.0-rc.11` and changes the first-join and update flow for this server:

- The first join shows one **Welcome** screen. **Accept** installs the pack. **Cancel** installs nothing.
- After that first accept, later pack updates install automatically unless the pack has optional groups to choose.
- The published pack includes the server files the host rules name, including world datapacks.
- If a required default-player mod is missing, publishing stops.
- A client on this line can take the AutoModpack jar the server is running when the version or jar hash does not match.
- Official AutoModpack jars from Modrinth or CurseForge stay on the upstream line. They do not join a Metis server, and this jar does not replace itself with an official Modrinth build.

See [changelog.md](changelog.md) for the full list.

## Requirements

- Minecraft 1.21.1
- NeoForge 21.1.x
- Java 21 to run the game and server
- The same `automodpack-5.0.0-metis.*` jar on the server and on every player

Official AutoModpack builds are a different line. Use this fork's jar on both sides.

## Server setup

1. Put `automodpack-5.0.0-metis.1.jar` in the server's `mods` folder.
2. Start the server. The pack is generated from the server files.
3. Share the server address with players.

By default the pack includes mods from `mods`, including nested jars, except mods that only work on a server. It also includes the usual AutoModpack host folders such as `kubejs` (except `kubejs/server_scripts`), `resourcepacks`, `defaultconfigs`, `datapacks`, and world datapacks. World saves themselves stay on the server.

Client-only mods such as minimaps go in `automodpack/host-modpack/main/mods/`. Then run `/automodpack generate`.

`/automodpack invite <your-server-address>` prints a pinned address. Players who use that address skip **Welcome**.

## Player setup

1. Make a new instance with Minecraft 1.21.1 and NeoForge 21.1.x.
2. Put only this fork's AutoModpack jar in the instance `mods` folder. The first install is by hand.
3. Start the game, add the server, and join.
4. On **Welcome**, press **Accept** if you trust the server.
5. When the download finishes, close the game, start it again, and join.

Pack mods load from AutoModpack's own folder. They do not need to sit in the player's `mods` folder.

## Build from source

Building uses JDK 25. The game itself still runs on Java 21.

```bash
./gradlew build -Pautomodpack.targets=1.21.1-neoforge
```

The installable jar is `merged/automodpack-5.0.0-metis.1.jar`. Jars under `versions/` are not the file to install.

To run the core tests:

```bash
./gradlew :core:test
```

## Documentation

- [Quick start](docs/quick-start.mdx)
- [For players](docs/players.mdx)
- [Building the modpack](docs/pack-content.mdx)
- [Security](docs/security.mdx)
- [Troubleshooting](docs/troubleshooting.mdx)
- [Changelog](changelog.md)
- [Contributing](CONTRIBUTING.md)

## Safety

Mods can run code on a player's computer. **Accept** on **Welcome** only if you trust the server owners. AutoModpack checks which server the files come from. It cannot check whether that server is honest or was hacked.

## Credit and license

- Original mod: [AutoModpack](https://github.com/Skidamek/AutoModpack) by Skidam
- Original license: [LGPL-3.0-or-later](LICENSE)
- This fork: Metis Mod Updater, same license

Source and issues for this fork: [github.com/digitalexpl0it/MetisModUpdater](https://github.com/digitalexpl0it/MetisModUpdater). Official AutoModpack issues belong on the [AutoModpack issue tracker](https://github.com/Skidamek/AutoModpack/issues).
