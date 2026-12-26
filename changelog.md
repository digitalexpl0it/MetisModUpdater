# Changelog

This fork starts from AutoModpack 5.0.0-rc.11. Player-facing notes for earlier upstream releases stay in the AutoModpack project.

## 5.0.0-metis.1 - 2026-12-26

### AutoModpack version sync from the server

- This build reports version `5.0.0-metis.1`, so it is distinct from official AutoModpack `5.0.0-rc.11`.
- When a client on this line joins with a different version, or the same version and a different jar, it downloads the jar the server is running from `/automodpack-mod.jar` and restarts. A later game start can pick up the same change after a trusted join.
- The signed advertisement carries that jar's hash, size, and file name. The client checks the download against those values before swapping.
- Official AutoModpack clients still look versions up on Modrinth, and they do not auto-upgrade onto this line. A player with no AutoModpack, or on official AutoModpack, still needs this jar installed once by hand.
- This line does not replace itself with an official Modrinth build.

### First join

- A first join with no saved pin shows one Welcome screen with Accept and Cancel.
- Accept saves the server pin and starts the pack download. Cancel installs nothing.
- Later updates from a trusted server install automatically, unless the pack has optional groups that still need a choice.

### Pack completeness

- The published pack includes the server files the host rules name, including world datapacks.
- An existing `server.toml` migrates onto the current from-server defaults.
- Publishing stops when a required default-player mod is missing.

## Unreleased

### GitHub build

- Plugin lookup asks the Gradle Plugin Portal before Maven Central, and Maven Central downloads can come from Google's mirror. GitHub runners otherwise fail while resolving the Foojay toolchain plugin.
- A blank GitHub repository override now turns the self-update lookup off even after `github_owner` and `github_repo` are set. Windows core tests failed because the unconfigured lookup still used the baked-in Metis repository.

### Join hash sync and jar install

- A required or already-synced join now runs AutoModpack version sync even when the advertised version matches and only the jar hash changed.
- The downloaded server jar is inspected, published into the object store, and swapped with the same durable `mods/` path as an official self-update. A jar that is not this loader's AutoModpack lineage is refused.
- Host sync requires the advertised Minecraft version, and the loader when the server names one. A required or already-synced join that cannot authenticate `/advertise` is refused instead of continuing unsynced.
- The first Welcome screen still asks Accept or Cancel. There is no extra pack-confirm step after that.
- Welcome greets the player by name, labels the address as the server, and uses simpler words for getting the mods this server needs.

### GitHub self-updater

- With no pack active, `self-updater` looks up newer `*-metis.*` builds on GitHub Releases at `digitalexpl0it/MetisModUpdater`. This line still never replaces itself with an official Modrinth build.
- Join and launch still take the jar the server is running, so a client matches that server even when GitHub has a newer build.
- The first install of this lineage is still by hand.
