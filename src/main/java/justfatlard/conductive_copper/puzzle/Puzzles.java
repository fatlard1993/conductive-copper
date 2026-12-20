package justfatlard.conductive_copper.puzzle;

import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.jspecify.annotations.Nullable;

/**
 * The levels, easiest first, each teaching one more thing about a copper line: that it carries at
 * all, round a corner to a door, up a wall, what a button powers, what weathering costs, scraping
 * it back, gold, and all of it at once; then high voltage, a coil's kick and a transformer stepping
 * a change up, past anything redstone makes. Each level hands out only the blocks it needs, and its last
 * hint is the answer, which the tests build.
 *
 * <p>Nothing here touches a block until a level is built, so the list loads without the game.
 */
final class Puzzles {
	private Puzzles() {}

	interface Build {
		void build(Room room);
	}

	/** A level's answer put in place; a player is set on the spot where the answer needs one standing. */
	interface Answer {
		void build(Room room, @Nullable ServerPlayer player);
	}

	interface Kit {
		List<ItemStack> items();
	}

	interface Check {
		boolean holds(Room room);
	}

	/**
	 * One level.
	 *
	 * @param task     what the lineworker asks for, on arriving
	 * @param hints    asked for one at a time: the idea, then a nudge, then the answer
	 * @param hold     seconds the check must hold without a break before it counts
	 * @param kit      the blocks and tools handed out for it, before any spares
	 * @param answer   the blocks of the answer in the last hint, set as the tests set them
	 * @param nearMiss a wrong answer that looks right, which the tests check is not solved, or null
	 * @param needs    the mod id of a block the level is built around, left out without it, or null
	 */
	record Puzzle(String name, String task, List<String> hints, int hold, Kit kit, Build build, Answer answer,
			@Nullable Answer nearMiss, Check solved, @Nullable String needs) {}

	private static final String PLAYER_DETECTOR = "player-detector-justfatlard";

