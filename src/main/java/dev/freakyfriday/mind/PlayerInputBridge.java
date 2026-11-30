package dev.freakyfriday.mind;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec3;

/** Routes authenticated client controls to the NPC physical body. */
public final class PlayerInputBridge {
    private static final Map<UUID, Controls> CONTROLS = new HashMap<>();
    private static final Map<UUID, LocomotionState> LOCOMOTION = new HashMap<>();
    private static final Map<Class<?>, RestingMethods> RESTING_METHODS = new HashMap<>();
    private static final Map<Class<?>, Boolean> CUSTOM_AI_OVERRIDES = new HashMap<>();

    private PlayerInputBridge() {}

    private record Controls(Input input, float yaw, float pitch) {}
    private record RestingMethods(Method isResting, Method setResting) {}
    private record LocomotionState(Mob body, boolean originalNoGravity,
                                   RestingMethods methods, boolean originallyResting) {}

    public static void begin(ServerPlayer player, Mob body) {
        CONTROLS.put(player.getUUID(), new Controls(Input.EMPTY, body.getYRot(), body.getXRot()));
        RestingMethods methods = restingMethods(body);
        if (methods != null && hasCustomServerAiStep(body)) {
            boolean originallyResting = invokeResting(methods, body);
            boolean originalNoGravity = body.isNoGravity();
            invokeSetResting(methods, body, false);
            body.setNoGravity(true);
            LOCOMOTION.put(player.getUUID(),
                new LocomotionState(body, originalNoGravity, methods, originallyResting));
        }
    }

    public static void capture(ServerPlayer player, Input input) {
        Mob body = PlayerPossessionState.npcBodyForPlayer(player);
        if (body == null || player.getCamera() != body) return;
        Controls old = CONTROLS.get(player.getUUID());
        if (old == null) return;
        CONTROLS.put(player.getUUID(), new Controls(input, old.yaw(), old.pitch()));
    }

    public static void captureLook(ServerPlayer player, float yaw, float pitch) {
        Mob body = PlayerPossessionState.npcBodyForPlayer(player);
        if (body == null || player.getCamera() != body) return;
        Controls old = CONTROLS.get(player.getUUID());
        if (old == null) return;
        CONTROLS.put(player.getUUID(), new Controls(old.input(), yaw, pitch));
    }

    public static void clear(UUID playerId) {
        CONTROLS.remove(playerId);
        LocomotionState locomotion = LOCOMOTION.remove(playerId);
        if (locomotion != null && locomotion.body().isAlive() && !locomotion.body().isRemoved()) {
            locomotion.body().setNoGravity(locomotion.originalNoGravity());
            invokeSetResting(locomotion.methods(), locomotion.body(), locomotion.originallyResting());
        }
    }

    /**
     * Apply the account's latest look and movement state to the physical Mob.
     * Called once before its concrete tick and again at serverAiStep RETURN,
     * after vanilla/custom AI has had a chance to reset or rewrite its axes.
     */
    public static void applyMovementInput(Mob body) {
        ServerPlayer player = PlayerPossessionState.playerForNpcBody(body);
        if (player == null || player.getCamera() != body) return;

        Controls controls = CONTROLS.getOrDefault(player.getUUID(),
            new Controls(Input.EMPTY, body.getYRot(), body.getXRot()));
        Input input = controls.input();

        body.setYRot(controls.yaw());
        body.setYHeadRot(controls.yaw());
        body.setYBodyRot(controls.yaw());
        body.setXRot(controls.pitch());
        body.setShiftKeyDown(input.shift());
        body.setSprinting(input.sprint());

        boolean hasSpecialMovementControl = shouldTickMoveControl(body);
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
        float vertical = input.jump() ? 1.0f : input.shift() ? -1.0f : 0.0f;
        body.setYya(vertical);
        body.setZza(forward);
        body.setXxa(strafe);

        LocomotionState locomotion = LOCOMOTION.get(player.getUUID());
        if (locomotion != null && locomotion.body() == body) {
            applyRestingFlightInput(body, controls, locomotion);
            return;
        }

        // Preserve specialized movement implementations (for example,
        // flight/hover controllers) instead of bypassing them with ground
        // movement axes. This is capability-based: no entity-name rules.
        if (hasSpecialMovementControl) {
            double yaw = Math.toRadians(controls.yaw());
            double forwardX = -Math.sin(yaw);
            double forwardZ = Math.cos(yaw);
            double leftX = Math.cos(yaw);
            double leftZ = Math.sin(yaw);
            double x = body.getX() + (forward * forwardX + strafe * leftX) * 6.0;
            double z = body.getZ() + (forward * forwardZ + strafe * leftZ) * 6.0;
            double y = body.getY() + vertical * 4.0;
            double speed = forward == 0.0f && strafe == 0.0f && vertical == 0.0f ? 0.0 : 1.0;
            body.getMoveControl().setWantedPosition(x, y, z, speed);
        }
    }

