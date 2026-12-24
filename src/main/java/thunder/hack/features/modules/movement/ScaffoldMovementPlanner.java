/*
 * This file is part of LiquidBounce (https://github.com/CCBlueX/LiquidBounce)
 *
 * Copyright (c) 2015 - 2026 CCBlueX
 *
 * LiquidBounce is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This Java adaptation is intended for BanClient Beta's Minecraft 1.21 mappings.
 * It ports the support tracking and movement-line calculations, not LiquidBounce's
 * rendering/debugging integrations.
 */
package thunder.hack.features.modules.movement;

import net.minecraft.block.BlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static thunder.hack.features.modules.Module.mc;

public final class ScaffoldMovementPlanner {
    private static final int MAX_LAST_PLACE_BLOCKS = 4;
    private static final int MAX_PLACEMENT_OFFSETS = 4;
    private static final ArrayDeque<Vec3d> LAST_PLACEMENT_OFFSETS = new ArrayDeque<>();
    private static final float DIRECTION_HYSTERESIS_DEGREES = 30.0F;
    private static final double SUPPORT_SURFACE_EPSILON = 1.0E-3;
    private static final double SUPPORT_MAX_SURFACE_GAP = 0.08;
    private static final double SUPPORT_OVERLAP_HYSTERESIS = 0.02;

    private static final ArrayDeque<BlockPos> LAST_PLACED_BLOCKS = new ArrayDeque<>();
    private static BlockPos lastPosition;
    private static SupportReference lastSupportReference;
    private static float lastDirectionAngle = Float.NaN;

    private ScaffoldMovementPlanner() {
    }

    public record SupportReference(BlockPos blockPos, double offsetX, double offsetZ) {
    }

    public record MovementLine(Vec3d anchor, Vec3d direction) {
        public Vec3d getNearestPoint(Vec3d point) {
            Vec3d delta = point.subtract(anchor);
            double distance = delta.x * direction.x + delta.z * direction.z;
            return anchor.add(direction.multiply(distance));
        }
    }

    private record SupportCandidate(BlockPos blockPos, double overlapArea, double surfaceDelta,
                                    double horizontalDistanceToPlayerSqr) {
    }

    /**
     * Estimates the player's intended 8-way movement line while preserving their
     * offset on the support block. Recent placements provide a more stable anchor.
     */
    public static MovementLine getOptimalMovementLine() {
        if (mc.player == null || mc.world == null || !thunder.hack.utility.player.MovementUtility.isMoving())
            return null;

        float currentAngle = thunder.hack.utility.player.MovementUtility.getMoveDirection();
        Vec3d direction = chooseDirection(currentAngle);
        SupportReference support = findSupportReferenceUnderPlayer();
        if (support == null)
            return null;

        MovementLine placedLine = fitLineThroughLastPlacedBlocks();
        Vec3d anchor;
        if (placedLine != null && placedLine.direction().dotProduct(direction) >= 0.5) {
            anchor = placedLine.getNearestPoint(mc.player.getPos());
        } else {
            anchor = new Vec3d(support.blockPos().getX() + 0.5 + support.offsetX(),
                    mc.player.getY(), support.blockPos().getZ() + 0.5 + support.offsetZ());
        }
        return new MovementLine(new Vec3d(anchor.x, mc.player.getY(), anchor.z), direction);
    }

    private static Vec3d chooseDirection(float currentAngle) {
        if (!Float.isNaN(lastDirectionAngle)
                && Math.abs(MathHelper.wrapDegrees(currentAngle - lastDirectionAngle)) <= DIRECTION_HYSTERESIS_DEGREES) {
            return directionFromYaw(lastDirectionAngle);
        }

        float directionNumber = currentAngle / 180.0F * 4.0F + 4.0F;
        lastDirectionAngle = MathHelper.wrapDegrees((Math.round(directionNumber) - 4.0F) / 4.0F * 180.0F);
        return directionFromYaw(lastDirectionAngle);
    }

