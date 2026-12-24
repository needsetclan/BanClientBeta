# BanClient Beta

[![Build BanClient Beta](https://github.com/needsetclan/BanClientBeta/actions/workflows/build.yml/badge.svg)](https://github.com/needsetclan/BanClientBeta/actions/workflows/build.yml)

BanClient Beta is a Minecraft **1.21 Fabric client mod** based on the archived
[ThunderHack Recode](https://github.com/Pan4ur/ThunderHack-Recode) project.

## Requirements

- Minecraft 1.21
- Fabric Loader 0.15.11 or newer
- Fabric API `0.100.3+1.21`
- Java 21

## Build

On Linux/macOS:

```bash
bash ./gradlew build
```

On Windows:

```bat
gradlew.bat build
```

The distributable JAR is created in `build/libs/`.
The published JAR checksum is recorded in [SHA256SUMS.txt](SHA256SUMS.txt).

## Validation

The Java 21 GitHub Actions build completes successfully and publishes the JAR artifact. CI validates mod metadata, access widener, FakeLagLiq registration, all mixin classes, and 11 locales in both asset namespaces. The artifact has been inspected, but in-game behavior still needs testing in a Minecraft 1.21 Fabric client/server session.
See [TESTING.md](TESTING.md) for the manual verification checklist.

## Install

1. Install Fabric Loader for Minecraft 1.21 and the matching Fabric API.
2. Place `banclientbeta-1.7.jar` in the Minecraft `mods` folder.
3. Launch the Fabric 1.21 profile with Java 21 or newer.

## Added module

The Fabric entrypoint and in-game branding are BanClient Beta. The legacy Java package and `ThunderHack` implementation class are retained internally to preserve upstream mixin, addon, and configuration compatibility; they are not the displayed client identity.

Existing user data in the `ThunderHackRecode` game directory is migrated to `BanClient` on first launch when the new directory does not already exist. If the migration cannot be completed, the client continues using the legacy directory so existing configs are not abandoned.

### FakeLagLiq

Find the module in the **Combat** category of the ClickGUI.

An independent implementation inspired by the configurable FakeLag behavior in
[LiquidBounce](https://github.com/CCBlueX/LiquidBounce).

- **Constant** mode delays outgoing packets continuously.
- **Dynamic** mode queues outgoing packets when a nearby player is within the configured client range and within RangeMax of the last server-visible position, while that server-visible position is no closer to the player and the hitboxes do not intersect.
- Configurable target range (default 2–5 blocks).
- Randomized delay range (default 300–600 ms) and recoil pause (default 250 ms).
- Separate flush toggles for entity interactions, block interactions, and actions such as mining or inventory clicks.
- Chat, keepalive, teleport confirmation, advancement-tab, and client-status packets pass through without delay.
- Flushes on player damage, knockback/explosions, server position corrections, joins, and respawns.
- Flushes when opening a screen, using an item, or entering water/lava.
- Bounded packet buffering and logout cleanup.
- FakeLagLiq descriptions are localized in English, German, Spanish, Russian, and Ukrainian variants.

The implementation is adapted to ThunderHack's packet event system; it is not copied code from LiquidBounce.

## Credits and license

- Original client code: [Pan4ur/ThunderHack-Recode](https://github.com/Pan4ur/ThunderHack-Recode)
- FakeLag behavior reference: [CCBlueX/LiquidBounce](https://github.com/CCBlueX/LiquidBounce)
- Original upstream contributors and dependency authors retain their respective credits.

This project is distributed under **GNU General Public License v3.0**.
See [LICENSE](LICENSE). BanClient Beta is a derivative work of ThunderHack Recode;
the upstream license and notices apply.
