package justfatlard.conductive_copper.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * The docs' picture of each built component, the same build twice: at rest on the left, at work on
 * the right. Taken only with -Ppictures; {@code site/shots/take parts} runs it.
 */
public final class PartsPictured implements FabricClientGameTest {
	private static final String COPPER = "waxed_copper_block", LAMP = "redstone_lamp", LEVER = "lever[face=floor,facing=east]", IRON = "iron_block";

	@Override
	public void runTest(ClientGameTestContext context) {
		Map<String, Consumer<Stage>> scenes = new LinkedHashMap<>();
		scenes.put("diode", PartsPictured::diode);
		scenes.put("capacitor", PartsPictured::capacitor);
		scenes.put("coil", PartsPictured::coil);
		scenes.put("transformer", PartsPictured::transformer);
		scenes.put("induction", PartsPictured::induction);
		scenes.put("sensor", PartsPictured::sensor);
		scenes.put("clock", PartsPictured::clock);
		scenes.put("filament", PartsPictured::filament);
		scenes.put("arc-lamp", PartsPictured::arcLamp);
		scenes.put("cell", PartsPictured::cell);
		scenes.put("thermocouple", PartsPictured::thermocouple);
		scenes.put("thermostat", PartsPictured::thermostat);
		scenes.put("gate", PartsPictured::gate);
		scenes.put("fuse", PartsPictured::fuse);
		Stage.play(context, scenes);
	}

	/** Both levers on; the rod on the left points back at its lever. */
	private static void diode(Stage stage) {
		stage.pair(half -> {
			half.set(0, 0, 0, LEVER);
			half.set(1, 0, 0, COPPER);
			half.set(2, 0, 0, "waxed_lightning_rod[facing=" + (half.working ? "east" : "west") + "]");
			half.set(3, 0, 0, COPPER);
			half.set(4, 0, 0, LAMP);
		});
		stage.lever(-6, 0, 0);
		stage.lever(1, 0, 0);
		stage.context.waitTicks(10);
		stage.darkThenLit(4, 0, 0);
		stage.lookAtPair();
		stage.snap("diode");
	}

	/** Both levers off; the one on the right was on until just now. */
	private static void capacitor(Stage stage) {
		stage.pair(half -> {
			half.set(0, 0, 0, LEVER);
			for (int up = 0; up <= 1; up++) for (int south = -1; south <= 0; south++) {
				half.set(1, up, south, COPPER);
				half.set(2, up, south, "cyan_glazed_terracotta");
				half.set(3, up, south, COPPER);
			}
			half.set(4, 0, 0, LAMP);
		});
		stage.lever(1, 0, 0);
		stage.context.waitTicks(500);
		stage.lookAtPair();
		stage.lever(1, 0, 0);
		stage.context.waitTicks(20);
		stage.darkThenLit(4, 0, 0);
		stage.snap("capacitor");
	}

	private static void ring(Stage.Half half, int up) {
		for (int east = 1; east <= 3; east++) for (int south = -1; south <= 1; south++) half.set(east, up, south, east == 2 && south == 0 ? IRON : COPPER);
	}

	private static void coil(Stage stage) {
		stage.pair(half -> {
			half.set(0, 0, 0, LEVER);
			ring(half, 0);
			half.set(4, 0, 0, LAMP);
		});
		stage.lever(1, 0, 0);
		stage.context.waitTicks(80);
		stage.darkThenLit(4, 0, 0);
		stage.look(stage.point(0, 7, 9), stage.point(0, 0.2, 0));
		stage.snap("coil");
	}

	/** The bulb on the right has had one pulse, from its lever going on. */
	private static void transformer(Stage stage) {
		stage.pair(half -> {
			half.set(0, 0, 0, LEVER);
			ring(half, 0);
			half.set(2, 1, 0, IRON);
			ring(half, 2);
			half.set(4, 0, 0, "stone_brick_wall");
			half.set(4, 1, 0, "stone_brick_wall");
			half.set(4, 2, 0, "waxed_copper_bulb");
		});
		stage.lookAtPair();
		stage.context.waitTicks(20);
		stage.lever(1, 0, 0);
		stage.context.waitTicks(30);
		stage.darkThenLit(4, 2, 0);
		stage.look(stage.point(0, 5.6, 11), stage.point(0, 1.1, 0));
		stage.snap("transformer");
	}

