package dev.freakyfriday.mind;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;

/**
 * Client camera bridge for authenticated player-to-Mob possession.
 *
 * The vanilla mouse handler sends turn() to LocalPlayer even when the camera
 * entity is a Mob. This method applies the same unmodified vanilla mouse
 * delta to that Mob and mirrors the resulting angles to LocalPlayer. The
 * normal server movement packet then carries the same view angles to the
 * server-side possession input bridge.
 */
public final class ClientPossessionLookRouter {
    private ClientPossessionLookRouter() {}

    /** @return true when the local-player turn was consumed by a possessed Mob camera. */
    public static boolean route(Entity turningEntity, double mouseX, double mouseY) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer account = minecraft.player;
        if (account == null || turningEntity != account || account.isSpectator()) return false;

        Entity camera = minecraft.getCameraEntity();
        if (!(camera instanceof Mob body) || camera == account) return false;

        // Invoke the Mob's inherited vanilla turn implementation. The client
        // Mixin re-enters for this Mob but immediately falls through because
        // it is not the LocalPlayer.
        body.turn(mouseX, mouseY);
        body.setYHeadRot(body.getYRot());
        body.setYBodyRot(body.getYRot());

        // Keep WASD movement and the existing ServerboundMovePlayerPacket look
        // payload relative to the same direction shown by the camera.
        account.setYRot(body.getYRot());
        account.setXRot(body.getXRot());
        return true;
    }
}
