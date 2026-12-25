/*
 * This file is part of BanClient Beta and is derived from the Scaffold/Clutch
 * planning approach of LiquidBounce (https://github.com/CCBlueX/LiquidBounce).
 *
 * Copyright (c) 2015 - 2026 CCBlueX and contributors.
 * BanClient Beta Java adaptation.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */
package thunder.hack.features.modules.movement;

import net.minecraft.block.SideShapeType;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;

/**
 * Predicts the falling player's future positions and the block layers crossed by
 * their feet. Kept separate from ScaffoldLiq so the placement module only has to
 * decide whether a predicted catch layer has a reachable support face.
 */
final class ScaffoldClutchPlanner {
    private ScaffoldClutchPlanner() {
    }

    record CatchLayer(BlockPos placementCell, int topY) {
    }

    static List<CatchLayer> findCatchLayers(PlayerEntity player, World world, int maxTicks, double reach) {
        List<Vec3d> fallPath = predictFallPath(player, world, maxTicks);
        List<CatchLayer> layers = new ArrayList<>();
        double previousY = player.getY();

        for (Vec3d position : fallPath) {
            int top = MathHelper.floor(previousY);
            previousY = position.y;

            // A catch is needed only after the feet cross a block-layer top.
            if (position.y >= top || top > player.getY()) continue;
            // The placement packet is sent from the player's current position,
            // even though the catch layer comes from a future point on the fall path.
            if (player.getEyePos().y - top > reach) break;

            // Match LiquidBounce's clutch transaction: the block is placed
            // from the player's current (or next-tick) column, not at the future
            // landing coordinate. The fall path selects the catch layer; it must
            // not make the planner chase a distant horizontal landing point.
            BlockPos below = BlockPos.ofFloored(player.getX(), top - 1.0, player.getZ());
            if (world.getBlockState(below).isSideSolid(world, below,
                    net.minecraft.util.math.Direction.UP, SideShapeType.CENTER)) {
                // The current fall column already has a stable support surface.
                return List.of();
            }
            layers.add(new CatchLayer(below, top));
        }

        return layers;
    }

    private static List<Vec3d> predictFallPath(PlayerEntity player, World world, int maxTicks) {
        List<Vec3d> path = new ArrayList<>();
        Vec3d position = player.getPos();
        Vec3d velocity = player.getVelocity();
        Box currentBox = player.getBoundingBox();

        for (int tick = 0; tick < maxTicks; tick++) {
            Box boxAtPosition = currentBox.offset(position.x - player.getX(),
                    position.y - player.getY(), position.z - player.getZ());

            double dx = velocity.x;
            double dy = velocity.y;
            double dz = velocity.z;

            // Resolve horizontal axes independently so a wall does not terminate
            // the entire fall prediction. The player can still descend alongside it.
            if (hasCollision(world, player, boxAtPosition.offset(dx, 0.0, 0.0))) dx = 0.0;
            if (hasCollision(world, player, boxAtPosition.offset(0.0, 0.0, dz))) dz = 0.0;
            if (hasCollision(world, player, boxAtPosition.offset(dx, 0.0, dz))) {
                dx = 0.0;
                dz = 0.0;
            }

            // A vertical collision ends the fall path; no catch layer below it is
            // needed because the player will land on or hit the existing geometry.
            if (hasCollision(world, player, boxAtPosition.offset(0.0, dy, 0.0))) break;

            // Handle diagonal corner contacts after the independent axis checks.
            if (hasCollision(world, player, boxAtPosition.offset(dx, dy, dz))) {
                dx = 0.0;
                dz = 0.0;
            }

            position = position.add(dx, dy, dz);
            path.add(position);
            velocity = new Vec3d(dx * 0.91,
                    (dy - 0.08) * 0.98,
                    dz * 0.91);
        }

        return path;
    }

    private static boolean hasCollision(World world, PlayerEntity player, Box box) {
        return world.getBlockCollisions(player, box).iterator().hasNext();
    }
}
