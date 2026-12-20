package justfatlard.conductive_copper;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * A surge: far more than a signal, all at once, as lightning striking a rod joined to a copper
 * line gives, or a charged capacitor whose plates are joined. It runs through every conductor
 * joined to where it starts, whichever way a diode points, and goes the first of four ways it can:
 *
 * <ul>
 *   <li><b>Grounded:</b> the line includes still water, or touches mud. The surge goes into the
 *       earth and harms nothing.</li>
 *   <li><b>Gapped:</b> one block of air lies between the line and the earth, or between it and
 *       another line that is grounded. A signal never crosses air, but a surge jumps it with a
 *       crackle and goes to ground: a spark gap, guarding the line without touching it.</li>
 *   <li><b>Fused:</b> the line has iron chains in it, or a miniature in it is built with one. Iron
 *       is a poor conductor, so it takes the heat: every chain in the line blows, and the line is
 *       open until it is mended.</li>
 *   <li><b>Neither:</b> it arcs. Whatever stands on the line near the rod is shocked, and carpet
 *       laid over the copper may catch. An oxidized copper golem statue the arc touches loses a
 *       stage of oxidation, a jolt back toward life.</li>
 * </ul>
 *
 * <p>Lightning surges at {@link ConductiveCopper#METAL_MAX}, the most metal carries, and an arc it
 * makes also leaves that on the line for a moment beside the rod: high voltage, shocking whoever is
 * wet on the metal or swimming in water it reaches, as a coil's spike does. A capacitor's surge is
 * its charge, never past {@link ConductiveCopper#REDSTONE_MAX}, and blows fuses only from
 * {@link #BLOWS} up; below that, without a ground, it only arcs, and weakly.
 */
public final class Surges {
	private Surges() {}

	public static final int ARC_REACH = 8;
	public static final float ARC_DAMAGE = 4;

	public enum Outcome { GROUNDED, GAPPED, FUSED, ARCED }

	/** Below this a surge does not blow a fuse. */
	public static final int BLOWS = 8;

	public static Outcome strike(ServerLevel level, BlockPos rod) {
		return surge(level, rod, line(level, rod), ConductiveCopper.METAL_MAX);
	}

	public static Outcome surge(ServerLevel level, BlockPos origin, Set<BlockPos> line, int strength) {

		BlockPos ground = groundOf(level, line);
		if (ground != null) {
			level.sendParticles(ParticleTypes.ELECTRIC_SPARK, ground.getX() + 0.5, ground.getY() + 0.5, ground.getZ() + 0.5, 20, 0.4, 0.4, 0.4, 0.1);
			return Outcome.GROUNDED;
		}

		BlockPos[] gap = gapOf(level, line);
		if (gap != null) {
			jump(level, gap[0], gap[1]);
			return Outcome.GAPPED;
		}

		List<BlockPos> fuses = new ArrayList<>();
		for (BlockPos pos : line) {
			if (level.getBlockState(pos).is(Blocks.IRON_CHAIN)) fuses.add(pos);
		}
		List<BlockPos> parts = justfatlard.conductive_copper.integration.Miniatures.fusesBeside(level, line);
		if ((!fuses.isEmpty() || !parts.isEmpty()) && strength >= BLOWS) {
			// A fuse built inside a miniature blows as a chain does, its chain cells gone from the build.
			for (BlockPos part : parts) {
				justfatlard.conductive_copper.integration.Miniatures.blow(level, part);
				level.sendParticles(ParticleTypes.LAVA, part.getX() + 0.5, part.getY() + 0.5, part.getZ() + 0.5, 6, 0.2, 0.2, 0.2, 0);
				level.playSound(null, part, SoundEvents.LAVA_EXTINGUISH, SoundSource.BLOCKS, 1.0f, 1.6f);
			}
			for (BlockPos fuse : fuses) {
				level.removeBlock(fuse, false);
				level.sendParticles(ParticleTypes.LAVA, fuse.getX() + 0.5, fuse.getY() + 0.5, fuse.getZ() + 0.5, 6, 0.2, 0.2, 0.2, 0);
				level.playSound(null, fuse, SoundEvents.LAVA_EXTINGUISH, SoundSource.BLOCKS, 1.0f, 1.4f);
			}
			return Outcome.FUSED;
		}

		arc(level, origin, line, strength);
		Overloads.overload(level, line, strength);
		if (strength > ConductiveCopper.REDSTONE_MAX) energise(level, origin, line, strength);
		return Outcome.ARCED;
	}

	/** What the arc leaves on the line: its strength, put into the metal touching where it struck, for a pulse's length. */
	private static void energise(ServerLevel level, BlockPos origin, Set<BlockPos> line, int strength) {
		Overdrive.spiked(level, strength, Pulses.LENGTH);
		List<BlockPos> struck = new ArrayList<>();
		struck.add(origin);
		for (Direction dir : Direction.values()) {
			BlockPos next = origin.relative(dir);
			if (line.contains(next)) struck.add(next);
		}
		for (BlockPos pos : struck) Pulses.fire(level, pos, strength);
		Dissipation.fromMetal(level, struck, strength);
	}

	private static void arc(ServerLevel level, BlockPos rod, Set<BlockPos> line, int strength) {
		DamageSource shock = new DamageSource(level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(Shocks.SHOCK));
		for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, new AABB(rod).inflate(ARC_REACH))) {
			if (entity.isSpectator() || !line.contains(entity.getOnPos())) continue;
			entity.hurtServer(level, shock, ARC_DAMAGE * strength / 15f);
			level.sendParticles(ParticleTypes.ELECTRIC_SPARK, entity.getX(), entity.getY() + 0.5, entity.getZ(), 12, 0.3, 0.5, 0.3, 0.1);
		}
		level.playSound(null, rod, SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.BLOCKS, 1.0f, 1.6f);

		// A statue beside the line, struck, sheds a stage of oxidation, keeping its pose.
		Set<BlockPos> jolted = new HashSet<>();
		for (BlockPos pos : line) {
			for (Direction dir : Direction.values()) {
				BlockPos next = pos.relative(dir);
				if (!jolted.add(next) || !ConductiveCopper.loaded(level, next)) continue;
				BlockState state = level.getBlockState(next);
				if (!(state.getBlock() instanceof net.minecraft.world.level.block.CopperGolemStatueBlock)) continue;
				net.minecraft.world.level.block.WeatheringCopper.getPrevious(state).ifPresent(fresher -> {
					level.setBlockAndUpdate(next, fresher);
					level.sendParticles(ParticleTypes.ELECTRIC_SPARK, next.getX() + 0.5, next.getY() + 0.5, next.getZ() + 0.5, 15, 0.3, 0.4, 0.3, 0.1);
				});
			}
		}

		// The carpet insulating the line is what an arc finds to burn.
		List<BlockPos> carpets = new ArrayList<>();
		for (BlockPos pos : line) {
			BlockPos above = pos.above();
			if (level.getBlockState(above).is(BlockTags.WOOL_CARPETS)) carpets.add(above);
		}
		if (!carpets.isEmpty() && level.getRandom().nextInt(3) == 0) {
			BlockPos carpet = carpets.get(level.getRandom().nextInt(carpets.size()));
			level.setBlockAndUpdate(carpet, BaseFireBlock.getState(level, carpet));
		}
	}

	/**
	 * A spark gap on the line: a line block, one block of air beside it, and past the air, straight
	 * on, the earth or a conductor whose own line is grounded. The line block and the far side, or
	 * null if there is none.
	 */
	static BlockPos[] gapOf(ServerLevel level, Set<BlockPos> line) {
		for (BlockPos pos : line) {
			for (Direction dir : Direction.values()) {
				BlockPos air = pos.relative(dir), far = air.relative(dir);
				if (line.contains(far) || !ConductiveCopper.loaded(level, far)) continue;
				if (!ConductiveCopper.isConductor(level.getBlockState(pos), dir) || !level.getBlockState(air).isAir()) continue;
				BlockState there = level.getBlockState(far);
				if (isEarth(there)) return new BlockPos[] {pos, far};
				if (ConductiveCopper.isConductor(there, dir.getOpposite()) && groundOf(level, line(level, far)) != null) return new BlockPos[] {pos, far};
			}
		}
		return null;
	}

	private static boolean isEarth(BlockState state) {
		return state.is(Blocks.MUD) || state.is(Blocks.MUDDY_MANGROVE_ROOTS)
			|| (ConductiveCopper.isWater(state) && state.getFluidState().isSource());
	}

	/** The spark across a gap: a line of sparks through the air, and a crackle. */
	private static void jump(ServerLevel level, BlockPos from, BlockPos to) {
		for (int i = 1; i < 8; i++) {
			double t = i / 8.0;
			level.sendParticles(ParticleTypes.ELECTRIC_SPARK,
				from.getX() + 0.5 + (to.getX() - from.getX()) * t,
				from.getY() + 0.5 + (to.getY() - from.getY()) * t,
				from.getZ() + 0.5 + (to.getZ() - from.getZ()) * t, 3, 0.05, 0.05, 0.05, 0.02);
		}
		level.playSound(null, from, SoundEvents.FIREWORK_ROCKET_TWINKLE, SoundSource.BLOCKS, 1.2f, 1.6f);
	}

	/** Every conductor joined to the rod, through diodes either way. */
	static Set<BlockPos> line(ServerLevel level, BlockPos rod) {
		Set<BlockPos> line = new HashSet<>();
		ArrayDeque<BlockPos> frontier = new ArrayDeque<>();
		line.add(rod);
		frontier.add(rod);
		while (!frontier.isEmpty() && line.size() < ConductiveCopper.MAX_NETWORK_SIZE) {
			BlockPos node = frontier.poll();
			BlockState here = level.getBlockState(node);
			for (Direction dir : Direction.values()) {
				BlockPos next = node.relative(dir);
				if (line.contains(next) || !ConductiveCopper.loaded(level, next)) continue;
				BlockState there = level.getBlockState(next);
				if (ConductiveCopper.isConductor(here, dir) && justfatlard.conductive_copper.integration.Miniatures.is(there)) {
					for (justfatlard.conductive_copper.integration.Miniatures.Exit exit : justfatlard.conductive_copper.integration.Miniatures.joined(level, next, dir.getOpposite())) {
						if (line.contains(exit.beyond()) || !ConductiveCopper.loaded(level, exit.beyond())) continue;
						if (!ConductiveCopper.isConductor(level.getBlockState(exit.beyond()), exit.face().getOpposite())) continue;
						line.add(exit.beyond());
						frontier.add(exit.beyond());
					}
					continue;
				}
				if (!ConductiveCopper.isConductor(here, dir) || !ConductiveCopper.isConductor(there, dir.getOpposite())) continue;
				if (!ConductiveCopper.touches(here, there, dir)) continue;
				line.add(next);
				frontier.add(next);
			}
		}
		return line;
	}

	/** Where the line meets the earth: still water in it, or mud beside it. Null if nowhere. */
	static BlockPos groundOf(ServerLevel level, Set<BlockPos> line) {
		for (BlockPos pos : line) {
			BlockState state = level.getBlockState(pos);
			if (ConductiveCopper.isWater(state) && state.getFluidState().isSource()) return pos;
			if (state.is(Blocks.MUD)) return pos;
			for (Direction dir : Direction.values()) {
				BlockPos next = pos.relative(dir);
				if (!ConductiveCopper.loaded(level, next)) continue;
				BlockState beside = level.getBlockState(next);
				if (beside.is(Blocks.MUD) || beside.is(Blocks.MUDDY_MANGROVE_ROOTS)) return next;
			}
		}
		return null;
	}
}