    /**
     * Finds the support edge in front of the player along the optimal movement line.
     * The downward-shifted player box is used as a support probe, matching the
     * upstream planner's edge-collision approach without relying on block-center tests.
     */
    public static Vec3d getFallOffPositionOnLine(MovementLine line) {
        if (mc.player == null || mc.world == null || line == null) return null;

        Vec3d playerPosition = mc.player.getPos();
        Vec3d nearest = line.getNearestPoint(playerPosition);
        Vec3d lineOffset = nearest.subtract(playerPosition);
        Vec3d direction = line.direction().normalize();
        double lastSupportedDistance = 0.0;
        boolean foundSupport = false;
        Box linePlayerBox = mc.player.getBoundingBox().offset(lineOffset.x, lineOffset.y, lineOffset.z);

        for (int step = 0; step <= 60; step++) {
            double distance = step * 0.05;
            Vec3d offset = direction.multiply(distance);
            // Start the support probe on the optimal movement line, not at the
            // player's lateral position. This matters when support tracking keeps
            // an intentional offset from the line anchor.
            // LiquidBounce tests a line 0.1 below the feet against collision
            // shapes expanded 0.3 horizontally and 0.55 above their top. A thin
            // foot-level probe at -0.65 approximates that without treating walls
            // beside the player's torso as ground support.
            double probeY = linePlayerBox.minY - 0.65;
            Box probe = new Box(linePlayerBox.minX, probeY, linePlayerBox.minZ,
                    linePlayerBox.maxX, probeY + 1.0E-3, linePlayerBox.maxZ)
                    .expand(0.3, 0.0, 0.3).offset(offset.x, 0.0, offset.z);
            boolean supported = mc.world.getBlockCollisions(mc.player, probe).iterator().hasNext();

            if (!supported) {
                if (!foundSupport) return null;
                Vec3d edge = nearest.add(direction.multiply(lastSupportedDistance));
                return new Vec3d(edge.x, mc.player.getY(), edge.z);
            }

            foundSupport = true;
            lastSupportedDistance = distance;
        }

        return null;
    }

    /**
     * Predicts the next placement position along the stable 8-way movement line.
     * This avoids diagonal drift from raw X/Z velocity when input direction changes.
     */
    public static Vec3d getPredictedPlacementPosition(int ticks, double cutoffDistance,
                                                       double bootstrapBackoff, int warmupPlacements) {
        if (mc.player == null) return null;
        MovementLine line = getOptimalMovementLine();
        if (line == null) return null;

        Vec3d fallOffPoint = getFallOffPositionOnLine(line);
        if (fallOffPoint != null) {
            Vec3d toPlayer = fallOffPoint.subtract(mc.player.getPos());
            double horizontalDistance = Math.sqrt(toPlayer.x * toPlayer.x + toPlayer.z * toPlayer.z);
            if (horizontalDistance <= cutoffDistance) return null;

            Vec3d bootstrap = toPlayer.lengthSquared() < 1.0E-8
                    ? fallOffPoint : fallOffPoint.subtract(toPlayer.normalize().multiply(bootstrapBackoff));
            Vec3d averageOffset = getAveragePlacementOffset();
            if (averageOffset == null) {
                SupportReference support = getCurrentSupportReference();
                return support != null
                        ? bootstrap.add(support.offsetX(), 0.0, support.offsetZ())
                        : bootstrap;
            }
            double lineAngle = Math.atan2(line.direction().z, line.direction().x);
            Vec3d predictedOffset = rotateY(averageOffset, -lineAngle);
            Vec3d historyPrediction = fallOffPoint.add(predictedOffset);
            // A zero warmup means history is trusted immediately. Returning the
            // bootstrap point here inverted the setting and disabled history entirely.
            if (warmupPlacements <= 0) return historyPrediction;
            double blend = Math.min(1.0, LAST_PLACEMENT_OFFSETS.size() / (double) warmupPlacements);
            return bootstrap.lerp(historyPrediction, blend);
        }

        Vec3d velocity = mc.player.getVelocity();
        Vec3d direction = line.direction();
        double projectedSpeed = velocity.x * direction.x + velocity.z * direction.z;
        // Do not project the player's speed forward along a stale movement line
        // when they are actually moving away from it. Let the caller fall back to
        // the real X/Z velocity in that case.
        if (projectedSpeed <= 1.0E-5) return null;

        double distance = Math.min(projectedSpeed * ticks, 0.8);
        return mc.player.getPos().add(direction.multiply(distance));
    }

