package justfatlard.conductive_copper;

import net.fabricmc.api.ModInitializer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import justfatlard.conductive_copper.integration.MixedSlabIntegration;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.WeatheringCopperCollection;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.redstone.Orientation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.ref.WeakReference;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.TimeUnit;

public class ConductiveCopper implements ModInitializer {
    public static final String MOD_ID = "conductive_copper";
    public static final int MAX_NETWORK_SIZE = 256;
    private static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    // A network over the limit is walked again on every read of it, so each kind of walk says so
    // at most once a minute rather than on every redstone tick.
    private static final OversizeWarning COPPER_TOO_BIG = new OversizeWarning("Copper");
    private static final OversizeWarning WIRE_TOO_BIG = new OversizeWarning("Wire");

    private static final class OversizeWarning {
        private static final long INTERVAL = TimeUnit.MINUTES.toNanos(1);
        private final String network;
        private long quietUntil = System.nanoTime();

        OversizeWarning(String network) {
            this.network = network;
        }

        void at(BlockPos pos) {
            long now = System.nanoTime();
            if (now - quietUntil < 0) return;
            quietUntil = now + INTERVAL;
            LOGGER.warn("{} network at {} exceeded {} blocks, signal may be incomplete (said at most once a minute)",
                network, pos, MAX_NETWORK_SIZE);
        }
    }

    // What a signal loses crossing each conductor. Copper pays for its oxidation; gold does not
    // oxidise and pays nothing.
    //
    // Weathering copper variants are not individual Blocks.* constants: they hang off
    // WeatheringCopperCollection<Block> via .weathering()/.waxed(), then
    // .unaffected()/.exposed()/.weathered()/.oxidized() on the resulting ByState<Block>.
    private static final Map<Block, Integer> RESISTANCE = new HashMap<>();
    private static final Set<Block> COPPER_BULBS = new HashSet<>();

    static {
        addFamily(Blocks.COPPER_BLOCK, false);
        addFamily(Blocks.CUT_COPPER, false);
        addFamily(Blocks.CHISELED_COPPER, false);
        addFamily(Blocks.COPPER_GRATE, false);
        addFamily(Blocks.CUT_COPPER_STAIRS, false);
        addFamily(Blocks.CUT_COPPER_SLAB, false);
        addFamily(Blocks.COPPER_BULB, true);

        RESISTANCE.put(Blocks.GOLD_BLOCK, 0);
    }

    /** Registers all eight weathering/waxed variants of a copper block family. */
    private static void addFamily(WeatheringCopperCollection<Block> family, boolean isBulb) {
        WeatheringCopperCollection.ByState<Block> unwaxed = family.weathering();
        WeatheringCopperCollection.ByState<Block> waxed = family.waxed();

        RESISTANCE.put(unwaxed.unaffected(), 0);
        RESISTANCE.put(waxed.unaffected(), 0);
        RESISTANCE.put(unwaxed.exposed(), 1);
        RESISTANCE.put(waxed.exposed(), 1);
        RESISTANCE.put(unwaxed.weathered(), 2);
        RESISTANCE.put(waxed.weathered(), 2);
        RESISTANCE.put(unwaxed.oxidized(), 3);
        RESISTANCE.put(waxed.oxidized(), 3);

        if (isBulb) {
            COPPER_BULBS.add(unwaxed.unaffected());
            COPPER_BULBS.add(unwaxed.exposed());
            COPPER_BULBS.add(unwaxed.weathered());
            COPPER_BULBS.add(unwaxed.oxidized());
            COPPER_BULBS.add(waxed.unaffected());
            COPPER_BULBS.add(waxed.exposed());
            COPPER_BULBS.add(waxed.weathered());
            COPPER_BULBS.add(waxed.oxidized());
        }
    }

    private static final Set<Block> CONDUCTORS = RESISTANCE.keySet();

    // Recursion guards, centralized here so the full defense system is visible in one place.
    // IS_PROPAGATING: prevents re-entrant copper network propagation (used by CopperBlockMixin)
    // IS_CHECKING_COPPER_POWER: prevents recursive getWeakRedstonePower calls (used by CopperPowerEmissionMixin)
    // CopperBulbs keeps its own per-position guard (different pattern).
    public static final ThreadLocal<Boolean> IS_PROPAGATING = ThreadLocal.withInitial(() -> false);
    public static final ThreadLocal<Boolean> IS_CHECKING_COPPER_POWER = ThreadLocal.withInitial(() -> false);

    // Signal cache: BlockPos -> int[6] (one slot per Direction ordinal), -1 = uncached.
    // Cleared on entry to and exit from every propagation cycle, and holds one world's answers
    // for one tick: a position means nothing without its dimension, and a read in a later tick
    // must see what changed since.
    private static final ThreadLocal<SignalCache> SIGNAL_CACHE =
        ThreadLocal.withInitial(SignalCache::new);

