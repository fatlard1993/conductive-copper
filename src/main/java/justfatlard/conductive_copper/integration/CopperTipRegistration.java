package justfatlard.conductive_copper.integration;

import justfatlard.block_tip.api.BlockTipApi;
import justfatlard.conductive_copper.ConductiveCopper;

/**
 * What this conductor costs a signal passing through it, and what it is carrying now.
 *
 * <p>The number is the whole mechanic and it is invisible twice over: metal
 * carries redstone at all, which nothing says, and each stage of copper's weathering
 * eats more of it, which nothing shows. A player looking at a green block has no way
 * to know it is the reason their lamp is dark.
 *
 * <p>The live reading is the other half. Dust shows its level on the card already;
 * a conductor has no POWER property to read, so the walk is run for it on the spot.
 * Said first, because it is the number a player debugging a dark lamp came to see.
 *
 * <p>Beside it go what the mod's built things show: a capacitor's charge, heat, soaked insulation,
 * a galvanic cell, a coil, rubbed sulfur, a thermostat, a gate's control, and a miniature part.
 */
public final class CopperTipRegistration {
	private CopperTipRegistration() {}

	/** block-tip's glyph for a signal strength, matched so the number reads the same everywhere. */
	private static final String POWER = "\u26A1";

	public static void register() {
		BlockTipApi.describe((level, pos, state, player) -> {
			justfatlard.conductive_copper.Capacitors.Capacitor cap = justfatlard.conductive_copper.Capacitors.of(level, pos);
			return cap == null ? null : "Capacitor " + cap.level() + "/15, holds " + cap.capacity();
		});
		BlockTipApi.describe((level, pos, state, player) -> justfatlard.conductive_copper.Cells.describe(level, pos));
		BlockTipApi.describe((level, pos, state, player) -> justfatlard.conductive_copper.Coils.describe(level, pos));
		BlockTipApi.describe((level, pos, state, player) -> justfatlard.conductive_copper.RubbedSulfur.describe(level, pos, state));

		BlockTipApi.describe((level, pos, state, player) -> {
			if (!justfatlard.conductive_copper.Heat.carries(state)) return null;
			if (justfatlard.conductive_copper.Quench.isQuenched(level, pos)) return "Quenched";
			return justfatlard.conductive_copper.Heat.describe(justfatlard.conductive_copper.Heat.at(level, pos));
		});

		BlockTipApi.describe((level, pos, state, player) -> {
			if (!ConductiveCopper.isConductor(state, net.minecraft.core.Direction.UP)) return null;
			net.minecraft.core.BlockPos above = pos.above();
			net.minecraft.world.level.block.state.BlockState cover = level.getBlockState(above);
			if (!cover.is(net.minecraft.tags.BlockTags.WOOL_CARPETS)) return null;
			return justfatlard.conductive_copper.Shocks.soaked(level, above, cover) ? "Soaked" : "Insulated";
		});

		BlockTipApi.describe((level, pos, state, player) -> justfatlard.conductive_copper.Thermostats.describe(level, pos, state));
		BlockTipApi.describe((level, pos, state, player) -> justfatlard.conductive_copper.QuartzGates.describe(level, pos, state));

		BlockTipApi.describe((level, pos, state, player) -> Miniatures.describe(level, pos, state));

		BlockTipApi.describe((level, pos, state, player) -> {
			if (!ConductiveCopper.isConductor(state)) return null;

			return POWER + " " + ConductiveCopper.shown(ConductiveCopper.signalAt(level, pos));
		});

		BlockTipApi.describe((level, pos, state, player) -> {
			Integer resistance = ConductiveCopper.resistanceOf(level, pos, state);
			if (resistance == null) return null;

			return resistance == 0
				? "Carries redstone, lossless"
				: "Carries redstone, losing " + resistance + " strength a block";
		});
	}
}
