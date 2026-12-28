package justfatlard.conductive_copper.puzzle;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import justfatlard.conductive_copper.ConductiveCopper;
import justfatlard.pvp_dimensions.api.ArenaGame;
import justfatlard.pvp_dimensions.api.GameRun;
import justfatlard.pvp_dimensions.api.Setting;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Circuit puzzles: a room for each level with something in it to light, open or ring, and a few
 * blocks of copper, gold and tools handed out to wire it with. What to do is one short line on the
 * screen. A lineworker stands in the gallery with the rest for whoever clicks her, and never speaks
 * first: the whole job, hints one at a time, the level started over, and the way on once it is solved.
 *
 * <p>A game of PvP Dimensions, loaded only where that mod is, by its {@code pvp-dimensions-game}
 * entrypoint. Played alone with {@code /pvp play}, it goes on from level to level in one arena; a
 * preset of it played together is won once the last level is solved. The player builds by hand, so
 * everything the level built is kept from breaking and only what they put down comes back up.
 */
public final class CircuitPuzzles implements ArenaGame {
	public static final String ID = ConductiveCopper.MOD_ID + ":circuit_puzzles";
	private static final String LINEWORKER = "Lineworker Tamsin";
	/** Ends the goal line until the player has met her. */
	static final String HELP = ". Tamsin can help";
	/** The most of a line the corner board has room for. */
	static final int HINT_LENGTH = 60;
	private static final String LEVEL = "conductive_copper.level";
	private static final String SOLVED = "conductive_copper.solved";
	private static final String ROOM = "conductive_copper.room";
	private static final String FIXED = "conductive_copper.fixed";
	/** The gallery spot the player is set down on, in the middle of the south side. */
	private static final int STAND_EAST = 5;
	private static final int STAND_SOUTH = 7;

	static final Setting.Toggle SPARES = new Setting.Toggle(ConductiveCopper.MOD_ID + ":spares", "Spare blocks",
		"Hand out one more of every block a level gives, so a block put in the wrong place is not the end of it", false);

	/** What a run keeps between its seconds that its saved data need not: rebuilt from that after a restart. */
	private static final class State {
		int level;
		boolean solved;
		int heldFor;
		Room room;
		/** The blocks the level built, which the player may not break. */
		final Set<Long> fixed = new HashSet<>();
		GameRun.@Nullable Guide lineworker;
		final Map<UUID, Integer> hintsShown = new HashMap<>();
		/** Who has clicked the lineworker in this run. */
		final Set<UUID> met = new HashSet<>();
	}

	private final Map<String, State> states = new HashMap<>();
	private @Nullable List<Puzzles.Puzzle> offered;

