package justfatlard.conductive_copper.gametest;

import justfatlard.conductive_copper.Pulses;
import justfatlard.conductive_copper.Quartz;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Quartz parts: a quartz or amethyst block stepped on, or moved by a piston, pulses the copper
 * touching it; a powered chiseled quartz block rings once a second, as a powered amethyst block
 * does, and an unpowered one does not; and a sculk sensor hears the ring at the frequency of the
 * signal powering the clock.
 *
 * <p>Full level only.
 */
public final class QuartzParts implements FabricClientGameTest {

	private static final int SETTLE = 8;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!"full".equals(System.getProperty("pandorical.test.level", "smoke"))) return;

		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();
			BlockPos spawn = server.computeOnServer(s -> connection.getServerPlayer().blockPosition());
			BlockPos origin = new BlockPos(spawn.getX() - 10, 200, spawn.getZ() - 10);
			BlockState copper = Blocks.COPPER_BLOCK.waxed().unaffected().defaultBlockState();

			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				for (int x = -2; x <= 10; x++) for (int z = -2; z <= 26; z++) for (int y = -1; y <= 2; y++) {
					level.setBlockAndUpdate(origin.offset(x, y, z), (y == -1 ? Blocks.STONE : Blocks.AIR).defaultBlockState());
				}
			});
			context.waitTicks(SETTLE);

			// Stepped on: quartz and amethyst both pulse the copper beside them.
			Block[] sensors = {Blocks.QUARTZ_BLOCK, Blocks.AMETHYST_BLOCK};
			for (int i = 0; i < sensors.length; i++) {
				BlockPos sensor = origin.south(i * 2);
				Block block = sensors[i];
				int pulse = server.computeOnServer(s -> {
					ServerLevel level = s.overworld();
					level.setBlockAndUpdate(sensor, block.defaultBlockState());
					level.setBlockAndUpdate(sensor.east(), copper);
					Pig pig = EntityTypes.PIG.create(level, EntitySpawnReason.COMMAND);
					pig.snapTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(sensor.above()));
					BlockState state = level.getBlockState(sensor);
					state.getBlock().stepOn(level, sensor, state, pig);
					return Pulses.at(level, sensor.east());
				});
				check(pulse == 15, "a pig stepping on " + block + " pulsed the copper beside it " + pulse + ", not 15");
			}

			// A piston pushes quartz up against copper: a pulse.
			BlockPos piston = origin.south(5);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				level.setBlockAndUpdate(piston, Blocks.PISTON.defaultBlockState().setValue(DirectionalBlock.FACING, Direction.EAST));
				level.setBlockAndUpdate(piston.east(1), Blocks.QUARTZ_BLOCK.defaultBlockState());
				level.setBlockAndUpdate(piston.east(3), copper);
			});
			context.waitTicks(SETTLE);
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(piston.west(), Blocks.REDSTONE_BLOCK.defaultBlockState()));
			boolean pushed = false;
			for (int t = 0; t < 10 && !pushed; t++) {
				context.waitTicks(1);
				pushed = server.computeOnServer(s -> Pulses.at(s.overworld(), piston.east(3)) > 0);
			}
			check(pushed, "quartz pushed by a piston against copper gave it no pulse");

			// A powered chiseled quartz block rings once a second; an unpowered one never.
			BlockPos clock = origin.south(9).east(1), still = origin.south(12).east(1), amethyst = origin.south(15).east(1);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				for (BlockPos at : new BlockPos[] {clock, still, amethyst}) {
					level.setBlockAndUpdate(at, (at == amethyst ? Blocks.AMETHYST_BLOCK : Blocks.CHISELED_QUARTZ_BLOCK).defaultBlockState());
					level.setBlockAndUpdate(at.east(), copper);
				}
				level.setBlockAndUpdate(clock.west(), Blocks.REDSTONE_BLOCK.defaultBlockState());
				level.setBlockAndUpdate(amethyst.west(), Blocks.REDSTONE_BLOCK.defaultBlockState());
			});
			int rings = 0, stillRings = 0, amethystRings = 0;
			boolean was = false, amethystWas = false;
			for (int t = 0; t < 50; t++) {
				context.waitTicks(1);
				boolean now = server.computeOnServer(s -> Pulses.at(s.overworld(), clock.east()) > 0);
				if (now && !was) rings++;
				was = now;
				boolean amethystNow = server.computeOnServer(s -> Pulses.at(s.overworld(), amethyst.east()) > 0);
				if (amethystNow && !amethystWas) amethystRings++;
				amethystWas = amethystNow;
				if (server.computeOnServer(s -> Pulses.at(s.overworld(), still.east()) > 0)) stillRings++;
			}
			check(rings >= 2, "a powered chiseled quartz block rang " + rings + " times in two and a half seconds, not 2 or more");
			check(amethystRings >= 2, "a powered amethyst block rang " + amethystRings + " times in two and a half seconds, not 2 or more");
			check(stillRings == 0, "an unpowered chiseled quartz block rang");

			// Fed 12 by redstone dust, a clock rings at frequency 12, and a sculk sensor hears that.
			BlockPos tuned = origin.south(20);
			BlockPos sensor = tuned.east(5).south(3);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				level.setBlockAndUpdate(tuned, Blocks.REDSTONE_BLOCK.defaultBlockState());
				for (int x = 1; x <= 4; x++) level.setBlockAndUpdate(tuned.east(x), Blocks.REDSTONE_WIRE.defaultBlockState());
				level.setBlockAndUpdate(tuned.east(5), Blocks.CHISELED_QUARTZ_BLOCK.defaultBlockState());
				level.setBlockAndUpdate(sensor, Blocks.SCULK_SENSOR.defaultBlockState());
			});
			int fed = server.computeOnServer(s -> s.overworld().getBestNeighborSignal(tuned.east(5)));
			context.waitTicks(100);
			int heard = server.computeOnServer(s -> ((net.minecraft.world.level.block.entity.SculkSensorBlockEntity)
				s.overworld().getBlockEntity(sensor)).getLastVibrationFrequency());
			check(heard == fed, "a clock fed " + fed + " was heard by a sculk sensor at frequency " + heard);

			// A geode's worth nothing feeds costs next to nothing, and one of them fed later still rings.
			BlockPos corner = origin.south(40).above(2);
			server.runOnServer(s -> {
				for (BlockPos at : BlockPos.betweenClosed(corner, corner.offset(15, 15, 15))) s.overworld().setBlock(at, Blocks.AMETHYST_BLOCK.defaultBlockState(), 2);
			});
			context.waitTicks(2 * Quartz.BEAT);
			// The quickest of three seconds: the machine pausing once is not the geode's doing.
			long spent = Long.MAX_VALUE;
			for (int second = 0; second < 3; second++) {
				long one = 0;
				for (int t = 0; t < Quartz.BEAT; t++) {
					context.waitTicks(1);
					one += server.computeOnServer(s -> {
						long from = System.nanoTime();
						Quartz.tick(s.overworld());
						return System.nanoTime() - from;
					});
				}
				spent = Math.min(spent, one);
			}
			long all = server.computeOnServer(s -> {
				long from = System.nanoTime();
				for (BlockPos at : BlockPos.betweenClosed(corner, corner.offset(15, 15, 15))) s.overworld().getBestNeighborSignal(at);
				return System.nanoTime() - from;
			});
			System.out.println("[conductive-copper test] a second beside a geode took " + spent / 1000 + " us, asking all of it " + all / 1000 + " us");
			check(spent < all / 2, "a second beside a geode nothing feeds took " + spent / 1000 + " us, where asking every block of it takes " + all / 1000);

			BlockPos fedLate = corner.offset(0, 8, 8);
			server.runOnServer(s -> {
				s.overworld().setBlockAndUpdate(fedLate.above(), copper);
				s.overworld().setBlockAndUpdate(fedLate.west(), Blocks.REDSTONE_BLOCK.defaultBlockState());
			});
			check(rang(context, server, fedLate.above()), "a geode's block fed after it was placed did not ring within a beat and a half");
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(fedLate.west(), Blocks.AIR.defaultBlockState()));
			context.waitTicks(Quartz.BEAT);
			check(!rang(context, server, fedLate.above()), "a clock whose power was taken away went on ringing");
		}
		context.waitTicks(10);
	}

	private static boolean rang(ClientGameTestContext context, TestServerContext server, BlockPos copper) {
		for (int t = 0; t < Quartz.BEAT * 3 / 2; t++) {
			context.waitTicks(1);
			if (server.computeOnServer(s -> Pulses.at(s.overworld(), copper) > 0)) return true;
		}
		return false;
	}

	private static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
