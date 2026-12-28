package justfatlard.conductive_copper.puzzle;

import java.util.ArrayList;
import java.util.List;

/** The words of the circuit puzzles' board and dialogs, and what a kit comes to: worked out here with no game running, so the tests can. */
final class Talk {
	static final String JOB = "The job";
	static final String PREVIOUS = "Previous hint";
	static final String NEXT = "Next hint";
	static final String ANOTHER = "Another hint";
	static final String THANKS = "Thanks";
	/** The most of a line the corner board has room for. */
	static final int LINE = 60;

	private Talk() {}

	/** The board's line for a level being played: a count running or just broken before a reading, for want of room for both. */
	static String status(int level, int levels, Puzzles.Puzzle puzzle, int reaching, int held, int brokeAt) {
		String line = "Level " + level + " of " + levels + ": " + puzzle.name();
		if (puzzle.hold() > 1 && held > 0) return line + ". Holding: " + held + " of " + puzzle.hold();
		if (brokeAt > 0) return line + ". Stopped at " + brokeAt + " of " + puzzle.hold();
		Puzzles.Gauge gauge = puzzle.gauge();
		return gauge == null ? line : line + ". Reaching the " + gauge.what() + ": " + reaching;
	}

	/** The buttons under hint {@code page} of {@code hints}, counted from 1, with {@code shown} of them seen. */
	static List<String> hintChoices(int page, int shown, int hints) {
		List<String> choices = new ArrayList<>();
		if (page < hints) choices.add(page < shown ? NEXT : ANOTHER);
		if (page > 1) choices.add(PREVIOUS);
		choices.add(JOB);
		choices.add(THANKS);
		return choices;
	}

	/** A chapter as this server has it: its name and the numbers of its levels, those round a mod that is not here left out. */
	record Section(String name, List<Integer> levels) {
		/** The levels a player this far along may start. */
		List<Integer> open(int solved) {
			return levels.stream().filter(level -> level <= solved + 1).toList();
		}

		String label(int solved) {
			long done = levels.stream().filter(level -> level <= solved).count();
			return name + (done == levels.size() ? " (solved)" : " (" + done + " of " + levels.size() + ")");
		}
	}

	static List<Section> sections(List<Puzzles.Puzzle> offered) {
		List<Section> sections = new ArrayList<>();
		for (int level = 1; level <= offered.size(); level++) {
			String chapter = Puzzles.chapter(offered.get(level - 1));
			if (sections.isEmpty() || !sections.getLast().name().equals(chapter)) sections.add(new Section(chapter, new ArrayList<>()));
			sections.getLast().levels().add(level);
		}
		return sections;
	}

	static String levelLabel(int level, String name, int solved) {
		return level + ". " + name + (level <= solved ? " (solved)" : "");
	}

	/**
	 * How many of something a player is handed: what the level gives one player, or as much of it as is
	 * missing from all that was given out, whichever is less. Somebody back after leaving gets what they
	 * took away with them and not what they left standing.
	 *
	 * @param players how many have been handed this level's kit, this one counted
	 * @param present how many are in the room, standing, lying or held
	 */
	static int due(int each, int players, int present) {
		return Math.clamp((long) each * players - present, 0, each);
	}
}
