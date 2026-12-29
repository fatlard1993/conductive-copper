package justfatlard.conductive_copper.gametest;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import justfatlard.conductive_copper.StaticCharge;
import justfatlard.conductive_copper.WarmFloors;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;

/** A player standing where the land is still on its way is no reason for the server to stop and make it. */
public final class NoWaitForLand implements FabricClientGameTest {

	private static final int UNMADE = 100_000;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!"full".equals(System.getProperty("pandorical.test.level", "smoke"))) return;

		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksRender();
			world.getServer().runOnServer(server -> {
				ServerPlayer player = world.getConnection().getServerPlayer();
				ServerLevel level = player.level();
				Vec3 home = player.position();
				List<String> waited = new ArrayList<>();
				try {
					int away = 0;
					for (var ask : Map.<String, Runnable>of("carpet", () -> StaticCharge.tick(level), "floor", () -> WarmFloors.tick(player)).entrySet()) {
						BlockPos far = BlockPos.containing(home).offset(UNMADE * ++away, 0, 0);
						player.setPos(Vec3.atBottomCenterOf(far));
						player.setOnGround(false); // forgets the block at home, which a player is still held to be on for a moment
						player.setOnGround(true);
						level.getChunkSource().addTicketWithRadius(TicketType.PORTAL, ChunkPos.containing(far), 1);
						level.getChunkSource().tick(() -> false, false);
						check(level.hasChunkAt(far) && !(level.getChunkSource().getChunkNow(far.getX() >> 4, far.getZ() >> 4) != null), "the land is not on its way, so this shows nothing");
						ask.getValue().run();
						if (level.getChunkSource().getChunkNow(far.getX() >> 4, far.getZ() >> 4) != null) waited.add(ask.getKey());
						level.getChunkSource().removeTicketWithRadius(TicketType.PORTAL, ChunkPos.containing(far), 1);
					}
				} finally {
					player.setPos(home);
				}
				Collections.sort(waited);
				check(waited.isEmpty(), "the server stopped to make the land under a player for " + waited);
			});
		}
		System.out.println("[conductive-copper test] PASSED NoWaitForLand");
	}

	private static void check(boolean ok, String complaint) {
		if (!ok) throw new AssertionError(complaint);
	}
}