	static final List<Puzzle> ALL = List.of(
		new Puzzle("First wire",
			"The lever and the lamp have a gap between them. Fill it with copper, then flip the lever.",
			List.of(
				"Copper blocks carry a signal like redstone dust does, from block to block, as long as they touch.",
				"Copper that touches the lever picks up its signal, and copper that touches the lamp hands it over.",
				"Put all five copper blocks in a row from the lever to the lamp, then flip the lever on."),
			2, () -> List.of(new ItemStack(fresh().asItem(), 5)),
			room -> {
				room.lever(2, 3);
				room.set(8, 0, 3, Blocks.REDSTONE_LAMP);
			},
			(room, player) -> {
				room.row(3, 7, 0, 3, fresh());
				room.pull(2, 3);
			},
			(room, player) -> {
				room.row(3, 6, 0, 3, fresh());
				room.pull(2, 3);
			},
			room -> room.lit(8, 0, 3), null),

		new Puzzle("The iron door",
			"An iron door won't open for a hand, only for a signal. Wire the lever to it and open it.",
			List.of(
				"A copper line can turn corners. It only has to touch the door at the end.",
				"The door is powered from the block in front of it, on your side of the wall.",
				"Lay six copper blocks east from the lever, turn north with two more up to the door, then flip the lever on."),
			2, () -> List.of(new ItemStack(fresh().asItem(), 8)),
			room -> {
				room.row(0, Room.WIDTH - 1, 0, 2, Blocks.TUFF_BRICKS);
				room.row(0, Room.WIDTH - 1, 1, 2, Blocks.TUFF_BRICKS);
				room.door(8, 0, 2);
				room.lever(2, 5);
			},
			(room, player) -> {
				room.row(3, 8, 0, 5, fresh());
				room.set(8, 0, 4, fresh());
				room.set(8, 0, 3, fresh());
				room.pull(2, 5);
			},
			null,
			room -> room.open(8, 0, 2), null),

		new Puzzle("Up the wall",
			"The lamp sits on top of the wall, three blocks up. Redstone dust can't climb a wall, but copper can.",
			List.of(
				"Copper carries a signal up as easily as along the floor. Stack it.",
				"Run the line to the foot of the wall, then up the wall's face until it touches the lamp.",
				"Three copper blocks north from the lever to the wall, three more stacked up its face, then flip the lever on."),
			2, () -> List.of(new ItemStack(fresh().asItem(), 6)),
			room -> {
				for (int up = 0; up < 3; up++) room.row(0, Room.WIDTH - 1, up, 0, Blocks.TUFF_BRICKS);
				room.set(5, 3, 0, Blocks.REDSTONE_LAMP);
				room.lever(5, 4);
			},
			(room, player) -> {
				for (int south = 1; south <= 3; south++) room.set(5, 0, south, fresh());
				for (int up = 1; up <= 3; up++) room.set(5, up, 1, fresh());
				room.pull(5, 4);
			},
			(room, player) -> {
				for (int south = 1; south <= 3; south++) room.set(5, 0, south, fresh());
				for (int up = 1; up <= 2; up++) room.set(5, up, 1, fresh());
				room.pull(5, 4);
			},
			room -> room.lit(5, 3, 0), null),

		new Puzzle("Ring the bell",
			"Press the button and ring the bell. The button is on a pillar, and the bell is across the room.",
			List.of(
				"A button powers the block it's pressed into, and that block hands the signal to copper touching it.",
				"The bottom of the pillar isn't powered, only the block the button is on. Your line has to touch that one.",
				"Put a copper block against the pillar beside the button, one under it, and four more along the floor to the bell. Then press."),
			1, () -> List.of(new ItemStack(fresh().asItem(), 6)),
			room -> {
				room.set(2, 0, 2, Blocks.TUFF_BRICKS);
				room.set(2, 1, 2, Blocks.TUFF_BRICKS);
				room.button(2, 1, 3);
				room.bell(8, 2);
			},
			(room, player) -> {
				room.set(3, 1, 2, fresh());
				room.row(3, 7, 0, 2, fresh());
				room.press(2, 1, 3);
			},
			(room, player) -> {
				room.row(3, 7, 0, 2, fresh());
				room.press(2, 1, 3);
			},
			room -> room.ringing(8, 2), null),

		new Puzzle("Weathered",
			"Most of your copper is weathered, and weathered copper eats the signal as it goes. Get enough of it to the lamp.",
			List.of(
				"A lever gives a signal of 15. Fresh copper passes it on whole, but each weathered block takes 2.",
				"Nine weathered blocks would take 18, more than the lever has. Your two fresh blocks cost nothing.",
				"Use both fresh blocks and seven weathered ones, in any order: 15 less 14 leaves 1, enough to light it. Then flip the lever."),
			2, () -> List.of(new ItemStack(Blocks.COPPER_BLOCK.waxed().weathered().asItem(), 9), new ItemStack(fresh().asItem(), 2)),
			room -> {
				room.lever(0, 3);
				room.set(Room.WIDTH - 1, 0, 3, Blocks.REDSTONE_LAMP);
			},
			(room, player) -> {
				room.row(1, 2, 0, 3, fresh());
				room.row(3, 9, 0, 3, Blocks.COPPER_BLOCK.waxed().weathered());
				room.pull(0, 3);
			},
			(room, player) -> {
				room.set(1, 0, 3, fresh());
				room.row(2, 9, 0, 3, Blocks.COPPER_BLOCK.waxed().weathered());
				room.pull(0, 3);
			},
			room -> room.lit(Room.WIDTH - 1, 0, 3), null),

		new Puzzle("Scrape it",
			"This old line is fully oxidized, and it eats the whole signal before the lamp. You can't break it, but you have an axe.",
			List.of(
				"Oxidized copper takes 3 a block. Six of them take 18, and the lever only gives 15.",
				"Right-click copper with an axe to scrape a stage of weathering off it. Each scrape saves the signal 1.",
				"Scrape four of the blocks once each, or two of them twice, then flip the lever: 15 less 14 leaves 1."),
			2, () -> List.of(new ItemStack(Items.IRON_AXE)),
			room -> {
				room.lever(2, 3);
				room.row(3, 8, 0, 3, Blocks.COPPER_BLOCK.weathering().oxidized());
				room.set(9, 0, 3, Blocks.REDSTONE_LAMP);
			},
			(room, player) -> {
				room.row(3, 6, 0, 3, Blocks.COPPER_BLOCK.weathering().weathered());
				room.pull(2, 3);
			},
			(room, player) -> {
				room.row(3, 5, 0, 3, Blocks.COPPER_BLOCK.weathering().weathered());
				room.pull(2, 3);
			},
			room -> room.lit(9, 0, 3), null),

		new Puzzle("Over the top",
			"The lamp is behind a glass wall, and nothing gets through glass. Go over it. Your copper is oxidized, but you have two blocks of gold.",
			List.of(
				"Gold never weathers, so it carries a signal and loses nothing. Oxidized copper loses 3 a block.",
				"Over the wall and down to the lamp takes six blocks at the least. Six oxidized ones would take 18.",
				"Two gold blocks north of the lever, one on the other, then four oxidized ones: up a step, across the top of the wall, and down onto the lamp. Then flip the lever."),
			2, () -> List.of(new ItemStack(Blocks.COPPER_BLOCK.waxed().oxidized().asItem(), 6), new ItemStack(Items.GOLD_BLOCK, 2)),
			room -> {
				room.row(0, Room.WIDTH - 1, 0, 3, Blocks.GLASS);
				room.row(0, Room.WIDTH - 1, 1, 3, Blocks.GLASS);
				room.set(5, 0, 2, Blocks.REDSTONE_LAMP);
				room.lever(5, 5);
			},
			(room, player) -> {
				overTheTop(room, 2);
				room.pull(5, 5);
			},
			(room, player) -> {
				overTheTop(room, 1);
				room.pull(5, 5);
			},
			room -> room.lit(5, 0, 2), null),

		new Puzzle("The loft door",
			"The iron door is up on the ledge. Wire the lever to it with what you have: three blocks of gold, five of old oxidized copper, and an axe.",
			List.of(
				"It's eight blocks from the lever to the door at the least: along the floor, up the face of the ledge, and onto it in front of the door.",
				"Three gold and five oxidized cost exactly 15, and the door needs at least 1 to reach it. One scrape is all it takes.",
				"Gold for the first three blocks north of the lever, then the five oxidized ones on to the door, then scrape any one of them once with the axe. Flip the lever."),
			2, () -> List.of(new ItemStack(Items.GOLD_BLOCK, 3), new ItemStack(Blocks.COPPER_BLOCK.weathering().oxidized().asItem(), 5), new ItemStack(Items.IRON_AXE)),
			room -> {
				for (int up = 0; up < 3; up++) {
					room.row(0, Room.WIDTH - 1, up, 0, Blocks.TUFF_BRICKS);
					room.row(0, Room.WIDTH - 1, up, 1, Blocks.TUFF_BRICKS);
				}
				room.door(5, 3, 0);
				room.lever(5, 6);
			},
			(room, player) -> {
				toTheLoft(room);
				room.set(5, 3, 1, Blocks.COPPER_BLOCK.weathering().weathered());
				room.pull(5, 6);
			},
			(room, player) -> {
				toTheLoft(room);
				room.pull(5, 6);
			},
			room -> room.open(5, 3, 0), null),

		new Puzzle("The kick",
			"The line to the bulb eats 18, more than any button gives. Wrap the iron in copper, then press the button.",
			List.of(
				"Copper wrapped round iron is a coil, and a coil fights change: when its feed lets go, it kicks back harder than redstone ever could, one past 15 for each turn of copper.",
				"Six oxidized blocks take 18, so the kick has to be 19: four turns. A button lets go by itself.",
				"Ring the iron with copper on all four sides, all four blocks up, sixteen in all. Press the button, and when it lets go the bulb lights."),
			2, () -> List.of(new ItemStack(fresh().asItem(), 16)),
			room -> {
				room.set(0, 0, 4, Blocks.TUFF_BRICKS);
				room.set(0, 1, 4, Blocks.TUFF_BRICKS);
				room.button(0, 1, 5);
				for (int up = 0; up < 4; up++) room.set(2, up, 4, Blocks.IRON_BLOCK);
				room.row(4, 9, 0, 4, Blocks.COPPER_BLOCK.waxed().oxidized());
				room.set(10, 0, 4, bulb());
			},
			(room, player) -> {
				coil(room, 2, 0, 4, 4);
				room.press(0, 1, 5);
			},
			(room, player) -> {
				coil(room, 2, 0, 3, 4);
				room.press(0, 1, 5);
			},
			room -> room.bulbLit(10, 0, 4), null),

		new Puzzle("Step it up",
			"The coil at the bottom is fed by the lever, and the line to the bulb on the ledge eats 17. Wrap the iron above the bare block in a second coil, then flip the lever on.",
			List.of(
				"Two coils on one column of iron are a transformer: a change in one crosses to the other, and more turns on the far side step it up past anything redstone makes.",
				"Only the change crosses, as the lever flips, never a steady signal. The second coil gives one past 15 for each turn it has, and the line takes 17.",
				"Ring the iron with copper on all four sides for three blocks up, starting above the bare one, twelve in all. Then flip the lever on."),
			2, () -> List.of(new ItemStack(fresh().asItem(), 12)),
			room -> {
				room.lever(0, 4);
				for (int up = 0; up < 6; up++) room.set(2, up, 4, Blocks.IRON_BLOCK);
				coil(room, 2, 0, 1, 4);
				for (int up = 0; up < 2; up++) room.row(4, 10, up, 4, Blocks.TUFF_BRICKS);
				room.row(4, 8, 2, 4, Blocks.COPPER_BLOCK.waxed().oxidized());
				room.set(9, 2, 4, Blocks.COPPER_BLOCK.waxed().weathered());
				room.set(10, 2, 4, bulb());
			},
			(room, player) -> {
				coil(room, 2, 2, 3, 4);
				room.pull(0, 4);
			},
			(room, player) -> {
				coil(room, 2, 2, 2, 4);
				room.pull(0, 4);
			},
			room -> room.bulbLit(10, 2, 4), null),

		new Puzzle("Only for you",
			"This door should open for a person and nothing else. Put the player detector on the step, wire it to the door, and stand on it.",
			List.of(
				"A player detector gives a signal only while a player stands on it, and powers the block under it too.",
				"The step under the detector is powered, so copper touching the step carries the signal on.",
				"Detector on the step, five copper blocks from the step's east side along the floor and north to the door. Then stand on the detector."),
			2, () -> List.of(new ItemStack(detector().asItem()), new ItemStack(fresh().asItem(), 5)),
			room -> {
				room.row(0, Room.WIDTH - 1, 0, 3, Blocks.TUFF_BRICKS);
				room.row(0, Room.WIDTH - 1, 1, 3, Blocks.TUFF_BRICKS);
				room.door(5, 0, 3);
				room.set(2, 0, 6, Blocks.TUFF_BRICKS);
			},
			(room, player) -> {
				room.set(2, 1, 6, detector());
				room.row(3, 5, 0, 6, fresh());
				room.set(5, 0, 5, fresh());
				room.set(5, 0, 4, fresh());
				if (player != null) {
					net.minecraft.core.BlockPos on = room.at(2, 1, 6);
					player.teleportTo(room.level(), on.getX() + 0.5, on.getY() + 0.2, on.getZ() + 0.5, java.util.Set.of(), 0F, 0F, true);
				}
			},
			null,
			room -> room.open(5, 0, 3) && room.powered(2, 1, 6), PLAYER_DETECTOR)
	);

