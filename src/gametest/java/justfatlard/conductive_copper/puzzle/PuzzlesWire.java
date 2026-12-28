package justfatlard.conductive_copper.puzzle;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import justfatlard.pandorical.gametest.Pictures;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;

/**
 * Every level of the circuit puzzles, built in a room in the sky one after another: not solved as
 * built, not solved by the wrong answer that looks right, and solved by the answer its last hint
 * gives, held as long as the game asks. So no level ships that its own answer cannot solve, none
 * that is solved before anything is wired, and none whose sums let a near miss through.
 */
public final class PuzzlesWire implements FabricClientGameTest {
	private static final int SETTLE = 20;
	/** How long a near miss is given to come true before it is judged, unless its level takes longer. */
	private static final int NEAR_MISS_SECONDS = 2;

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, "conductive_copper", session -> {
			command(session, "time set day");
			command(session, "difficulty peaceful");
			session.waitTicks(2);
			Room room = ask(session, server -> Room.around(server.overworld(), session.player().blockPosition().offset(0, 30, 16)));
			int played = 0;
			// Every level is played before any is complained of: one that fails says nothing about the next.
			List<String> failed = new ArrayList<>();
			for (Puzzles.Puzzle puzzle : Puzzles.ALL) {
				if (puzzle.needs() != null && !FabricLoader.getInstance().isModLoaded(puzzle.needs())) {
					said(puzzle.name() + " left out: " + puzzle.needs() + " is not loaded");
					continue;
				}
				played++;
				try {
					play(context, session, room, puzzle, played);
				} catch (AssertionError e) {
					failed.add(e.getMessage());
					said("FAILED " + e.getMessage());
				}
			}
			ask(session, server -> {
				room.clear();
				return null;
			});
			check(failed.isEmpty(), failed.size() + " levels failed: " + String.join("; ", failed));
			check(played >= 29, "only " + played + " levels were played");
		});
		System.out.println("[conductive-copper test] PASSED PuzzlesWire");
	}

	/** One level: open as built, still open after its near miss, solved by its answer. */
	private static void play(ClientGameTestContext context, Smoke.Session session, Room room, Puzzles.Puzzle puzzle, int number) {
		build(session, room, puzzle);
		picture(context, puzzle, number, "built");
		check(!ask(session, server -> puzzle.solved().holds(room)), puzzle.name() + " is solved as it is built");

		if (puzzle.nearMiss() != null) {
			ask(session, server -> {
				puzzle.nearMiss().build(room, session.player());
				return null;
			});
			for (int second = 0; second < (puzzle.settles() > 3 ? puzzle.settles() : NEAR_MISS_SECONDS); second++) second(session, room, puzzle);
			// As the game counts it: solved only if it holds for as long as the level asks, with no break.
			boolean stillSolved = ask(session, server -> puzzle.solved().holds(room));
			for (int second = 0; stillSolved && second < puzzle.hold(); second++) stillSolved = second(session, room, puzzle);
			check(!stillSolved, puzzle.name() + " is solved by its near miss");
			build(session, room, puzzle);
		}

		ask(session, server -> {
			puzzle.answer().build(room, session.player());
			return null;
		});
		// A kick or a stepped-up pulse comes a moment after the answer, once a button lets go or a coil sees the change.
		int held = 0;
		for (int second = 0; second < puzzle.settles() + puzzle.hold() && held < puzzle.hold(); second++) held = second(session, room, puzzle) ? held + 1 : 0;
		check(held >= puzzle.hold(), puzzle.name() + " is not solved by its answer: held " + held + "s of " + puzzle.hold() + " by the time it was given up on");
		Puzzles.Gauge gauge = puzzle.gauge();
		if (gauge != null && gauge.what().equals("lamp")) {
			int reaching = ask(session, server -> room.reaching(gauge.east(), gauge.up(), gauge.south()));
			check(reaching >= 1, puzzle.name() + " has its lamp lit and reads " + reaching + " reaching it");
		}
		picture(context, puzzle, number, "solved");
		said(puzzle.name() + " solved by its answer");
	}

	/** The room as a player finds it and as they leave it, for looking over by eye. */
	private static void picture(ClientGameTestContext context, Puzzles.Puzzle puzzle, int number, String when) {
		if (!Pictures.wanted()) return;
		context.waitTicks(5);
		context.takeScreenshot(TestScreenshotOptions.of(String.format("level_%02d_%s", number, when)).disableCounterPrefix());
	}

	/** A second of play: the game's ticks, then what the room does of itself, then whether it is solved, as the game takes them. */
	private static boolean second(Smoke.Session session, Room room, Puzzles.Puzzle puzzle) {
		session.waitTicks(SETTLE);
		return ask(session, server -> {
			puzzle.tend().build(room);
			return puzzle.solved().holds(room);
		});
	}

	private static void build(Smoke.Session session, Room room, Puzzles.Puzzle puzzle) {
		ask(session, server -> {
			BlockPos stand = room.at(5, 0, 8);
			session.player().teleportTo(room.level(), stand.getX() + 0.5, stand.getY(), stand.getZ() + 0.5, java.util.Set.of(), 180F, 0F, true);
			room.clear();
			puzzle.build().build(room);
			return null;
		});
		second(session, room, puzzle);
	}

	private static void command(Smoke.Session session, String command) {
		session.onServer(server -> server.getCommands().performPrefixedCommand(
			server.createCommandSourceStack().withPosition(session.player().position()), command));
	}

	private static <T> T ask(Smoke.Session session, Function<MinecraftServer, T> question) {
		AtomicReference<T> answer = new AtomicReference<>();
		session.onServer(server -> answer.set(question.apply(server)));
		return answer.get();
	}

	private static void said(String line) {
		System.out.println("[conductive-copper test] " + line);
	}

	private static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
