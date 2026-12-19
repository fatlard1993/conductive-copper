package justfatlard.conductive_copper.puzzle;

import justfatlard.pandorical.gametest.Smoke;
import justfatlard.pvp_dimensions.arena.Arena;
import justfatlard.pvp_dimensions.arena.Arenas;
import justfatlard.pvp_dimensions.arena.Games;
import justfatlard.pvp_dimensions.arena.Goals;
import justfatlard.pvp_dimensions.arena.Levels;
import justfatlard.pvp_dimensions.arena.Travel;
import justfatlard.pvp_dimensions.arena.Visit;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

/**
 * The circuit puzzles played alone through PvP Dimensions, as {@code /pvp play} starts them: the
 * room built on ground of its own, the player set down in its gallery with the first level's copper
 * and a pickaxe, the level's own blocks kept from breaking while the copper they put down is not,
 * the first level wired and counted solved, and the way home.
 */
public final class CircuitPlay implements FabricClientGameTest {

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!Smoke.full()) return;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();

			server.runOnServer(s -> {
				check(Games.game(CircuitPuzzles.ID) instanceof CircuitPuzzles, "the circuit puzzles are not among the games: " + Games.games());
				check(Games.game(CircuitPuzzles.ID).levels() == Puzzles.ALL.size(), "the player detector's level is left out with it loaded");
				Games.play(connection.getServerPlayer(), CircuitPuzzles.ID, 0);
			});
			server.waitFor(s -> Visit.of(connection.getServerPlayer()) != null, 2400);
			// Set down, then taken to the gallery and handed the kit as the game hears the arrival.
			server.waitFor(s -> connection.getServerPlayer().getInventory().contains(stack -> stack.is(Items.IRON_PICKAXE)), 200);

			server.runOnServer(s -> {
				ServerPlayer player = connection.getServerPlayer();
				Arena arena = Arenas.of(player);
				check(arena != null && CircuitPuzzles.ID.equals(arena.solo), "the player is not playing the circuit puzzles alone");
				Room room = ((CircuitPuzzles) Games.game(CircuitPuzzles.ID)).room(arena.id);
				check(room != null, "the run has no room");
				check(room.get(2, 0, 3).is(Blocks.LEVER) && room.get(8, 0, 3).is(Blocks.REDSTONE_LAMP), "the first level is not built in the room");
				check(player.blockPosition().closerThan(room.at(5, 0, 7), 2), "the player is at " + player.blockPosition() + ", not in the gallery at " + room.at(5, 0, 7));
				check(player.getInventory().countItem(Puzzles.fresh().asItem()) == 5, "the player was handed "
					+ player.getInventory().countItem(Puzzles.fresh().asItem()) + " copper, not the first level's five");
				check(("Level 1 of " + Puzzles.ALL.size() + ": First wire").equals(Goals.status(arena, player.getUUID())), "the scoreboard line is " + Goals.status(arena, player.getUUID()));

				BlockPos lever = room.at(2, 0, 3);
				check(Goals.protectedBlock(arena, lever, player), "the level's lever can be broken");
				check(Goals.protectedBlock(arena, room.at(5, -1, 3), player), "the room's floor can be broken");
				room.set(3, 0, 3, Puzzles.fresh());
				check(!Goals.protectedBlock(arena, room.at(3, 0, 3), player), "copper the player put down cannot be taken back up");
				Puzzles.ALL.getFirst().answer().build(room, player);
			});
			server.waitFor(s -> Levels.solved(connection.getServerPlayer(), CircuitPuzzles.ID) == 1, 200);

			server.runOnServer(s -> {
				ServerPlayer player = connection.getServerPlayer();
				Arena arena = Arenas.of(player);
				check("Solved: First wire".equals(Goals.status(arena, player.getUUID())), "solved, the scoreboard line is " + Goals.status(arena, player.getUUID()));
				Travel.goHome(player, arena, Travel.Why.COMMAND);
			});
			server.waitFor(s -> Arenas.demos(s).isEmpty(), 200);
		}
		context.waitTicks(10);
		System.out.println("[conductive-copper test] PASSED CircuitPlay");
	}

	private static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
