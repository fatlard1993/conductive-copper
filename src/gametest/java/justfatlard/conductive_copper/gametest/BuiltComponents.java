package justfatlard.conductive_copper.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Components built from blocks that follow the rules, not crafted ones: a lightning rod in a
 * copper run passes a signal from its base to its tip and not back; lightning on a rod joined to
 * a line blows the iron chains in it, goes to ground through mud instead, or with neither arcs;
 * two copper plates with wool between them hold a charge after their feed is gone, until grounded,
 * and the same plates with only air between hold nothing; still water by potent sulfur with copper
 * and an iron chain in it drives the copper weakly, until its iron is eaten; a charged capacitor
 * whose plates are joined empties at once, blowing an iron chain joining them, and with no fuse
 * arcs, scraping a stage of oxidation off a copper golem statue beside it; a ring of copper around
 * an iron block builds a signal slowly and holds it a moment after it is cut, where the same ring
 * around stone is plain copper.
 *
 * <p>Full level only.
 */
public final class BuiltComponents implements FabricClientGameTest {

	private static final int SETTLE = 8;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!"full".equals(System.getProperty("pandorical.test.level", "smoke"))) return;

		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();
			BlockPos spawn = server.computeOnServer(s -> connection.getServerPlayer().blockPosition());
			BlockPos origin = new BlockPos(spawn.getX() - 12, 200, spawn.getZ() - 12);

			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				for (int x = -2; x <= 10; x++) for (int z = -2; z <= 60; z++) for (int y = -1; y <= 2; y++) {
					level.setBlockAndUpdate(origin.offset(x, y, z), (y == -1 ? Blocks.STONE : Blocks.AIR).defaultBlockState());
				}
			});
			context.waitTicks(SETTLE);

			BlockState copper = Blocks.COPPER_BLOCK.waxed().unaffected().defaultBlockState();
			BlockState rodEast = Blocks.LIGHTNING_ROD.waxed().unaffected().defaultBlockState().setValue(DirectionalBlock.FACING, Direction.EAST);
			BlockPos forward = origin, backward = origin.south(3), direct = origin.south(6);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				// Fed at the base: redstone block, copper, rod pointing east, copper, lamp.
				level.setBlockAndUpdate(forward.east(1), copper);
				level.setBlockAndUpdate(forward.east(2), rodEast);
				level.setBlockAndUpdate(forward.east(3), copper);
				level.setBlockAndUpdate(forward.east(4), Blocks.REDSTONE_LAMP.defaultBlockState());
				level.setBlockAndUpdate(forward, Blocks.REDSTONE_BLOCK.defaultBlockState());
				// The same run fed at the tip: the lamp at the base end stays dark.
				level.setBlockAndUpdate(backward, Blocks.REDSTONE_LAMP.defaultBlockState());
				level.setBlockAndUpdate(backward.east(1), copper);
				level.setBlockAndUpdate(backward.east(2), rodEast);
				level.setBlockAndUpdate(backward.east(3), copper);
				level.setBlockAndUpdate(backward.east(4), Blocks.REDSTONE_BLOCK.defaultBlockState());
				// A rod lights a lamp straight off its tip.
				level.setBlockAndUpdate(direct.east(1), copper);
				level.setBlockAndUpdate(direct.east(2), rodEast);
				level.setBlockAndUpdate(direct.east(3), Blocks.REDSTONE_LAMP.defaultBlockState());
				level.setBlockAndUpdate(direct, Blocks.REDSTONE_BLOCK.defaultBlockState());
			});
			context.waitTicks(SETTLE);
			check(lit(server, forward.east(4)), "a lamp past a lightning rod fed at its base was dark");
			check(!lit(server, backward), "a lightning rod let a signal back from its tip to its base");
			check(lit(server, direct.east(3)), "a lamp at a lightning rod's tip was dark");

			// Lightning on a rod standing on a line with an iron chain in it: the chain blows.
			BlockPos fused = origin.south(9), grounded = origin.south(12), arced = origin.south(15);
			BlockState chain = Blocks.IRON_CHAIN.defaultBlockState()
				.setValue(net.minecraft.world.level.block.RotatedPillarBlock.AXIS, Direction.Axis.X);
			BlockState rodUp = Blocks.LIGHTNING_ROD.waxed().unaffected().defaultBlockState();
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				for (BlockPos lane : new BlockPos[] {fused, grounded, arced}) {
					for (int i = 1; i <= 4; i++) level.setBlockAndUpdate(lane.east(i), copper);
					level.setBlockAndUpdate(lane.east(1).above(), rodUp);
				}
				level.setBlockAndUpdate(fused.east(3), chain);
				level.setBlockAndUpdate(grounded.east(3), chain);
				// The same line, with mud under its far end: the surge goes to ground.
				level.setBlockAndUpdate(grounded.east(4).below(), Blocks.MUD.defaultBlockState());
			});
			context.waitTicks(SETTLE);
			strike(server, fused.east(1).above());
			strike(server, grounded.east(1).above());
			context.waitTicks(2);
			check(!is(server, fused.east(3), Blocks.IRON_CHAIN), "lightning on an ungrounded line left its iron chain whole");
			check(is(server, grounded.east(3), Blocks.IRON_CHAIN), "lightning on a line grounded in mud blew its iron chain");

			// A spark gap: one block of air from the line's end to mud. The surge jumps it and the
			// chain lives; with two blocks of air it cannot, and the chain blows.
			BlockPos gapped = origin.south(54), wide = origin.south(57);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				for (BlockPos lane : new BlockPos[] {gapped, wide}) {
					for (int i = 1; i <= 4; i++) level.setBlockAndUpdate(lane.east(i), copper);
					level.setBlockAndUpdate(lane.east(3), chain);
					level.setBlockAndUpdate(lane.east(1).above(), rodUp);
				}
				level.setBlockAndUpdate(gapped.east(6), Blocks.MUD.defaultBlockState());
				level.setBlockAndUpdate(wide.east(7), Blocks.MUD.defaultBlockState());
			});
			context.waitTicks(SETTLE);
			strike(server, gapped.east(1).above());
			strike(server, wide.east(1).above());
			context.waitTicks(2);
			check(is(server, gapped.east(3), Blocks.IRON_CHAIN), "lightning on a line one block of air from mud blew its iron chain: the spark gap did not take it");
			check(!is(server, wide.east(3), Blocks.IRON_CHAIN), "lightning jumped two blocks of air to mud");

			// Neither fuse nor ground: it arcs, and a pig standing on the line is shocked.
			float health = server.computeOnServer(s -> {
				ServerLevel level = s.overworld();
				net.minecraft.world.entity.animal.pig.Pig pig = net.minecraft.world.entity.EntityTypes.PIG.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
				pig.snapTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(arced.east(3).above()));
				level.addFreshEntity(pig);
				BlockState rod = level.getBlockState(arced.east(1).above());
				((net.minecraft.world.level.block.LightningRodBlock) rod.getBlock()).onLightningStrike(rod, level, arced.east(1).above());
				return pig.getHealth();
			});
			check(health < 10, "a pig standing on an ungrounded, unfused line was not shocked by the arc: health " + health);

			// The arc overloads its line: hot through, enough to set wool and carpet touching it
			// alight. The line whose fuse blew stays cold.
			int arcHeat = server.computeOnServer(s -> justfatlard.conductive_copper.Heat.at(s.overworld(), arced.east(2)));
			check(arcHeat >= justfatlard.conductive_copper.Heat.HOT, "a line an arc ran through is " + arcHeat + ", not hot");
			int fusedHeat = server.computeOnServer(s -> justfatlard.conductive_copper.Heat.at(s.overworld(), fused.east(1)));
			check(fusedHeat == 0, "a line whose fuse blew was heated to " + fusedHeat);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				level.setBlockAndUpdate(arced.east(2).north(), Blocks.WOOL.white().defaultBlockState());
				level.setBlockAndUpdate(arced.east(4).above(), Blocks.CARPET.white().defaultBlockState());
				level.setBlockAndUpdate(fused.east(1).north(), Blocks.WOOL.white().defaultBlockState());
				for (BlockPos pos : new BlockPos[] {arced.east(2).north(), arced.east(4).above(), fused.east(1).north()}) {
					level.getBlockState(pos).randomTick(level, pos, level.getRandom());
				}
			});
			check(is(server, arced.east(2).north().above(), Blocks.FIRE), "wool beside an overloaded line did not catch");
			check(is(server, arced.east(4).above(), Blocks.FIRE), "carpet on an overloaded line did not catch");
			check(!is(server, fused.east(1).north().above(), Blocks.FIRE), "wool beside a line whose fuse blew caught fire");

			// A weak surge arcs weakly: a capacitor fed down eight blocks of exposed copper charges to
			// about 7, and shorted it only warms its line, too little to light anything.
			BlockPos weak = origin.south(60).west(2);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				level.setBlockAndUpdate(weak, Blocks.REDSTONE_BLOCK.defaultBlockState());
				for (int x = 1; x <= 8; x++) level.setBlockAndUpdate(weak.east(x), Blocks.COPPER_BLOCK.waxed().exposed().defaultBlockState());
				level.setBlockAndUpdate(weak.east(9), copper);
				level.setBlockAndUpdate(weak.east(10), Blocks.WOOL.white().defaultBlockState());
				level.setBlockAndUpdate(weak.east(11), copper);
			});
			context.waitTicks(100);
			int weakCharge = server.computeOnServer(s -> justfatlard.conductive_copper.Capacitors.at(s.overworld(), weak.east(11)));
			check(weakCharge > 0 && weakCharge < justfatlard.conductive_copper.Overloads.BURNS, "the weakly fed capacitor charged to " + weakCharge + ": the lane is wrong");
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				level.setBlockAndUpdate(weak, Blocks.STONE.defaultBlockState());
				for (int x = 9; x <= 11; x++) level.setBlockAndUpdate(weak.east(x).above(), copper);
			});
			context.waitTicks(30);
			int weakHeat = server.computeOnServer(s -> justfatlard.conductive_copper.Heat.at(s.overworld(), weak.east(5)));
			check(weakHeat > 0 && weakHeat < justfatlard.conductive_copper.Heat.HOT, "a capacitor shorted at " + weakCharge + " left its line at heat " + weakHeat + ", not warm and short of Hot");
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				for (BlockPos pos : new BlockPos[] {arced.east(2).north(), arced.east(2).north().above(), arced.east(4).above(), fused.east(1).north()}) {
					level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
				}
			});

			// Plates two blocks high, wool between: fed on one, a lamp on the other.
			BlockPos cap = origin.south(19), gap = origin.south(23);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				for (BlockPos lane : new BlockPos[] {cap, gap}) {
					for (int y = 0; y <= 1; y++) {
						level.setBlockAndUpdate(lane.east(1).above(y), copper);
						level.setBlockAndUpdate(lane.east(3).above(y), copper);
					}
					level.setBlockAndUpdate(lane.east(4), Blocks.REDSTONE_LAMP.defaultBlockState());
				}
				for (int y = 0; y <= 1; y++) level.setBlockAndUpdate(cap.east(2).above(y), Blocks.WOOL.white().defaultBlockState());
				level.setBlockAndUpdate(cap, Blocks.REDSTONE_BLOCK.defaultBlockState());
				level.setBlockAndUpdate(gap, Blocks.REDSTONE_BLOCK.defaultBlockState());
			});
			context.waitTicks(80);
			check(lit(server, cap.east(4)), "a capacitor fed on one plate did not light the lamp on the other");
			check(!lit(server, gap.east(4)), "plates with only air between them passed a signal across");
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(cap, Blocks.STONE.defaultBlockState()));
			context.waitTicks(20);
			check(lit(server, cap.east(4)), "the capacitor let go of its charge as soon as its feed was gone");
			int held = server.computeOnServer(s -> justfatlard.conductive_copper.Capacitors.at(s.overworld(), cap.east(3)));
			check(held >= 10, "the capacitor held " + held + " a second after its feed went, not 10 or more");
			// A comparator behind a plate reads the charge.
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(cap.east(3).north(), Blocks.COMPARATOR.defaultBlockState()
				.setValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING, net.minecraft.core.Direction.SOUTH)));
			context.waitTicks(4);
			int[] read = server.computeOnServer(s -> {
				ServerLevel level = s.overworld();
				int out = ((net.minecraft.world.level.block.entity.ComparatorBlockEntity) level.getBlockEntity(cap.east(3).north())).getOutputSignal();
				return new int[] {out, justfatlard.conductive_copper.Capacitors.at(level, cap.east(3))};
			});
			check(read[0] > 0 && Math.abs(read[0] - read[1]) <= 1, "a comparator behind a plate holding " + read[1] + " read " + read[0]);
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(cap.east(3).north(), Blocks.AIR.defaultBlockState()));
			// Mud touching the far plate grounds it, and it empties.
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(cap.east(3).south(), Blocks.MUD.defaultBlockState()));
			context.waitTicks(30);
			check(!lit(server, cap.east(4)), "a grounded capacitor kept the lamp lit");

			// A galvanic cell: water walled by potent sulfur, copper, an iron chain and glass, and a
			// lamp off the copper.
			BlockPos water = origin.south(28).east(2);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				level.setBlockAndUpdate(water.north(), Blocks.POTENT_SULFUR.defaultBlockState());
				level.setBlockAndUpdate(water.west(), Blocks.GLASS.defaultBlockState());
				level.setBlockAndUpdate(water.east(), chain);
				level.setBlockAndUpdate(water.south(), copper);
				level.setBlockAndUpdate(water.south(2), Blocks.REDSTONE_LAMP.defaultBlockState());
				level.setBlockAndUpdate(water, Blocks.WATER.defaultBlockState());
			});
			context.waitTicks(SETTLE);
			int cell = server.computeOnServer(s -> justfatlard.conductive_copper.ConductiveCopper.signalAt(s.overworld(), water.south()));
			check(cell == justfatlard.conductive_copper.Cells.STRENGTH, "a galvanic cell's copper carried " + cell + ", not " + justfatlard.conductive_copper.Cells.STRENGTH);
			check(lit(server, water.south(2)), "a galvanic cell did not light the lamp off its copper");
			String cellLabel = server.computeOnServer(s -> justfatlard.conductive_copper.Cells.describe(s.overworld(), water.south()));
			check(("Galvanic cell " + justfatlard.conductive_copper.Cells.STRENGTH + "/15").equals(cellLabel), "Block Tip reads \"" + cellLabel + "\" on a cell's copper");
			// It eats its iron; with none left it is spent.
			server.runOnServer(s -> justfatlard.conductive_copper.Cells.useIron(s.overworld(), water));
			context.waitTicks(SETTLE);
			check(!is(server, water.east(), Blocks.IRON_CHAIN), "the cell did not eat its iron chain");
			check(!lit(server, water.south(2)), "a cell with no iron left still lit the lamp");
			// Its chain gone, the cell's water would flow out and, conducting, join the plates below.
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(water, Blocks.STONE.defaultBlockState()));
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				for (int x = -2; x <= 10; x++) for (int z = 27; z <= 42; z++) for (int y = 0; y <= 2; y++) {
					if (level.getBlockState(origin.offset(x, y, z)).is(Blocks.WATER)) level.setBlockAndUpdate(origin.offset(x, y, z), Blocks.AIR.defaultBlockState());
				}
			});

			// Two charged capacitors, their plates then joined over the top: one through an iron
			// chain, one by copper alone beside an oxidized golem statue.
			BlockPos fuseCap = origin.south(33), defib = origin.south(37);
			BlockState wool = Blocks.WOOL.white().defaultBlockState();
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				for (BlockPos lane : new BlockPos[] {fuseCap, defib}) {
					for (int y = 0; y <= 1; y++) {
						level.setBlockAndUpdate(lane.east(1).above(y), copper);
						level.setBlockAndUpdate(lane.east(2).above(y), wool);
						level.setBlockAndUpdate(lane.east(3).above(y), copper);
					}
					level.setBlockAndUpdate(lane, Blocks.REDSTONE_BLOCK.defaultBlockState());
				}
				level.setBlockAndUpdate(defib.east(3).south(), Blocks.COPPER_GOLEM_STATUE.weathering().oxidized().defaultBlockState());
			});
			context.waitTicks(80);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				level.setBlockAndUpdate(fuseCap, Blocks.STONE.defaultBlockState());
				level.setBlockAndUpdate(defib, Blocks.STONE.defaultBlockState());
			});
			int before = server.computeOnServer(s -> justfatlard.conductive_copper.Capacitors.at(s.overworld(), fuseCap.east(3)));
			check(before >= justfatlard.conductive_copper.Surges.BLOWS, "the capacitor to discharge held only " + before);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				level.setBlockAndUpdate(fuseCap.east(1).above(2), copper);
				level.setBlockAndUpdate(fuseCap.east(2).above(2), chain);
				level.setBlockAndUpdate(fuseCap.east(3).above(2), copper);
				for (int x = 1; x <= 3; x++) level.setBlockAndUpdate(defib.east(x).above(2), copper);
			});
			context.waitTicks(30);
			check(!is(server, fuseCap.east(2).above(2), Blocks.IRON_CHAIN), "a charged capacitor joined through an iron chain did not blow it");
			int after = server.computeOnServer(s -> justfatlard.conductive_copper.Capacitors.at(s.overworld(), defib.east(3)));
			check(after == 0, "a capacitor with its plates joined still held " + after);
			boolean revived = server.computeOnServer(s -> s.overworld().getBlockState(defib.east(3).south()).is(Blocks.COPPER_GOLEM_STATUE.weathering().weathered()));
			check(revived, "the arc of a discharging capacitor did not scrape a stage off the oxidized golem statue beside it");

			// A coil: copper ringing an iron block, fed at the west of the ring, a lamp past the east.
			// Beside it the same ring around stone.
			BlockPos coil = origin.south(44).east(3), plain = origin.south(49).east(3);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				for (BlockPos core : new BlockPos[] {coil, plain}) {
					// Corners too: without them the ring's sides meet only at an edge, and do not touch.
					for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
						if (x != 0 || z != 0) level.setBlockAndUpdate(core.offset(x, 0, z), copper);
					}
					level.setBlockAndUpdate(core.east(2), Blocks.REDSTONE_LAMP.defaultBlockState());
				}
				level.setBlockAndUpdate(coil, Blocks.IRON_BLOCK.defaultBlockState());
				level.setBlockAndUpdate(plain, Blocks.STONE.defaultBlockState());
			});
			context.waitTicks(SETTLE);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				level.setBlockAndUpdate(coil.west(2), Blocks.REDSTONE_BLOCK.defaultBlockState());
				level.setBlockAndUpdate(plain.west(2), Blocks.REDSTONE_BLOCK.defaultBlockState());
			});
			context.waitTicks(4);
			int early = signal(server, coil.east()), plainEarly = signal(server, plain.east());
			check(plainEarly == 15, "a copper ring around stone carried " + plainEarly + " at once, not 15");
			check(early < 15, "a coil carried the full signal at once: " + early);
			context.waitTicks(80);
			int late = signal(server, coil.east());
			check(late >= 14, "a coil fed for four seconds carried only " + late);
			String coilLabel = server.computeOnServer(s -> justfatlard.conductive_copper.Coils.describe(s.overworld(), coil.east()));
			check(coilLabel != null && coilLabel.startsWith("Coil ") && coilLabel.endsWith("/15, 1 turn"), "Block Tip reads \"" + coilLabel + "\" on a coil's ring");
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(coil.west(2), Blocks.STONE.defaultBlockState()));
			context.waitTicks(4);
			check(lit(server, coil.east(2)), "a coil let its lamp go dark the moment the feed was cut");
			context.waitTicks(60);
			check(!lit(server, coil.east(2)), "a coil kept its lamp lit three seconds after the feed was cut");
		}
		context.waitTicks(10);
	}

	private static int signal(TestServerContext server, BlockPos pos) {
		return server.computeOnServer(s -> justfatlard.conductive_copper.ConductiveCopper.signalAt(s.overworld(), pos));
	}

	private static void strike(TestServerContext server, BlockPos rod) {
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			BlockState state = level.getBlockState(rod);
			((net.minecraft.world.level.block.LightningRodBlock) state.getBlock()).onLightningStrike(state, level, rod);
		});
	}

	private static boolean is(TestServerContext server, BlockPos pos, net.minecraft.world.level.block.Block block) {
		return server.computeOnServer(s -> s.overworld().getBlockState(pos).is(block));
	}

	private static boolean lit(TestServerContext server, BlockPos lamp) {
		return server.computeOnServer(s -> s.overworld().getBlockState(lamp).getValue(RedstoneLampBlock.LIT));
	}

	private static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