    private static final class SignalCache {
        final Map<BlockPos, int[]> slots = new HashMap<>();
        private WeakReference<Level> level = new WeakReference<>(null);
        private long tick;

        Map<BlockPos, int[]> scopedTo(Level world) {
            long now = world.getGameTime();
            if (level.get() != world || tick != now) {
                slots.clear();
                level = new WeakReference<>(world);
                tick = now;
            }
            return slots;
        }
    }

    /** Unknown blocks return Integer.MAX_VALUE (non-conductor). */
    public static int getResistance(Block block) {
        return RESISTANCE.getOrDefault(block, Integer.MAX_VALUE);
    }

    /**
     * What a signal loses crossing this block.
     *
     * <p>Sees through a mixed slab, and <b>must</b>, because this and {@link #isConductor}
     * are read as a pair: the walk asks whether a neighbour conducts and then immediately asks
     * what crossing it costs. Teaching only the first one left copper inside a mixed slab
     * conducting at a cost of {@code Integer.MAX_VALUE}, which the walk added to a running total
     * and overflowed into a negative - a path that got cheaper the further it went.
     *
     * <p><b>The cheapest half wins.</b> With one copper half the other is simply not in the
     * signal's way, so the copper's own oxidation is the whole answer. With two - a mixed slab can
     * hold any pair of the eight cut copper variants - they are two conductors sharing one block,
     * which is a parallel circuit: the current goes the better way, and an oxidised half beside a
     * clean one costs what the clean one costs. Taking the worse of the two, or averaging them,
     * would mean a block conducted worse for having more metal in it.
     */
    public static int getResistance(BlockState state) {
        Block block = state.getBlock();
        int direct = getResistance(block);
        if (direct != Integer.MAX_VALUE || !MixedSlabIntegration.mightBeMixedSlab(block)) return direct;

        int best = Integer.MAX_VALUE;
        for (Block half : MixedSlabIntegration.halvesOf(state)) {
            best = Math.min(best, getResistance(half));
        }
        return best;
    }

    /** The same question block-tip asks, seeing through a mixed slab as everything else does. */
    public static Integer resistanceOf(BlockState state) {
        int resistance = getResistance(state);
        return resistance == Integer.MAX_VALUE ? null : resistance;
    }

    public static boolean isConductor(Block block) {
        return CONDUCTORS.contains(block);
    }

    public static boolean isConductor(BlockState state) {
        Block block = state.getBlock();
        if (isConductor(block)) return true;
        if (!MixedSlabIntegration.mightBeMixedSlab(block)) return false;

        // A cut copper slab built into a mixed slab is still copper and still touching its
        // neighbours; only its block identity changed. One copper half is enough - the metal is
        // there, and asking for both would make a copper-and-oak step a wall the signal dies at.
        for (Block half : MixedSlabIntegration.halvesOf(state)) {
            if (isConductor(half)) return true;
        }
        return false;
    }

    /**
     * Whether this block carries a signal across its face on the {@code face} side.
     *
     * <p>Every conductor is metal all the way through except a mixed slab, which is two materials
     * stacked: its top face is all top half, its bottom face all bottom half, and each side is
     * half of each. So copper under stone conducts down and sideways but not up - dust or a lever
     * on the stone is on stone, not on copper.
     */
    public static boolean isConductor(BlockState state, Direction face) {
        Block block = state.getBlock();
        if (isConductor(block)) return true;
        if (!MixedSlabIntegration.mightBeMixedSlab(block)) return false;

        List<Block> halves = MixedSlabIntegration.halvesOf(state);
        if (halves.size() != 2) return false;

        boolean bottom = isConductor(halves.get(0));
        boolean top = isConductor(halves.get(1));
        return switch (face) {
            case UP -> top;
            case DOWN -> bottom;
            default -> top || bottom;
        };
    }

    /**
     * Whether telling this block a neighbour changed can do anything: its class, or one between it
     * and {@link BlockBehaviour}, answers {@code neighborChanged}. Stone, air, planks and the rest
     * of what surrounds copper inherit the empty default, and a network wakes only what listens.
     */
    public static boolean reactsToNeighbours(BlockState state) {
        return REACTS_TO_NEIGHBOURS.get(state.getBlock().getClass());
    }

    private static final Class<?>[] NEIGHBOR_CHANGED = {
        BlockState.class, Level.class, BlockPos.class, Block.class, Orientation.class, boolean.class
    };

