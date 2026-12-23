# BanClient Beta

A Fabric client modification for Minecraft 1.21, based on ThunderHack Recode.

> **Status:** repository bootstrap only. The upstream source tree has not yet been imported, so this repository is not currently buildable as the complete client.

## Planned changes

- Rebrand the client as **BanClient Beta**.
- Preserve upstream credits and notices.
- Add a packet-latency module named **FakeLagLiq**, based on the FakeLag behavior from LiquidBounce.
- Keep the project compatible with Minecraft 1.21, Fabric and Java 21.

## Upstream projects and licensing

- Base project: [Pan4ur/ThunderHack-Recode](https://github.com/Pan4ur/ThunderHack-Recode)
- FakeLag reference: [CCBlueX/LiquidBounce](https://github.com/CCBlueX/LiquidBounce)
- License: GNU GPL v3. See [LICENSE](LICENSE).

This is a modified project and is not affiliated with or endorsed by the upstream authors. Original copyright and attribution notices must remain intact. Any distributed modified version must comply with the applicable GPL-3.0 source and notice requirements.

## Build requirements

- Java 21
- Minecraft 1.21
- Fabric Loader and Fabric API versions compatible with the imported upstream project

Build command once the source tree and Gradle wrapper are present:

```bash
./gradlew build
```
