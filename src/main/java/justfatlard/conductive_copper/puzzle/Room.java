package justfatlard.conductive_copper.puzzle;

import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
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

	/** Swept bare: every block and dropped item of the last level gone, the floor and walls put back. */
	void clear() {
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
		for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, box().inflate(2))) item.discard();
	}

	/** Every block standing in the room now, as the level built it: what the player may not break. */
	Set<Long> standing() {
		Set<Long> found = new HashSet<>();
		for (int east = -1; east <= WIDTH; east++) {
			for (int south = -1; south <= DEPTH; south++) {
				for (int up = -1; up <= HEIGHT; up++) {
					BlockPos pos = at(east, up, south);
					if (!level.getBlockState(pos).isAir()) found.add(pos.asLong());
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
}