    private static Vec3d directionFromYaw(float yaw) {
        double radians = Math.toRadians(yaw);
        return new Vec3d(-Math.sin(radians), 0.0, Math.cos(radians)).normalize();
    }

    private static MovementLine fitLineThroughLastPlacedBlocks() {
        if (LAST_PLACED_BLOCKS.size() < 2)
            return null;

        BlockPos last = LAST_PLACED_BLOCKS.peekLast();
        BlockPos previous = null;
        int index = 0;
        for (BlockPos pos : LAST_PLACED_BLOCKS) {
            if (index++ == LAST_PLACED_BLOCKS.size() - 2) {
                previous = pos;
                break;
            }
        }
        if (previous == null || previous.equals(last))
            return null;

        Vec3d firstCenter = Vec3d.ofBottomCenter(previous);
        Vec3d secondCenter = Vec3d.ofBottomCenter(last);
        Vec3d direction = secondCenter.subtract(firstCenter).normalize();
        direction = new Vec3d(direction.x, 0.0, direction.z).normalize();
        if (direction.lengthSquared() < 1.0E-8)
            return null;
        return new MovementLine(firstCenter.add(secondCenter).multiply(0.5), direction);
    }

    private static SupportReference findSupportReferenceUnderPlayer() {
        Box playerBox = mc.player.getBoundingBox();
        int lowerSupportY = MathHelper.floor(playerBox.minY) - 1;
        int upperSupportY = MathHelper.floor(playerBox.minY);
        Map<BlockPos, SupportCandidate> candidates = new HashMap<>();

        for (int x = MathHelper.floor(playerBox.minX); x <= MathHelper.floor(playerBox.maxX); x++) {
            for (int z = MathHelper.floor(playerBox.minZ); z <= MathHelper.floor(playerBox.maxZ); z++) {
                for (int y = lowerSupportY; y <= upperSupportY; y++) {
                    BlockPos pos = new BlockPos(x, y, z);
                    BlockState state = mc.world.getBlockState(pos);
                    VoxelShape shape = state.getCollisionShape(mc.world, pos);
                    if (shape.isEmpty()) continue;

                    SupportCandidate candidate = createSupportCandidate(pos, shape, playerBox);
                    if (candidate.overlapArea() > 0.0
                            && candidate.surfaceDelta() <= SUPPORT_MAX_SURFACE_GAP) {
                        candidates.put(pos, candidate);
                    }
                }
            }
        }

        if (candidates.isEmpty()) {
            lastSupportReference = null;
            lastPosition = null;
            return null;
        }

        SupportCandidate best = candidates.values().stream().min(ScaffoldMovementPlanner::compareCandidates).orElse(null);
        if (best == null)
            return null;

        BlockPos lastPlaced = LAST_PLACED_BLOCKS.peekLast();
        SupportCandidate preferred = candidates.get(lastPlaced);
        if (preferred == null)
            preferred = candidates.get(lastPosition);
        SupportCandidate chosen = preferred != null && isStableComparedTo(preferred, best) ? preferred : best;

        lastPosition = chosen.blockPos();
        lastSupportReference = new SupportReference(chosen.blockPos(),
                mc.player.getX() - (chosen.blockPos().getX() + 0.5),
                mc.player.getZ() - (chosen.blockPos().getZ() + 0.5));
        return lastSupportReference;
    }

