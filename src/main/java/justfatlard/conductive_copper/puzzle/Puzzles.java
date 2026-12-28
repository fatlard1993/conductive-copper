package justfatlard.conductive_copper.puzzle;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import justfatlard.conductive_copper.Quartz;
import justfatlard.conductive_copper.block.CarbonizedBamboo;
import justfatlard.conductive_copper.block.Filament;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.jspecify.annotations.Nullable;

/**
 * The levels, easiest first, each teaching one more thing about a copper line: that it carries at
 * all, round a corner to a door, up a wall, what a button powers, what weathering costs, scraping
 * it back, gold, and all of it at once; then high voltage, a coil's kick and a transformer stepping
 * a change up, past anything redstone makes. After those, the rest of what metal does, a part at a
 * time: capacitors and quartz, water and sulfur, heat and cold, the filament lamp and the gate, high
 * voltage and lightning. Each level hands out only the blocks it needs, and its last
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
	 * @param goal     what to do, never how, kept in the corner of the screen: a few words, with no full stop
	 * @param task     what the lineworker asks for, when clicked
	 * @param hints    asked for one at a time: the idea, then a nudge, then the answer
	 * @param hold     seconds the check must hold without a break before it counts
	 * @param kit      the blocks and tools handed out for it, before any spares
	 * @param answer   the blocks of the answer in the last hint, set as the tests set them
	 * @param nearMiss a wrong answer that looks right, which the tests check is not solved, or null
	 * @param needs    the mod id of a block the level is built around, left out without it, or null
	 * @param tend     what the room does of itself, once a second just before the check: a mill's wheel
	 *                 turning, heat felt at once rather than in minutes, water a player's block pushed out
	 *                 put back. It works from what stands in the room, so it goes on after a restart
	 * @param settles  the most seconds the answer takes to come true, for the tests to wait
	 * @param gauge    the lamp, bulb or bell the player is told the strength arriving at, or null where it
	 *                 would give the answer away or say nothing of what is wrong
	 */
	record Puzzle(String name, String goal, String task, List<String> hints, int hold, Kit kit, Build build, Answer answer,
			@Nullable Answer nearMiss, Check solved, @Nullable String needs, Build tend, int settles, @Nullable Gauge gauge) {
		Puzzle(String name, String goal, String task, List<String> hints, int hold, Kit kit, Build build, Answer answer,
				@Nullable Answer nearMiss, Check solved, @Nullable String needs) {
			this(name, goal, task, hints, hold, kit, build, answer, nearMiss, solved, needs, room -> {}, 3, null);
		}

		Puzzle tended(Build tend) {
			return new Puzzle(name, goal, task, hints, hold, kit, build, answer, nearMiss, solved, needs, tend, settles, gauge);
		}

		Puzzle settling(int seconds) {
			return new Puzzle(name, goal, task, hints, hold, kit, build, answer, nearMiss, solved, needs, tend, seconds, gauge);
		}

		Puzzle read(String what, int east, int up, int south) {
			return new Puzzle(name, goal, task, hints, hold, kit, build, answer, nearMiss, solved, needs, tend, settles, new Gauge(what, east, up, south));
		}
	}

	/** Something in a room that a signal is meant to reach: "lamp", and where it is. */
	record Gauge(String what, int east, int up, int south) {}

	/** A run of levels about one thing, from the level called {@code first} to the next chapter's. */
	record Chapter(String name, String first) {}

	static final List<Chapter> CHAPTERS = List.of(
		new Chapter("First wires", "First wire"),
		new Chapter("Old copper", "Weathered"),
		new Chapter("Coils and callers", "The kick"),
		new Chapter("Capacitors", "Hold that light"),
		new Chapter("Quartz", "The doormat"),
		new Chapter("Water", "Mind the gap"),
		new Chapter("Heat and cold", "Chill the line"),
		new Chapter("Light", "Make a light"),
		new Chapter("High voltage", "The booster"),
		new Chapter("The kitchen", "The ice box"));

	/** The name of the chapter a level is in. */
	static String chapter(Puzzle puzzle) {
		String chapter = CHAPTERS.getFirst().name();
		for (Puzzle each : ALL) {
			for (Chapter starts : CHAPTERS) {
				if (starts.first().equals(each.name())) chapter = starts.name();
			}
			if (each == puzzle) break;
		}
		return chapter;
	}

	private static final String PLAYER_DETECTOR = "player-detector-justfatlard";
	private static final String LETS_COOK = "lets-cook-justfatlard";

	static final List<Puzzle> ALL = List.of(
		new Puzzle("First wire",
			"Join the lever to the lamp",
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
			room -> room.lit(8, 0, 3), null).read("lamp", 8, 0, 3),

		new Puzzle("The iron door",
			"Open the iron door with the lever",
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
			"Light the lamp on top of the wall",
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
			room -> room.lit(5, 3, 0), null).read("lamp", 5, 3, 0),

		new Puzzle("Ring the bell",
			"Ring the bell with the button",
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
			room -> room.ringing(8, 2), null).read("bell", 8, 0, 2),

		new Puzzle("Weathered",
			"Get enough signal to the lamp",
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
			room -> room.lit(Room.WIDTH - 1, 0, 3), null).read("lamp", Room.WIDTH - 1, 0, 3),

		new Puzzle("Scrape it",
			"Light the lamp down the old line",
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
			room -> room.lit(9, 0, 3), null).read("lamp", 9, 0, 3),

		new Puzzle("Over the top",
			"Light the lamp behind the glass",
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
			room -> room.lit(5, 0, 2), null).read("lamp", 5, 0, 2),

		new Puzzle("The loft door",
			"Open the iron door up on the ledge",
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
			"Light the bulb with the button",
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
			room -> room.bulbLit(10, 0, 4), null).read("bulb", 10, 0, 4),

		new Puzzle("Step it up",
			"Light the bulb up on the ledge",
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
			room -> room.bulbLit(10, 2, 4), null).read("bulb", 10, 2, 4),

		new Puzzle("Only for you",
			"Make the door open when you stand there",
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
			room -> room.open(5, 0, 3) && room.powered(2, 1, 6), PLAYER_DETECTOR),

		// --- Storing it: capacitors and quartz ---

		new Puzzle("Hold that light",
			"Keep the lamp lit after you let go",
			"One press of the button, and the lamp has to stay lit for five seconds after the button has let go.",
			List.of(
				"Two copper blocks with one block of wool between them are a capacitor. It fills while it's fed, and gives it back slowly.",
				"Wool doesn't carry a signal, but a full capacitor feeds the lines on both its sides. It can stand right in the line.",
				"Copper beside the button's block, then the wool, then copper against the lamp. Press the button once."),
			5, () -> List.of(new ItemStack(fresh().asItem(), 3), new ItemStack(Blocks.WOOL.white())),
			room -> {
				room.set(3, 0, 3, Blocks.TUFF_BRICKS);
				room.button(3, 0, 4);
				room.set(7, 0, 3, Blocks.REDSTONE_LAMP);
			},
			(room, player) -> {
				room.row(4, 6, 0, 3, fresh());
				room.set(5, 0, 3, Blocks.WOOL.white());
				room.press(3, 0, 4);
			},
			(room, player) -> {
				room.row(4, 6, 0, 3, fresh());
				room.press(3, 0, 4);
			},
			room -> room.lit(7, 0, 3) && !room.powered(3, 0, 4), null).read("lamp", 7, 0, 3),

		new Puzzle("The mill",
			"Keep the lamp lit while the lever rests",
			"The mill works this lever: six seconds on, six seconds off, over and over. Keep the lamp lit right through, for a whole turn of the wheel.",
			List.of(
				"What you put between a capacitor's plates decides how much it holds. Wool holds least. Glazed terracotta holds eight times as much.",
				"The old copper takes 12, so the lamp needs 13 or more left in the capacitor all through the rest. Wool leaks down past that in about four seconds.",
				"Copper, then the glazed terracotta, then copper, filling the gap. It fills slowly, so give it two or three turns of the wheel."),
			12, () -> List.of(new ItemStack(fresh().asItem(), 3), new ItemStack(Blocks.WOOL.white()), new ItemStack(Blocks.GLAZED_TERRACOTTA.yellow())),
			room -> {
				room.lever(1, 3);
				room.set(2, 0, 3, fresh());
				room.row(6, 9, 0, 3, oxidized());
				room.set(10, 0, 3, Blocks.REDSTONE_LAMP);
			},
			(room, player) -> {
				room.row(3, 5, 0, 3, fresh());
				room.set(4, 0, 3, Blocks.GLAZED_TERRACOTTA.yellow());
			},
			(room, player) -> {
				room.row(3, 5, 0, 3, fresh());
				room.set(4, 0, 3, Blocks.WOOL.white());
			},
			room -> room.lit(10, 0, 3), null).read("lamp", 10, 0, 3)
			.tended(room -> room.work(1, 3, milling(room))).settling(30),

		new Puzzle("The doormat",
			"Ring the bell by stepping on the mark",
			"No button here, only a pale mark in the floor. Make the bell ring when somebody steps there.",
			List.of(
				"Quartz squeezed underfoot gives a kick of electricity to the copper touching it. It isn't a wire, though, and carries nothing itself.",
				"You're heavy enough for 15. Something you throw on it only makes 4, and the old copper in this line takes 6. Creep across and it feels nothing.",
				"The quartz block on the mark, two copper blocks from its east side to the old line, two more from the line's far end north to the bell. Then hop up on the quartz."),
			1, () -> List.of(new ItemStack(Blocks.QUARTZ_BLOCK), new ItemStack(fresh().asItem(), 4)),
			room -> {
				room.set(2, -1, 5, Blocks.QUARTZ_BRICKS);
				room.row(5, 7, 0, 5, weathered());
				room.bell(8, 3);
			},
			(room, player) -> {
				doormat(room);
				room.step(2, 0, 5, player);
			},
			(room, player) -> {
				doormat(room);
				Quartz.squeeze(room.level(), room.at(2, 0, 5), Quartz.LIGHT);
			},
			room -> room.is(2, 0, 5, Blocks.QUARTZ_BLOCK) && room.ringing(8, 3), null).read("bell", 8, 0, 3),

		new Puzzle("Every second",
			"Make the bell keep ringing by itself",
			"The redstone block is always on, so a bell wired to it rings once and that's that. Make it keep ringing, with nobody touching anything.",
			List.of(
				"A bell rings as its signal arrives, not while it lasts. It has to come and go, again and again.",
				"Chiseled quartz with power beside it is a clock: once a second it gives a short pulse to the copper touching it. The bell itself isn't copper, so it needs some in between.",
				"The chiseled quartz against the redstone block, then five copper blocks from it to the bell."),
			5, () -> List.of(new ItemStack(Blocks.CHISELED_QUARTZ_BLOCK), new ItemStack(fresh().asItem(), 6)),
			room -> {
				room.set(1, 0, 3, Blocks.REDSTONE_BLOCK);
				room.bell(8, 3);
			},
			(room, player) -> {
				room.set(2, 0, 3, Blocks.CHISELED_QUARTZ_BLOCK);
				room.row(3, 7, 0, 3, fresh());
			},
			(room, player) -> room.row(2, 7, 0, 3, fresh()),
			room -> room.tolling(8, 0, 3), null),

		new Puzzle("The porch light",
			"Step on, walk off, and leave it lit",
			"Step on the mark and walk away, and the porch lamp should stay on behind you for five seconds.",
			List.of(
				"You know both halves: quartz makes a pulse underfoot, and a capacitor keeps what it's given.",
				"One footstep is a very short pulse. A big capacitor hardly starts to fill in that time, and a small one gets enough.",
				"Quartz on the mark, then copper, wool, and copper to the lamp. Step on the quartz and off again."),
			5, () -> List.of(new ItemStack(Blocks.QUARTZ_BLOCK), new ItemStack(fresh().asItem(), 3), new ItemStack(Blocks.WOOL.white()),
				new ItemStack(Blocks.GLAZED_TERRACOTTA.yellow())),
			room -> {
				room.set(3, -1, 4, Blocks.QUARTZ_BRICKS);
				room.set(7, 0, 4, Blocks.REDSTONE_LAMP);
			},
			(room, player) -> {
				porch(room, Blocks.WOOL.white());
				room.step(3, 0, 4, player);
			},
			(room, player) -> {
				porch(room, Blocks.GLAZED_TERRACOTTA.yellow());
				room.step(3, 0, 4, player);
			},
			room -> room.is(3, 0, 4, Blocks.QUARTZ_BLOCK) && room.lit(7, 0, 4) && !room.stoodOn(3, 0, 4), null).read("lamp", 7, 0, 4),

		// --- Water, and what is in it ---

		new Puzzle("Mind the gap",
			"Light the lamp across the trough",
			"The power is already on, but there's a trough four blocks long between it and the lamp. You have one block of copper and a bucket of water.",
			List.of(
				"Water carries a signal too, just not very well.",
				"Still water takes 4 and running water takes 5 a block. Three blocks of it get through, and four don't.",
				"The copper block in one end of the trough, against the copper that's there, and the water poured in beside it."),
			2, () -> List.of(new ItemStack(Items.WATER_BUCKET), new ItemStack(fresh().asItem())),
			room -> {
				room.set(1, 0, 3, Blocks.REDSTONE_BLOCK);
				room.row(2, 3, 0, 3, fresh());
				room.row(4, 7, 0, 2, Blocks.TUFF_BRICKS);
				room.row(4, 7, 0, 4, Blocks.TUFF_BRICKS);
				room.set(8, 0, 3, fresh());
				room.set(9, 0, 3, Blocks.REDSTONE_LAMP);
			},
			(room, player) -> {
				room.set(4, 0, 3, fresh());
				room.set(5, 0, 3, Blocks.WATER);
			},
			(room, player) -> room.set(4, 0, 3, Blocks.WATER),
			room -> room.lit(9, 0, 3), null).read("lamp", 9, 0, 3)
			.tended(Room::refill),

		new Puzzle("Sulfur water",
			"Light the lamp across the full trough",
			"This trough is full, but it's five blocks long, and fresh water eats the whole signal before the lamp. You have three blocks of potent sulfur.",
			List.of(
				"It's what is dissolved in water that carries a signal. Water touching potent sulfur turns to acid, and acid carries it far better.",
				"Fresh water takes 4 a block and sulfur water takes 2, but only the water a sulfur block touches. In the water, sulfur is only in the way.",
				"Lay the sulfur on top of the water, building out from the rim, so each block sits over a different one of the five. Three take 6 and the other two take 8: 15 less 14 leaves 1. Then flip the lever."),
			2, () -> List.of(new ItemStack(Blocks.POTENT_SULFUR, 3)),
			room -> {
				room.lever(1, 3);
				room.set(2, 0, 3, fresh());
				room.set(8, 0, 3, fresh());
				room.set(9, 0, 3, Blocks.REDSTONE_LAMP);
				room.row(3, 7, 0, 2, Blocks.TUFF_BRICKS);
				room.row(3, 7, 0, 4, Blocks.TUFF_BRICKS);
				room.row(3, 7, 0, 3, Blocks.WATER);
			},
			(room, player) -> {
				room.row(3, 5, 1, 3, Blocks.POTENT_SULFUR);
				room.pull(1, 3);
			},
			(room, player) -> {
				room.row(3, 5, 1, 2, Blocks.POTENT_SULFUR);
				room.pull(1, 3);
			},
			room -> room.lit(9, 0, 3), null).read("lamp", 9, 0, 3)
			.tended(room -> room.spring(3, 7, 0, 3)),

		new Puzzle("The first battery",
			"Light the lamp from the pot of water",
			"No lever and no redstone, just a pot of sulfur water with copper in one side of it. Light the lamp from that.",
			List.of(
				"Two different metals in the same acid make a current. The copper is in it already.",
				"Iron is the other metal. The chain has to touch the water, so hang it from the beam, right over the pot.",
				"Hang the iron chain under the beam above the water, then four copper blocks from the pot's copper to the lamp. A battery is weak, only 4, but fresh copper loses none of it."),
			2, () -> List.of(new ItemStack(Items.IRON_CHAIN), new ItemStack(fresh().asItem(), 4)),
			room -> {
				room.set(3, 0, 3, Blocks.WATER);
				room.set(3, 0, 2, Blocks.POTENT_SULFUR);
				room.set(3, 0, 4, Blocks.GLASS);
				room.set(4, 0, 3, fresh());
				for (int up = 0; up < 3; up++) room.set(2, up, 3, Blocks.TUFF_BRICKS);
				room.set(3, 2, 3, Blocks.TUFF_BRICKS);
				room.set(9, 0, 3, Blocks.REDSTONE_LAMP);
			},
			(room, player) -> {
				room.set(3, 1, 3, upright(Blocks.IRON_CHAIN));
				room.row(5, 8, 0, 3, fresh());
			},
			(room, player) -> {
				room.set(4, 1, 3, upright(Blocks.IRON_CHAIN));
				room.row(5, 8, 0, 3, fresh());
			},
			room -> room.lit(9, 0, 3), null).read("lamp", 9, 0, 3)
			.tended(room -> {
				room.spring(3, 3, 0, 3);
				// A cell eats its iron, about a chain a day.
				room.owed(Blocks.IRON_CHAIN);
			}),

		// --- Heat and cold ---

		new Puzzle("Chill the line",
			"Light the lamp down the weathered line",
			"The far end of this line is weathered and takes 20, more than the lever has. No axe this time, only a block of blue ice.",
			List.of(
				"Cold metal is a better conductor. A freezing copper block costs the signal 1 less, but new copper costs nothing already and gains nothing.",
				"The cold runs about eight blocks along copper each way from the ice. Put it where the old copper gets the good of it, not the new.",
				"Set the blue ice against the weathered part, near the corner, then flip the lever. Ten blocks at 1 each leave 5 for the lamp."),
			2, () -> List.of(new ItemStack(Blocks.BLUE_ICE)),
			room -> {
				room.lever(0, 5);
				room.row(1, 5, 0, 5, fresh());
				room.row(6, 10, 0, 5, weathered());
				room.set(10, 0, 4, weathered());
				room.set(10, 0, 3, weathered());
				room.row(8, 10, 0, 2, weathered());
				room.set(7, 0, 2, Blocks.REDSTONE_LAMP);
			},
			(room, player) -> {
				room.set(8, 0, 4, Blocks.BLUE_ICE);
				room.pull(0, 5);
			},
			(room, player) -> {
				room.set(1, 0, 4, Blocks.BLUE_ICE);
				room.pull(0, 5);
			},
			room -> room.lit(7, 0, 2), null).read("lamp", 7, 0, 2),

		new Puzzle("Thaw",
			"Melt the ice, then light the lamp",
			"There's a block of ice in the middle of the line, walled in where you can't get at it. The iron beside it touches it, and there's magma in the corner.",
			List.of(
				"Ice carries nothing, but water does. Melt it and the line closes itself.",
				"Metal carries heat as well as a signal. The magma gives 10. Each copper block loses 1 on the way, and each iron block loses 3.",
				"Five blocks from the magma to the iron, all three copper and only two of the iron: that loses 9, and 1 is enough to melt ice. Mind your feet, the first few get hot. Then flip the lever."),
			2, () -> List.of(new ItemStack(fresh().asItem(), 3), new ItemStack(Items.IRON_BLOCK, 3)),
			room -> {
				room.lever(1, 2);
				// Gold, which carries no heat, so the way to the ice is through the iron.
				room.row(2, 4, 0, 2, Blocks.GOLD_BLOCK);
				room.row(6, 7, 0, 2, Blocks.GOLD_BLOCK);
				room.set(8, 0, 2, Blocks.REDSTONE_LAMP);
				room.set(5, 0, 1, Blocks.TUFF_BRICKS);
				room.set(5, 0, 3, Blocks.IRON_BLOCK);
				room.set(5, 1, 2, Blocks.GLASS);
				room.set(5, 0, 2, Blocks.ICE);
				room.set(10, 0, 4, Blocks.MAGMA_BLOCK);
				room.set(10, 1, 4, Blocks.TUFF_BRICKS);
			},
			(room, player) -> {
				room.row(7, 9, 0, 4, fresh());
				room.row(5, 6, 0, 4, Blocks.IRON_BLOCK);
				room.pull(1, 2);
			},
			(room, player) -> {
				room.row(8, 9, 0, 4, fresh());
				room.row(5, 7, 0, 4, Blocks.IRON_BLOCK);
				room.pull(1, 2);
			},
			room -> room.lit(8, 0, 2), null).read("lamp", 8, 0, 2)
			.tended(room -> room.feelHeat(5, 0, 2)),

		new Puzzle("No lever",
			"Light the lamp from the magma and ice",
			"No lever, no button, no battery. There's magma in one post and blue ice in the other, and that's enough to light the lamp.",
			List.of(
				"Where copper meets iron at one heat, and meets it again at another, the difference makes a signal.",
				"One run of iron, hot at one end and cold at the other, with copper on both ends. Only the copper at the warm end carries anything.",
				"In a row along the posts, from the lamp: copper, the three iron blocks with the first against the magma and the last against the ice, then the other copper."),
			2, () -> List.of(new ItemStack(fresh().asItem(), 2), new ItemStack(Items.IRON_BLOCK, 3)),
			room -> {
				room.set(4, 0, 2, Blocks.MAGMA_BLOCK);
				room.set(4, 1, 2, Blocks.TUFF_BRICKS);
				room.set(6, 0, 2, Blocks.BLUE_ICE);
				room.set(6, 1, 2, Blocks.TUFF_BRICKS);
				room.set(2, 0, 3, Blocks.REDSTONE_LAMP);
			},
			(room, player) -> couple(room),
			(room, player) -> {
				couple(room);
				room.set(7, 0, 3, Blocks.AIR);
				room.set(4, 1, 3, fresh());
			},
			room -> room.lit(2, 0, 3), null).read("lamp", 2, 0, 3),

		new Puzzle("Light the brazier",
			"Light the coal, but not the wool",
			"Set the coal alight with hot copper from the lava. There's a bale of wool in the way, and it had better not catch. Hot copper burns feet too, so sneak over it or go round.",
			List.of(
				"Hot metal sets fire to what it touches: coal, and wool just as well.",
				"The lava gives 15 and each copper block loses 1. It takes 8 to start a fire, so eight blocks is as far as it goes.",
				"Start on the south side of the cauldron and run all eight copper blocks straight east, one row clear of the wool, to the coal's south side. If the wool caught, take away the copper beside it and you'll get a new bale."),
			2, () -> List.of(new ItemStack(fresh().asItem(), 8)),
			room -> {
				room.set(1, 0, 4, Blocks.LAVA_CAULDRON);
				room.set(1, 1, 4, Blocks.TUFF_BRICKS);
				room.set(4, 0, 3, Blocks.WOOL.white());
				room.set(8, 0, 4, Blocks.COAL_BLOCK);
			},
			(room, player) -> room.row(1, 8, 0, 5, fresh()),
			(room, player) -> room.row(2, 7, 0, 4, fresh()),
			room -> room.get(8, 1, 4).is(Blocks.FIRE) && room.is(4, 0, 3, Blocks.WOOL.white()) && !room.burning(4, 0, 3), null)
			.tended(room -> {
				room.evict(4, 0, 3, Blocks.WOOL.white());
				room.evict(8, 0, 4, Blocks.COAL_BLOCK);
				if (!room.hotBeside(4, 0, 3)) {
					room.douse(4, 0, 3);
					if (!room.is(4, 0, 3, Blocks.WOOL.white())) room.set(4, 0, 3, Blocks.WOOL.white());
				}
				if (!room.hotBeside(8, 0, 4)) room.douse(8, 0, 4);
				if (!room.is(8, 0, 4, Blocks.COAL_BLOCK)) room.set(8, 0, 4, Blocks.COAL_BLOCK);
				room.feelHeat(4, 0, 3);
				room.feelHeat(8, 0, 4);
			}),

		// --- Light, and how much of it ---

		new Puzzle("Make a light",
			"Build a lamp and light it",
			"The stores are out of lamps. You have a stalk of charred bamboo and five blocks of glass, so make one.",
			List.of(
				"Carbon glows when a signal runs through it, as long as no air gets to it.",
				"The bamboo carries a signal only from end to end, so stand it on the copper. Then every other side of it wants glass.",
				"Two copper blocks east from the lever, the bamboo standing on the second, glass on its four sides and the fifth on top. Then flip the lever."),
			2, () -> List.of(new ItemStack(fresh().asItem(), 2), new ItemStack(CarbonizedBamboo.ITEM), new ItemStack(Items.GLASS, 5)),
			room -> room.lever(3, 3),
			(room, player) -> {
				room.row(4, 5, 0, 3, fresh());
				room.set(5, 1, 3, upright(CarbonizedBamboo.BLOCK));
				glaze(room, 5, 1, 3);
				room.pull(3, 3);
			},
			(room, player) -> {
				room.row(4, 5, 0, 3, fresh());
				room.set(5, 1, 3, upright(CarbonizedBamboo.BLOCK));
				glaze(room, 5, 1, 3);
				room.set(5, 2, 3, Blocks.AIR);
				room.pull(3, 3);
			},
			Room::glowing, null),

		new Puzzle("Not too bright",
			"Match the lamp by the east wall",
			"Make your lamp glow exactly as bright as the one by the east wall. The dust along the back is a gauge: it should light as far as the post. There are four gaps and five blocks.",
			List.of(
				"This lamp glows as brightly as the signal it gets. Each stage of weathering costs the signal 1 more: fresh takes nothing, then 1, 2 and 3.",
				"The dust shows what's left, one glowing piece for each. The post is at the seventh, so the four blocks between them have to take 8 of the lever's 15.",
				"Both oxidized blocks, the weathered one and the fresh one: 3, 3, 2 and 0. Leave the slightly brown exposed one out, and flip the lever."),
			2, () -> List.of(new ItemStack(fresh().asItem()), new ItemStack(exposed().asItem()), new ItemStack(weathered().asItem()), new ItemStack(oxidized().asItem(), 2)),
			room -> {
				room.lever(8, 3);
				room.row(1, 3, 0, 3, fresh());
				room.set(1, 0, 2, fresh());
				for (int east = 1; east < Room.WIDTH; east++) room.join(east, 0, 1, Blocks.REDSTONE_WIRE);
				room.set(7, 0, 0, Blocks.CHISELED_TUFF);
				// The lamp to match, on a line of its own that loses the same 8.
				room.set(6, 0, 5, Blocks.REDSTONE_BLOCK);
				room.row(7, 8, 0, 5, oxidized());
				room.set(9, 0, 5, weathered());
				room.set(9, 0, 6, fresh());
				room.set(9, 1, 6, upright(CarbonizedBamboo.BLOCK));
				glaze(room, 9, 1, 6);
				room.set(3, 1, 3, upright(CarbonizedBamboo.BLOCK));
				glaze(room, 3, 1, 3);
			},
			(room, player) -> {
				room.row(6, 7, 0, 3, oxidized());
				room.set(5, 0, 3, weathered());
				room.set(4, 0, 3, fresh());
				room.pull(8, 3);
			},
			(room, player) -> {
				room.row(6, 7, 0, 3, oxidized());
				room.set(5, 0, 3, exposed());
				room.set(4, 0, 3, fresh());
				room.pull(8, 3);
			},
			// Seven on the dust, and the bamboo takes 2 of it.
			room -> room.glow(3, 1, 3) == 5 && room.glow(9, 1, 6) == 5, null),

		new Puzzle("The gate",
			"Light the lamp past the quartz pillar",
			"There's a quartz pillar in this line, and nothing gets past it. Two copper blocks aren't enough to go round it, but they're enough to open it.",
			List.of(
				"A quartz pillar lying in a line is a gate. A signal at its side decides how much goes through from end to end.",
				"With nothing at its side it's shut. With 15 there it's wide open, and the line on the lever's side of it has 15 to spare.",
				"One copper block beside the last copper before the pillar, and one next to that, against the pillar's own side. Then flip the lever."),
			2, () -> List.of(new ItemStack(fresh().asItem(), 2)),
			room -> {
				room.lever(1, 3);
				room.row(2, 4, 0, 3, fresh());
				room.set(5, 0, 3, Blocks.QUARTZ_PILLAR.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X));
				room.row(6, 7, 0, 3, fresh());
				room.set(8, 0, 3, Blocks.REDSTONE_LAMP);
			},
			(room, player) -> {
				room.row(4, 5, 0, 4, fresh());
				room.pull(1, 3);
			},
			(room, player) -> {
				room.row(5, 6, 0, 4, fresh());
				room.pull(1, 3);
			},
			room -> room.lit(8, 0, 3), null).read("lamp", 8, 0, 3),

		// --- High voltage and lightning ---

		new Puzzle("The booster",
			"Get the coil's kick to the bulb",
			"Somebody put a repeater in this line, and now the coil's kick never reaches the bulb. The kick is 19 and the line takes 18, so it ought to. Fix it, then press the button.",
			List.of(
				"Copper can carry up to 31, but redstone knows nothing past 15. Whatever goes through a repeater comes out as 15 at the most.",
				"The kick reaches the repeater as 16 and leaves it as 15, and the last five blocks take 15. It has to stay in copper the whole way.",
				"Three copper blocks beside the repeater, joining the copper before it to the copper after it. Then press the button, and the bulb lights as it lets go."),
			2, () -> List.of(new ItemStack(fresh().asItem(), 3)),
			room -> {
				room.set(0, 0, 4, Blocks.TUFF_BRICKS);
				room.set(0, 1, 4, Blocks.TUFF_BRICKS);
				room.button(0, 1, 5);
				for (int up = 0; up < 4; up++) room.set(2, up, 4, Blocks.IRON_BLOCK);
				coil(room, 2, 0, 4, 4);
				room.set(4, 0, 4, oxidized());
				room.set(5, 0, 4, Blocks.REPEATER.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.WEST));
				room.row(6, 10, 0, 4, oxidized());
				room.set(10, 0, 3, bulb());
			},
			(room, player) -> {
				room.row(4, 6, 0, 3, fresh());
				room.press(0, 1, 5);
			},
			(room, player) -> {
				room.row(5, 6, 0, 3, fresh());
				room.press(0, 1, 5);
			},
			room -> room.bulbLit(10, 0, 3), null).read("bulb", 10, 0, 3),

		new Puzzle("The electric fence",
			"Make the bell ring once a second",
			"Make the fence bite once a second by itself. It takes 15 to get round it, so only more than redstone can keep the bell ringing. The frog will twitch too, but it never gets hurt.",
			List.of(
				"A real fence isn't live all the time. It's a coil, switched on and off, and each time it's cut off it kicks.",
				"Feed the coil from something that comes and goes: chiseled quartz beside power gives a pulse every second. The redstone block on its own never lets go, so the coil never kicks.",
				"Chiseled quartz against the redstone block, and copper on all four sides of the iron. One of the four touches the quartz, and the opposite one touches the fence."),
			4, () -> List.of(new ItemStack(Blocks.CHISELED_QUARTZ_BLOCK), new ItemStack(fresh().asItem(), 5)),
			room -> {
				room.set(1, 0, 4, Blocks.REDSTONE_BLOCK);
				room.set(4, 0, 4, Blocks.IRON_BLOCK);
				room.set(6, 0, 4, fresh());
				for (int east = 7; east <= 10; east++) room.join(east, 0, 4, Blocks.COPPER_BARS.waxed().weathered());
				for (int south = 3; south >= 1; south--) room.join(10, 0, south, Blocks.COPPER_BARS.waxed().weathered());
				room.join(9, 0, 1, Blocks.COPPER_BARS.waxed().exposed());
				room.bell(8, 1);
				for (int up = 1; up <= 2; up++) {
					for (Direction dir : Direction.Plane.HORIZONTAL) room.set(6 + dir.getStepX(), up, 4 + dir.getStepZ(), Blocks.GLASS);
				}
				room.set(6, 3, 4, Blocks.GLASS);
				room.creature(EntityTypes.FROG, 6, 1, 4);
			},
			(room, player) -> {
				room.set(2, 0, 4, Blocks.CHISELED_QUARTZ_BLOCK);
				coil(room, 4, 0, 1, 4);
			},
			(room, player) -> {
				room.set(2, 0, 4, fresh());
				coil(room, 4, 0, 1, 4);
			},
			room -> room.tolling(8, 0, 1), null).read("bell", 8, 0, 1)
			.settling(5),

		new Puzzle("Down to earth",
			"Save the chain from the lightning",
			"The lever calls a storm down on the rod. Each strike blows the iron chain and puts the lamp out. Give the lightning a better way to go, then stand clear and call it down.",
			List.of(
				"Lightning wants the earth, and mud is earth. If the line gets there, the strike goes with it and leaves everything else alone.",
				"Three copper blocks won't quite reach the mud. They don't have to: a signal can't cross air, but lightning jumps one block of it.",
				"All three copper blocks north from the copper after the chain, in line with the mud, with one block of air left between. Step off the copper and throw the lever."),
			2, () -> List.of(new ItemStack(fresh().asItem(), 3)),
			room -> {
				room.set(1, 0, 5, Blocks.REDSTONE_BLOCK);
				room.set(2, 0, 5, fresh());
				mast(room, 3, 5);
				room.set(4, 0, 5, fresh());
				room.set(5, 0, 5, chain());
				room.set(6, 0, 5, fresh());
				room.set(7, 0, 5, Blocks.REDSTONE_LAMP);
				room.set(6, 0, 0, Blocks.MUD);
				room.lever(9, 6);
				room.set(9, 0, 3, bulb());
			},
			(room, player) -> {
				for (int south = 2; south <= 4; south++) room.set(6, 0, south, fresh());
				room.pull(9, 6);
			},
			(room, player) -> {
				for (int south = 3; south <= 4; south++) room.set(6, 0, south, fresh());
				room.pull(9, 6);
			},
			// The bulb by the lever is lit by a strike, and goes out again if the chain blew.
			room -> room.bulbLit(9, 0, 3) && room.is(5, 0, 5, Blocks.IRON_CHAIN) && room.lit(7, 0, 5), null)
			.tended(room -> {
				room.evict(5, 0, 5, Blocks.IRON_CHAIN);
				if (!room.is(5, 0, 5, Blocks.IRON_CHAIN)) {
					room.set(5, 0, 5, chain());
					room.set(9, 0, 3, bulb());
				} else if (room.strikeWhenThrown(9, 6, 3, 2, 5)) {
					room.set(9, 0, 3, bulb().defaultBlockState().setValue(BlockStateProperties.LIT, true));
				}
			}).settling(5),

		new Puzzle("Jump start",
			"Bring the lightning to the golem",
			"This golem has rusted solid, and only lightning will shift it. The lever calls the storm down on the rod. Bring the strike to the golem, and don't stand on the copper.",
			List.of(
				"This time you want it to arc. A strike with nowhere else to go jolts everything its line touches, and knocks the rust off a golem.",
				"The mud steals it. Lightning jumps one block of air to get to earth, so the line has to stay at least two blocks of air away.",
				"From the south side of the mast run all eight copper blocks east, one row further from the mud than the straight way, to finish against the golem's south side. Step off and throw the lever. The copper stays hot for a while after."),
			1, () -> List.of(new ItemStack(fresh().asItem(), 8)),
			room -> {
				mast(room, 2, 3);
				room.set(5, 0, 1, Blocks.MUD);
				room.set(9, 0, 3, Blocks.COPPER_GOLEM_STATUE.weathering().oxidized().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH));
				room.lever(9, 6);
			},
			(room, player) -> {
				room.row(2, 9, 0, 4, fresh());
				room.pull(9, 6);
			},
			(room, player) -> {
				room.row(3, 8, 0, 3, fresh());
				room.pull(9, 6);
			},
			room -> !room.is(9, 0, 3, Blocks.COPPER_GOLEM_STATUE.weathering().oxidized()), null)
			.tended(room -> room.strikeWhenThrown(9, 6, 2, 2, 3)).settling(5),

		// --- Levels round another mod's block, last, so adding or removing the mod moves no other level's number ---

		new Puzzle("The ice box",
			"Bring the cold to the ice box",
			"The ice box is empty of ice, and the only blue ice is across the room. Bring the cold to it. No lever, nothing to switch on: it's cold you're carrying, not a signal.",
			List.of(
				"Cold runs along metal just as heat does. Any cold metal against the box will keep it.",
				"Copper loses 1 a block and iron loses 3, out of the ice's 15. Gold is the best wire there is, and carries no heat or cold at all.",
				"Fill the eight blocks between the ice and the box with all five copper and all three iron, in any order, and leave the gold out."),
			2, () -> List.of(new ItemStack(fresh().asItem(), 5), new ItemStack(Items.IRON_BLOCK, 3), new ItemStack(Items.GOLD_BLOCK, 2)),
			room -> {
				room.set(1, 0, 3, Blocks.BLUE_ICE);
				room.set(10, 0, 3, iceBox().defaultBlockState().trySetValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH));
			},
			(room, player) -> {
				room.row(2, 6, 0, 3, fresh());
				room.row(7, 9, 0, 3, Blocks.IRON_BLOCK);
			},
			(room, player) -> {
				room.row(2, 6, 0, 3, fresh());
				room.set(7, 0, 3, Blocks.IRON_BLOCK);
				room.row(8, 9, 0, 3, Blocks.GOLD_BLOCK);
			},
			room -> cold(room.get(10, 0, 3)), LETS_COOK)
	);

	/** Copper that never weathers and costs nothing: what most levels hand out. */
	static Block fresh() {
		return Blocks.COPPER_BLOCK.waxed().unaffected();
	}

	private static @Nullable Set<Block> handedOut;

	/** Every block some level hands out. */
	static Set<Block> handedOut() {
		if (handedOut == null) {
			Set<Block> blocks = new HashSet<>();
			for (Puzzle puzzle : ALL) {
				for (ItemStack stack : puzzle.kit().items()) {
					if (stack.getItem() instanceof BlockItem item) blocks.add(item.getBlock());
				}
			}
			handedOut = blocks;
		}
		return handedOut;
	}

	/** Copper that never weathers further, at the worst it gets. */
	private static Block oxidized() {
		return Blocks.COPPER_BLOCK.waxed().oxidized();
	}

	private static Block weathered() {
		return Blocks.COPPER_BLOCK.waxed().weathered();
	}

	private static Block exposed() {
		return Blocks.COPPER_BLOCK.waxed().exposed();
	}

	private static BlockState chain() {
		return Blocks.IRON_CHAIN.defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.X);
	}

	private static BlockState upright(Block block) {
		return block.defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.Y);
	}

	/** Two copper blocks up from the floor with a lightning rod on top. */
	private static void mast(Room room, int east, int south) {
		room.set(east, 0, south, fresh());
		room.set(east, 1, south, fresh());
		room.set(east, 2, south, Blocks.LIGHTNING_ROD.waxed().unaffected().defaultBlockState().setValue(BlockStateProperties.FACING, Direction.UP));
	}

	/** The mill's wheel turns for six seconds and rests for six. */
	private static boolean milling(Room room) {
		return room.level().getGameTime() / 20 % 12 < 6;
	}

	/** Glass on all four sides of the stalk standing there, and on top of it. */
	private static void glaze(Room room, int east, int up, int south) {
		for (Direction dir : Direction.Plane.HORIZONTAL) room.set(east + dir.getStepX(), up, south + dir.getStepZ(), Blocks.GLASS);
		room.set(east, up + 1, south, Blocks.GLASS);
	}

	/** Copper, three iron and copper again along the wall with the magma and the ice in it. */
	private static void couple(Room room) {
		room.set(3, 0, 3, fresh());
		room.row(4, 6, 0, 3, Blocks.IRON_BLOCK);
		room.set(7, 0, 3, fresh());
	}

	private static Block iceBox() {
		return BuiltInRegistries.BLOCK.getValue(Identifier.fromNamespaceAndPath(LETS_COOK, "ice_box"));
	}

	/** Whether the ice box there has cold in it, read by its property's name, since nothing here names its mod. */
	private static boolean cold(BlockState state) {
		return state.getValues().anyMatch(value -> value.property().getName().equals("cold") && Boolean.TRUE.equals(value.value()));
	}

	/** The quartz on its mark and the line from it to the bell, the old copper in the middle of it. */
	private static void doormat(Room room) {
		room.set(2, 0, 5, Blocks.QUARTZ_BLOCK);
		room.row(3, 4, 0, 5, fresh());
		room.set(8, 0, 5, fresh());
		room.set(8, 0, 4, fresh());
	}

	/** The quartz on its mark and a capacitor of this filling between it and the lamp. */
	private static void porch(Room room, Block filling) {
		room.set(3, 0, 4, Blocks.QUARTZ_BLOCK);
		room.row(4, 6, 0, 4, fresh());
		room.set(5, 0, 4, filling);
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
