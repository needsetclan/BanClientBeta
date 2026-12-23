# Changelog

## BanClient Beta 1.7

- Imported the BanClient Beta (based on ThunderHack Recode) Fabric 1.21 codebase and retained its GPL-3.0 license and upstream credits.
- Rebranded the Fabric mod metadata as BanClient Beta.
- Added the rebranded asset namespace for fonts, sounds, shaders, textures, and language files, with FakeLagLiq descriptions in 11 language variants.
- Added and registered `FakeLagLiq` in the Combat category, with outgoing packet queueing and chat/keepalive pass-through.
- Added Constant and Dynamic modes, target range controls, randomized delay, recoil pause, and configurable interaction flush triggers.
- Dynamic mode compares the last server-visible player position with the current position and avoids lagging through target hitboxes.
- Flushes on player damage, player knockback, explosions, joins, respawns, and server position corrections.
- Added bounded packet buffering, correction/environment flushes, and logout cleanup.
- Added a Java 21 GitHub Actions build that publishes the Fabric JAR artifact.