    /**
     * Runs the physical body's real concrete tick, including its Mob and
     * species-specific subclass overrides (bat flight, swimming, hopping,
     * custom locomotion, and modded tick state). Only autonomous selectors and
     * controls are bypassed; the body retains its own physical tick pipeline.
     */
    public static void tickControlledMob(Mob body) {
        ServerPlayer player = PlayerPossessionState.playerForNpcBody(body);
        if (player == null || player.getCamera() != body) {
            body.tick();
            return;
        }

        // Commit client inventory-menu changes to the Mob's body-owned slots
        // once before this Mob tick. Do not repeat this in each AI sub-phase.
        PlayerPossessionState.syncInventoryFromAccount(player);

        Controls controls = CONTROLS.getOrDefault(player.getUUID(),
            new Controls(Input.EMPTY, body.getYRot(), body.getXRot()));
        Input input = controls.input();

        // Seed input before the concrete tick. MobServerAiStepMixin reapplies
        // axes/look at serverAiStep RETURN so vanilla cannot overwrite them.
        applyMovementInput(body);
        boolean specialMovementControl = shouldTickMoveControl(body);
        if (input.jump() && !specialMovementControl)
            body.getJumpControl().jump();
        body.tick();
        // Some native flying mobs (such as resting-state fliers) overwrite
        // velocity in their concrete tick after serverAiStep. Reapply the
        // authenticated 3-D input after that tick so their own post-super
        // damping cannot erase the player's flight command.
        LocomotionState locomotion = LOCOMOTION.get(player.getUUID());
        if (locomotion != null && locomotion.body() == body) {
            applyRestingFlightInput(body, controls, locomotion);
        }
        PlayerPossessionState.syncInventoryToAccount(player);
    }

    /** True when the physical body has a native non-ground locomotion controller. */
    public static boolean shouldTickMoveControl(Mob body) {
        if (body == null) return false;
        return body.getMoveControl().getClass() != MoveControl.class
            || body.getNavigation() instanceof FlyingPathNavigation
            || body.isNoGravity()
            || (restingMethods(body) != null && hasCustomServerAiStep(body));
    }

    private static void applyRestingFlightInput(Mob body, Controls controls, LocomotionState locomotion) {
        invokeSetResting(locomotion.methods(), body, false);
        body.setNoGravity(true);

        Input input = controls.input();
        float forward = axis(input.forward(), input.backward());
        float strafe = axis(input.left(), input.right());
        float vertical = (input.jump() ? 1.0F : 0.0F) - (input.shift() ? 1.0F : 0.0F);
        double yaw = Math.toRadians(controls.yaw());
        double pitch = Math.toRadians(controls.pitch());
        double cosPitch = Math.cos(pitch);

        double x = forward * -Math.sin(yaw) * cosPitch + strafe * Math.cos(yaw);
        double y = forward * -Math.sin(pitch) + vertical;
        double z = forward * Math.cos(yaw) * cosPitch - strafe * Math.sin(yaw);
        double length = Math.sqrt(x * x + y * y + z * z);
        double speed = input.sprint() ? 0.65 : 0.45;
        if (length > 1.0E-6) {
            x = x / length * speed;
            y = y / length * speed;
            z = z / length * speed;
        } else {
            x = 0.0;
            y = 0.0;
            z = 0.0;
        }

        body.setDeltaMovement(new Vec3(x, y, z));
        body.setYRot(controls.yaw());
        body.setYHeadRot(controls.yaw());
        body.setYBodyRot(controls.yaw());
        body.setXRot(controls.pitch());
    }

    private static RestingMethods restingMethods(Mob body) {
        return RESTING_METHODS.computeIfAbsent(body.getClass(), type -> {
            try {
                Method isResting = type.getMethod("isResting");
                Method setResting = type.getMethod("setResting", boolean.class);
                if (isResting.getReturnType() != boolean.class
                        && isResting.getReturnType() != Boolean.class) return null;
                isResting.trySetAccessible();
                setResting.trySetAccessible();
                return new RestingMethods(isResting, setResting);
            } catch (ReflectiveOperationException ignored) {
                return null;
            }
        });
    }

    private static boolean hasCustomServerAiStep(Mob body) {
        return CUSTOM_AI_OVERRIDES.computeIfAbsent(body.getClass(), type -> {
            for (Class<?> current = type; current != null && current != Mob.class;
                    current = current.getSuperclass()) {
                for (Method method : current.getDeclaredMethods()) {
                    if (method.getName().equals("customServerAiStep")) return true;
                }
            }
            return false;
        });
    }

    private static boolean invokeResting(RestingMethods methods, Mob body) {
        try {
            return Boolean.TRUE.equals(methods.isResting().invoke(body));
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("Could not inspect native resting state", failure);
        }
    }

    private static void invokeSetResting(RestingMethods methods, Mob body, boolean resting) {
        try {
            methods.setResting().invoke(body, resting);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("Could not update native resting state", failure);
        }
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
