package justfatlard.conductive_copper;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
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

    /**
     * A block beside the conductor at {@code pos} changed.
     *
     * @return every conductor whose neighbours were told, none if the line was let be
     */
    public static Set<BlockPos> wake(Level world, BlockPos pos) {
        if (world.isClientSide() || ConductiveCopper.IS_PROPAGATING.get()) {
            return Set.of();
        }

        try {
            ConductiveCopper.IS_PROPAGATING.set(true);
            ConductiveCopper.clearSignalCache();
            return QuietNetworks.stillQuiet(world, pos) ? Set.of() : propagateUpdates(world, pos);
        } finally {
            ConductiveCopper.clearSignalCache();
            ConductiveCopper.IS_PROPAGATING.set(false);
        }
    }

    /**
     * Water is walked only as far as a signal could cross it: until what the water since the last
     * metal costs has eaten a whole signal. Past that nothing a change here could reach is waiting,
     * and a copper line on a beach would otherwise walk the ocean, every time kelp grew beside it.
     */
    private static int waterCost(Level world, BlockPos pos, BlockState state) {
        return ConductiveCopper.isSoft(state) ? ConductiveCopper.getResistance(world, pos, state) : 0;
    }

    private static Set<BlockPos> propagateUpdates(Level world, BlockPos startPos) {
        Map<BlockPos, Integer> waterRun = new HashMap<>();
        Set<BlockPos> neighborsToUpdate = new HashSet<>();
        Queue<BlockPos> toVisit = new ArrayDeque<>();
        Set<BlockPos> told = new HashSet<>();
        boolean powered = false;
        // Powered counts a lever standing off, which could yet come on; fed only what gives a signal now.
        boolean fed = false;
        boolean whole = true;

        toVisit.add(startPos);
        waterRun.put(startPos, waterCost(world, startPos, world.getBlockState(startPos)));

        while (!toVisit.isEmpty()) {
            if (waterRun.size() >= ConductiveCopper.MAX_NETWORK_SIZE) {
                whole = false;
                break;
            }

            BlockPos current = toVisit.poll();
            told.add(current);
            BlockState currentState = world.getBlockState(current);
            int run = waterRun.get(current);
            boolean own = ConductiveCopper.carriesSource(currentState) || Pulses.at(world, current) > 0 || Capacitors.at(world, current) > 0 || Cells.at(world, current) > 0 || RubbedSulfur.at(world, current) > 0 || Thermostats.at(world, current) > 0 || QuartzGates.at(world, current) > 0 || Coils.at(world, current) > 0 || Thermocouples.at(world, current, currentState) > 0;
            powered |= own;
            fed |= own;

            for (Direction dir : Direction.values()) {
                if (!ConductiveCopper.isConductor(currentState, dir)) continue;

                BlockPos neighborPos = current.relative(dir);

                Integer seen = waterRun.get(neighborPos);
                if (seen != null && seen <= run) {
                    continue;
                }

                // Past the edge of what is loaded the network is not seen, so it is not known
                // quiet either; the chunk is never loaded to find out.
                if (!ConductiveCopper.loaded(world, neighborPos)) {
                    whole = false;
                    continue;
                }

                BlockState neighborState = world.getBlockState(neighborPos);

                if (justfatlard.conductive_copper.integration.Miniatures.is(neighborState)) {
                    // Through a miniature to the lines its copper joins this one to.
                    for (justfatlard.conductive_copper.integration.Miniatures.Exit exit : justfatlard.conductive_copper.integration.Miniatures.joined(world, neighborPos, dir.getOpposite())) {
                        if (!ConductiveCopper.loaded(world, exit.beyond())) {
                            whole = false;
                            continue;
                        }
                        BlockState beyondState = world.getBlockState(exit.beyond());
                        if (!ConductiveCopper.isConductor(beyondState, exit.face().getOpposite())) continue;
                        int beyondRun = ConductiveCopper.isSoft(beyondState) ? waterCost(world, exit.beyond(), beyondState) : 0;
                        Integer had = waterRun.get(exit.beyond());
                        if (beyondRun >= 15 || (had != null && had <= beyondRun)) continue;
                        waterRun.put(exit.beyond(), beyondRun);
                        toVisit.add(exit.beyond());
                        if (listens(beyondState)) neighborsToUpdate.add(exit.beyond());
                    }
                    boolean through = QuietNetworks.feeds(world, neighborPos, neighborState)
                        || justfatlard.conductive_copper.integration.Miniatures.sourceAt(world, neighborPos, dir.getOpposite()) > 0;
                    powered |= through;
                    fed |= through;
                    continue;
                }

                if (ConductiveCopper.isConductor(neighborState, dir.getOpposite())) {
                    if (!ConductiveCopper.touches(currentState, neighborState, dir)) continue;

                    int nextRun = ConductiveCopper.isSoft(neighborState) ? run + waterCost(world, neighborPos, neighborState) : 0;
                    if (nextRun >= 15) {
                        // Not whole: a source out in the water could still reach back in here.
                        whole = false;
                        continue;
                    }
                    if (seen != null && seen <= nextRun) continue;
                    // Reached again by a shorter swim: walked again, since it now reaches further.
                    waterRun.put(neighborPos, nextRun);
                    toVisit.add(neighborPos);

                    if (listens(neighborState)) {
                        neighborsToUpdate.add(neighborPos);
                    }
                } else {
                    // Every non-copper neighbour is collected, listening or not, and the ones
                    // that do not listen are passed over only below: the order the rest are told
                    // in follows this set's iteration, which hangs on everything in it.
                    neighborsToUpdate.add(neighborPos);
                    boolean feeds = QuietNetworks.feeds(world, neighborPos, neighborState);
                    powered |= feeds;
                    fed |= feeds && QuietNetworks.gives(world, neighborPos, neighborState, dir);
                }
            }
        }

        BlockState startState = world.getBlockState(startPos);
        if (listens(startState)) {
            neighborsToUpdate.add(startPos);
        }

        for (BlockPos updatePos : neighborsToUpdate) {
            BlockState updateState = world.getBlockState(updatePos);
            if (ConductiveCopper.isCopperBulb(updateState.getBlock())) {
                // An unpowered bulb has nothing to hear from a line nothing feeds, and asking walks the line again for each.
                if (fed || updateState.getValue(BlockStateProperties.POWERED)) CopperBulbs.answer(world, updatePos);
            } else if (updateState.getBlock() instanceof justfatlard.conductive_copper.block.Filament) {
                justfatlard.conductive_copper.block.Filament.refresh(updateState, world, updatePos);
            } else if (ConductiveCopper.reactsToNeighbours(updateState)) {
                world.neighborChanged(updatePos, Blocks.COPPER_BLOCK.weathering().unaffected(), null);
            }
        }

        Set<BlockPos> water = new HashSet<>();
        for (BlockPos pos : waterRun.keySet()) {
            BlockState state = world.getBlockState(pos);
            if (ConductiveCopper.isWater(state)) water.add(pos);
        }
        // The water standing on the metal may be due to start bubbling, or to stop.
        BubbleColumns.refresh(world, waterRun.keySet(), fed, whole);
        LiveWater.walked(world, water, powered);

        QuietNetworks.walked(world, waterRun.keySet(), whole && !powered);
        return told;
    }

    /** A conductor that shows what reaches it, and so is told when its line changes. */
    private static boolean listens(BlockState state) {
        return ConductiveCopper.isCopperBulb(state.getBlock()) || state.getBlock() instanceof justfatlard.conductive_copper.block.Filament;
    }
}
