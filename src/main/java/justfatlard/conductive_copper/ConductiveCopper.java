package justfatlard.conductive_copper;

import net.fabricmc.api.ModInitializer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BiomeTags;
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

    /** The strongest signal redstone knows, and the most any block outside the metal is ever handed: {@link Dissipation} spends the rest as heat. */
    public static final int REDSTONE_MAX = 15;

    /**
     * The strongest signal metal carries, past anything redstone makes: only lightning reaches it, and a
     * coil's induced spike up to {@link Coils#ceiling} for its turns ({@link Overdrive}). It never leaves
     * the metal: what redstone reads off copper is clamped to {@link #REDSTONE_MAX}.
     */
    public static final int METAL_MAX = 31;

    /** The weakest signal that shocks: one past redstone, so a line can lose some and still bite. */
    public static final int SHOCKS = REDSTONE_MAX + 1;

    /** A strength as Block Tip shows it: out of redstone's 15, or past it, out of the metal's 31. */
    public static String shown(int strength) {
        return strength <= REDSTONE_MAX ? strength + "/" + REDSTONE_MAX : strength + "/" + METAL_MAX + " high voltage";
    }

    /**
     * What iron costs a block: five of it eat a lever's whole signal. The powered, detector and
     * activator rails are left out: they are redstone components in their own right, and a rail
     * that carried the line would stop reading it.
     */
    public static final int IRON = 3;

    // What a signal loses crossing each conductor. Copper pays for its oxidation; gold does not
    // oxidise and pays nothing; iron is cheap and pays as much as copper at its worst.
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
        addFamily(Blocks.COPPER_BARS, false);
        addFamily(Blocks.COPPER_CHAIN, false);
        addFamily(Blocks.LIGHTNING_ROD, false);

        RESISTANCE.put(Blocks.GOLD_BLOCK, 0);

        RESISTANCE.put(Blocks.IRON_BARS, IRON);
        RESISTANCE.put(Blocks.IRON_CHAIN, IRON);
        RESISTANCE.put(Blocks.RAIL, IRON);

        // Heat crosses iron in every form, the iron block too, which carries no signal.
        for (Block iron : List.of(Blocks.IRON_BARS, Blocks.IRON_CHAIN, Blocks.RAIL, Blocks.IRON_BLOCK)) {
            Heat.conducts(iron, IRON);
        }
    }

    /**
     * What water costs a block, by how much is dissolved in it. Fresh water is nearly pure and
     * crosses three blocks; the ocean's salt carries four; water touching potent sulfur is an acid
     * and carries seven. Flowing water is the thinnest of all, crossing two, which is still enough
     * to close a gap it floods into. Ice is not water and carries nothing.
     */
    public static final int SULFUR_WATER = 2;
    public static final int SEA_WATER = 3;
    public static final int FRESH_WATER = 4;
    public static final int FLOWING_WATER = 5;

    /** Mud carries a signal a little worse than fresh water, clay worse again; fired, as terracotta, not at all. */
    public static final int MUD = 5;
    public static final int CLAY = 6;
    /** A block of coal: a carbon resistor, steady where copper weathers. */
    public static final int CARBON = 2;

    private static final java.util.Set<Block> SOFT = java.util.Set.of(Blocks.WET_SPONGE, Blocks.MUD, Blocks.CLAY);

    /** Water, or something wet or earthy that carries a signal as water does: bounded the same way when woken. */
    public static boolean isSoft(BlockState state) {
        return isWater(state) || SOFT.contains(state.getBlock());
    }

    /** Registers a conductor that is not one of the game's own, such as this mod's slabs. */
    public static void addConductor(Block block, int resistance) {
        RESISTANCE.put(block, resistance);
    }

    /** Registers all eight weathering/waxed variants of a copper block family. */
    private static void addFamily(WeatheringCopperCollection<Block> family, boolean isBulb) {
        WeatheringCopperCollection.ByState<Block> unwaxed = family.weathering();
        WeatheringCopperCollection.ByState<Block> waxed = family.waxed();

        for (Block copper : List.of(unwaxed.unaffected(), unwaxed.exposed(), unwaxed.weathered(), unwaxed.oxidized(),
                waxed.unaffected(), waxed.exposed(), waxed.weathered(), waxed.oxidized())) {
            Heat.conducts(copper, Heat.COPPER_LOSS);
        }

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
        if (isWater(state)) return isFlowing(state) ? FLOWING_WATER : FRESH_WATER;
        int direct = getResistance(block);
        if (direct != Integer.MAX_VALUE || !MixedSlabIntegration.mightBeMixedSlab(block)) return direct;

        int best = Integer.MAX_VALUE;
        for (Block half : MixedSlabIntegration.halvesOf(state)) {
            best = Math.min(best, getResistance(half));
        }
        return best;
    }

    /**
     * What crossing this block costs where it stands: water is priced by what is in it, which
     * only its place can say. Everything else costs what its state costs.
     */
    public static int getResistance(Level world, BlockPos pos, BlockState state) {
        if (!isWater(state) || isFlowing(state)) {
            int resistance = getResistance(state);
            if (resistance == Integer.MAX_VALUE || !Heat.carries(state)) return resistance;
            return Heat.adjust(resistance, Heat.at(world, pos));
        }
        for (Direction dir : Direction.values()) {
            BlockPos beside = pos.relative(dir);
            if (loaded(world, beside) && world.getBlockState(beside).is(Blocks.POTENT_SULFUR)) return SULFUR_WATER;
        }
        return world.getBiome(pos).is(BiomeTags.IS_OCEAN) ? SEA_WATER : FRESH_WATER;
    }

    /** The same question block-tip asks, seeing through a mixed slab as everything else does. */
    public static Integer resistanceOf(Level world, BlockPos pos, BlockState state) {
        int resistance = getResistance(world, pos, state);
        return resistance == Integer.MAX_VALUE ? null : resistance;
    }

    public static boolean isConductor(Block block) {
        return CONDUCTORS.contains(block);
    }

    /**
     * Water standing in a block of its own carries a signal, still or flowing, and so does a bubble
     * column, which is water moving. Water held by a block that does not conduct, such as a
     * waterlogged stone stair, does not. Water held by a conductor is that conductor's: it costs
     * what the metal costs, and joins it to the water around it.
     */
    public static boolean isWater(BlockState state) {
        Block block = state.getBlock();
        return block == Blocks.WATER || block == Blocks.BUBBLE_COLUMN;
    }

    private static boolean isFlowing(BlockState state) {
        return !state.getFluidState().isSource();
    }

    private static boolean holdsWater(BlockState state) {
        return state.getFluidState().isSource() && !isWater(state);
    }

    public static boolean isConductor(BlockState state) {
        Block block = state.getBlock();
        if (isConductor(block)) return true;
        if (isWater(state)) return true;
        if (!MixedSlabIntegration.mightBeMixedSlab(block)) return false;

        // A cut copper slab built into a mixed slab is still copper and still touching its
        // neighbours; only its block identity changed. One copper half is enough - the metal is
        // there, and asking for both would make a copper-and-oak step a wall the signal dies at.
        for (Block half : MixedSlabIntegration.halvesOf(state)) {
            if (isConductor(half)) return true;
        }
        return false;
    }

    // Where a conductor's copper is, as eighths of its block: bit (x | y << 1 | z << 2), each axis
    // 0 for the low half and 1 for the high. A full block is all eight; a bottom slab the four
    // with y = 0; a stair its slab plus the eighths its step fills.
    private static final int FULL = 0xFF;
    private static final int LOWER = 0x33;
    private static final int UPPER = 0xCC;

    private static final Map<BlockState, Integer> SHAPED = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * Which eighths of this block are copper, or 0 for a block that is not a conductor.
     *
     * <p>Read off the block's own collision shape rather than its properties, so a stair's corner
     * shapes and anything else copper is cut into come out right without a case for each. A mixed
     * slab is the exception: its shape is a full cube of two materials, so it is asked which of
     * its halves are copper.
     */
    public static int copperEighths(BlockState state) {
        Block block = state.getBlock();
        if (isConductor(block)) {
            // The water in a waterlogged slab or stair fills the rest of the block, and conducts.
            if (holdsWater(state)) return FULL;
            return SHAPED.computeIfAbsent(state, ConductiveCopper::eighthsOfShape);
        }
        if (isWater(state)) return FULL;
        if (!MixedSlabIntegration.mightBeMixedSlab(block)) return 0;

        List<Block> halves = MixedSlabIntegration.halvesOf(state);
        if (halves.size() != 2) return 0;
        return (isConductor(halves.get(0)) ? LOWER : 0) | (isConductor(halves.get(1)) ? UPPER : 0);
    }

    private static int eighthsOfShape(BlockState state) {
        java.util.List<net.minecraft.world.phys.AABB> boxes =
            state.getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO).toAabbs();
        int eighths = 0;
        for (int i = 0; i < 8; i++) {
            double x = (i & 1) == 0 ? 0.25 : 0.75;
            double y = (i & 2) == 0 ? 0.25 : 0.75;
            double z = (i & 4) == 0 ? 0.25 : 0.75;
            for (net.minecraft.world.phys.AABB box : boxes) {
                if (box.contains(x, y, z)) {
                    eighths |= 1 << i;
                    break;
                }
            }
        }
        // A conductor with no collision at all is still copper; count it whole rather than dead.
        return eighths == 0 ? FULL : eighths;
    }

    /**
     * The copper showing on one face, as the four quarters of that face: which of the eighths
     * touching it are copper, flattened onto the face.
     */
    private static int faceQuarters(int eighths, Direction face) {
        int axis = face.getAxis().ordinal();   // X 0, Y 1, Z 2: the bit each eighth keeps it in
        int side = face.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1 : 0;
        int quarters = 0;
        for (int i = 0; i < 8; i++) {
            if ((eighths & (1 << i)) == 0 || ((i >> axis) & 1) != side) continue;
            // The two bits that are not this face's axis, in axis order, name the quarter.
            int quarter = 0, bit = 0;
            for (int a = 0; a < 3; a++) {
                if (a == axis) continue;
                quarter |= ((i >> a) & 1) << bit++;
            }
            quarters |= 1 << quarter;
        }
        return quarters;
    }

    /**
     * Whether this block has copper on its face on the {@code face} side: whether anything there
     * can feed it or read it.
     *
     * <p>A slab's empty half is air or water, and a mixed slab's other half is its own material,
     * so copper under stone or under nothing conducts down and sideways but not up.
     */
    public static boolean isConductor(BlockState state, Direction face) {
        if (isRod(state)) return face.getAxis() == tip(state).getAxis();
        if (state.getBlock() instanceof justfatlard.conductive_copper.block.Filament) return justfatlard.conductive_copper.block.Filament.conductsOn(state, face);
        return faceQuarters(copperEighths(state), face) != 0;
    }

    /**
     * A lightning rod in a copper run is a diode: it touches the line only at its two ends, and a
     * signal crosses it only from the end it stands on to the end it points to. The walk runs from
     * the reader back toward the sources, so it may step into a rod only from beyond its tip and
     * leave it only through its base.
     */
    public static boolean isRod(BlockState state) {
        return state.getBlock() instanceof net.minecraft.world.level.block.LightningRodBlock;
    }

    public static Direction tip(BlockState state) {
        return state.getValue(net.minecraft.world.level.block.DirectionalBlock.FACING);
    }

    /** Whether the walk, at a block in {@code here}, may step {@code dir} onto {@code there}. */
    public static boolean diodeAllows(BlockState here, BlockState there, Direction dir) {
        if (isRod(here) && dir != tip(here).getOpposite()) return false;
        return !isRod(there) || dir == tip(there).getOpposite();
    }

    /** Whether this conductor gives its line's signal to what is beside it on this face: a rod only at its tip. */
    public static boolean emitsOn(BlockState state, Direction face) {
        if (isRod(state)) return face == tip(state);
        return isConductor(state, face);
    }

    /**
     * Whether two conductors side by side carry a signal between them: their copper meets
     * somewhere on the face they share. A bottom slab beside a top slab touches nothing, and
     * neither does a slab under a block of copper with its empty half between them.
     *
     * @param dir from {@code here} toward {@code there}
     */
    public static boolean touches(BlockState here, BlockState there, Direction dir) {
        return (faceQuarters(copperEighths(here), dir) & faceQuarters(copperEighths(there), dir.getOpposite())) != 0;
    }

    /**
     * The signal this block gives as a source of its own: every source the mod adds that is not a
     * redstone component, and what a switch riding on a copper half gives it. A lever, button or
     * plate standing on copper powers it strongly, as it would the block it stood on; asked of the
     * mixed slab's own strong signal upward, which is the component's answer to the block beneath
     * it, a torch powers the block above it instead and answers 0 here, as it should. A coil is not
     * among these sources: the walk meets its ring itself, as a wall that gives the coil's current.
     */
    public static int ownSignal(Level world, BlockPos pos, BlockState state) {
        int pulse = Math.max(Math.max(Pulses.at(world, pos), Thermocouples.at(world, pos, state)), Math.max(Math.max(Capacitors.at(world, pos), Cells.at(world, pos)), Math.max(RubbedSulfur.at(world, pos), Math.max(Thermostats.at(world, pos), QuartzGates.at(world, pos)))));
        if (!carriesSource(state)) return pulse;
        return Math.max(pulse, state.getDirectSignal(world, pos, Direction.UP));
    }

    /** Whether this conductor has a redstone component riding on its copper. */
    public static boolean carriesSource(BlockState state) {
        return MixedSlabIntegration.mightBeMixedSlab(state.getBlock())
            && (copperEighths(state) & LOWER) != 0
            && state.isSignalSource();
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

    /**
     * Whether a walk may read this block. A network running into a chunk that is not loaded stops
     * at its edge: reading the block would load the chunk on the server thread, in the middle of a
     * redstone update. What lies past it counts as not seen yet, and is read again once the chunk
     * is there.
     */
    public static boolean loaded(Level world, BlockPos pos) {
        return world.hasChunkAt(pos);
    }

    /** Whether this block and every block beside it can be read, as a strong-power read needs. */
    public static boolean loadedAround(Level world, BlockPos pos) {
        return world.hasChunksAt(pos.getX() - 1, pos.getZ() - 1, pos.getX() + 1, pos.getZ() + 1);
    }

    /**
     * Whether a block beside this one lies in another chunk. A chunk load reads only from its own
     * chunk: reading the next one can load it, whose load reads the next, until the watchdog fires.
     */
    public static boolean atChunkEdge(BlockPos pos) {
        int x = pos.getX() & 15, z = pos.getZ() & 15;
        return x == 0 || x == 15 || z == 0 || z == 15;
    }

    public static boolean isCopperBulb(Block block) {
        return COPPER_BULBS.contains(block);
    }

    public static void clearSignalCache() {
        SIGNAL_CACHE.get().slots.clear();
    }

    @Override
    public void onInitialize() {
        justfatlard.conductive_copper.block.MetalSlabs.register();
        justfatlard.conductive_copper.block.CarbonizedBamboo.register();

        // Wet and earthy things carry a little, like water; the dry kind of each does not.
        addConductor(Blocks.WET_SPONGE, FRESH_WATER);
        addConductor(Blocks.MUD, MUD);
        addConductor(Blocks.CLAY, CLAY);
        // Carbon: a resistor that never weathers, and burns.
        addConductor(Blocks.COAL_BLOCK, CARBON);

        net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents.CHUNK_LOAD.register((level, chunk, generated) -> {
            Cells.loaded(level, chunk);
            Coils.loaded(level, chunk);
            Quartz.loaded(level, chunk);
            Thermostats.loaded(level, chunk);
            QuartzGates.loaded(level, chunk);
        });
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_LEVEL_TICK.register(level -> {
            Pulses.tick(level);
            Quench.tick(level);
            Sun.tick(level);
            HeatChanges.tick(level);
            Capacitors.tick(level);
            Cells.tick(level);
            Coils.tick(level);
            Quartz.tick(level);
            Overloads.tick(level);
            ArcLamps.tick(level);
            justfatlard.conductive_copper.integration.Miniatures.tick(level);
            Storms.tick(level);
            StaticCharge.tick(level);
            RubbedSulfur.tick(level);
            Thermostats.tick(level);
            QuartzGates.tick(level);
        });
        RubbedSulfur.register();
        net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.DISCONNECT.register(
            (handler, server) -> StaticCharge.forget(handler.getPlayer().getUUID()));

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

        // Redstone sees 15 at most, so its walk stops on finding 15 even while a spike is live.
        int signal = Math.min(REDSTONE_MAX, walk(world, copperPos, fromDirection, REDSTONE_MAX));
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
            return walk(world, pos, null, METAL_MAX);
        } finally {
            IS_CHECKING_COPPER_POWER.set(false);
        }
    }

    /**
     * @param fromDirection the querying neighbour's side, skipped at the start block; null skips nothing
     * @param enough the strongest signal worth looking for: the walk stops on finding it
     */
    /**
     * From a block a signal of this strength reaches, every block of the line it must reach too, and at
     * least how strongly: what one walk found, told to the rest of the line instead of walked for again.
     */
    static void spread(Level world, BlockPos from, int signal, Set<BlockPos> line, Map<BlockPos, Integer> known) {
        ArrayDeque<BlockPos> toVisit = new ArrayDeque<>();
        known.put(from, signal);
        toVisit.add(from);
        while (!toVisit.isEmpty()) {
            BlockPos current = toVisit.poll();
            if (Coils.of(world, current) != null) continue;
            BlockState state = world.getBlockState(current);
            for (Direction dir : Direction.values()) {
                BlockPos next = current.relative(dir);
                if (!line.contains(next) || !isConductor(state, dir) || Coils.of(world, next) != null) continue;
                BlockState nextState = world.getBlockState(next);
                // The next block reads this one, so it is asked from its side.
                if (!isConductor(nextState, dir.getOpposite()) || !touches(nextState, state, dir.getOpposite())
                    || !diodeAllows(nextState, state, dir.getOpposite())) continue;
                int crossing = getResistance(world, next, nextState);
                int reaches = crossing == Integer.MAX_VALUE ? 0 : known.get(current) - crossing;
                if (reaches <= known.getOrDefault(next, 0)) continue;
                known.put(next, reaches);
                toVisit.add(next);
            }
        }
    }

    private static long signalWalks;

    /** How many times a line has been walked for its signal since the game began: what this mod costs a tick. */
    public static long signalWalks() {
        return signalWalks;
    }

    private static int walk(Level world, BlockPos copperPos, Direction fromDirection, int enough) {
        signalWalks++;
        // The strongest any source can be right now, past which a path's cost leaves it nothing.
        // Apart from enough: redstone stops at 15, but a spike of 31 twenty blocks off still reaches it with 11.
        int strongest = Overdrive.ceiling(world);
        int ceiling = Math.min(enough, strongest);
        Map<BlockPos, Integer> minResistance = new HashMap<>();
        Map<BlockPos, Integer> tracedWires = new HashMap<>();
        PriorityQueue<CopperNode> toVisit = new PriorityQueue<>();
        int maxSignal = 0;
        boolean truncated = false;

        if (!loaded(world, copperPos)) return 0;
        // A coil's ring carries the coil's current and nothing through it.
        Coils.Coil startCoil = Coils.of(world, copperPos);
        if (startCoil != null && !Coils.reading(startCoil)) return startCoil.level();
        BlockState startState = world.getBlockState(copperPos);
        int startResistance = getResistance(world, copperPos, startState);
        toVisit.add(new CopperNode(copperPos, startResistance));
        minResistance.put(copperPos, startResistance);

        while (!toVisit.isEmpty()) {
            CopperNode node = toVisit.poll();
            BlockPos current = node.pos;
            int currentResistance = node.resistance;

            if (currentResistance > minResistance.getOrDefault(current, Integer.MAX_VALUE)) {
                continue;
            }

            // Dead path: no source is stronger than this, so this path can't yield positive signal
            if (currentResistance > strongest) {
                continue;
            }

            BlockState currentState = world.getBlockState(current);

            int own = ownSignal(world, current, currentState);
            if (own > 0) {
                maxSignal = Math.max(maxSignal, Math.max(0, own - currentResistance));
                if (maxSignal >= ceiling) return maxSignal;
            }

            for (Direction dir : Direction.values()) {
                // A face this block does not conduct across neither passes the signal on nor
                // takes one in: the stone top of a copper-and-stone mixed slab.
                if (!isConductor(currentState, dir)) continue;

                BlockPos neighborPos = current.relative(dir);
                if (!loaded(world, neighborPos)) continue;
                BlockState neighborState = world.getBlockState(neighborPos);

                if (justfatlard.conductive_copper.integration.Miniatures.is(neighborState)) {
                    // A miniature is the copper inside it: through to the blocks past the faces
                    // its cells join this one to, at what those cells cost.
                    for (justfatlard.conductive_copper.integration.Miniatures.Exit exit : justfatlard.conductive_copper.integration.Miniatures.exits(world, neighborPos, dir.getOpposite())) {
                        if (!loaded(world, exit.beyond())) continue;
                        BlockState beyondState = world.getBlockState(exit.beyond());
                        if (!isConductor(beyondState, exit.face().getOpposite())) continue;
                        if (minResistance.size() >= MAX_NETWORK_SIZE) {
                            truncated = true;
                            continue;
                        }
                        int crossing = getResistance(world, exit.beyond(), beyondState);
                        if (crossing == Integer.MAX_VALUE) continue;
                        int beyondResistance = currentResistance + exit.cost() + crossing;
                        if (beyondResistance < minResistance.getOrDefault(exit.beyond(), Integer.MAX_VALUE)) {
                            minResistance.put(exit.beyond(), beyondResistance);
                            toVisit.add(new CopperNode(exit.beyond(), beyondResistance));
                        }
                    }
                    // And what the miniature gives itself: its handle, a chip's output, a lever on it.
                    if (!(current.equals(copperPos) && dir == fromDirection)) {
                        int given = Math.max(neighborState.getSignal(world, neighborPos, dir), neighborState.getDirectSignal(world, neighborPos, dir));
                        // A capacitor's charge or a coil's current, built inside it.
                        given = Math.max(given, justfatlard.conductive_copper.integration.Miniatures.sourceAt(world, neighborPos, dir.getOpposite()));
                        maxSignal = Math.max(maxSignal, Math.max(0, given - currentResistance));
                        if (maxSignal >= ceiling) return maxSignal;
                    }
                    continue;
                }

                Coils.Coil coil = Coils.of(world, neighborPos);
                if (coil != null) {
                    // A ring is a wall: read as a source of the coil's current, never walked into.
                    if (!Coils.reading(coil)) maxSignal = Math.max(maxSignal, Math.max(0, coil.level() - currentResistance));
                    if (maxSignal >= ceiling) return maxSignal;
                    continue;
                }

                if (isConductor(neighborState, dir.getOpposite())) {
                    // Copper beside copper that it does not meet is neither the same line nor a
                    // source: reading it would hand this line the other one's signal.
                    if (!touches(currentState, neighborState, dir)) continue;
                    if (!diodeAllows(currentState, neighborState, dir)) continue;

                    if (minResistance.size() >= MAX_NETWORK_SIZE) {
                        truncated = true;
                        continue;
                    }

                    int crossing = getResistance(world, neighborPos, neighborState);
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
                    // A rod reads what feeds it only at its base.
                    if (isRod(currentState) && dir != tip(currentState).getOpposite()) continue;

                    int power = 0;

                    if (neighborState.getBlock() == Blocks.REDSTONE_WIRE) {
                        power = traceWireNetworkPower(world, neighborPos, tracedWires);
                    } else {
                        int weakPower = neighborState.getSignal(world, neighborPos, dir);
                        int strongPower = neighborState.getDirectSignal(world, neighborPos, dir);
                        power = Math.max(weakPower, strongPower);
                        if (neighborState.isRedstoneConductor(world, neighborPos) && loadedAround(world, neighborPos)) {
                            power = Math.max(power, world.getDirectSignalTo(neighborPos));
                        }
                    }

                    if (power > 0) {
                        int effectivePower = Math.max(0, power - currentResistance);
                        maxSignal = Math.max(maxSignal, effectivePower);

                        if (maxSignal >= ceiling) {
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

                if (!loaded(world, adjacentPos)) {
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
                    if (adjacentState.isRedstoneConductor(world, adjacentPos) && loadedAround(world, adjacentPos)) {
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