	/** Snow over both coils and ice in a glass kerb beside them; the one on the right is live. */
	private static void induction(Stage stage) {
		stage.pair(half -> {
			half.set(0, 0, 0, LEVER);
			ring(half, 0);
			for (int east = 1; east <= 3; east++) for (int south = -1; south <= 1; south++) half.set(east, 1, south, "snow[layers=2]");
			for (int south = -1; south <= 1; south++) half.set(4, 0, south, "glass");
			half.set(5, 0, 0, "glass");
			half.set(4, 0, 0, "ice");
		});
		stage.lever(1, 0, 0);
		stage.server.runCommand("gamerule random_tick_speed 300");
		stage.context.waitTicks(200);
		stage.server.runCommand("gamerule random_tick_speed 3");
		Stage.check(stage.is(-4, 1, 0, "snow"), "the snow melted off the cold coil");
		for (int east = 2; east <= 4; east++) for (int south = -1; south <= 1; south++) Stage.check(stage.is(east, 1, south, "air"), "snow is left on the live coil at " + east + ", " + south);
		Stage.check(stage.is(-2, 0, 0, "ice") && stage.is(5, 0, 0, "water"), "the ice is not as it should be");
		stage.look(stage.point(0, 7, 9), stage.point(0, 0.2, 0));
		stage.snap("induction");
	}

	/** One step on the quartz on the right, which is one pulse, and the bulb keeps it. */
	private static void sensor(Stage stage) {
		stage.pair(half -> {
			half.set(1, 0, 0, "quartz_block");
			half.set(2, 0, 0, COPPER);
			half.set(3, 0, 0, "waxed_copper_bulb");
		});
		stage.lookAtPair();
		stage.server.runOnServer(s -> {
			BlockPos quartz = stage.at(2, 0, 0);
			Pig pig = EntityTypes.PIG.create(s.overworld(), EntitySpawnReason.COMMAND);
			pig.snapTo(Vec3.atBottomCenterOf(quartz.above()).x, quartz.getY() + 1, Vec3.atBottomCenterOf(quartz).z, 35, 0);
			pig.setYHeadRot(20);
			pig.setYBodyRot(35);
			pig.setNoAi(true);
			s.overworld().addFreshEntity(pig);
			BlockState state = s.overworld().getBlockState(quartz);
			state.getBlock().stepOn(s.overworld(), quartz, state, pig);
		});
		stage.context.waitTicks(20);
		stage.darkThenLit(3, 0, 0);
		stage.snap("pressure-sensor");
	}

	private static void clock(Stage stage) {
		stage.pair(half -> {
			half.set(0, 0, 0, LEVER);
			half.set(1, 0, 0, "chiseled_quartz_block");
			half.set(2, 0, 0, COPPER);
			half.set(3, 0, 0, COPPER);
			half.set(4, 0, 0, LAMP);
		});
		stage.lever(1, 0, 0);
		stage.lookAtPair();
		for (int tick = 0; !stage.lit(5, 0, 0); tick++) {
			Stage.check(tick < 60, "the clock lit no lamp in three seconds");
			stage.context.waitTick();
		}
		stage.context.waitTick();
		stage.darkThenLit(4, 0, 0);
		stage.snap("quartz-clock");
	}

	/** One lever down one line of exposed copper before a pale wall at midnight, six lamps along it, each fed a little less. */
	private static void filament(Stage stage) {
		stage.server.runCommand("time set 18000");
		stage.floor(9, 4, 4);
		stage.fill(-9, 0, -2, 9, 4, -2, "smooth_sandstone");
		stage.set(-7, 0, 0, LEVER);
		for (int east = -6; east <= 6; east++) {
			boolean bulb = Math.floorMod(east, 2) == 1;
			stage.set(east, 0, 0, "waxed_exposed_copper");
			stage.set(east, 1, 0, "glass");
			if (!bulb) continue;
			stage.set(east, 1, -1, "glass");
			stage.set(east, 1, 1, "glass");
			stage.set(east, 2, 0, "glass");
			stage.set(east, 1, 0, "conductive_copper:carbonized_bamboo[axis=y]");
		}
		stage.context.waitTicks(10);
		stage.lever(-7, 0, 0);
		stage.context.waitTicks(10);
		int[] glows = new int[6];
		for (int i = 0; i < 6; i++) {
			int east = -5 + i * 2;
			glows[i] = stage.server.computeOnServer(s -> s.overworld().getBlockState(stage.at(east, 1, 0)).getValue(justfatlard.conductive_copper.block.Filament.GLOW));
		}
		System.out.println("[conductive-copper pictures] the filaments glow " + java.util.Arrays.toString(glows));
		for (int i = 1; i < 6; i++) Stage.check(glows[i] > 0 && glows[i] < glows[i - 1], "the filaments do not dim along the line: " + java.util.Arrays.toString(glows));
		stage.look(stage.point(0, 3, 10.8), stage.point(0, 1.5, 0));
		stage.snap("filament-lamp");
	}

