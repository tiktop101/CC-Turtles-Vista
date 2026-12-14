package com.tom.visturtle;

import net.mehvahdjukaar.vista.common.view_finder.ViewFinderBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

public class TurtleViewFinder extends ViewFinderBlockEntity {
    private volatile BlockPos turtlePos;

    public TurtleViewFinder(BlockPos pos, BlockState state) {
        super(pos, state);
        this.turtlePos = pos;
    }

    @Override
    public BlockPos getBlockPos() {
        return turtlePos;
    }

    public void setTurtlePos(BlockPos pos) {
        this.turtlePos = pos;
    }
}
