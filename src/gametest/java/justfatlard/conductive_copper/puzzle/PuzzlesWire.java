package justfatlard.conductive_copper.puzzle;

import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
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
	/** How long an answer may take to come true before it is held. */
	private static final int ANSWER_SECONDS = 3;

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, "conductive_copper", session -> {
			command(session, "time set day");
			command(session, "difficulty peaceful");
			session.waitTicks(2);
			Room room = ask(session, server -> Room.around(server.overworld(), session.player().blockPosition().offset(0, 30, 16)));
			int played = 0;
			for (Puzzles.Puzzle puzzle : Puzzles.ALL) {
				if (puzzle.needs() != null && !FabricLoader.getInstance().isModLoaded(puzzle.needs())) {
					said(puzzle.name() + " left out: " + puzzle.needs() + " is not loaded");
					continue;
				}
				played++;
				build(session, room, puzzle);
				check(!ask(session, server -> puzzle.solved().holds(room)), puzzle.name() + " is solved as it is built");

				if (puzzle.nearMiss() != null) {
					ask(session, server -> {
						puzzle.nearMiss().build(room, session.player());
						return null;
					});
					session.waitTicks(SETTLE * 2);
					check(!ask(session, server -> puzzle.solved().holds(room)), puzzle.name() + " is solved by its near miss");
					build(session, room, puzzle);
				}

				ask(session, server -> {
					puzzle.answer().build(room, session.player());
					return null;
				});
				// A kick or a stepped-up pulse comes a moment after the answer, once a button lets go or a coil sees the change.
				for (int wait = 0; wait < ANSWER_SECONDS && !ask(session, server -> puzzle.solved().holds(room)); wait++) session.waitTicks(SETTLE);
				for (int second = 0; second < puzzle.hold(); second++) {
					session.waitTicks(SETTLE);
					int at = second + 1;
					check(ask(session, server -> puzzle.solved().holds(room)), puzzle.name() + " is not solved by its answer, " + at + "s after it was built");
				}
				said(puzzle.name() + " solved by its answer");
			}
			check(played >= 10, "only " + played + " levels were played");
		});
		System.out.println("[conductive-copper test] PASSED PuzzlesWire");
	}

	private static void build(Smoke.Session session, Room room, Puzzles.Puzzle puzzle) {
		ask(session, server -> {
			BlockPos stand = room.at(5, 0, 8);
			session.player().teleportTo(room.level(), stand.getX() + 0.5, stand.getY(), stand.getZ() + 0.5, java.util.Set.of(), 180F, 0F, true);
			room.clear();
			puzzle.build().build(room);
			return null;
		});
		session.waitTicks(SETTLE);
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