	private static void arcLamp(Stage stage) {
		stage.pair(half -> {
			half.set(0, 0, 0, LEVER);
			half.set(1, 0, 0, COPPER);
			half.set(2, 0, 0, "blue_wool");
			half.set(3, 0, 0, COPPER);
			half.set(1, 0, 1, "coal_block");
			half.set(3, 0, 1, "coal_block");
		});
		stage.lookAtPair();
		stage.lever(1, 0, 0);
		for (int tick = 0; !stage.is(3, 0, 1, "light"); tick++) {
			Stage.check(tick < 200, "the arc lamp did not flash in ten seconds");
			stage.context.waitTick();
		}
		stage.burst("arc-lamp", 4);
	}

	/** The same pot twice, stone where the left one's iron chain would hang. */
	private static void cell(Stage stage) {
		stage.pair(half -> {
			half.set(2, 0, -1, "potent_sulfur");
			half.set(2, 0, 1, "glass");
			half.set(0, 0, 0, LAMP);
			half.set(1, 0, 0, COPPER);
			half.set(3, 0, 0, half.working ? "iron_chain[axis=x]" : "stone_bricks");
			half.set(4, 0, 0, "stone_bricks");
			half.set(2, 0, 0, "water");
		});
		stage.context.waitTicks(10);
		stage.darkThenLit(0, 0, 0);
		stage.look(stage.point(0, 6.2, 9.6), stage.point(0, 0.3, 0));
		stage.snap("galvanic-cell");
	}

	/** Magma before one end of the iron on the right and blue ice before the other. */
	private static void thermocouple(Stage stage) {
		stage.pair(half -> {
			half.set(0, 0, 0, LAMP);
			half.set(1, 0, 0, COPPER);
			for (int east = 2; east <= 4; east++) half.set(east, 0, 0, IRON);
			half.set(5, 0, 0, COPPER);
			half.set(2, 0, 1, half.working ? "magma_block" : "stone_bricks");
			half.set(4, 0, 1, half.working ? "blue_ice" : "stone_bricks");
		});
		stage.context.waitTicks(20);
		stage.darkThenLit(0, 0, 0);
		stage.look(stage.point(0, 7, 9.6), stage.point(0, 0.2, 0));
		stage.snap("thermocouple");
	}

	private static void thermostat(Stage stage) {
		stage.pair(half -> {
			half.set(0, 0, 0, "campfire[lit=" + half.working + "]");
			half.set(1, 0, 0, COPPER);
			half.set(2, 0, 0, "cinnabar");
			half.set(3, 0, 0, COPPER);
			half.set(4, 0, 0, LAMP);
		});
		stage.context.waitTicks(30);
		stage.darkThenLit(4, 0, 0);
		stage.lookAtPair();
		stage.snap("thermostat");
	}

	/** Both lines are live; only the right one's side lever is on. */
	private static void gate(Stage stage) {
		stage.pair(half -> {
			half.set(0, 0, 0, LEVER);
			half.set(1, 0, 0, COPPER);
			half.set(2, 0, 0, "quartz_pillar[axis=x]");
			half.set(3, 0, 0, COPPER);
			half.set(4, 0, 0, LAMP);
			half.set(2, 0, 1, "lever[face=floor,facing=north]");
		});
		stage.lever(-6, 0, 0);
		stage.lever(1, 0, 0);
		stage.lever(3, 0, 1);
		stage.context.waitTicks(20);
		stage.darkThenLit(4, 0, 0);
		stage.lookAtPair();
		stage.snap("quartz-gate");
	}

	/** Lightning on both rods. The left line ends on mud; the right has only its iron chain. */
	private static void fuse(Stage stage) {
		stage.pair(half -> {
			for (int east = 0; east <= 3; east++) half.set(east, 0, 0, east == 2 ? "iron_chain[axis=x]" : COPPER);
			half.set(0, 1, 0, "waxed_lightning_rod[facing=up]");
			half.set(4, 0, 0, half.working ? "stone_bricks" : "mud");
		});
		stage.look(stage.point(0, 4.6, 11), stage.point(0, 1.2, 0));
		stage.server.runOnServer(s -> {
			for (int east : new int[] {-6, 1}) {
				LightningBolt bolt = EntityTypes.LIGHTNING_BOLT.create(s.overworld(), EntitySpawnReason.COMMAND);
				bolt.snapTo(Vec3.atBottomCenterOf(stage.at(east, 2, 0)));
				s.overworld().addFreshEntity(bolt);
			}
		});
		stage.burst("fuse-strike", 6);
		stage.context.waitTicks(80);
		Stage.check(stage.is(-4, 0, 0, "iron_chain"), "the grounded line lost its chain");
		Stage.check(stage.is(3, 0, 0, "air"), "the chain on the line with no ground is whole");
		stage.snap("fuse");
	}
}
