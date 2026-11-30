package dev.freakyfriday.mind;

import com.mojang.authlib.GameProfile;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * Independent physical Player body for the displaced NPC mind.
 *
 * This is a distinct ServerPlayer instance with its own inventory, health,
 * effects, equipment, pose, position, and tick state. It reuses the account
 * UUID/entity ID only as the authenticated client's representation after the
 * original ServerPlayer is removed from the world.
 */
public final class SurrogatePlayerBody extends ServerPlayer {
    public SurrogatePlayerBody(
            MinecraftServer server,
            ServerLevel level,
            GameProfile profile,
            ClientInformation clientInformation) {
        super(server, level, profile, clientInformation);
    }
}
