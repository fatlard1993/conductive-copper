package justfatlard.conductive_copper.gametest;

import justfatlard.conductive_copper.ConductiveCopper;
import justfatlard.conductive_copper.RubbedSulfur;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Rubbing a sulfur block with wool or leather builds static the copper touching it carries; it
 * bleeds away within seconds, and a capacitor on the line keeps it after.
 *
 * <ul>
 * <li>A bare hand, or sneaking with wool, builds nothing, and sneaking places the wool.
 * <li>Rubbing with wool and with leather charges the block and its copper.
 * <li>Ten seconds on, both blocks have lost their charge and the bare line is dead, while the
 * capacitor's far line is still live.
 * </ul>
 *
 * <p>Full level only.
 */
public final class SulfurStatic implements FabricClientGameTest {
	private static final BlockState COPPER = Blocks.COPPER_BLOCK.waxed().unaffected().defaultBlockState();

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!"full".equals(System.getProperty("pandorical.test.level", "smoke"))) return;

		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();
			BlockPos spawn = server.computeOnServer(s -> connection.getServerPlayer().blockPosition());
			// Sulfur at the west end of each lane: one into a capacitor, one into bare copper.
			BlockPos cap = new BlockPos(spawn.getX() - 3, 200, spawn.getZ() - 3), bare = cap.south(4);

			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				s.getCommands().performPrefixedCommand(s.createCommandSourceStack().withSuppressedOutput(), "weather clear");
				for (int x = -1; x <= 6; x++) for (int z = -2; z <= 6; z++) for (int y = -1; y <= 2; y++) {
					level.setBlockAndUpdate(cap.offset(x, y, z), (y == -1 ? Blocks.STONE : Blocks.AIR).defaultBlockState());
				}
				level.setBlockAndUpdate(cap, Blocks.SULFUR.defaultBlockState());
				level.setBlockAndUpdate(cap.east(1), COPPER);
				level.setBlockAndUpdate(cap.east(2), Blocks.GLASS.defaultBlockState());
				level.setBlockAndUpdate(cap.east(3), COPPER);
				level.setBlockAndUpdate(cap.east(4), COPPER);
				level.setBlockAndUpdate(bare, Blocks.SULFUR.defaultBlockState());
				level.setBlockAndUpdate(bare.east(1), COPPER);
				level.setBlockAndUpdate(bare.east(2), COPPER);
			});
			context.waitTicks(10);

			use(server, cap, ItemStack.EMPTY, false);
			check(charge(server, cap) == 0, "rubbing sulfur with a bare hand charged it to " + charge(server, cap));
			use(server, cap, new ItemStack(Blocks.WOOL.white()), true);
			check(charge(server, cap) == 0, "sneaking with wool charged the sulfur to " + charge(server, cap));
			boolean placed = server.computeOnServer(s -> s.overworld().getBlockState(cap.above()).is(Blocks.WOOL.white()));
			check(placed, "sneaking with wool against sulfur did not place the wool");
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(cap.above(), Blocks.AIR.defaultBlockState()));

			for (int i = 0; i < 8; i++) {
				use(server, cap, new ItemStack(Blocks.WOOL.white()), false);
				use(server, bare, new ItemStack(Items.LEATHER), false);
				context.waitTicks(4);
			}
			check(charge(server, cap) >= 10, "eight rubs with wool charged the sulfur only to " + charge(server, cap));
			String[] shown = server.computeOnServer(s -> new String[] {"Static " + RubbedSulfur.charge(s.overworld(), cap) + "/15",
				RubbedSulfur.describe(s.overworld(), cap, s.overworld().getBlockState(cap))});
			check(shown[0].equals(shown[1]), "Block Tip reads \"" + shown[1] + "\" on rubbed sulfur, not \"" + shown[0] + "\"");
			int line = signal(server, bare.east(2));
			check(line >= 10, "eight rubs with leather gave the bare line only " + line);
			boolean wool = server.computeOnServer(s -> s.overworld().getBlockState(cap.above()).isAir());
			check(wool, "rubbing sulfur with wool placed the wool");

			context.waitTicks(200);
			check(charge(server, cap) == 0 && charge(server, bare) == 0,
				"rubbed sulfur still held " + charge(server, cap) + " and " + charge(server, bare) + " ten seconds on");
			check(signal(server, bare.east(2)) == 0, "the bare line was still live ten seconds on: " + signal(server, bare.east(2)));
			int kept = signal(server, cap.east(4));
			check(kept >= 6, "the capacitor kept its far line only at " + kept + " ten seconds after the rubbing stopped");
		}
		context.waitTicks(10);
	}

	/** The player uses what it holds on the top of this block, sneaking or not. */
	private static void use(TestServerContext server, BlockPos pos, ItemStack held, boolean sneaking) {
		server.runOnServer(s -> {
			ServerPlayer player = s.getPlayerList().getPlayers().get(0);
			player.setItemInHand(InteractionHand.MAIN_HAND, held.copy());
			player.setShiftKeyDown(sneaking);
			player.gameMode.useItemOn(player, s.overworld(), player.getMainHandItem(), InteractionHand.MAIN_HAND,
				new BlockHitResult(Vec3.atCenterOf(pos).add(0, 0.5, 0), Direction.UP, pos, false));
			player.setShiftKeyDown(false);
		});
	}

	private static int charge(TestServerContext server, BlockPos pos) {
		return server.computeOnServer(s -> RubbedSulfur.charge(s.overworld(), pos));
	}

	private static int signal(TestServerContext server, BlockPos pos) {
		return server.computeOnServer(s -> ConductiveCopper.signalAt(s.overworld(), pos));
	}

	private static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