    // If the method cannot be found under this name on BlockBehaviour itself, nothing can be told
    // apart, and every block counts as listening - waking too much rather than too little.
    private static final boolean CAN_TELL_LISTENERS = declaresNeighborChanged(BlockBehaviour.class);

    private static final ClassValue<Boolean> REACTS_TO_NEIGHBOURS = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            if (!CAN_TELL_LISTENERS) return true;
            for (Class<?> c = type; c != null && c != BlockBehaviour.class; c = c.getSuperclass()) {
                if (declaresNeighborChanged(c)) return true;
            }
            return false;
        }
    };

    private static boolean declaresNeighborChanged(Class<?> type) {
        try {
            type.getDeclaredMethod("neighborChanged", NEIGHBOR_CHANGED);
            return true;
        } catch (NoSuchMethodException e) {
            return false;
        }
    }

    public static boolean isCopperBulb(Block block) {
        return COPPER_BULBS.contains(block);
    }

    public static void clearSignalCache() {
        SIGNAL_CACHE.get().slots.clear();
    }

    @Override
    public void onInitialize() {
        if (net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("block-tip")) {
            justfatlard.conductive_copper.integration.CopperTipRegistration.register();
        }

		// Guarded class load: SignalQuestRegistration names village-quests types
		// directly, so it must not be touched when that mod is absent.
		if (net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("village-quests-justfatlard")) {
			justfatlard.conductive_copper.integration.SignalQuestRegistration.register();
		}

        LOGGER.info("Conductive Copper loaded!");
    }

    private static class CopperNode implements Comparable<CopperNode> {
        final BlockPos pos;
        final int resistance;

        CopperNode(BlockPos pos, int resistance) {
            this.pos = pos;
            this.resistance = resistance;
        }

        @Override
        public int compareTo(CopperNode other) {
            return Integer.compare(this.resistance, other.resistance);
        }
    }

    /**
     * Dijkstra over the copper network for minimum-resistance paths.
     * Final signal = source_power - accumulated_resistance.
     */
    public static int getSignalThroughCopper(Level world, BlockPos copperPos, Direction fromDirection) {
        Map<BlockPos, int[]> cache = SIGNAL_CACHE.get().scopedTo(world);
        int[] cached = cache.get(copperPos);
        if (cached != null && cached[fromDirection.ordinal()] >= 0) {
            return cached[fromDirection.ordinal()];
        }

        int signal = walk(world, copperPos, fromDirection);
        storeInCache(cache, copperPos, fromDirection, signal);
        return signal;
    }

    /**
     * What the network is carrying at this block, asked by nobody in particular.
     *
     * <p>The redstone path always asks on behalf of a neighbour, and leaves that neighbour out so
     * it cannot be read as its own source. A player looking at the block has no such seat, so
     * every side counts. The signal cache keeps a slot per side asked from, and this asks from
     * none, so it stays out of it, and raises the same re-entry guard the emission mixin does.
     */
    public static int signalAt(Level world, BlockPos pos) {
        if (IS_CHECKING_COPPER_POWER.get()) return 0;

        try {
            IS_CHECKING_COPPER_POWER.set(true);
            return walk(world, pos, null);
        } finally {
            IS_CHECKING_COPPER_POWER.set(false);
        }
    }

    /** @param fromDirection the querying neighbour's side, skipped at the start block; null skips nothing */
    private static int walk(Level world, BlockPos copperPos, Direction fromDirection) {
        Map<BlockPos, Integer> minResistance = new HashMap<>();
        Map<BlockPos, Integer> tracedWires = new HashMap<>();
        PriorityQueue<CopperNode> toVisit = new PriorityQueue<>();
        int maxSignal = 0;
        boolean truncated = false;

        BlockState startState = world.getBlockState(copperPos);
        int startResistance = getResistance(startState);
        toVisit.add(new CopperNode(copperPos, startResistance));
        minResistance.put(copperPos, startResistance);

        while (!toVisit.isEmpty()) {
            CopperNode node = toVisit.poll();
            BlockPos current = node.pos;
            int currentResistance = node.resistance;

            if (currentResistance > minResistance.getOrDefault(current, Integer.MAX_VALUE)) {
                continue;
            }

            // Dead path: no source produces > 15, so this path can't yield positive signal
            if (currentResistance > 15) {
                continue;
            }

            BlockState currentState = world.getBlockState(current);

            for (Direction dir : Direction.values()) {
                // A face this block does not conduct across neither passes the signal on nor
                // takes one in: the stone top of a copper-and-stone mixed slab.
                if (!isConductor(currentState, dir)) continue;

                BlockPos neighborPos = current.relative(dir);
                BlockState neighborState = world.getBlockState(neighborPos);

                if (isConductor(neighborState, dir.getOpposite())) {
                    if (minResistance.size() >= MAX_NETWORK_SIZE) {
                        truncated = true;
                        continue;
                    }

                    int crossing = getResistance(neighborState);
                    // Belt and braces against the pair disagreeing again: anything that says it
                    // conducts but cannot price the crossing is dropped rather than added to a
                    // running total, where MAX_VALUE would wrap the sum negative and make the
                    // path look free.
                    if (crossing == Integer.MAX_VALUE) continue;

                    int neighborResistance = currentResistance + crossing;

                    if (neighborResistance < minResistance.getOrDefault(neighborPos, Integer.MAX_VALUE)) {
                        minResistance.put(neighborPos, neighborResistance);
                        toVisit.add(new CopperNode(neighborPos, neighborResistance));
                    }
                } else {
                    // Skip the direction we entered from to prevent the querying block
                    // from being read as its own power source. The deeper protection
                    // against copper-wire-copper feedback loops lives in
                    // traceWireNetworkPower, which skips copper blocks entirely.
                    if (current.equals(copperPos) && dir == fromDirection) {
                        continue;
                    }

                    int power = 0;

                    if (neighborState.getBlock() == Blocks.REDSTONE_WIRE) {
                        power = traceWireNetworkPower(world, neighborPos, tracedWires);
                    } else {
                        int weakPower = neighborState.getSignal(world, neighborPos, dir);
                        int strongPower = neighborState.getDirectSignal(world, neighborPos, dir);
                        power = Math.max(weakPower, strongPower);
                        if (neighborState.isRedstoneConductor(world, neighborPos)) {
                            power = Math.max(power, world.getDirectSignalTo(neighborPos));
                        }
                    }

                    if (power > 0) {
                        int effectivePower = Math.max(0, power - currentResistance);
                        maxSignal = Math.max(maxSignal, effectivePower);

                        if (maxSignal >= 15) {
                            return maxSignal;
                        }
                    }
                }
            }
        }

        if (truncated) {
            COPPER_TOO_BIG.at(copperPos);
        }
        return maxSignal;
    }

    private static void storeInCache(Map<BlockPos, int[]> cache, BlockPos pos, Direction dir, int value) {
        int[] slots = cache.computeIfAbsent(pos, k -> new int[]{-1, -1, -1, -1, -1, -1});
        slots[dir.ordinal()] = value;
    }

    /**
     * Trace through a wire network to find original power sources (levers, repeaters, etc.)
     * This avoids using copper-boosted power values by following wires back to their source.
     *
     * @param traced wire networks this walk has already traced to the end. A trace that empties
     *               its queue has seen the whole connected wire network, which every one of its
     *               wires would trace to the same answer, so it is recorded for all of them. One
     *               cut short, by the size limit or by finding full power, is not.
     */
    private static int traceWireNetworkPower(Level world, BlockPos wirePos, Map<BlockPos, Integer> traced) {
        Integer known = traced.get(wirePos);
        if (known != null) return known;

        Set<BlockPos> visitedWires = new HashSet<>();
        Queue<BlockPos> wiresToCheck = new ArrayDeque<>();
        int maxPower = 0;

        wiresToCheck.add(wirePos);
        visitedWires.add(wirePos);

        while (!wiresToCheck.isEmpty()) {
            if (visitedWires.size() >= MAX_NETWORK_SIZE) {
                WIRE_TOO_BIG.at(wirePos);
                return maxPower;
            }

            BlockPos currentWire = wiresToCheck.poll();

            for (Direction dir : Direction.values()) {
                BlockPos adjacentPos = currentWire.relative(dir);

                if (visitedWires.contains(adjacentPos)) {
                    continue;
                }

                BlockState adjacentState = world.getBlockState(adjacentPos);

                if (isConductor(adjacentState, dir.getOpposite())) {
                    continue;
                }

                if (adjacentState.getBlock() == Blocks.REDSTONE_WIRE) {
                    visitedWires.add(adjacentPos);
                    wiresToCheck.add(adjacentPos);
                } else {
                    int srcPower = adjacentState.getSignal(world, adjacentPos, dir);
                    srcPower = Math.max(srcPower, adjacentState.getDirectSignal(world, adjacentPos, dir));
                    if (adjacentState.isRedstoneConductor(world, adjacentPos)) {
                        srcPower = Math.max(srcPower, world.getDirectSignalTo(adjacentPos));
                    }
                    maxPower = Math.max(maxPower, srcPower);

                    if (maxPower >= 15) {
                        return maxPower;
                    }
                }
            }
        }

        for (BlockPos wire : visitedWires) {
            traced.put(wire, maxPower);
        }
        return maxPower;
    }
}
