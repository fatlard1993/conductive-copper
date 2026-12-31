package justfatlard.conductive_copper.gametest;

import justfatlard.conductive_copper.ConductiveCopper;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.bee.Bee;
import net.minecraft.world.entity.animal.frog.Frog;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * The docs' pictures of heat and of live copper: a path kept clear of snow, a lift, frogs and bees.
 * Taken only with -Ppictures; {@code site/shots/take live} runs it.
 */
public final class LivePictured implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		Map<String, Consumer<Stage>> scenes = new LinkedHashMap<>();
		scenes.put("path", LivePictured::path);
		scenes.put("lift", LivePictured::lift);
		scenes.put("frogs", LivePictured::frogs);
		scenes.put("bees", LivePictured::bees);
		Stage.play(context, scenes);
	}

	/** Two copper paths through the snow to one cabin, lava under the far end of the right one. */
	private static void path(Stage stage) {
		stage.server.runCommand("time set 6000");
		stage.fill(-24, 0, -20, 24, 0, 16, "snow[layers=2]");
		// The cabin, and the lava in a pit against its wall.
		stage.fill(-5, 0, -7, 4, 3, -4, "spruce_planks");
		for (int east : new int[] {-5, 4}) stage.fill(east, 0, -4, east, 3, -4, "stripped_spruce_log");
		for (int step = 0; step < 3; step++) stage.fill(-6, 4 + step, -8 + step, 5, 4 + step, -3 - step, step == 2 ? "spruce_planks" : "dark_oak_planks");
		stage.fill(-6, 5, -3, 5, 5, -3, "air");
		for (int east : new int[] {-3, 2}) {
			stage.set(east, 0, -4, "spruce_door[facing=north,half=lower]");
			stage.set(east, 1, -4, "spruce_door[facing=north,half=upper]");
			stage.fill(east, -1, -3, east, -1, 5, "waxed_cut_copper");
		}
		stage.set(-1, 1, -4, "glass");
		stage.set(0, 1, -4, "glass");
		stage.set(-1, 1, -5, "lantern");
		stage.set(3, -2, -3, "stone_bricks");
		stage.set(4, -1, -3, "stone_bricks");
		stage.set(3, -1, -2, "stone_bricks");
		stage.set(3, -1, -3, "lava");
		stage.set(3, 0, -3, "iron_trapdoor[half=bottom]");
		stage.server.runCommand("gamerule random_tick_speed 300");
		stage.context.waitTicks(200);
		stage.server.runCommand("gamerule random_tick_speed 3");
		for (int south = -2; south <= 5; south++) {
			Stage.check(stage.is(2, 0, south, "air"), "snow lies on the warm path at " + south);
			Stage.check(stage.is(-3, 0, south, "snow"), "the snow is off the cold path at " + south);
		}
		stage.look(stage.point(0, 8, 16), stage.point(0, 1.4, -2));
		stage.snap("a-path-clear-of-snow");
	}

	/** An armour stand let go in each: it stands on the still one's floor, and the live one's bubbles carry it up. */
	private static void lift(Stage stage) {
		stage.server.runCommand("time set 6000");
		stage.floor(8, 4, 4);
		for (int west : new int[] {-6, 1}) {
			stage.set(west, 0, 0, "lever[face=floor,facing=east]");
			stage.fill(west + 1, 0, -1, west + 3, 0, 1, "waxed_copper_block");
			stage.fill(west + 1, 1, -1, west + 3, 6, 1, "glass");
			stage.fill(west + 2, 1, 0, west + 2, 5, 0, "water");
			stage.set(west + 2, 6, 0, "air");
		}
		stage.context.waitTicks(10);
		stage.lever(1, 0, 0);
		stage.context.waitTicks(80);
		Stage.check(stage.is(-4, 5, 0, "water") && stage.is(3, 5, 0, "bubble_column"), "the water over live copper is not a bubble column to its top");
		ArmorStand[] stands = new ArmorStand[2];
		stage.server.runOnServer(s -> {
			for (int i = 0; i < 2; i++) {
				stands[i] = EntityTypes.ARMOR_STAND.create(s.overworld(), EntitySpawnReason.COMMAND);
				Vec3 at = stage.point(i == 0 ? -3.5 : 3.5, 1.2, 0.5);
				stands[i].snapTo(at.x, at.y, at.z, 0, 0);
				stands[i].setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.COPPER_HELMET));
				stands[i].setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.COPPER_CHESTPLATE));
				s.overworld().addFreshEntity(stands[i]);
			}
		});
		stage.look(stage.point(0, 4.6, 13), stage.point(0, 2.9, 0));
		double floor = stage.point(0, 1, 0).y;
		for (int tick = 0; stage.server.computeOnServer(s -> stands[1].getY() < floor + 3); tick++) {
			Stage.check(tick < 200, "the lift carried nothing up in ten seconds");
			stage.context.waitTick();
		}
		stage.context.waitTicks(6);
		Stage.check(stage.server.computeOnServer(s -> stands[0].getY() < floor + 0.5), "the stand in still water did not stay down");
		stage.snap("a-lift-with-a-lever");
	}

	private static <T extends Mob> T put(Stage stage, EntityType<T> type, Vec3 at, float yaw) {
		return stage.server.computeOnServer(s -> {
			ServerLevel level = s.overworld();
			T mob = type.create(level, EntitySpawnReason.COMMAND);
			mob.snapTo(at.x, at.y, at.z, yaw, 0);
			mob.setYHeadRot(yaw);
			mob.setYBodyRot(yaw);
			mob.setPersistenceRequired();
			level.addFreshEntity(mob);
			return mob;
		});
	}

	/** The same frog twice, held where it sits but for what the copper does to it. */
	private static void frogs(Stage stage) {
		stage.server.runCommand("time set 6000");
		stage.pair(half -> {
			half.set(1, 0, 0, "lever[face=floor,facing=east]");
			for (int east = 2; east <= 4; east++) for (int south = -1; south <= 1; south++) half.set(east, 0, south, "waxed_copper_block");
		});
		stage.look(stage.point(1, 3.2, 9.4), stage.point(1, 1.5, 0));
		Frog still = put(stage, EntityTypes.FROG, stage.point(-2.5, 1, 0.5), 20), live = put(stage, EntityTypes.FROG, stage.point(4.5, 1, 0.5), -20);
		stage.server.runOnServer(s -> {
			for (Frog frog : new Frog[] {still, live}) frog.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
		});
		stage.context.waitTicks(10);
		stage.lever(2, 0, 0);
		double copper = stage.point(0, 1, 0).y;
		for (int tick = 0; stage.server.computeOnServer(s -> live.getY() < copper + 1.3); tick++) {
			Stage.check(tick < 200, "the frog on live copper did not hop in ten seconds");
			stage.context.waitTick();
		}
		Stage.check(stage.server.computeOnServer(s -> still.getY() < copper + 0.1), "the frog on still copper hopped");
		stage.snap("frog-on-live-copper");
	}

	/** Copper at 5 on the left, fed by a comparator on a composter, and at 15 on the right, with bees let go by both. */
	private static void bees(Stage stage) {
		stage.server.runCommand("time set 6000");
		stage.floor(9, 4, 4);
		stage.set(-4, 0, 0, "waxed_copper_block");
		stage.set(-5, 0, 0, "comparator[facing=west]");
		stage.set(-6, 0, 0, "composter[level=5]");
		stage.set(4, 0, 0, "waxed_copper_block");
		stage.set(5, 0, 0, "lever[face=floor,facing=west]");
		stage.context.waitTicks(10);
		stage.lever(5, 0, 0);
		stage.context.waitTicks(10);
		int weak = stage.server.computeOnServer(s -> ConductiveCopper.signalAt(s.overworld(), stage.at(-4, 0, 0)));
		int strong = stage.server.computeOnServer(s -> ConductiveCopper.signalAt(s.overworld(), stage.at(4, 0, 0)));
		Stage.check(weak == 5 && strong == 15, "the two coppers carry " + weak + " and " + strong + ", not 5 and 15");
		stage.look(stage.point(0, 4.4, 11), stage.point(0, 1.2, 0));
		List<Bee> bees = new ArrayList<>();
		for (int i = 0; i < 5; i++) {
			bees.add(put(stage, EntityTypes.BEE, stage.point(-5 + i * 0.7, 2, 1 - i % 2), 40 * i));
			bees.add(put(stage, EntityTypes.BEE, stage.point(2.5 + i * 0.7, 2, 1 - i % 2), -40 * i));
		}
		Vec3 draws = stage.point(-3.5, 1.5, 0.5), drives = stage.point(4.5, 1.5, 0.5);
		for (int tick = 0; stage.server.computeOnServer(s -> bees.stream().filter(bee -> bee.position().distanceTo(draws) < 2.2).count() < 4
				|| bees.stream().anyMatch(bee -> bee.position().distanceTo(drives) < 3.5)); tick++) {
			Stage.check(tick < 1200, "in a minute the bees did not gather over the weak copper and leave the strong");
			stage.context.waitTick();
		}
		stage.snap("bees");
	}
}