    private static SupportCandidate createSupportCandidate(BlockPos pos, VoxelShape shape, Box playerBox) {
        double bestSurfaceDelta = Double.POSITIVE_INFINITY;
        double overlapArea = 0.0;

        for (Box localBox : shape.getBoundingBoxes()) {
            double minX = pos.getX() + localBox.minX;
            double maxX = pos.getX() + localBox.maxX;
            double minZ = pos.getZ() + localBox.minZ;
            double maxZ = pos.getZ() + localBox.maxZ;
            double maxY = pos.getY() + localBox.maxY;

            double overlapX = Math.min(playerBox.maxX, maxX) - Math.max(playerBox.minX, minX);
            double overlapZ = Math.min(playerBox.maxZ, maxZ) - Math.max(playerBox.minZ, minZ);
            if (overlapX <= 0.0 || overlapZ <= 0.0)
                continue;

            double surfaceDelta = Math.abs(playerBox.minY - maxY);
            double area = overlapX * overlapZ;
            if (surfaceDelta + SUPPORT_SURFACE_EPSILON < bestSurfaceDelta) {
                bestSurfaceDelta = surfaceDelta;
                overlapArea = area;
            } else if (Math.abs(surfaceDelta - bestSurfaceDelta) <= SUPPORT_SURFACE_EPSILON) {
                overlapArea += area;
            }
        }

        double dx = mc.player.getX() - (pos.getX() + 0.5);
        double dz = mc.player.getZ() - (pos.getZ() + 0.5);
        return new SupportCandidate(pos, overlapArea, bestSurfaceDelta, dx * dx + dz * dz);
    }

    private static int compareCandidates(SupportCandidate first, SupportCandidate second) {
        if (first.surfaceDelta() + SUPPORT_SURFACE_EPSILON < second.surfaceDelta()) return -1;
        if (second.surfaceDelta() + SUPPORT_SURFACE_EPSILON < first.surfaceDelta()) return 1;
        if (first.overlapArea() > second.overlapArea() + SUPPORT_OVERLAP_HYSTERESIS) return -1;
        if (first.overlapArea() + SUPPORT_OVERLAP_HYSTERESIS < second.overlapArea()) return 1;
        return Double.compare(first.horizontalDistanceToPlayerSqr(), second.horizontalDistanceToPlayerSqr());
    }

    private static boolean isStableComparedTo(SupportCandidate candidate, SupportCandidate best) {
        return candidate.surfaceDelta() <= best.surfaceDelta() + SUPPORT_SURFACE_EPSILON
                && candidate.overlapArea() + SUPPORT_OVERLAP_HYSTERESIS >= best.overlapArea();
    }

    /**
     * Records the player's offset from the edge at a confirmed placement, allowing
     * the predictor to learn how far ahead the next placement should be.
     */
    public static void trackPlacement(MovementLine line, Vec3d fallOffPoint, Vec3d playerPosition) {
        if (line == null || fallOffPoint == null || playerPosition == null) return;
        double angle = Math.atan2(line.direction().z, line.direction().x);
        Vec3d offset = rotateY(playerPosition.subtract(fallOffPoint), angle);
        LAST_PLACEMENT_OFFSETS.addLast(offset);
        while (LAST_PLACEMENT_OFFSETS.size() > MAX_PLACEMENT_OFFSETS) {
            LAST_PLACEMENT_OFFSETS.removeFirst();
        }
    }

    private static Vec3d getAveragePlacementOffset() {
        if (LAST_PLACEMENT_OFFSETS.isEmpty()) return null;
        Vec3d sum = Vec3d.ZERO;
        for (Vec3d offset : LAST_PLACEMENT_OFFSETS) sum = sum.add(offset);
        return sum.multiply(1.0 / LAST_PLACEMENT_OFFSETS.size());
    }

    private static Vec3d rotateY(Vec3d vector, double angle) {
        double cos = Math.cos(angle);
        double sin = Math.sin(angle);
        return new Vec3d(vector.x * cos + vector.z * sin, vector.y,
                vector.z * cos - vector.x * sin);
    }

    public static void trackPlacedBlock(BlockPos target) {
        if (target == null || target.equals(LAST_PLACED_BLOCKS.peekLast()))
            return;
        while (LAST_PLACED_BLOCKS.size() >= MAX_LAST_PLACE_BLOCKS)
            LAST_PLACED_BLOCKS.removeFirst();
        LAST_PLACED_BLOCKS.addLast(target.toImmutable());
    }

    public static SupportReference getCurrentSupportReference() {
        return lastSupportReference;
    }

    public static void reset() {
        LAST_PLACED_BLOCKS.clear();
        LAST_PLACEMENT_OFFSETS.clear();
        lastPosition = null;
        lastSupportReference = null;
        lastDirectionAngle = Float.NaN;
    }
}
