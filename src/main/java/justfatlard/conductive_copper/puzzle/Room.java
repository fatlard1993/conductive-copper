package justfatlard.conductive_copper.puzzle;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import justfatlard.conductive_copper.ConductiveCopper;
import justfatlard.conductive_copper.Heat;
import justfatlard.conductive_copper.Overloads;
import justfatlard.conductive_copper.Thaw;
import justfatlard.conductive_copper.block.Filament;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.entity.BellBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BellAttachType;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * The room a circuit puzzle is built in: eleven blocks east to west and nine north to south, walled
 * in tuff bricks, which carry no signal, with a gallery along its south side where the player and
 * the lineworker stand. Every spot is measured from its north-west corner at floor height.
 */
record Room(ServerLevel level, BlockPos origin) {
	static final int WIDTH = 11;
	static final int DEPTH = 9;
	/** How high anything a level builds reaches, its iron door on a ledge the tallest. */
	static final int HEIGHT = 5;
	/** How far past the room, over it and round it, what a player put down still counts as the game's. */
	static final int OVER_THE_WALLS = 8;
	/** The puzzle's own creatures carry this, and nothing else in an arena does. */
	private static final String TAG = ConductiveCopper.MOD_ID + ".puzzle";

	/** The room whose middle is {@code middle}, standing on the ground there. */
	static Room around(ServerLevel level, BlockPos middle) {
		return new Room(level, middle.offset(-WIDTH / 2, 0, -DEPTH / 2));
	}

	BlockPos at(int east, int up, int south) {
		return origin.offset(east, up, south);
	}

	/** Whether a block is part of the room: its floor, its walls, or anything in it. */
	boolean holds(BlockPos pos) {
		return pos.getX() >= origin.getX() - 1 && pos.getX() <= origin.getX() + WIDTH
			&& pos.getZ() >= origin.getZ() - 1 && pos.getZ() <= origin.getZ() + DEPTH
			&& pos.getY() >= origin.getY() - 1 && pos.getY() <= origin.getY() + HEIGHT;
	}

	AABB box() {
		return new AABB(Vec3.atCenterOf(at(-1, -1, -1)), Vec3.atCenterOf(at(WIDTH, HEIGHT, DEPTH))).inflate(0.5);
	}

	/** The room and what is round it and over it, from its floor up: as far as a player's blocks, water or fire get. */
	private AABB reach() {
		return box().inflate(OVER_THE_WALLS);
	}

	/**
	 * Swept bare: every block, creature, fire and dropped item of the last level gone, with the heat it
	 * left behind, the water and blocks put down past the walls too, and the floor and walls put back.
	 */
	void clear() {
		for (Entity entity : level.getEntitiesOfClass(Entity.class, reach(), entity -> entity.entityTags().contains(TAG))) entity.discard();
		for (BlockPos pos : BlockPos.betweenClosed(at(-1 - OVER_THE_WALLS, 0, -1 - OVER_THE_WALLS), at(WIDTH + OVER_THE_WALLS, HEIGHT + OVER_THE_WALLS, DEPTH + OVER_THE_WALLS))) {
			BlockState state = level.getBlockState(pos);
			if (state.isAir() || !ConductiveCopper.loaded(level, pos)) continue;
			if (!state.getFluidState().isEmpty() || state.is(BlockTags.FIRE) || ConductiveCopper.isConductor(state) || Puzzles.handedOut().contains(state.getBlock())) {
				level.setBlock(pos.immutable(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
			}
		}
		for (int east = -1; east <= WIDTH; east++) {
			for (int south = -1; south <= DEPTH; south++) {
				for (int up = HEIGHT; up >= 0; up--) level.setBlock(at(east, up, south), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
				level.setBlock(at(east, -1, south), Blocks.POLISHED_TUFF.defaultBlockState(), Block.UPDATE_ALL);
				if (east == -1 || east == WIDTH || south == -1 || south == DEPTH) {
					for (int up = 0; up < 2; up++) level.setBlock(at(east, up, south), Blocks.TUFF_BRICKS.defaultBlockState(), Block.UPDATE_ALL);
				}
			}
		}
		// After the blocks: a lever or door losing what held it drops itself as it goes.
		for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, reach())) item.discard();
		Overloads.forget(level, reach());
	}

	/** Every block standing in the room now, as the level built it: what the player may not break. Not water, which a player's block may take the place of. */
	Set<Long> standing() {
		Set<Long> found = new HashSet<>();
		for (int east = -1; east <= WIDTH; east++) {
			for (int south = -1; south <= DEPTH; south++) {
				for (int up = -1; up <= HEIGHT; up++) {
					BlockPos pos = at(east, up, south);
					BlockState state = level.getBlockState(pos);
					if (!state.isAir() && !ConductiveCopper.isWater(state)) found.add(pos.asLong());
				}
			}
		}
		return found;
	}

	BlockState get(int east, int up, int south) {
		return level.getBlockState(at(east, up, south));
	}

	void set(int east, int up, int south, BlockState state) {
		level.setBlock(at(east, up, south), state, Block.UPDATE_ALL);
	}

	void set(int east, int up, int south, Block block) {
		set(east, up, south, block.defaultBlockState());
	}

	/** A row of one block from {@code fromEast} to {@code toEast}, both included. */
	void row(int fromEast, int toEast, int up, int south, Block block) {
		for (int east = fromEast; east <= toEast; east++) set(east, up, south, block);
	}

	/** A lever on the floor, off. */
	void lever(int east, int south) {
		set(east, 0, south, Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.FLOOR).setValue(LeverBlock.FACING, Direction.SOUTH));
	}

