package justfatlard.conductive_copper.puzzle;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Every level says what it wants, gives three hints ending in the answer, and has that answer for the tests to build. */
class PuzzleHintsTest {

	@Test
	void everyLevelHasThreeHintsAndAnAnswer() {
		assertEquals(29, Puzzles.ALL.stream().filter(puzzle -> puzzle.needs() == null).count(), "twenty-nine levels need nothing but this mod");
		Set<String> names = new HashSet<>();
		for (Puzzles.Puzzle puzzle : Puzzles.ALL) {
			assertTrue(names.add(puzzle.name()), "two levels called " + puzzle.name());
			assertFalse(puzzle.task().isBlank(), puzzle.name() + " says nothing of what it wants");
			assertEquals(3, puzzle.hints().size(), puzzle.name() + ": the idea, a nudge, then the answer");
			for (String hint : puzzle.hints()) assertFalse(hint.isBlank(), puzzle.name() + " has a blank hint");
			assertNotNull(puzzle.answer(), puzzle.name() + " has no answer for the tests to build");
			assertTrue(puzzle.hold() >= 1, puzzle.name() + " counts as solved without being looked at");
		}
	}

	/** The goal stays in the corner of the screen the whole level, on a narrow board. */
	@Test
	void everyGoalFitsTheCorner() {
		for (Puzzles.Puzzle puzzle : Puzzles.ALL) {
			assertFalse(puzzle.goal().isBlank(), puzzle.name() + " has no goal for the corner");
			assertFalse(puzzle.goal().endsWith("."), puzzle.name() + ": its goal gets its full stop with the rest of the line");
			String line = puzzle.goal() + CircuitPuzzles.HELP;
			assertTrue(line.length() <= CircuitPuzzles.HINT_LENGTH, puzzle.name() + ": " + line.length() + " characters: " + line);
		}
	}

	/** "Only for you" was the last level when it was made, and a player's progress is a count of levels, so it stays the eleventh. */
	@Test
	void optionalLevelsComeLast() {
		assertEquals("Only for you", Puzzles.ALL.get(10).name(), "a level was put in before the eleventh, so everybody's progress moved");
		boolean optional = false;
		for (Puzzles.Puzzle puzzle : Puzzles.ALL) {
			if (puzzle == Puzzles.ALL.get(10)) continue;
			if (puzzle.needs() != null) optional = true;
			else assertFalse(optional, puzzle.name() + " comes after a level some servers leave out, so its number would change");
		}
	}

	@Test
	void writtenWithoutDashesOrCurlyQuotes() {
		for (Puzzles.Puzzle puzzle : Puzzles.ALL) {
			for (String line : puzzle.hints()) plain(puzzle.name(), line);
			plain(puzzle.name(), puzzle.task());
			plain(puzzle.name(), puzzle.goal());
			plain(puzzle.name(), puzzle.name());
		}
	}

	private static void plain(String level, String text) {
		assertFalse(text.contains(" - ") || text.contains("\u2014") || text.contains("\u2013"), level + ": " + text);
		assertFalse(text.contains("\u2018") || text.contains("\u2019") || text.contains("\u201C") || text.contains("\u201D"), level + ": " + text);
	}
}