	public CircuitPuzzles() {
		PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, blockEntity) -> {
			if (level instanceof ServerLevel server) handBack(server, player, pos, state);
		});
	}

	/** Copper and gold drop only for a pickaxe, glass and blue ice for nothing a level hands out, and a level gives no more than it needs: a block that would drop nothing goes back to whoever broke it. */
	private void handBack(ServerLevel level, Player player, BlockPos pos, BlockState state) {
		if (player.isCreative()) return;
		if (player.hasCorrectToolForDrops(state) && (!Puzzles.handedOut().contains(state.getBlock()) || dropsItself(level, player, pos, state))) return;
		if (states.values().stream().noneMatch(playing -> playing.room.level() == level && playing.room.box().inflate(Room.OVER_THE_WALLS).contains(Vec3.atCenterOf(pos)))) return;
		player.getInventory().placeItemBackInInventory(new ItemStack(state.getBlock()), Prediction.SERVER_ONLY);
	}

	private static boolean dropsItself(ServerLevel level, Player player, BlockPos pos, BlockState state) {
		return Block.getDrops(state, level, pos, null, player, player.getMainHandItem()).stream().anyMatch(drop -> drop.is(state.getBlock().asItem()));
	}

	@Override
	public String id() {
		return ID;
	}

	@Override
	public String name() {
		return "Circuit puzzles";
	}

	@Override
	public String icon() {
		return "minecraft:redstone_lamp";
	}

	@Override
	public String about() {
		return "Wire each room with the copper you're handed: light the lamp, open the door, ring the bell";
	}

	@Override
	public List<Setting> settings() {
		return List.of(SPARES);
	}

	@Override
	public int levels() {
		return offered().size();
	}

	@Override
	public String levelName(int level) {
		return level + ". " + puzzle(level).name();
	}

	/** The levels this server can build: one around another mod's block only where that mod is. */
	private List<Puzzles.Puzzle> offered() {
		if (offered == null) {
			offered = Puzzles.ALL.stream().filter(puzzle -> puzzle.needs() == null || FabricLoader.getInstance().isModLoaded(puzzle.needs())).toList();
		}
		return offered;
	}

	private Puzzles.Puzzle puzzle(int level) {
		List<Puzzles.Puzzle> puzzles = offered();
		return puzzles.get(Math.clamp(level, 1, puzzles.size()) - 1);
	}

	// --- The run ---

	@Override
	public void begin(GameRun run) {
		start(run, Math.max(1, run.firstLevel()));
	}

	@Override
	public void joined(GameRun run, ServerPlayer player) {
		ready(run, state(run), player);
	}

	/** Hot copper and fire can kill, and what was carried falls where it happened: alone, the level is built afresh. */
	@Override
	public void respawned(GameRun run, ServerPlayer player) {
		State state = state(run);
		if (run.alone() && !state.solved) start(run, state.level);
		else ready(run, state, player);
	}

	@Override
	public void left(GameRun run, ServerPlayer player) {
		State state = states.get(run.id());
		if (state == null) return;
		state.hintsShown.remove(player.getUUID());
		state.met.remove(player.getUUID());
	}

	@Override
	public void tick(GameRun run) {
		State state = state(run);
		if (state.lineworker == null || !state.lineworker.here()) state.lineworker = lineworker(run, state);
		if (state.solved) return;
		Puzzles.Puzzle puzzle = puzzle(state.level);
		puzzle.tend().build(state.room);
		if (!puzzle.solved().holds(state.room)) {
			state.heldFor = 0;
			return;
		}
		if (++state.heldFor < Math.max(1, puzzle.hold())) return;
		solved(run, state);
	}

	@Override
	public boolean protects(GameRun run, BlockPos pos, @Nullable ServerPlayer breaker) {
		State state = state(run);
		return state.room.holds(pos) && state.fixed.contains(pos.asLong());
	}

	@Override
	public InteractionResult useBlock(GameRun run, ServerPlayer player, BlockPos pos, InteractionHand hand) {
		State state = state(run);
		if (!state.room.holds(pos)) return InteractionResult.PASS;
		if (run.level().getBlockState(pos).getBlock() instanceof BellBlock) {
			player.sendOverlayMessage(Component.literal("Your circuit has to ring it, not your hand"));
			return InteractionResult.FAIL;
		}
		return InteractionResult.PASS;
	}

	@Override
	public @Nullable String status(GameRun run, ServerPlayer player) {
		State state = state(run);
		return (state.solved ? "Solved: " : "Level " + state.level + " of " + levels() + ": ") + puzzle(state.level).name();
	}

	// No @Override: PvP Dimensions before this line existed has no hint() to override, and the game runs there too.
	public @Nullable String hint(GameRun run, ServerPlayer player) {
		State state = state(run);
		if (state.solved) return state.level >= levels() ? "Solved! That was the last room" : "Solved! See Tamsin for the next room";
		return puzzle(state.level).goal() + (state.met.contains(player.getUUID()) ? "" : HELP);
	}

	/** The hint line once over the hotbar, for where the corner board does not keep it. */
	private void say(GameRun run, ServerPlayer player) {
		String hint = hint(run, player);
		if (hint != null) player.sendOverlayMessage(Component.literal(hint));
	}

	@Override
	public void end(GameRun run) {
		states.remove(run.id());
	}

	// --- Levels ---

	/** The room a run plays in, for the tests. */
	@Nullable Room room(String runId) {
		State state = states.get(runId);
		return state == null ? null : state.room;
	}

	/** The run's state, read back from its saved data the first time it is asked for after a restart. */
	private State state(GameRun run) {
		return states.computeIfAbsent(run.id(), id -> {
			State state = new State();
			state.level = Math.max(1, run.data().getIntOr(LEVEL, Math.max(1, run.firstLevel())));
			state.solved = run.data().getBooleanOr(SOLVED, false);
			state.room = Room.around(run.level(), run.data().getLong(ROOM).map(BlockPos::of).orElseGet(() -> site(run)));
			run.data().getLongArray(FIXED).ifPresent(fixed -> {
				for (long pos : fixed) state.fixed.add(pos);
			});
			return state;
		});
	}

	/** Ground of its own for the room, asked for once and kept, or the arena's middle where there is none. */
	private static BlockPos site(GameRun run) {
		int reach = Math.max(Room.WIDTH, Room.DEPTH) / 2 + 2;
		BlockPos middle = run.place("circuit_room", run.width() / 2, run.width() / 2, reach, Room.HEIGHT + 1, false);
		if (middle == null) middle = run.center();
		run.data().putLong(ROOM, middle.asLong());
		return middle;
	}

	/** The room swept and built for this level, everyone inside handed what it needs. */
	private void start(GameRun run, int level) {
		State state = state(run);
		state.level = level;
		state.solved = false;
		state.heldFor = 0;
		state.hintsShown.clear();
		run.data().putInt(LEVEL, level);
		run.data().putBoolean(SOLVED, false);
		state.room.clear();
		puzzle(level).build().build(state.room);
		state.fixed.clear();
		state.fixed.addAll(state.room.standing());
		run.data().putLongArray(FIXED, state.fixed.stream().mapToLong(Long::longValue).toArray());
		if (state.lineworker == null || !state.lineworker.here()) state.lineworker = lineworker(run, state);
		for (ServerPlayer player : run.players()) ready(run, state, player);
	}

	/** Set down in the gallery, told the goal, with what the level hands out and a pickaxe to take back what they put down. */
	private void ready(GameRun run, State state, ServerPlayer player) {
		BlockPos stand = state.room.at(STAND_EAST, 0, STAND_SOUTH);
		player.teleportTo(run.level(), stand.getX() + 0.5, stand.getY(), stand.getZ() + 0.5, java.util.Set.of(), 180F, 0F, true);
		player.getInventory().clearContent();
		say(run, player);
		if (state.solved) return;
		boolean spares = run.toggle(SPARES);
		for (ItemStack stack : puzzle(state.level).kit().items()) {
			ItemStack handed = stack.copy();
			if (spares && handed.getItem() instanceof BlockItem) handed.grow(1);
			player.getInventory().add(handed);
		}
		player.getInventory().add(new ItemStack(Items.IRON_PICKAXE));
		player.containerMenu.broadcastChanges();
	}

	private void solved(GameRun run, State state) {
		state.solved = true;
		run.data().putBoolean(SOLVED, true);
		for (ServerPlayer player : run.players()) {
			run.solve(player, state.level);
			player.level().playSound(null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 1F, 1F);
			say(run, player);
		}
		if (!run.alone() && state.level >= levels()) run.winTogether("every room wired");
	}

	// --- The lineworker ---

	private GameRun.Guide lineworker(GameRun run, State state) {
		return run.guide(LINEWORKER, "minecraft:villager", state.room.at(1, 0, STAND_SOUTH), 180F, player -> {
			State now = state(run);
			now.met.add(player.getUUID());
			talk(run, now, player);
		});
	}

	/** What the lineworker says when clicked, and only then: the job, or well done. */
	private void talk(GameRun run, State state, ServerPlayer player) {
		GameRun.Guide lineworker = state.lineworker;
		if (lineworker == null || !lineworker.here()) return;
		Puzzles.Puzzle puzzle = puzzle(state.level);
		if (state.solved) {
			boolean last = state.level >= levels();
			String text = "Solved: " + puzzle.name() + ". Nicely wired."
				+ (last ? " That was the last room. You know copper as well as I do now." : " Next: " + puzzle(state.level + 1).name() + ".");
			List<String> choices = last ? List.of("Levels", "Leave") : List.of("Next level", "Stay a while", "Leave");
			lineworker.say(player, text, choices, (who, choice) -> {
				switch (choices.get(choice)) {
					case "Next level" -> start(run, state.level + 1);
					case "Levels" -> levels(run, who);
					case "Leave" -> leave(who);
					default -> { }
				}
			});
			return;
		}
		int shown = state.hintsShown.getOrDefault(player.getUUID(), 0);
		String text = "Level " + state.level + ": " + puzzle.name() + ".\n" + puzzle.task();
		List<String> choices = new ArrayList<>();
		choices.add(shown == 0 ? "A hint" : shown < puzzle.hints().size() ? "Another hint" : "The answer again");
		choices.add("Start over");
		choices.add("Levels");
		choices.add("Leave");
		lineworker.say(player, text, choices, (who, choice) -> {
			switch (choice) {
				case 0 -> nextHint(run, state, who);
				case 1 -> start(run, state.level);
				case 2 -> levels(run, who);
				case 3 -> leave(who);
				default -> { }
			}
		});
	}

	/** The next hint, the last of which is the answer. */
	private void nextHint(GameRun run, State state, ServerPlayer player) {
		GameRun.Guide lineworker = state.lineworker;
		if (lineworker == null) return;
		List<String> hints = puzzle(state.level).hints();
		int shown = Math.min(state.hintsShown.getOrDefault(player.getUUID(), 0) + 1, hints.size());
		state.hintsShown.put(player.getUUID(), shown);
		List<String> choices = shown < hints.size() ? List.of("Another hint", "Thanks") : List.of("Thanks");
		lineworker.say(player, hints.get(shown - 1), choices, (who, choice) -> {
			if (choice == 0 && shown < hints.size()) nextHint(run, state, who);
		});
	}

	/** Every level this player may start: each one solved, and the one after. */
	private void levels(GameRun run, ServerPlayer player) {
		State state = state(run);
		GameRun.Guide lineworker = state.lineworker;
		if (lineworker == null) return;
		int solved = Math.min(run.solved(player), levels());
		int open = Math.min(solved + 1, levels());
		List<String> choices = new ArrayList<>();
		for (int level = 1; level <= open; level++) choices.add(levelName(level));
		lineworker.say(player, "Which room? You've solved " + solved + " of " + levels() + ".", choices,
			(who, choice) -> start(run, choice + 1));
	}

	private static void leave(ServerPlayer player) {
		player.level().getServer().getCommands().performPrefixedCommand(player.createCommandSourceStack(), "pvp leave");
	}
}
