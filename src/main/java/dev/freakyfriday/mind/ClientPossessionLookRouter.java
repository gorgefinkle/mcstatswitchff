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
    /**
     * Vanilla LocalPlayer suppresses movement and key-input packets while its
     * camera is another entity. During Freaky Friday possession that camera
     * must be a Mob, while the authenticated account itself remains a
     * non-spectator LocalPlayer. This predicate is used only by the packet
     * sender mixin and mouse-look router.
     */
    public static boolean shouldForwardPossessionPackets(LocalPlayer account) {
        if (account == null || account.isSpectator()) return false;
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != account) return false;
        Entity camera = minecraft.getCameraEntity();
        return camera instanceof Mob && camera != account;
    }

    /**
     * The authenticated LocalPlayer is an off-camera account endpoint during
     * possession, not an additional physical body. If it is still present in
     * ClientLevel's render list, suppress only its own local render while the
     * actual camera is the possessed Mob.
     */
    public static boolean shouldHideLocalPlayerBody(Entity entity) {
        return entity instanceof LocalPlayer account
            && shouldForwardPossessionPackets(account);
    }

    /** @return true when the local-player turn was consumed by a possessed Mob camera. */
    public static boolean route(Entity turningEntity, double mouseX, double mouseY) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer account = minecraft.player;
        if (account == null || turningEntity != account
                || !shouldForwardPossessionPackets(account)) return false;

        Entity camera = minecraft.getCameraEntity();
        if (!(camera instanceof Mob body)) return false;

        // Invoke the Mob's inherited vanilla turn implementation. The client
        // Mixin re-enters for this Mob but immediately falls through because
        // it is not the LocalPlayer.
        body.turn(mouseX, mouseY);
        body.setYHeadRot(body.getYRot());
        body.setYBodyRot(body.getYRot());

        return true;
    }
}