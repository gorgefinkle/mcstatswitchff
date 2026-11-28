package dev.freakyfriday.mind;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec3;

/** Routes authenticated client controls to the NPC physical body. */
public final class PlayerInputBridge {
    private static final Map<UUID, Controls> CONTROLS = new HashMap<>();

    private PlayerInputBridge() {}

    private record Controls(Input input, float yaw, float pitch) {}

    public static void begin(ServerPlayer player, Mob body) {
        CONTROLS.put(player.getUUID(), new Controls(Input.EMPTY, body.getYRot(), body.getXRot()));
    }

    public static void capture(ServerPlayer player, Input input) {
        Controls old = CONTROLS.get(player.getUUID());
        if (old == null) return;
        CONTROLS.put(player.getUUID(), new Controls(input, old.yaw(), old.pitch()));
    }

    public static void captureLook(ServerPlayer player, float yaw, float pitch) {
        Controls old = CONTROLS.get(player.getUUID());
        if (old == null) return;
        CONTROLS.put(player.getUUID(), new Controls(old.input(), yaw, pitch));
    }

    public static void clear(UUID playerId) {
        CONTROLS.remove(playerId);
    }

    /**
     * Apply the account's latest look and movement state to the physical Mob.
     * Called once before its concrete tick and again at serverAiStep RETURN,
     * after vanilla/custom AI has had a chance to reset or rewrite its axes.
     */
    public static void applyMovementInput(Mob body) {
        ServerPlayer player = PlayerPossessionState.playerForNpcBody(body);
        if (player == null) return;

        Controls controls = CONTROLS.getOrDefault(player.getUUID(),
            new Controls(Input.EMPTY, body.getYRot(), body.getXRot()));
        Input input = controls.input();

        body.setYRot(controls.yaw());
        body.setYHeadRot(controls.yaw());
        body.setYBodyRot(controls.yaw());
        body.setXRot(controls.pitch());
        body.setShiftKeyDown(input.shift());
        body.setSprinting(input.sprint());

        var movementSpeedAttribute = body.getAttribute(Attributes.MOVEMENT_SPEED);
        float movementSpeed = movementSpeedAttribute == null
            ? body.getSpeed()
            : (float) body.getAttributeValue(Attributes.MOVEMENT_SPEED);
        if (!Float.isFinite(movementSpeed) || movementSpeed <= 0.0f) {
            movementSpeed = 0.1f;
        }

        // setSpeed writes the forward axis in 26.2, so write the normalized
        // player axes after it. Positive forward follows the body's yaw.
        body.setSpeed(movementSpeed);
        float forward = axis(input.forward(), input.backward());
        float strafe = axis(input.left(), input.right());
        float magnitude = (float) Math.sqrt(forward * forward + strafe * strafe);
        if (magnitude > 1.0f) {
            forward /= magnitude;
            strafe /= magnitude;
        }
        body.setZza(forward);
        body.setXxa(strafe);
    }

    /**
     * Runs the physical body's real concrete tick, including its Mob and
     * species-specific subclass overrides (bat flight, swimming, hopping,
     * custom locomotion, and modded tick state). Only autonomous selectors and
     * controls are bypassed; the body retains its own physical tick pipeline.
     */
    public static void tickControlledMob(Mob body) {
        ServerPlayer player = PlayerPossessionState.playerForNpcBody(body);
        if (player == null) {
            body.tick();
            return;
        }

        Controls controls = CONTROLS.getOrDefault(player.getUUID(),
            new Controls(Input.EMPTY, body.getYRot(), body.getXRot()));
        Input input = controls.input();

        // Seed input before the concrete tick. MobServerAiStepMixin reapplies
        // axes/look at serverAiStep RETURN so vanilla cannot overwrite them.
        applyMovementInput(body);
        if (input.jump()) body.getJumpControl().jump();
        body.tick();
    }

    private static float axis(boolean positive, boolean negative) {
        return (positive ? 1.0f : 0.0f) - (negative ? 1.0f : 0.0f);
    }

    /** Normalized, world-independent digital intent for tests and diagnostics. */
    public static Vec3 movementIntent(ServerPlayer player) {
        Controls controls = CONTROLS.get(player.getUUID());
        if (controls == null) return Vec3.ZERO;
        Input input = controls.input();
        float forward = axis(input.forward(), input.backward());
        float strafe = axis(input.left(), input.right());
        float magnitude = (float) Math.sqrt(forward * forward + strafe * strafe);
        if (magnitude > 1.0f) {
            forward /= magnitude;
            strafe /= magnitude;
        }
        return new Vec3(strafe, 0.0, forward);
    }
}