	/** Flips the lever there, as a hand would. */
	void pull(int east, int south) {
		BlockState state = get(east, 0, south);
		if (state.getBlock() instanceof LeverBlock lever) lever.pull(state, level, at(east, 0, south), null);
	}

	/** A stone button on the south face of the block north of it. */
	void button(int east, int up, int south) {
		set(east, up, south, Blocks.STONE_BUTTON.defaultBlockState().setValue(ButtonBlock.FACE, AttachFace.WALL).setValue(ButtonBlock.FACING, Direction.SOUTH));
	}

	void press(int east, int up, int south) {
		BlockState state = get(east, up, south);
		if (state.getBlock() instanceof ButtonBlock button) button.press(state, level, at(east, up, south), null);
	}

	/** An iron door, shut, its lower half here, facing the gallery. */
	void door(int east, int up, int south) {
		BlockState lower = Blocks.IRON_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.SOUTH);
		level.setBlock(at(east, up, south), lower.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER), Block.UPDATE_CLIENTS);
		set(east, up + 1, south, lower.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
	}

	void bell(int east, int south) {
		set(east, 0, south, Blocks.BELL.defaultBlockState().setValue(BellBlock.ATTACHMENT, BellAttachType.FLOOR).setValue(BellBlock.FACING, Direction.SOUTH));
	}

	boolean lit(int east, int up, int south) {
		BlockState state = get(east, up, south);
		return state.is(Blocks.REDSTONE_LAMP) && state.getValue(RedstoneLampBlock.LIT);
	}

	boolean bulbLit(int east, int up, int south) {
		BlockState state = get(east, up, south);
		return state.getBlock() instanceof net.minecraft.world.level.block.CopperBulbBlock && state.getValue(net.minecraft.world.level.block.CopperBulbBlock.LIT);
	}

	boolean open(int east, int up, int south) {
		BlockState state = get(east, up, south);
		return state.getBlock() instanceof DoorBlock && state.getValue(DoorBlock.OPEN);
	}

	/** Whether the bell there is swinging, which it does for a couple of seconds after it rings. */
	boolean ringing(int east, int south) {
		return level.getBlockEntity(at(east, 0, south)) instanceof BellBlockEntity bell && bell.shaking;
	}

	boolean powered(int east, int up, int south) {
		BlockState state = get(east, up, south);
		return state.hasProperty(BlockStateProperties.POWERED) && state.getValue(BlockStateProperties.POWERED);
	}

	/** A block set down joined to what is beside it, as a hand sets down bars or dust. */
	void join(int east, int up, int south, Block block) {
		set(east, up, south, Block.updateFromNeighbourShapes(block.defaultBlockState(), level, at(east, up, south)));
	}

	boolean is(int east, int up, int south, Block block) {
		return get(east, up, south).is(block);
	}

	/** The room's own hand on a floor lever: thrown to this side if it is not there already. */
	void work(int east, int south, boolean on) {
		if (powered(east, 0, south) != on) pull(east, south);
	}

	/** Whether the bell there was struck this last second, so a bell that keeps ringing always is and one rung once soon is not. */
	boolean tolling(int east, int up, int south) {
		return level.getBlockEntity(at(east, up, south)) instanceof BellBlockEntity bell && bell.shaking && bell.ticks < 25;
	}

	/** The strongest signal arriving at the block there, from the metal touching it or anything else beside it. */
	int reaching(int east, int up, int south) {
		BlockPos pos = at(east, up, south);
		if (!ConductiveCopper.loadedAround(level, pos)) return 0;
		int strongest = level.getBestNeighborSignal(pos);
		for (Direction dir : Direction.values()) {
			BlockPos beside = pos.relative(dir);
			// Redstone hears 15 at most, so only the metal itself says what a kick brought.
			if (ConductiveCopper.isConductor(level.getBlockState(beside))) strongest = Math.max(strongest, ConductiveCopper.signalAt(level, beside));
		}
		return strongest;
	}

	/** How bright a filament there glows, 0 to 15, or 0 where there is none. */
	int glow(int east, int up, int south) {
		BlockState state = get(east, up, south);
		return state.getBlock() instanceof Filament ? state.getValue(Filament.GLOW) : 0;
	}

	/** Whether a filament glows anywhere in the room. */
	boolean glowing() {
		for (int east = 0; east < WIDTH; east++) {
			for (int south = 0; south < DEPTH; south++) {
				for (int up = 0; up <= HEIGHT; up++) {
					if (glow(east, up, south) > 0) return true;
				}
			}
		}
		return false;
	}

	/** A foot put down on the block there, as walking onto it does. */
	void step(int east, int up, int south, @Nullable ServerPlayer player) {
		if (player == null) return;
		BlockState state = get(east, up, south);
		state.getBlock().stepOn(level, at(east, up, south), state, player);
	}

	/** Whether a player is standing over the block there. */
	boolean stoodOn(int east, int up, int south) {
		return !level.getEntitiesOfClass(Player.class, new AABB(at(east, up + 1, south))).isEmpty();
	}

	/** A creature for the level, kept from wandering off for good and swept up with the room. */
	void creature(EntityType<? extends Mob> type, int east, int up, int south) {
		Mob made = type.create(level, EntitySpawnReason.MOB_SUMMONED);
		if (made == null) return;
		made.snapTo(Vec3.atBottomCenterOf(at(east, up, south)), 180F, 0F);
		made.addTag(TAG);
		made.setPersistenceRequired();
		level.addFreshEntity(made);
	}

	/** Lets heat do to the block there now what it does on the game's own random ticks, which can take minutes: ice melts, coal and wool catch. */
	void feelHeat(int east, int up, int south) {
		BlockPos pos = at(east, up, south);
		Thaw.randomTick(level, pos, level.getBlockState(pos));
	}

	/** Whether metal touching the block there is hot enough to set fire to it. */
	boolean hotBeside(int east, int up, int south) {
		return Heat.beside(level, at(east, up, south)) >= Heat.HOT;
	}

	/** Whether fire touches the block there. */
	boolean burning(int east, int up, int south) {
		for (Direction dir : Direction.values()) {
			if (level.getBlockState(at(east, up, south).relative(dir)).is(BlockTags.FIRE)) return true;
		}
		return false;
	}

	/** Every fire touching the block there put out, and any in its own place. */
	void douse(int east, int up, int south) {
		BlockPos pos = at(east, up, south);
		if (level.getBlockState(pos).is(BlockTags.FIRE)) level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
		for (Direction dir : Direction.values()) {
			if (level.getBlockState(pos.relative(dir)).is(BlockTags.FIRE)) level.setBlockAndUpdate(pos.relative(dir), Blocks.AIR.defaultBlockState());
		}
	}

	/** Still water in this row again wherever a block a player put down has left a hole in it. */
	void spring(int fromEast, int toEast, int up, int south) {
		for (int east = fromEast; east <= toEast; east++) {
			BlockState state = get(east, up, south);
			if (state.isAir() || ConductiveCopper.isWater(state) && !state.getFluidState().isSource()) set(east, up, south, Blocks.WATER);
		}
	}

	/** A player's block standing where the level's own burned away, a place they may not break, goes back to them. */
	void evict(int east, int up, int south, Block built) {
		BlockState state = get(east, up, south);
		if (state.isAir() || state.is(built) || state.is(BlockTags.FIRE)) return;
		set(east, up, south, Blocks.AIR);
		give(new ItemStack(state.getBlock()));
	}

	/** One more of a block a level uses up of itself, once none is standing, held or lying about. */
	void owed(Block block) {
		if (players().isEmpty()) return;
		for (Player player : players()) {
			if (player.getInventory().contains(stack -> stack.is(block.asItem())) || player.containerMenu.getCarried().is(block.asItem())) return;
		}
		if (!level.getEntitiesOfClass(ItemEntity.class, reach(), item -> item.getItem().is(block.asItem())).isEmpty()) return;
		if (count(state -> state.is(block)) == 0) give(new ItemStack(block));
	}

	/** A bucket filled again when the water poured from it is gone, pushed out by a block, say. */
	void refill() {
		int empty = 0;
		for (Player player : players()) empty += player.getInventory().countItem(Items.BUCKET);
		if (empty == 0 || empty <= count(state -> ConductiveCopper.isWater(state) && state.getFluidState().isSource())) return;
		for (Player player : players()) {
			int slot = player.getInventory().findSlotMatchingItem(new ItemStack(Items.BUCKET));
			if (slot < 0) continue;
			player.getInventory().setItem(slot, new ItemStack(Items.WATER_BUCKET));
			return;
		}
	}

	/**
	 * Lightning down onto the rod there, if the lever has been thrown and nobody stands on metal it
	 * would run through; the lever goes back as it strikes. Only the rod is struck: the bolt itself
	 * hurts nobody and lights nothing.
	 *
	 * @return whether it struck
	 */
	boolean strikeWhenThrown(int leverEast, int leverSouth, int rodEast, int rodUp, int rodSouth) {
		if (!powered(leverEast, 0, leverSouth)) return false;
		for (Player player : players()) {
			if (!ConductiveCopper.isConductor(level.getBlockState(player.getOnPos()))) continue;
			for (Player told : players()) told.sendOverlayMessage(Component.literal("The storm is waiting: everyone off the copper first"));
			return false;
		}
		pull(leverEast, leverSouth);
		LightningBolt bolt = EntityTypes.LIGHTNING_BOLT.create(level, EntitySpawnReason.EVENT);
		if (bolt == null) return false;
		bolt.snapTo(Vec3.atBottomCenterOf(at(rodEast, rodUp + 1, rodSouth)));
		bolt.setVisualOnly(true);
		level.addFreshEntity(bolt);
		return true;
	}

	/** How many of something players have here: held, lying about, or standing where the level built nothing. */
	int present(Predicate<ItemStack> item, Predicate<BlockState> block, Set<Long> built) {
		int found = 0;
		for (Player player : players()) {
			for (ItemStack stack : player.getInventory()) {
				if (item.test(stack)) found += stack.getCount();
			}
			if (item.test(player.containerMenu.getCarried())) found += player.containerMenu.getCarried().getCount();
		}
		for (ItemEntity lying : level.getEntitiesOfClass(ItemEntity.class, reach(), entity -> item.test(entity.getItem()))) found += lying.getItem().getCount();
		for (BlockPos pos : BlockPos.betweenClosed(at(-1 - OVER_THE_WALLS, -1, -1 - OVER_THE_WALLS), at(WIDTH + OVER_THE_WALLS, HEIGHT + OVER_THE_WALLS, DEPTH + OVER_THE_WALLS))) {
			if (ConductiveCopper.loaded(level, pos) && block.test(level.getBlockState(pos)) && !built.contains(pos.asLong())) found++;
		}
		return found;
	}

	/** Whether a player can stay where they are in a room just built round them: with a floor to stand on and a way out, in no block, water or fire, and on nothing hot. */
	boolean safe(Player player) {
		AABB body = player.getBoundingBox();
		if (!level.noCollision(player, body) || level.noCollision(player, body.move(0, -0.6, 0))) return false;
		if (level.getBlockStates(body.inflate(0.3)).anyMatch(state -> state.is(BlockTags.FIRE) || !state.getFluidState().isEmpty())) return false;
		BlockPos on = player.getOnPos();
		if (level.getBlockState(on).is(Blocks.MAGMA_BLOCK) || Heat.at(level, on) >= Heat.HOT) return false;
		for (Direction dir : Direction.Plane.HORIZONTAL) {
			if (level.noCollision(player, body.move(dir.getStepX(), 0, dir.getStepZ()))) return true;
		}
		return false;
	}

	private List<Player> players() {
		return level.getEntitiesOfClass(Player.class, reach(), player -> !player.isSpectator());
	}

	private void give(ItemStack stack) {
		List<Player> players = players();
		if (!players.isEmpty() && !stack.isEmpty()) players.getFirst().getInventory().placeItemBackInInventory(stack, Prediction.SERVER_ONLY);
	}

	private int count(Predicate<BlockState> which) {
		int found = 0;
		for (BlockPos pos : BlockPos.betweenClosed(at(-1 - OVER_THE_WALLS, -1, -1 - OVER_THE_WALLS), at(WIDTH + OVER_THE_WALLS, HEIGHT + OVER_THE_WALLS, DEPTH + OVER_THE_WALLS))) {
			if (ConductiveCopper.loaded(level, pos) && which.test(level.getBlockState(pos))) found++;
		}
		return found;
	}
}
