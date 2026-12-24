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

    record CatchLayer(BlockPos placementCell, BlockPos predictedCell, int topY) {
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
            // The eye position moves with the predicted fall; using the current
            // eye height can incorrectly reject a catch layer several ticks ahead.
            double predictedEyeY = player.getEyePos().y + (position.y - player.getY());
            if (predictedEyeY - top > reach) break;

            BlockPos below = BlockPos.ofFloored(player.getX(), top - 1.0, player.getZ());
            if (world.getBlockState(below).isSideSolid(world, below,
                    net.minecraft.util.math.Direction.UP, SideShapeType.CENTER)) {
                // The current fall column already has a stable support surface.
                return List.of();
            }
            BlockPos predictedBelow = BlockPos.ofFloored(position.x, top - 1.0, position.z);
            layers.add(new CatchLayer(below, predictedBelow, top));
        }

        return layers;
    }

    private static List<Vec3d> predictFallPath(PlayerEntity player, World world, int maxTicks) {
        List<Vec3d> path = new ArrayList<>();
        Vec3d position = player.getPos();
        Vec3d velocity = player.getVelocity();
        Box currentBox = player.getBoundingBox();

        for (int tick = 0; tick < maxTicks; tick++) {
            Vec3d nextPosition = position.add(velocity);
            Box nextBox = currentBox.offset(nextPosition.x - player.getX(),
                    nextPosition.y - player.getY(), nextPosition.z - player.getZ());
            boolean collided = world.getBlockCollisions(player, nextBox).iterator().hasNext();

            path.add(nextPosition);
            if (collided) break;

            position = nextPosition;
            velocity = new Vec3d(velocity.x * 0.91,
                    (velocity.y - 0.08) * 0.98,
                    velocity.z * 0.91);
        }

        return path;
    }
}
