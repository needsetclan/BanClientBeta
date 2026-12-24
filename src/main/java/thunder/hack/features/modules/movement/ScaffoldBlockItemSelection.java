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
 * LiquidBounce is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with LiquidBounce. If not, see <https://www.gnu.org/licenses/>.
 */
package thunder.hack.features.modules.movement;

import net.minecraft.block.Block;
import net.minecraft.block.BlockEntityProvider;
import net.minecraft.block.SideShapeType;
import net.minecraft.block.Blocks;
import net.minecraft.block.FallingBlock;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import thunder.hack.features.modules.Module;

/**
 * BanClient/Fabric adapter for LiquidBounce's ScaffoldBlockItemSelection.
 *
 * Selection is deliberately split into validity and preference: valid but
 * awkward blocks remain a fallback when the inventory has no better option.
 */
final class ScaffoldBlockItemSelection {
    private ScaffoldBlockItemSelection() {
    }

    static boolean isValid(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !(stack.getItem() instanceof BlockItem blockItem))
            return false;

        Block block = blockItem.getBlock();
        if (block instanceof FallingBlock)
            return false;

        if (block == Blocks.TNT || block == Blocks.COBWEB || block == Blocks.NETHER_PORTAL)
            return false;

        return !block.getDefaultState().isReplaceable()
                && block.getDefaultState().isSideSolid(Module.mc.world, BlockPos.ORIGIN, Direction.UP, SideShapeType.CENTER);
    }

    static boolean isUnfavourable(ItemStack stack) {
        if (!(stack.getItem() instanceof BlockItem blockItem))
            return true;

        Block block = blockItem.getBlock();
        return block instanceof BlockEntityProvider
                || block.getSlipperiness() > 0.6F
                || block.getVelocityMultiplier() < 1.0F
                || block.getJumpVelocityMultiplier() < 1.0F
                || !block.getDefaultState().isFullCube(Module.mc.world, BlockPos.ORIGIN)
                || block == Blocks.CRAFTING_TABLE
                || block == Blocks.JIGSAW
                || block == Blocks.SMITHING_TABLE
                || block == Blocks.FLETCHING_TABLE
                || block == Blocks.ENCHANTING_TABLE
                || block == Blocks.CAULDRON
                || block == Blocks.MAGMA_BLOCK;
    }
}