	/** Copper that never weathers and costs nothing: what most levels hand out. */
	static Block fresh() {
		return Blocks.COPPER_BLOCK.waxed().unaffected();
	}

	private static Block detector() {
		return BuiltInRegistries.BLOCK.getValue(Identifier.fromNamespaceAndPath(PLAYER_DETECTOR, "player_detector"));
	}

	private static Block bulb() {
		return Blocks.COPPER_BULB.waxed().unaffected();
	}

	/** Copper on all four sides of the iron at {@code east, south}, from {@code up} for this many turns. */
	private static void coil(Room room, int east, int up, int turns, int south) {
		for (int turn = up; turn < up + turns; turn++) {
			for (Direction dir : Direction.Plane.HORIZONTAL) room.set(east + dir.getStepX(), turn, south + dir.getStepZ(), fresh());
		}
	}

	/** Over the glass wall with this many gold blocks at the start and oxidized copper the rest of the way. */
	private static void overTheTop(Room room, int gold) {
		int[][] path = {{0, 4}, {1, 4}, {2, 4}, {2, 3}, {2, 2}, {1, 2}};
		for (int i = 0; i < path.length; i++) {
			room.set(5, path[i][0], path[i][1], i < gold ? Blocks.GOLD_BLOCK : Blocks.COPPER_BLOCK.waxed().oxidized());
		}
	}

	/** Lever to loft door: three gold, then five oxidized. */
	private static void toTheLoft(Room room) {
		int[][] path = {{0, 5}, {0, 4}, {0, 3}, {0, 2}, {1, 2}, {2, 2}, {3, 2}, {3, 1}};
		for (int i = 0; i < path.length; i++) {
			room.set(5, path[i][0], path[i][1], i < 3 ? Blocks.GOLD_BLOCK : Blocks.COPPER_BLOCK.weathering().oxidized());
		}
	}
}
