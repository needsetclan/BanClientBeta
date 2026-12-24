# Manual test checklist

The CI pipeline verifies that the Fabric mod compiles. These checks require a real Minecraft 1.21 Fabric client and a test server.

## Install

1. Use Java 21.
2. Install Fabric Loader for Minecraft 1.21 and the matching Fabric API.
3. Put `banclientbeta-1.7.jar` in the `mods` directory.
4. Launch the Fabric profile and open the client ClickGUI.

## BanClient branding and migration

- [ ] Verify the main menu has no upstream changelog list or ThunderHack donation/team buttons; verify the Big, Small, Classic, and Rifk watermark modes display BanClient branding and Rifk shows the current BC build date.
- [ ] Verify the Small watermark text and background panel fully contain `BanClient` in both Blurry and non-Blurry HUD styles.
- [ ] Verify the Fabric Mods list shows **BanClient Beta**, version 1.7, and the BanClient Team alongside upstream credits.
- [ ] With only an existing `ThunderHackRecode` data folder, launch once and verify it is migrated to `BanClient` with configs, friends, sounds, and images intact.
- [ ] If both data folders already exist, verify the existing `BanClient` folder is used and the legacy folder is left untouched.
- [ ] Verify Discord RPC custom image settings are saved under `BanClient/misc/RPC.txt`.
- [ ] Load a configuration created before the rename and verify the legacy RPC picture value `Recode` still loads.

## FakeLagLiq

Find `FakeLagLiq` in the **Combat** category.

- [ ] Enable the module in Constant mode and confirm its array-list suffix changes from `Ready` to `Lagging N/MaxPackets` while packets are queued, then returns to `Ready` after flush.
- [ ] Confirm the queue drains after the configured delay.
- [ ] Confirm each burst uses a delay within MinDelay/MaxDelay and waits RecoilTime before starting another burst.
- [ ] Confirm MaxPackets forces a flush instead of allowing the queue to grow indefinitely.
- [ ] Confirm disabling the module flushes queued packets.
- [ ] Confirm chat, keepalive, teleport-confirm, advancement-tab, and client-status packets pass without being queued.
- [ ] In Dynamic mode, verify the suffix shows `Idle` outside a valid target range, `Ready` when a valid target is present but no packets are queued, and `Lagging N/MaxPackets` during a queued burst.
- [ ] Verify it pauses outside that range, when the server-visible position would be closer to the target, or when hitboxes intersect.
- [ ] With multiple nearby players, verify each player's client/server distances and hitbox are evaluated together: an ineligible or intersecting player must not mask another eligible target.
- [ ] Verify entity-interaction, block-interaction, and action flush toggles independently.
- [ ] Verify player damage, player knockback/explosions, joins, respawns, and server position corrections flush the queue.
- [ ] Enable before joining a world and reconnect after logout to verify the server-position baseline is initialized correctly.
- [ ] Verify menus, item use, water/lava, and disconnects do not leave stale queued packets.
- [ ] Test on a private server first and check for rubber-banding or timeout behavior.

Do not use the module on servers where client modifications or packet delay are prohibited.
