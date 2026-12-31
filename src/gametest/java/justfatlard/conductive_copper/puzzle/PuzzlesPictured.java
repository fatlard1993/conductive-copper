package justfatlard.conductive_copper.puzzle;

import justfatlard.conductive_copper.gametest.Stage;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * The docs' pictures of the circuit puzzles' rooms, each as a player finds it and none of them
 * solved. Taken only with -Ppictures; {@code site/shots/take puzzles} runs it.
 */
public final class PuzzlesPictured implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		Map<String, Consumer<Stage>> scenes = new LinkedHashMap<>();
		scenes.put("loft", stage -> room(stage, "The loft door", "puzzle-the-loft-door"));
		scenes.put("fence", stage -> room(stage, "The electric fence", "puzzle-the-electric-fence"));
		scenes.put("golem", stage -> room(stage, "Jump start", "puzzle-jump-start"));
		Stage.play(context, scenes);
	}

	private static void room(Stage stage, String level, String name) {
		Puzzles.Puzzle puzzle = Puzzles.ALL.stream().filter(one -> one.name().equals(level)).findFirst().orElseThrow();
		Room[] room = new Room[1];
		stage.server.runOnServer(s -> {
			room[0] = Room.around(s.overworld(), stage.middle);
			room[0].clear();
			puzzle.build().build(room[0]);
			puzzle.tend().build(room[0]);
		});
		stage.context.waitTicks(20);
		Stage.check(!stage.server.computeOnServer(s -> puzzle.solved().holds(room[0])), level + " is solved as it is built");
		stage.server.runCommand("time set 6000");
		stage.look(stage.point(0.5, 9, 9.5), stage.point(0.5, 1, -0.8));
		stage.snap(name);
	}
}
