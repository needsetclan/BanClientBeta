# BanClient Beta

[![Build BanClient Beta](https://github.com/needsetclan/BanClientBeta/actions/workflows/build.yml/badge.svg)](https://github.com/needsetclan/BanClientBeta/actions/workflows/build.yml)

BanClient Beta is a Minecraft **1.21 Fabric client mod** based on the archived
[ThunderHack Recode](https://github.com/Pan4ur/ThunderHack-Recode) project.

## Requirements

- Minecraft 1.21
- Fabric Loader 0.15.11 or newer
- Fabric API for Minecraft 1.21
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

## Install

1. Install Fabric Loader for Minecraft 1.21 and the matching Fabric API.
2. Place `banclientbeta-1.7.jar` in the Minecraft `mods` folder.
3. Launch the Fabric 1.21 profile with Java 21 or newer.

## Added module

### FakeLagLiq

A movement-packet delay module inspired by the configurable FakeLag behavior in
[LiquidBounce](https://github.com/CCBlueX/LiquidBounce).

- **Constant** mode delays movement continuously; **Dynamic** mode activates when a nearby player is within the configured range and movement is carrying you away from them
- Configurable target range (default 2–5 blocks)
- Randomized delay range (default 300–600 ms) and recoil pause (default 250 ms)
- Separate flush toggles for entity interactions, block interactions, and actions such as mining/inventory clicks
- Flushes on server position/velocity corrections
- Flushes when opening a screen, using an item, or entering water/lava
- Bounded, synchronized packet queue to avoid unbounded growth and packet-drain races

This feature is an independent implementation for BanClient Beta; it is not
presented as code authored by LiquidBounce.

## Credits and license

- Original client code: [Pan4ur/ThunderHack-Recode](https://github.com/Pan4ur/ThunderHack-Recode)
- FakeLag behavior reference: [CCBlueX/LiquidBounce](https://github.com/CCBlueX/LiquidBounce)
- Original upstream contributors and dependency authors retain their respective credits.

This project is distributed under **GNU General Public License v3.0**.
See [LICENSE](LICENSE). BanClient Beta is a derivative work of ThunderHack Recode;
the upstream license and notices apply.
