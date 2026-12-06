package dev.freakyfriday.mind;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.NonNullList;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * Universal body-owned inventory for possessed Mobs.
 *
 * Mobs have equipment slots but do not share Player's 36-slot inventory.
 * This registry supplies a consistent body inventory without changing the
 * native Mob class or adding per-species rules. Equipment slots remain on the
 * Mob; its general storage and selected hotbar slot are keyed by the Mob UUID.
 */
public final class BodyInventoryRegistry {
    private static final class BodyInventory {
        private final NonNullList<ItemStack> storage = NonNullList.withSize(36, ItemStack.EMPTY);
        private int selectedSlot;
        private boolean initialized;
    }

    private static final Map<UUID, BodyInventory> INVENTORIES = new HashMap<>();

    private BodyInventoryRegistry() {}

    private static BodyInventory inventory(Mob body) {
        BodyInventory state = INVENTORIES.computeIfAbsent(body.getUUID(), ignored -> new BodyInventory());
        return state;
    }

    /**
     * Inventory projection is about the Mob's native physical equipment, not
     * whichever body its mind currently controls. Calling these methods while
     * the Mob is the active MindBodyContext controller would redirect
     * getItemBySlot/setItemSlot to the surrogate and leak that body's inventory
     * into the account projection.
     */
    private static void requireNativeMobContext(Mob body) {
        if (MindBodyContext.bodyFor(body) != body) {
            throw new IllegalStateException(
                "Mob body inventory synchronization must run outside its active MindBodyContext");
        }
    }

    /** Seed a Mob's virtual slots from its existing held item and equipment once. */
    public static void initialize(Mob body) {
        if (body == null) return;
        requireNativeMobContext(body);
        BodyInventory state = inventory(body);
        if (state.initialized) return;
        state.storage.set(0, body.getItemBySlot(EquipmentSlot.MAINHAND));
        state.selectedSlot = 0;
        state.initialized = true;
    }

    /** Make the account's vanilla inventory menu a view of the Mob body. */
    public static void syncToAccount(Mob body, ServerPlayer account) {
        if (body == null || account == null) return;
        requireNativeMobContext(body);
        BodyInventory state = inventory(body);
        Inventory view = account.getInventory();

        state.storage.set(state.selectedSlot, body.getItemBySlot(EquipmentSlot.MAINHAND));
        state.initialized = true;
        int mainSlots = Math.min(36, view.getContainerSize());
        for (int slot = 0; slot < mainSlots; slot++) {
            view.setItem(slot, state.storage.get(slot));
        }
        view.setSelectedSlot(Math.max(0, Math.min(state.selectedSlot, 8)));

        setIfPresent(view, 36, body.getItemBySlot(EquipmentSlot.FEET));
        setIfPresent(view, 37, body.getItemBySlot(EquipmentSlot.LEGS));
        setIfPresent(view, 38, body.getItemBySlot(EquipmentSlot.CHEST));
        setIfPresent(view, 39, body.getItemBySlot(EquipmentSlot.HEAD));
        setIfPresent(view, 40, body.getItemBySlot(EquipmentSlot.OFFHAND));

        account.inventoryMenu.broadcastChanges();
    }

    /** Commit inventory menu changes to the Mob's body-owned slots/equipment. */
    public static void syncFromAccount(Mob body, ServerPlayer account) {
        if (body == null || account == null) return;
        requireNativeMobContext(body);
        BodyInventory state = inventory(body);
        Inventory view = account.getInventory();

        int mainSlots = Math.min(36, view.getContainerSize());
        for (int slot = 0; slot < mainSlots; slot++) {
            state.storage.set(slot, view.getItem(slot));
        }
        state.selectedSlot = Math.max(0, Math.min(view.getSelectedSlot(), 8));

        body.setItemSlot(EquipmentSlot.MAINHAND, view.getItem(state.selectedSlot));
        body.setItemSlot(EquipmentSlot.FEET, getOrEmpty(view, 36));
        body.setItemSlot(EquipmentSlot.LEGS, getOrEmpty(view, 37));
        body.setItemSlot(EquipmentSlot.CHEST, getOrEmpty(view, 38));
        body.setItemSlot(EquipmentSlot.HEAD, getOrEmpty(view, 39));
        body.setItemSlot(EquipmentSlot.OFFHAND, getOrEmpty(view, 40));
    }

    private static void setIfPresent(Inventory inventory, int slot, ItemStack stack) {
        if (slot >= 0 && slot < inventory.getContainerSize()) inventory.setItem(slot, stack);
    }

    private static ItemStack getOrEmpty(Inventory inventory, int slot) {
        return slot >= 0 && slot < inventory.getContainerSize()
            ? inventory.getItem(slot)
            : ItemStack.EMPTY;
    }

    /**
     * Verifies that the authenticated account's vanilla inventory menu is a
     * faithful projection of the Mob's virtual storage and equipped items.
     * An occupied slot is not a failure: it must match the Mob's actual item.
     */
    public static boolean accountViewMatchesBody(Mob body, ServerPlayer account) {
        if (body == null || account == null) return false;
        BodyInventory state = INVENTORIES.get(body.getUUID());
        if (state == null || !state.initialized) return false;

        Inventory view = account.getInventory();
        int selected = Math.max(0, Math.min(state.selectedSlot, 8));
        if (view.getSelectedSlot() != selected) return false;

        int mainSlots = Math.min(36, view.getContainerSize());
        for (int slot = 0; slot < mainSlots; slot++) {
            if (!ItemStack.matches(view.getItem(slot), state.storage.get(slot))) return false;
        }
        if (!ItemStack.matches(view.getItem(selected),
                body.getItemBySlot(EquipmentSlot.MAINHAND))) return false;

        return ItemStack.matches(getOrEmpty(view, 36), body.getItemBySlot(EquipmentSlot.FEET))
            && ItemStack.matches(getOrEmpty(view, 37), body.getItemBySlot(EquipmentSlot.LEGS))
            && ItemStack.matches(getOrEmpty(view, 38), body.getItemBySlot(EquipmentSlot.CHEST))
            && ItemStack.matches(getOrEmpty(view, 39), body.getItemBySlot(EquipmentSlot.HEAD))
            && ItemStack.matches(getOrEmpty(view, 40), body.getItemBySlot(EquipmentSlot.OFFHAND));
    }

    public static int nonEmptySlots(Mob body) {
        if (body == null) return 0;
        BodyInventory state = INVENTORIES.get(body.getUUID());
        if (state == null) return 0;
        int count = 0;
        for (ItemStack stack : state.storage) if (!stack.isEmpty()) count++;
        return count;
    }
}
