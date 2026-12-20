package justfatlard.conductive_copper.api;

import justfatlard.conductive_copper.ConductiveCopper;
import justfatlard.conductive_copper.Heat;
import justfatlard.conductive_copper.QuietNetworks;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/**
 * For other mods, reached by reflection behind {@code isModLoaded("conductive_copper")}.
 * Vanilla types only.
 */
public final class ConductiveCopperApi {
	private ConductiveCopperApi() {}

	/**
	 * Forget every signal and temperature worked out this tick, and every network remembered as
	 * having no source. Call it after writing blocks without neighbour updates, as restoring a saved
	 * state does: without one, reads later in the same tick are answered from the blocks as they were.
	 * Server thread only.
	 */
	public static void invalidate(ServerLevel level) {
		ConductiveCopper.clearSignalCache();
		Heat.forgetCached();
		QuietNetworks.forget(level);
	}

	/**
	 * How cold the coldest metal touching this block is, in degrees below nothing, or 0 when none
	 * of it is cold: what an ice box against a chilled line feels. Server thread only.
	 */
	public static int coldBeside(ServerLevel level, BlockPos pos) {
		return Heat.coldBeside(level, pos);
	}
}
