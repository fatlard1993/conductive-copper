package justfatlard.conductive_copper.gametest;

import com.mojang.authlib.GameProfile;
import justfatlard.pandorical.mixin.MannequinAccess;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.phys.Vec3;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * The site's first picture: a workshop whose lights and lift all run off one lever by the door, by
 * copper alone. Taken only with -Ppictures; {@code site/shots/take front} runs it.
 */
public final class FrontPictured implements FabricClientGameTest {
	private static final String COPPER = "waxed_copper_block";

	@Override
	public void runTest(ClientGameTestContext context) {
		Map<String, Consumer<Stage>> scenes = new LinkedHashMap<>();
		scenes.put("workshop", FrontPictured::workshop);
		Stage.play(context, scenes);
	}

	private static void workshop(Stage stage) {
		stage.server.runCommand("time set 13000");
		stage.fill(-7, -1, 1, 9, -1, 2, "stone_bricks");
		stage.fill(-6, 0, -5, 4, 4, 0, "bricks");
		stage.fill(-5, 0, -4, 3, 3, -1, "air");
		for (int east : new int[] {-6, 4}) for (int south : new int[] {-5, 0}) stage.fill(east, 0, south, east, 3, south, "stripped_dark_oak_log");
		stage.fill(-6, 4, -5, 4, 4, -1, "dark_oak_planks");
		stage.set(-2, 0, 0, "dark_oak_door[facing=north,half=lower]");
		stage.set(-2, 1, 0, "dark_oak_door[facing=north,half=upper]");
		stage.fill(-5, 1, 0, -4, 2, 0, "glass");
		stage.fill(2, 1, 0, 3, 2, 0, "glass");
		stage.set(-4, 3, -2, "lantern[hanging=true]");
		stage.set(2, 3, -2, "lantern[hanging=true]");
		// The line: up the wall beside the door, both ways along the eaves, and along the ground to the lift.
		stage.fill(0, 0, 0, 0, 4, 0, COPPER);
		stage.fill(-6, 4, 0, 4, 4, 0, COPPER);
		for (int east : new int[] {-5, -2, 2, 4}) stage.set(east, 4, 0, "waxed_copper_bulb");
		stage.fill(1, 0, 0, 8, 0, 0, COPPER);
		// Filaments under glass along the roof.
		stage.fill(-6, 5, -1, 4, 5, 1, "air");
		for (int east = -5; east <= 3; east += 2) {
			stage.set(east - 1, 5, 0, "glass");
			stage.set(east + 1, 5, 0, "glass");
			stage.set(east, 5, -1, "glass");
			stage.set(east, 5, 1, "glass");
			stage.set(east, 6, 0, "glass");
			stage.set(east, 5, 0, "conductive_copper:carbonized_bamboo[axis=y]");
		}
		// The lift.
		stage.fill(6, 0, -1, 8, 0, 1, COPPER);
		stage.fill(6, 1, -1, 8, 6, 1, "glass");
		stage.fill(7, 1, 0, 7, 6, 0, "water");
		stage.set(0, 1, 1, "lever[face=wall,facing=south]");
		stage.context.waitTicks(20);
		stage.lever(0, 1, 1);
		stage.context.waitTicks(80);
		for (int east : new int[] {-5, -2, 2, 4}) Stage.check(stage.lit(east, 4, 0), "the bulb at " + east + " is dark");
		Stage.check(stage.is(7, 6, 0, "bubble_column"), "the lift does not run");
		stage.server.runOnServer(s -> {
			Mannequin body = EntityTypes.MANNEQUIN.create(s.overworld(), EntitySpawnReason.COMMAND);
			Vec3 at = stage.point(1.6, 0, 2.2);
			body.snapTo(at.x, at.y, at.z, 150, 0);
			body.setYHeadRot(150);
			body.setYBodyRot(150);
			((MannequinAccess) body).pandorical$setHideDescription(true);
			body.setComponent(DataComponents.PROFILE, ResolvableProfile.createResolved(new GameProfile(new UUID(0, 3), "Wren")));
			s.overworld().addFreshEntity(body);
		});
		stage.look(stage.point(2.5, 4.5, 17.5), stage.point(1, 2.9, 0));
		stage.context.waitTicks(20);
		stage.snap("one-lever");
	}
}
