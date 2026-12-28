package justfatlard.conductive_copper.puzzle;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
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
			assertTrue(puzzle.task().length() <= 180, puzzle.name() + ": a task of " + puzzle.task().length() + " characters");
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
			assertTrue(line.length() <= Talk.LINE, puzzle.name() + ": " + line.length() + " characters: " + line);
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

	/** Every line the corner board can say, at its longest. */
	@Test
	void everyStatusFitsTheCorner() {
		int levels = Puzzles.ALL.size();
		for (int level = 1; level <= levels; level++) {
			Puzzles.Puzzle puzzle = Puzzles.ALL.get(level - 1);
			for (String line : List.of(Talk.status(level, levels, puzzle, 31, 0, 0), Talk.status(level, levels, puzzle, 0, puzzle.hold(), 0), Talk.status(level, levels, puzzle, 0, 0, puzzle.hold()))) {
				assertTrue(line.length() <= Talk.LINE, line.length() + " characters: " + line);
			}
		}
		Puzzles.Puzzle mill = named("The mill");
		assertEquals("Level 13 of 31: The mill. Reaching the lamp: 9", Talk.status(13, 31, mill, 9, 0, 0));
		assertEquals("Level 13 of 31: The mill. Holding: 5 of 12", Talk.status(13, 31, mill, 9, 5, 0));
		assertEquals("Level 13 of 31: The mill. Stopped at 5 of 12", Talk.status(13, 31, mill, 9, 0, 5));
	}

	/** The brightness is the puzzle in one, a steady 15 never rings the bell in the other. */
	@Test
	void noReadingWhereItWouldGiveItAwayOrMislead() {
		for (String level : List.of("Not too bright", "Every second", "Make a light", "Down to earth")) assertNull(named(level).gauge(), level);
	}

	@Test
	void everyHintSeenIsAButtonAway() {
		assertEquals(List.of(Talk.ANOTHER, Talk.JOB, Talk.THANKS), Talk.hintChoices(1, 1, 3));
		assertEquals(List.of(Talk.NEXT, Talk.JOB, Talk.THANKS), Talk.hintChoices(1, 3, 3));
		assertEquals(List.of(Talk.NEXT, Talk.PREVIOUS, Talk.JOB, Talk.THANKS), Talk.hintChoices(2, 3, 3));
		assertEquals(List.of(Talk.PREVIOUS, Talk.JOB, Talk.THANKS), Talk.hintChoices(3, 3, 3));
	}

	@Test
	void everyLevelIsInAShortChapter() {
		for (Puzzles.Chapter chapter : Puzzles.CHAPTERS) named(chapter.first());
		List<Talk.Section> sections = Talk.sections(Puzzles.ALL);
		assertEquals(Puzzles.CHAPTERS.stream().map(Puzzles.Chapter::name).toList(), sections.stream().map(Talk.Section::name).toList());
		int next = 1;
		for (Talk.Section section : sections) {
			assertTrue(section.levels().size() <= 4, section.name() + " has " + section.levels().size() + " levels, more than a dialog shows without scrolling");
			for (int level : section.levels()) assertEquals(next++, level);
		}
		assertEquals(Puzzles.ALL.size(), next - 1);
		assertEquals("Old copper (2 of 4)", sections.get(1).label(6));
		assertEquals("First wires (solved)", sections.get(0).label(6));
		assertEquals(List.of(5, 6, 7), sections.get(1).open(6));
		assertEquals("6. Scrape it (solved)", Talk.levelLabel(6, "Scrape it", 6));
	}

	/** Leaving with some of a kit and coming back never makes more of it. */
	@Test
	void aKitIsHandedOutOnce() {
		assertEquals(5, Talk.due(5, 1, 0), "the first to arrive");
		assertEquals(2, Talk.due(5, 1, 3), "back after leaving three standing");
		assertEquals(0, Talk.due(5, 1, 5), "back after leaving all five standing");
		assertEquals(5, Talk.due(5, 2, 5), "a second player, the first's five in the room");
		assertEquals(5, Talk.due(5, 2, 0), "a second player, the first gone with theirs");
	}

	private static Puzzles.Puzzle named(String name) {
		return Puzzles.ALL.stream().filter(puzzle -> puzzle.name().equals(name)).findFirst().orElseThrow(() -> new AssertionError("no level is called " + name));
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
