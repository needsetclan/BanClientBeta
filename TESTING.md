# Manual test checklist

The CI pipeline verifies that the Fabric mod compiles. These checks require a real Minecraft 1.21 Fabric client and a test server.

## Install

1. Use Java 21.
2. Install Fabric Loader for Minecraft 1.21 and the matching Fabric API.
3. Put `banclientbeta-1.7.jar` in the `mods` directory.
4. Launch the Fabric profile and open the client ClickGUI.

## FakeLagLiq

Find `FakeLagLiq` in the **Combat** category.

- [ ] Enable the module in Constant mode and confirm the packet counter rises while moving and sending non-chat actions.
- [ ] Confirm the queue drains after the configured delay.
- [ ] Confirm each burst uses a delay within MinDelay/MaxDelay and waits RecoilTime before starting another burst.
- [ ] Confirm MaxPackets forces a flush instead of allowing the queue to grow indefinitely.
- [ ] Confirm disabling the module flushes queued packets.
- [ ] Confirm chat, keepalive, teleport-confirm, advancement-tab, and client-status packets pass without being queued.
- [ ] In Dynamic mode, verify it activates only while another player is within RangeMin/RangeMax of the client and within RangeMax of the server-visible position, when the server-visible position is no closer than the client position and hitboxes do not intersect.
- [ ] Verify it pauses outside that range, when the server-visible position would be closer to the target, or when hitboxes intersect.
- [ ] With multiple nearby players, verify each player's client/server distances and hitbox are evaluated together: an ineligible or intersecting player must not mask another eligible target.
- [ ] Verify entity-interaction, block-interaction, and action flush toggles independently.
- [ ] Verify player damage, player knockback/explosions, joins, respawns, and server position corrections flush the queue.
- [ ] Enable before joining a world and reconnect after logout to verify the server-position baseline is initialized correctly.
- [ ] Verify menus, item use, water/lava, and disconnects do not leave stale queued packets.
- [ ] Test on a private server first and check for rubber-banding or timeout behavior.

Do not use the module on servers where client modifications or packet delay are prohibited.
