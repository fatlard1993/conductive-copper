package justfatlard.conductive_copper.puzzle;

import java.util.Set;
import justfatlard.conductive_copper.block.CarbonizedBamboo;
import justfatlard.pandorical.gametest.Pictures;
import justfatlard.pandorical.gametest.Smoke;
import justfatlard.pandorical.npc.Npc;
import justfatlard.pvp_dimensions.api.GameRun;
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
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * The circuit puzzles played alone through PvP Dimensions, as {@code /pvp play} starts them: the
 * room built on ground of its own, the player set down in its gallery with the first level's copper
 * and a pickaxe, the level's own blocks kept from breaking while the copper they put down is not,
 * the first level wired and counted solved, and the way home.
 */
public final class CircuitPlay implements FabricClientGameTest {
	/** Every level but those round a mod that is not loaded. */
	private static final long LEVELS = Puzzles.ALL.stream().filter(puzzle -> puzzle.needs() == null || FabricLoader.getInstance().isModLoaded(puzzle.needs())).count();

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!Smoke.full()) return;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();

			server.runOnServer(s -> {
				check(Games.game(CircuitPuzzles.ID) instanceof CircuitPuzzles, "the circuit puzzles are not among the games: " + Games.games());
				check(Games.game(CircuitPuzzles.ID).levels() == LEVELS, "the game offers " + Games.game(CircuitPuzzles.ID).levels() + " levels, not " + LEVELS);
				Games.play(connection.getServerPlayer(), CircuitPuzzles.ID, 0);
			});
			server.waitFor(s -> Visit.of(connection.getServerPlayer()) != null, 2400);
			// Set down, then taken to the gallery and handed the kit as the game hears the arrival.
			server.waitFor(s -> connection.getServerPlayer().getInventory().contains(stack -> stack.is(Items.IRON_PICKAXE)), 200);

			quiet(context, connection, "arriving");
			hinted(server, connection, "Join the lever to the lamp. Tamsin can help");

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
				check(("Level 1 of " + LEVELS + ": First wire. Reaching the lamp: 0").equals(Goals.status(arena, player.getUUID())), "the scoreboard line is " + Goals.status(arena, player.getUUID()));

				BlockPos lever = room.at(2, 0, 3);
				check(Goals.protectedBlock(arena, lever, player), "the level's lever can be broken");
				check(Goals.protectedBlock(arena, room.at(5, -1, 3), player), "the room's floor can be broken");
				room.set(3, 0, 3, Puzzles.fresh());
				check(!Goals.protectedBlock(arena, room.at(3, 0, 3), player), "copper the player put down cannot be taken back up");
			});
			for (ItemStack tool : new ItemStack[] {ItemStack.EMPTY, new ItemStack(Items.IRON_AXE), new ItemStack(Items.IRON_PICKAXE)}) {
				takenUp(server, connection, Puzzles.fresh(), tool);
				// Glass and blue ice drop for no tool a level hands out; the rest are what else it gives.
				for (Block block : new Block[] {Blocks.GLASS, Blocks.BLUE_ICE, Blocks.POTENT_SULFUR, Blocks.WOOL.white(), Blocks.IRON_CHAIN, CarbonizedBamboo.BLOCK}) takenUp(server, connection, block, tool);
			}
			if (Pictures.wanted()) {
				// The docs' picture: the first level half wired, from the gallery wall, with the lineworker
				// at the side and the copper still to place in hand. Moved by the server, not by /tp,
				// which the arena takes for leaving and asks about first.
				server.runOnServer(s -> {
					ServerPlayer player = connection.getServerPlayer();
					Room room = ((CircuitPuzzles) Games.game(CircuitPuzzles.ID)).room(Arenas.of(player).id);
					room.row(3, 5, 0, 3, Puzzles.fresh());
					for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
						if (player.getInventory().getItem(slot).is(Puzzles.fresh().asItem())) {
							player.getInventory().getItem(slot).shrink(3);
							break;
						}
					}
					aim(player, Vec3.atBottomCenterOf(room.at(6, 2, 9)), Vec3.atCenterOf(room.at(5, 0, 3)));
				});
				connection.waitForClientboundPackets();
				context.runOnClient(client -> {
					for (int slot = 0; slot < 9; slot++) {
						if (client.player.getInventory().getItem(slot).is(Puzzles.fresh().asItem())) client.player.getInventory().setSelectedSlot(slot);
					}
				});
				context.setScreen(() -> null);
				// The HUD stays hidden, as the test client starts: shown, Pandorical's notice badge and the
				// round's toasts came up over the room.
				boolean shown = !context.computeOnClient(client -> client.gui.hud.isHidden());
				if (shown) context.runOnClient(client -> client.gui.hud.toggle());
				Pictures.shoot(context, connection, "circuit_puzzles");
				if (shown) context.runOnClient(client -> client.gui.hud.toggle());
			}

			server.runOnServer(s -> {
				ServerPlayer player = connection.getServerPlayer();
				Room room = ((CircuitPuzzles) Games.game(CircuitPuzzles.ID)).room(Arenas.of(player).id);
				Puzzles.ALL.getFirst().answer().build(room, player);
			});
			// The board counts the seconds it has to hold, and says so when the lever goes back before they are up.
			server.waitFor(s -> {
				if (!status(connection).endsWith(". Holding: 1 of 2")) return false;
				room(connection).pull(2, 3);
				return true;
			}, 200);
			server.waitFor(s -> status(connection).endsWith(". Stopped at 1 of 2"), 200);
			// With the lever off and the last reading gone, then on again: 15 at the lever, and fresh copper loses none of it.
			server.waitFor(s -> status(connection).endsWith(". Reaching the lamp: 0"), 400);
			server.runOnServer(s -> {
				Room room = room(connection);
				room.pull(2, 3);
				check(room.reaching(8, 0, 3) == 15, "five fresh copper from a lever bring the lamp " + room.reaching(8, 0, 3) + ", not 15");
			});
			server.waitFor(s -> Levels.solved(connection.getServerPlayer(), CircuitPuzzles.ID) == 1, 200);
			server.runOnServer(s -> check("Solved: First wire".equals(status(connection)), "solved, the scoreboard line is " + status(connection)));
			quiet(context, connection, "solving the level");
			hinted(server, connection, "Solved! See Tamsin for the next room");

			// She speaks when clicked, solved or not.
			clicked(context, server, connection);
			context.runOnClient(client -> client.gui.screen().onClose());
			connection.waitForServerboundPackets();
			server.runOnServer(s -> {
				GameRun run = Games.runOf(connection.getServerPlayer());
				CircuitPuzzles game = (CircuitPuzzles) Games.game(CircuitPuzzles.ID);
				game.next(run, 1);
				check(status(connection).startsWith("Level 2 "), "after Next level the scoreboard line is " + status(connection));
				// A second player's press, on the dialog they still have up.
				game.next(run, 1);
				check(status(connection).startsWith("Level 2 "), "Next level pressed twice for one level went on to " + status(connection));
			});
			server.runOnServer(s -> {
				ServerPlayer player = connection.getServerPlayer();
				((CircuitPuzzles) Games.game(CircuitPuzzles.ID)).begin(Games.runOf(player));
			});
			quiet(context, connection, "a level starting");
			hinted(server, connection, "Join the lever to the lamp");
			clicked(context, server, connection);
			context.runOnClient(client -> client.gui.screen().onClose());

			server.runOnServer(s -> {
				ServerPlayer player = connection.getServerPlayer();
				GameRun run = Games.runOf(player);
				CircuitPuzzles game = (CircuitPuzzles) Games.game(CircuitPuzzles.ID);
				Room room = room(connection);

				// Arriving again with three of the five left standing, as somebody back after leaving does.
				room.row(3, 5, 0, 3, Puzzles.fresh());
				game.joined(run, player);
				check(held(room, player, Puzzles.fresh()) == 2, "back with three copper standing, the player was handed " + held(room, player, Puzzles.fresh()) + ", not two");
				check(player.getInventory().contains(stack -> stack.is(Items.IRON_PICKAXE)), "back, the player has no pickaxe");

				// Start over moves nobody who can stay.
				BlockPos corner = room.at(3, 0, 5);
				player.snapTo(Vec3.atBottomCenterOf(corner));
				game.again(run, 1);
				check(player.blockPosition().equals(corner), "started over, the player was moved from " + corner + " to " + player.blockPosition());
				check(held(room, player, Puzzles.fresh()) == 5, "started over, the player has " + held(room, player, Puzzles.fresh()) + " copper, not five");
				player.snapTo(Vec3.atBottomCenterOf(room.at(8, 0, 3)));
				game.again(run, 1);
				check(player.blockPosition().closerThan(room.at(5, 0, 7), 2), "started over standing in the lamp, the player was left there");
				Travel.goHome(player, Arenas.of(player), Travel.Why.COMMAND);
			});
			server.waitFor(s -> Arenas.demos(s).isEmpty(), 200);
		}
		context.waitTicks(10);
		System.out.println("[conductive-copper test] PASSED CircuitPlay");
	}

	private static Room room(TestServerConnection connection) {
		return ((CircuitPuzzles) Games.game(CircuitPuzzles.ID)).room(Arenas.of(connection.getServerPlayer()).id);
	}

	/** The scoreboard line the player has now. */
	private static String status(TestServerConnection connection) {
		ServerPlayer player = connection.getServerPlayer();
		return String.valueOf(Goals.status(Arenas.of(player), player.getUUID()));
	}

	/** No dialog up a second later: the lineworker never speaks first. */
	private static void quiet(ClientGameTestContext context, TestServerConnection connection, String after) {
		context.waitTicks(20);
		connection.waitForClientboundPackets();
		String open = context.computeOnClient(client -> client.gui.screen() == null ? null : client.gui.screen().getClass().getSimpleName());
		check(open == null, "after " + after + " a screen is open that nobody asked for: " + open);
	}

	private static void hinted(TestServerContext server, TestServerConnection connection, String line) {
		server.runOnServer(s -> {
			ServerPlayer player = connection.getServerPlayer();
			String hint = ((CircuitPuzzles) Games.game(CircuitPuzzles.ID)).hint(Games.runOf(player), player);
			check(line.equals(hint), "the hint line is \"" + hint + "\", not \"" + line + "\"");
		});
	}

	/** The lineworker clicked, and her dialog up. */
	private static void clicked(ClientGameTestContext context, TestServerContext server, TestServerConnection connection) {
		server.runOnServer(s -> {
			ServerPlayer player = connection.getServerPlayer();
			Room room = ((CircuitPuzzles) Games.game(CircuitPuzzles.ID)).room(Arenas.of(player).id);
			Entity lineworker = room.level().getEntitiesOfClass(Entity.class, room.box(), entity -> entity instanceof Npc).stream().findFirst().orElse(null);
			check(lineworker != null, "there is no lineworker in the room");
			lineworker.interact(player, InteractionHand.MAIN_HAND, lineworker.position());
		});
		context.waitFor(client -> client.gui.screen() != null, 100);
	}

	/** A block a level hands out put down and broken as a player breaks one, holding {@code tool}: one comes back, and only one. */
	private static void takenUp(TestServerContext server, TestServerConnection connection, Block block, ItemStack tool) {
		String of = block.getName().getString();
		String with = tool.isEmpty() ? "a bare hand" : tool.getItem().toString();
		server.runOnServer(s -> {
			ServerPlayer player = connection.getServerPlayer();
			Room room = ((CircuitPuzzles) Games.game(CircuitPuzzles.ID)).room(Arenas.of(player).id);
			Inventory inventory = player.getInventory();
			if (!inventory.contains(stack -> stack.is(block.asItem()))) inventory.add(new ItemStack(block));
			int before = held(room, player, block);
			inventory.setSelectedSlot(8);
			player.setItemInHand(InteractionHand.MAIN_HAND, tool.copy());
			inventory.getItem(inventory.findSlotMatchingItem(new ItemStack(block))).shrink(1);
			room.set(3, 0, 3, block);
			check(held(room, player, block) == before - 1, "no " + of + " was taken from the player to put down");
			check(player.gameMode.destroyBlock(room.at(3, 0, 3)), of + " the player put down does not break for " + with);
			check(room.get(3, 0, 3).isAir(), of + " broken with " + with + " still stands");
			check(held(room, player, block) == before, "of " + before + " " + of + ", " + held(room, player, block) + " is left once one is put down and broken with " + with);
			player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
			inventory.setSelectedSlot(0);
		});
	}

	/** How many of a block are on the player and lying loose in the room. */
	private static int held(Room room, ServerPlayer player, Block block) {
		return player.getInventory().countItem(block.asItem()) + room.level().getEntitiesOfClass(ItemEntity.class, room.box().inflate(2)).stream()
			.filter(item -> item.getItem().is(block.asItem())).mapToInt(item -> item.getItem().getCount()).sum();
	}

	/** The player stood at one place and looking at another, from eye height. */
	private static void aim(ServerPlayer player, Vec3 from, Vec3 at) {
		double dx = at.x - from.x;
		double dy = at.y - (from.y + player.getEyeHeight());
		double dz = at.z - from.z;
		float yaw = (float) -Math.toDegrees(Math.atan2(dx, dz));
		float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
		player.teleportTo(player.level(), from.x, from.y, from.z, Set.of(), yaw, pitch, true);
	}

	private static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
