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
- [ ] Join a server with a long hostname and verify the Small/Blurry server label and optional proxy label remain inside the second panel.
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
- [ ] Toggle `RenderServerBox` and verify the translucent blue outline tracks the last position sent to the server while movement packets are queued; confirm it follows the player again after flush.
- [ ] Verify menus, item use, water/lava, and disconnects do not leave stale queued packets.
- [ ] Test on a private server first and check for rubber-banding or timeout behavior.

Do not use the module on servers where client modifications or packet delay are prohibited.


## ScaffoldCA

Find `ScaffoldCA` next to the existing `Scaffold` in the **Movement** category.

- [ ] Confirm both modules are independently toggleable and their settings do not affect one another.
- [ ] Test NCP and StrictNCP placement on a flat platform, while walking, sprinting, and bridging over an edge.
- [ ] Test Grim mode separately on a compatible test server; confirm rotations and placement packets are sent in the expected order.
- [ ] Verify Silent, Normal, Inventory and None switching behavior, including restoring the previous slot.
- [ ] Verify SafeWalk is off by default; when explicitly enabled, it prevents walking off an edge without cancelling unchanged movement. Verify Ledge recovery is scoped to GodBridge and does not freeze Normal, Expand, Breezily or Clutch.
- [ ] Verify Tower and AutoJump only activate when their conditions are met.
- [ ] Verify the placement preview appears only for the selected target and does not remain after disabling the module.


## ScaffoldLiq (LiquidBounce-inspired Java adaptation)
- Confirm Scaffold, ScaffoldCA and ScaffoldLiq appear independently in Movement and can be toggled separately.
- Technique: test Normal, Expand, GodBridge, Breezily and Clutch separately. For Clutch, test stationary and moving falls, diagonal falls, walls beside the fall path, partial blocks, and catch cells at multiple heights. Verify the selected placement cell stays directly under the predicted fall path and never jumps several blocks sideways to a merely reachable support face.
- Breezily movement regression: while the player is moving forward but not yet at a block edge, verify the module does not cancel an unchanged movement vector; when the edge correction activates, verify only the intended sideways correction is applied and normal movement resumes when the correction is zero.
- Clutch face validation: verify placement is sent only when the server-facing ray hits the exact planned support block and face; a ray hitting another face must skip that attempt rather than synthesizing a different hit result.
- GodBridge edge regression: while grounded and fully supported, make the placement target unavailable without approaching an edge and verify no recovery action occurs; then approach an unsupported edge and verify the selected Jump/Sneak/StopInput/Backwards action occurs. Verify a nearby wall does not count as floor support, partial-height floor blocks still count when stood on, a still-grounded player whose inner foot area already overhangs the edge is detected, manually holding Sneak takes priority over GodBridge recovery, no repeated trigger occurs after fully leaving support, and a valid placement target keeps normal placement behavior.
- Normal RotationMode: test Center, Random, Stabilized, NearestRotation, ReverseYaw, DiagonalYaw, AngleYaw and EdgePoint.
- Expand Length: verify the module searches from the nearest position outward through the configured range and does not skip nearer valid placements.
- ClutchPredictionTicks: verify the first reachable catch layer is selected, the horizontal cell follows predicted X/Z movement at the layer crossing, and the planner stops when a real landing/support is predicted. Verify it does not select neighboring/far-away placement cells.
- SameY: test Off, On, JumpKey and Falling while walking, jumping and descending.
- TowerMode: test None, Motion and Pulldown while holding jump, with and without a block stack; test Karhu, Vulcan and Hypixel only on compatible private/test servers.
- Prediction: compare enabled/disabled placement on a straight bridge and while changing direction; test PredictionWarmupPlacements 0-4 and PredictionCutoffDistance/BootstrapBackoff.
- Eagle/Ledge: test EagleOnlyOnGround on/off, BlocksToEagle reset cadence, and Ledge independently; verify automatic sneak is released correctly and never releases a physically held Sneak key.
- Telly: test jump cadence, StraightTicks, Reset/Reverse, AimOnTower, and manual jumps while using Normal technique.
- SprintControl: test ForceSprint, ForceNoSprint, NoSprintOnPlace and NoSprintOnGround; disable ScaffoldLiq mid-run and verify the original client/server sprint states are restored.
- Acceleration, Strafe, StrafeOnJump and SpeedLimiter: test each independently, ground-only options, straight/diagonal movement and the configured speed cap; verify disabling the module does not leave altered velocity.
- Blink: verify packet queues flush on timeout, placement, tower, sneak, ground and in-air conditions as configured; confirm disable/logout drains or clears the queue safely.
- Disconnect/reconnect with ScaffoldLiq enabled: verify Eagle/GodBridge sneak flags, sprint overrides, timer ownership, placement state and Blink queues are reset before the next world.
- AutoBlock: test enabled/disabled and DoNotUseBelowCount; verify offhand and hotbar stacks are selected as expected and the original slot is restored. Test Switch=Inventory with blocks in main inventory and hotbar; verify the swap uses the selected hotbar slot, restores the exact source slot, and does not send inventory clicks while a chest/shop/container screen is active.
- RequiresSight: enable it and confirm placement is suppressed when the target face is not under the crosshair.
- Delay 0/1/5 and MinDist 0.0/0.1/0.25: verify timing and distance gating.
- Test NCP, StrictNCP and Grim only on a compatible private/test server; server anti-cheat behavior is not guaranteed.
- ScaffoldLiq includes an adapted movement planner and placement history, Eagle/Telly, SprintControl, Acceleration, Strafe, StrafeOnJump, SpeedLimiter and Blink implementations. It is not feature-identical to upstream LiquidBounce; planner timing, rotations, packet ordering and anti-cheat-specific behavior still require in-game verification.
