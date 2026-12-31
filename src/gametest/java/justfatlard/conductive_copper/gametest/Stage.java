package justfatlard.conductive_copper.gametest;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import justfatlard.pandorical.gametest.Pictures;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Where the docs' pictures are taken: one open patch of plains, swept between scenes, each scene
 * built out of blocks and worked as a player works it. Spots are measured from its middle, east,
 * up and south, 0 up being the block that stands on the floor, and the camera looks north.
 *
 * <p>{@code SHOTS_SCENES} in the environment names the scenes to take, commas between; all without.
 */
public final class Stage {
	/** After sundown: lamps show, and so does everything else. */
	public static final int DUSK = 12700;
	private static final int REACH = 24;
	private static final long SEED = 20261231L;
	private static final int FOV = 40;
	private static final BlockState AIR = Blocks.AIR.defaultBlockState();

	public final ClientGameTestContext context;
	public final TestServerContext server;
	public final TestServerConnection connection;
	public final BlockPos middle;

	private Stage(ClientGameTestContext context, TestServerContext server, TestServerConnection connection, BlockPos middle) {
		this.context = context;
		this.server = server;
		this.connection = connection;
		this.middle = middle;
	}

	/** Every scene in one world, each on a swept stage. One that fails does not lose the others. */
	public static void play(ClientGameTestContext context, Map<String, Consumer<Stage>> scenes) {
		if (!Pictures.wanted()) return;
		String only = System.getenv("SHOTS_SCENES");
		Set<String> asked = only == null || only.isBlank() ? scenes.keySet() : Set.of(only.split(","));
		int fov = context.computeOnClient(client -> client.options.fov().get());
		try (TestSingleplayerContext world = Pictures.world(context, SEED)) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			BlockPos flat = server.computeOnServer(s -> {
				BlockPos from = connection.getServerPlayer().blockPosition();
				BlockPos found = Pictures.flattest(s.overworld(), from, "minecraft:plains", 160, 48);
				return found != null ? found : from;
			});
			server.runCommand("difficulty easy");
			server.runCommand("tp @a " + flat.getX() + " " + (flat.getY() + 4) + " " + flat.getZ());
			context.waitTicks(40);
			BlockPos ground = server.computeOnServer(s -> Pictures.ground(s.overworld(), flat.getX(), flat.getZ()));
			Pictures.stage(context, server, DUSK);
			context.runOnClient(client -> {
				client.gui.toastManager().clear();
				client.options.fov().set(FOV);
			});
			Stage stage = new Stage(context, server, connection, ground);
			List<String> failed = new ArrayList<>();
			scenes.forEach((name, scene) -> {
				if (!asked.contains(name)) return;
				try {
					stage.sweep();
					scene.accept(stage);
				} catch (AssertionError | RuntimeException e) {
					e.printStackTrace();
					failed.add(name + ": " + e.getMessage());
				}
			});
			if (!failed.isEmpty()) throw new AssertionError("scenes not taken: " + String.join("; ", failed));
		} finally {
			context.runOnClient(client -> client.options.fov().set(fov));
		}
	}

	/** Grass, open air and a floor of stone bricks, whatever stood there before, at dusk. */
	private void sweep() {
		server.runCommand("time set " + DUSK);
		server.runCommand("gamerule random_tick_speed 3");
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			for (Entity entity : level.getEntitiesOfClass(Entity.class, new AABB(middle).inflate(40), entity -> !(entity instanceof Player))) entity.discard();
			for (int pass = 0; pass < 2; pass++) {
				for (BlockPos at : BlockPos.betweenClosed(middle.offset(-REACH, 0, -REACH), middle.offset(REACH, 18, REACH))) {
					if (!level.getBlockState(at).isAir()) level.setBlock(at.immutable(), AIR, Block.UPDATE_ALL);
				}
			}
			for (BlockPos at : BlockPos.betweenClosed(middle.offset(-REACH, -3, -REACH), middle.offset(REACH, -1, REACH))) {
				boolean top = at.getY() == middle.getY() - 1;
				level.setBlock(at.immutable(), (top ? Blocks.GRASS_BLOCK : Blocks.DIRT).defaultBlockState(), Block.UPDATE_ALL);
			}
			for (Entity entity : level.getEntitiesOfClass(Entity.class, new AABB(middle).inflate(40), entity -> !(entity instanceof Player))) entity.discard();
		});
		context.waitTicks(5);
	}

	/** Stone bricks underfoot, this far each way from the middle. */
	public void floor(int wide, int north, int south) {
		fill(-wide, -1, -north, wide - 1, -1, south, "stone_bricks");
	}

	/** A build stood twice, five or six blocks wide, at rest on the left and at work on the right. */
	public void pair(Consumer<Half> build) {
		floor(8, 4, 4);
		build.accept(new Half(-6, false));
		build.accept(new Half(1, true));
		context.waitTicks(10);
	}

	/** One of a pair: its own west end is 0 east. */
	public final class Half {
		public final int west;
		public final boolean working;

		private Half(int west, boolean working) {
			this.west = west;
			this.working = working;
		}

		public void set(int east, int up, int south, String state) {
			Stage.this.set(west + east, up, south, state);
		}
	}

	public BlockPos at(int east, int up, int south) {
		return middle.offset(east, up, south);
	}

	public static BlockState state(String written) {
		try {
			return BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK, written, false).blockState();
		} catch (CommandSyntaxException e) {
			throw new AssertionError("no such block: " + written, e);
		}
	}

	public void set(int east, int up, int south, String written) {
		BlockState state = state(written);
		server.runOnServer(s -> s.overworld().setBlock(at(east, up, south), state, Block.UPDATE_ALL));
	}

	public void fill(int east, int up, int south, int toEast, int toUp, int toSouth, String written) {
		BlockState state = state(written);
		server.runOnServer(s -> {
			for (BlockPos at : BlockPos.betweenClosed(at(east, up, south), at(toEast, toUp, toSouth))) s.overworld().setBlock(at.immutable(), state, Block.UPDATE_ALL);
		});
	}

	/** Throws the lever here. */
	public void lever(int east, int up, int south) {
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			BlockPos at = at(east, up, south);
			BlockState lever = level.getBlockState(at);
			((net.minecraft.world.level.block.LeverBlock) lever.getBlock()).pull(lever, level, at, null);
		});
	}

	public boolean is(int east, int up, int south, String block) {
		Block wanted = state(block).getBlock();
		return server.computeOnServer(s -> s.overworld().getBlockState(at(east, up, south)).is(wanted));
	}

	public boolean lit(int east, int up, int south) {
		return server.computeOnServer(s -> s.overworld().getBlockState(at(east, up, south)).getValue(BlockStateProperties.LIT));
	}

	/** Fails unless the lamp on the left is dark and the one on the right lit, this far along each half. */
	public void darkThenLit(int east, int up, int south) {
		check(!lit(-6 + east, up, south), "the lamp on the left is lit");
		check(lit(1 + east, up, south), "the lamp on the right is dark");
	}

	public static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}

	public Vec3 point(double east, double up, double south) {
		return new Vec3(middle.getX() + east, middle.getY() + up, middle.getZ() + south);
	}

	/** The camera's eye at one point and aimed at another, everything in view drawn. */
	public void look(Vec3 eye, Vec3 target) {
		Pictures.look(server, eye.subtract(0, 1.62, 0), target);
		context.waitTicks(10);
		Pictures.settle(context, connection);
	}

	/** The view every pair is taken from. */
	public void lookAtPair() {
		look(point(0, 5.2, 10.5), point(0, 0.5, 0));
	}

	/** The frame as it stands, into the run folder. */
	public void snap(String name) {
		check(server.computeOnServer(s -> connection.getServerPlayer().isAlive()), "the camera's player died before " + name);
		context.runOnClient(client -> client.gui.hud.getChat().clearMessages(false));
		context.takeScreenshot(TestScreenshotOptions.of(name).withSize(Pictures.WIDTH, Pictures.HEIGHT).disableCounterPrefix());
	}

	/** A frame a tick, for what is over in a moment; the script names the one kept. */
	public void burst(String name, int frames) {
		for (int frame = 1; frame <= frames; frame++) {
			context.waitTick();
			snap(name + "-" + frame);
		}
	}
}
