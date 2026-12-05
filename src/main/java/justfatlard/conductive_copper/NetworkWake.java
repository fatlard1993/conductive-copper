package justfatlard.conductive_copper;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Queue;
import java.util.Set;

/**
 * Telling everything touching a copper network that it may have changed: every block beside it
 * that listens for a neighbour update, unless the network is already known to carry nothing (see
 * QuietNetworks).
 *
 * <p>A change in the copper itself counts as much as one beside it. A block of copper mined,
 * placed, weathered or scraped changes what the whole line carries, not just what its own
 * neighbours read.
 */
public final class NetworkWake {
    private NetworkWake() {}

    /** A block beside the conductor at {@code pos} changed. */
    public static void wake(Level world, BlockPos pos) {
        if (world.isClientSide() || ConductiveCopper.IS_PROPAGATING.get()) {
            return;
        }

        try {
            ConductiveCopper.IS_PROPAGATING.set(true);
            ConductiveCopper.clearSignalCache();
            if (!QuietNetworks.stillQuiet(world, pos)) {
                propagateUpdates(world, pos);
            }
        } finally {
            ConductiveCopper.clearSignalCache();
            ConductiveCopper.IS_PROPAGATING.set(false);
        }
    }

    private static void propagateUpdates(Level world, BlockPos startPos) {
        Set<BlockPos> visitedCopper = new HashSet<>();
        Set<BlockPos> neighborsToUpdate = new HashSet<>();
        Queue<BlockPos> toVisit = new ArrayDeque<>();
        boolean powered = false;
        boolean whole = true;

        toVisit.add(startPos);
        visitedCopper.add(startPos);

        while (!toVisit.isEmpty()) {
            if (visitedCopper.size() >= ConductiveCopper.MAX_NETWORK_SIZE) {
                whole = false;
                break;
            }

            BlockPos current = toVisit.poll();
            BlockState currentState = world.getBlockState(current);
            powered |= ConductiveCopper.carriesSource(currentState);

            for (Direction dir : Direction.values()) {
                if (!ConductiveCopper.isConductor(currentState, dir)) continue;

                BlockPos neighborPos = current.relative(dir);

                if (visitedCopper.contains(neighborPos)) {
                    continue;
                }

                // Past the edge of what is loaded the network is not seen, so it is not known
                // quiet either; the chunk is never loaded to find out.
                if (!ConductiveCopper.loaded(world, neighborPos)) {
                    whole = false;
                    continue;
                }

                BlockState neighborState = world.getBlockState(neighborPos);

                if (ConductiveCopper.isConductor(neighborState, dir.getOpposite())) {
                    if (!ConductiveCopper.touches(currentState, neighborState, dir)) continue;

                    visitedCopper.add(neighborPos);
                    toVisit.add(neighborPos);

                    if (ConductiveCopper.isCopperBulb(neighborState.getBlock())) {
                        neighborsToUpdate.add(neighborPos);
                    }
                } else {
                    // Every non-copper neighbour is collected, listening or not, and the ones
                    // that do not listen are passed over only below: the order the rest are told
                    // in follows this set's iteration, which hangs on everything in it.
                    neighborsToUpdate.add(neighborPos);
                    powered |= QuietNetworks.feeds(world, neighborPos, neighborState);
                }
            }
        }

        BlockState startState = world.getBlockState(startPos);
        if (ConductiveCopper.isCopperBulb(startState.getBlock())) {
            neighborsToUpdate.add(startPos);
        }

        for (BlockPos updatePos : neighborsToUpdate) {
            BlockState updateState = world.getBlockState(updatePos);
            if (ConductiveCopper.isCopperBulb(updateState.getBlock())) {
                CopperBulbs.answer(world, updatePos);
            } else if (ConductiveCopper.reactsToNeighbours(updateState)) {
                world.neighborChanged(updatePos, Blocks.COPPER_BLOCK.weathering().unaffected(), null);
            }
        }

        QuietNetworks.walked(world, visitedCopper, whole && !powered);
    }
}
