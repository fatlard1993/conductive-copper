package justfatlard.conductive_copper;

import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * A sulfur block rubbed with wool or leather builds a static charge, as the first electric machine,
 * a ball of sulfur turned against a hand, did: {@link #RUB} strength a rub, up to fifteen. The
 * copper touching the block carries the charge as a source, and it bleeds away a strength every
 * half second, so the line goes dead within seconds of the rubbing stopping. A capacitor on the
 * line is what keeps it. Sneaking places the wool as usual.
 */
public final class RubbedSulfur {
	private RubbedSulfur() {}

	public static final int RUB = 2;
	private static final int BLEEDS_EVERY = 10;

	private static final Map<Level, Map<BlockPos, Integer>> CHARGES = new WeakHashMap<>();

	public static void register() {
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (player.isShiftKeyDown() || player.isSpectator()) return InteractionResult.PASS;
			if (!level.getBlockState(hit.getBlockPos()).is(Blocks.SULFUR) || !rubsWith(player.getItemInHand(hand))) return InteractionResult.PASS;
			if (level instanceof ServerLevel server) rub(server, hit.getBlockPos());
			return InteractionResult.SUCCESS;
		});
	}

	static boolean rubsWith(ItemStack stack) {
		return stack.is(ItemTags.WOOL) || stack.is(Items.LEATHER);
	}

	/** One rub of the sulfur block here: its charge up by {@link #RUB}, and the copper touching it woken. */
	public static void rub(ServerLevel level, BlockPos pos) {
		Map<BlockPos, Integer> here = CHARGES.computeIfAbsent(level, l -> new HashMap<>());
		int charge = Math.min(15, here.getOrDefault(pos, 0) + RUB);
		here.put(pos.immutable(), charge);
		level.sendParticles(ParticleTypes.ELECTRIC_SPARK, pos.getX() + 0.5, pos.getY() + 1.05, pos.getZ() + 0.5, 3, 0.3, 0.05, 0.3, 0.05);
		level.playSound(null, pos, SoundEvents.BRUSH_GENERIC, SoundSource.BLOCKS, 0.6f, 1.6f);
		wake(level, pos);
	}

	/** The static charge of the sulfur block here, 0 for none. */
	public static int charge(Level level, BlockPos pos) {
		Map<BlockPos, Integer> here = CHARGES.get(level);
		return here == null ? 0 : here.getOrDefault(pos, 0);
	}

	/** What Block Tip shows on rubbed sulfur: "Static 8/15", or null. */
	public static String describe(Level level, BlockPos pos, BlockState state) {
		int charge = state.is(Blocks.SULFUR) ? charge(level, pos) : 0;
		return charge > 0 ? "Static " + charge + "/15" : null;
	}

	/** What this conductor takes from rubbed sulfur touching it: the strongest charge beside it. */
	public static int at(Level level, BlockPos pos) {
		Map<BlockPos, Integer> here = CHARGES.get(level);
		if (here == null || here.isEmpty()) return 0;
		int best = 0;
		for (Direction dir : Direction.values()) best = Math.max(best, here.getOrDefault(pos.relative(dir), 0));
		return best;
	}

	public static void tick(ServerLevel level) {
		Map<BlockPos, Integer> here = CHARGES.get(level);
		if (here == null || here.isEmpty() || level.getGameTime() % BLEEDS_EVERY != 0) return;
		for (BlockPos pos : new ArrayList<>(here.keySet())) {
			// Static does not outlast its chunk: nothing there is read while it is gone.
			if (!ConductiveCopper.loaded(level, pos)) {
				here.remove(pos);
				continue;
			}
			BlockState state = level.getBlockState(pos);
			int charge = state.is(Blocks.SULFUR) ? here.get(pos) - 1 : 0;
			if (charge <= 0) here.remove(pos);
			else here.put(pos, charge);
			wake(level, pos);
		}
	}

	private static void wake(ServerLevel level, BlockPos sulfur) {
		QuietNetworks.forget(level);
		ConductiveCopper.clearSignalCache();
		for (Direction dir : Direction.values()) {
			BlockPos next = sulfur.relative(dir);
			if (ConductiveCopper.loaded(level, next) && ConductiveCopper.isConductor(level.getBlockState(next))) NetworkWake.wake(level, next);
		}
	}
}
