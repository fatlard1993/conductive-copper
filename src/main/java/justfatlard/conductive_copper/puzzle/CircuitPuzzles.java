package justfatlard.conductive_copper.puzzle;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.LongStream;
import justfatlard.conductive_copper.ConductiveCopper;
import justfatlard.pvp_dimensions.api.ArenaGame;
import justfatlard.pvp_dimensions.api.GameRun;
import justfatlard.pvp_dimensions.api.Setting;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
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
	private static final String LEVEL = "conductive_copper.level";
	private static final String SOLVED = "conductive_copper.solved";
	private static final String ROOM = "conductive_copper.room";
	private static final String FIXED = "conductive_copper.fixed";
	private static final String HANDED = "conductive_copper.handed";
	/** How many ticks a reading stays up: a kick lasts four, and nobody could read it. */
	private static final int READING_STAYS = 40;
	/** How many seconds the board says a count broke. */
	private static final int BROKEN_STAYS = 4;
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
		/** Where a count last broke, and for how many more seconds that is said. */
		int brokeAt;
		int brokenFor;
		/** The strongest signal lately at what the level reads, and the game time it was last seen. */
		int reaching;
		long reachedAt;
		/** Who has been given this level's kit. */
		final Set<UUID> handed = new HashSet<>();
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
		// Every tick, since a kick is over between one of a run's seconds and the next.
		ServerTickEvents.END_SERVER_TICK.register(server -> states.values().forEach(CircuitPuzzles.this::read));
		// Each is read back from its run's data when the run is next played.
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> states.clear());
	}

	/** Copper and gold drop only for a pickaxe, glass and blue ice for nothing a level hands out, and a level gives no more than it needs: a block that would drop nothing goes back to whoever broke it. */
	private void handBack(ServerLevel level, Player player, BlockPos pos, BlockState state) {
		if (player.isCreative()) return;
		if (player.hasCorrectToolForDrops(state) && (!Puzzles.handedOut().contains(state.getBlock()) || dropsItself(level, player, pos, state))) return;
		if (states.values().stream().noneMatch(playing -> playing.room.level() == level && playing.room.box().inflate(Room.OVER_THE_WALLS).contains(Vec3.atCenterOf(pos)))) return;
		player.getInventory().placeItemBackInInventory(new ItemStack(state.getBlock()), Prediction.SERVER_ONLY);
	}

	private void read(State state) {
		Puzzles.Gauge gauge = puzzle(state.level).gauge();
		if (gauge == null || state.solved) return;
		int now = state.room.reaching(gauge.east(), gauge.up(), gauge.south());
		long time = state.room.level().getGameTime();
		if (now < state.reaching && time - state.reachedAt < READING_STAYS) return;
		state.reaching = now;
		state.reachedAt = time;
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
		start(run, Math.max(1, run.firstLevel()), true);
	}

	@Override
	public void joined(GameRun run, ServerPlayer player) {
		State state = state(run);
		setDown(run, state, player);
		hand(run, state, player);
	}

	/** Hot copper and fire can kill, and what was carried falls where it happened: alone, the level is built afresh. */
	@Override
	public void respawned(GameRun run, ServerPlayer player) {
		State state = state(run);
		if (run.alone() && !state.solved) start(run, state.level, true);
		else joined(run, player);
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
		if (state.brokenFor > 0 && --state.brokenFor == 0) state.brokeAt = 0;
		if (!puzzle.solved().holds(state.room)) {
			if (state.heldFor > 0) {
				state.brokeAt = state.heldFor;
				state.brokenFor = BROKEN_STAYS;
			}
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
		Puzzles.Puzzle puzzle = puzzle(state.level);
		return state.solved ? "Solved: " + puzzle.name() : Talk.status(state.level, levels(), puzzle, state.reaching, state.heldFor, state.brokeAt);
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
			run.data().getLongArray(HANDED).ifPresent(ids -> {
				for (int i = 0; i + 1 < ids.length; i += 2) state.handed.add(new UUID(ids[i], ids[i + 1]));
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

	/** The next level, if the run is still at the solved one this was offered for: two people pressing it move on once. */
	void next(GameRun run, int from) {
		State state = state(run);
		if (state.solved && state.level == from && from < levels()) start(run, from + 1, true);
	}

	/** This level again, nobody moved who can stay where they are; nothing if the run has moved on from it. */
	void again(GameRun run, int level) {
		if (state(run).level == level) start(run, level, false);
	}

	/** The room swept and built for this level, and everyone inside handed what it needs, set down in the gallery first if {@code setDown} or if the room is now no place to be standing. */
	private void start(GameRun run, int level, boolean setDown) {
		State state = state(run);
		state.level = level;
		state.solved = false;
		state.heldFor = 0;
		state.brokeAt = 0;
		state.brokenFor = 0;
		state.reaching = 0;
		if (setDown) state.hintsShown.clear();
		state.handed.clear();
		run.data().putInt(LEVEL, level);
		run.data().putBoolean(SOLVED, false);
		state.room.clear();
		puzzle(level).build().build(state.room);
		state.fixed.clear();
		state.fixed.addAll(state.room.standing());
		run.data().putLongArray(FIXED, state.fixed.stream().mapToLong(Long::longValue).toArray());
		if (state.lineworker == null || !state.lineworker.here()) state.lineworker = lineworker(run, state);
		for (ServerPlayer player : run.players()) empty(player);
		for (ServerPlayer player : run.players()) {
			if (setDown || !state.room.safe(player)) setDown(run, state, player);
			hand(run, state, player);
		}
	}

	/** Set down in the gallery. */
	private void setDown(GameRun run, State state, ServerPlayer player) {
		BlockPos stand = state.room.at(STAND_EAST, 0, STAND_SOUTH);
		player.teleportTo(run.level(), stand.getX() + 0.5, stand.getY(), stand.getZ() + 0.5, java.util.Set.of(), 180F, 0F, true);
	}

	/** Told the goal, and given what the level hands out and a pickaxe to take back what they put down, less whatever of theirs is still in the room. */
	private void hand(GameRun run, State state, ServerPlayer player) {
		empty(player);
		say(run, player);
		state.handed.add(player.getUUID());
		run.data().putLongArray(HANDED, state.handed.stream().flatMapToLong(id -> LongStream.of(id.getMostSignificantBits(), id.getLeastSignificantBits())).toArray());
		boolean spares = run.toggle(SPARES);
		int players = state.handed.size();
		List<ItemStack> kit = new ArrayList<>();
		int copper = 0;
		for (ItemStack stack : puzzle(state.level).kit().items()) {
			ItemStack handed = stack.copy();
			if (spares && handed.getItem() instanceof BlockItem) handed.grow(1);
			if (isCopper(handed)) copper += handed.getCount();
			kit.add(handed);
		}
		// An axe or the weather turns one kind of copper into another, so all of it together is counted too.
		int copperLeft = Talk.due(copper, players, state.room.present(CircuitPuzzles::isCopper, block -> block.is(BlockTags.COPPER), state.fixed));
		for (ItemStack handed : kit) {
			if (handed.is(Items.WATER_BUCKET)) {
				bucket(state, player, players);
				continue;
			}
			Block block = handed.getItem() instanceof BlockItem item ? item.getBlock() : null;
			int due = Talk.due(handed.getCount(), players, state.room.present(stack -> stack.is(handed.getItem()), standing -> block != null && standing.is(block), state.fixed));
			if (isCopper(handed)) {
				due = Math.min(due, copperLeft);
				copperLeft -= due;
			}
			if (due > 0) player.getInventory().add(handed.copyWithCount(due));
		}
		player.getInventory().add(new ItemStack(Items.IRON_PICKAXE));
		player.containerMenu.broadcastChanges();
	}

	/** A bucket for a player who is owed one, empty if the water poured from it still stands. */
	private static void bucket(State state, ServerPlayer player, int players) {
		int buckets = state.room.present(stack -> stack.is(Items.WATER_BUCKET) || stack.is(Items.BUCKET), block -> false, state.fixed);
		if (Talk.due(1, players, buckets) == 0) return;
		int water = state.room.present(stack -> stack.is(Items.WATER_BUCKET), block -> ConductiveCopper.isWater(block) && block.getFluidState().isSource(), state.fixed);
		player.getInventory().add(new ItemStack(Talk.due(1, players, water) == 0 ? Items.BUCKET : Items.WATER_BUCKET));
	}

	private static void empty(ServerPlayer player) {
		player.getInventory().clearContent();
		player.containerMenu.setCarried(ItemStack.EMPTY);
	}

	private static boolean isCopper(ItemStack stack) {
		return stack.getItem() instanceof BlockItem item && item.getBlock().defaultBlockState().is(BlockTags.COPPER);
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
		int level = state.level;
		if (state.solved) {
			boolean last = state.level >= levels();
			String text = "Solved: " + puzzle.name() + ". Nicely wired."
				+ (last ? " That was the last room. You know copper as well as I do now." : " Next: " + puzzle(state.level + 1).name() + ".");
			List<String> choices = last ? List.of("Levels", "Leave") : List.of("Next level", "Stay a while", "Leave");
			lineworker.say(player, text, choices, (who, choice) -> {
				switch (choices.get(choice)) {
					case "Next level" -> next(run, level);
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
		choices.add(shown == 0 ? "A hint" : "Hints");
		choices.add("Start over");
		choices.add("Levels");
		choices.add("Leave");
		lineworker.say(player, text, choices, (who, choice) -> {
			switch (choice) {
				case 0 -> {
					if (state.level == level && !state.solved) hint(run, state, who, Math.max(1, shown));
					else talk(run, state, who);
				}
				case 1 -> again(run, level);
				case 2 -> levels(run, who);
				case 3 -> leave(who);
				default -> { }
			}
		});
	}

	/** One hint, counted from 1, with the ones already seen a button away and the last of them the answer. */
	private void hint(GameRun run, State state, ServerPlayer player, int page) {
		GameRun.Guide lineworker = state.lineworker;
		if (lineworker == null) return;
		int level = state.level;
		List<String> hints = puzzle(level).hints();
		int shown = Math.max(page, state.hintsShown.getOrDefault(player.getUUID(), 0));
		state.hintsShown.put(player.getUUID(), shown);
		List<String> choices = Talk.hintChoices(page, shown, hints.size());
		lineworker.say(player, "Hint " + page + " of " + hints.size() + ". " + hints.get(page - 1), choices, (who, choice) -> {
			String pressed = choices.get(choice);
			if (pressed.equals(Talk.THANKS)) return;
			if (pressed.equals(Talk.JOB) || state.level != level || state.solved) talk(run, state, who);
			else hint(run, state, who, pressed.equals(Talk.PREVIOUS) ? page - 1 : page + 1);
		});
	}

	/** The chapter the player is in, or every chapter where none of it is open to them. */
	private void levels(GameRun run, ServerPlayer player) {
		State state = state(run);
		int solved = solvedBy(run, player);
		for (Talk.Section section : Talk.sections(offered())) {
			if (section.levels().contains(state.level) && !section.open(solved).isEmpty()) {
				chapter(run, player, section);
				return;
			}
		}
		chapters(run, player);
	}

	/** The levels of a chapter this player may start: each one solved, and the one after. */
	private void chapter(GameRun run, ServerPlayer player, Talk.Section section) {
		State state = state(run);
		if (state.lineworker == null) return;
		int solved = solvedBy(run, player);
		List<Integer> open = section.open(solved);
		List<String> choices = new ArrayList<>();
		for (int level : open) choices.add(Talk.levelLabel(level, puzzle(level).name(), solved));
		choices.add("All chapters");
		choices.add("Back");
		state.lineworker.say(player, section.name() + ". Which room? You've solved " + solved + " of " + levels() + ".", choices, (who, choice) -> {
			if (choice < open.size()) start(run, open.get(choice), true);
			else if (choice == open.size()) chapters(run, who);
			else talk(run, state, who);
		});
	}

	private void chapters(GameRun run, ServerPlayer player) {
		State state = state(run);
		if (state.lineworker == null) return;
		int solved = solvedBy(run, player);
		List<Talk.Section> open = Talk.sections(offered()).stream().filter(section -> !section.open(solved).isEmpty()).toList();
		List<String> choices = new ArrayList<>();
		for (Talk.Section section : open) choices.add(section.label(solved));
		choices.add("Back");
		state.lineworker.say(player, "Which chapter? You've solved " + solved + " of " + levels() + ".", choices, (who, choice) -> {
			if (choice < open.size()) chapter(run, who, open.get(choice));
			else talk(run, state, who);
		});
	}

	private int solvedBy(GameRun run, ServerPlayer player) {
		return Math.min(run.solved(player), levels());
	}

	private static void leave(ServerPlayer player) {
		player.level().getServer().getCommands().performPrefixedCommand(player.createCommandSourceStack(), "pvp leave");
	}
}
