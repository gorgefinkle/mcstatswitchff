package dev.freakyfriday.mind;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import com.mojang.logging.LogUtils;
import org.slf4j.Logger;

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

    private static final String PERSISTED_KEY = "FreakyFridayBodyInventory";
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Map<UUID, BodyInventory> INVENTORIES = new HashMap<>();
    private static final Set<UUID> DEBUG_PERSISTENCE_VERIFIED = new HashSet<>();

    private BodyInventoryRegistry() {}

    private static BodyInventory inventory(Mob body) {
        return INVENTORIES.computeIfAbsent(body.getUUID(), ignored -> load(body));
    }

    /**
     * Read the virtual slots from the Mob's own NeoForge persistent entity data.
     * Equipment itself remains in the Mob's vanilla entity NBT; only the extra
     * 36-slot storage and selected hotbar index are stored here.
     */
    private static BodyInventory load(Mob body) {
        BodyInventory state = new BodyInventory();
        CompoundTag entityData = body.getPersistentData();
        if (!entityData.contains(PERSISTED_KEY)) return state;

        CompoundTag saved = entityData.getCompound(PERSISTED_KEY).orElseGet(CompoundTag::new);
        ValueInput input = TagValueInput.create(
            ProblemReporter.DISCARDING, body.level().registryAccess(), saved);
        ContainerHelper.loadAllItems(input, state.storage);
        state.selectedSlot = Math.max(0, Math.min(8, saved.getIntOr("SelectedSlot", 0)));
        state.initialized = saved.getBooleanOr("Initialized", false);
        return state;
    }

    /** Commit the virtual inventory into the Mob's entity-persistent NBT. */
    private static void writePersistent(Mob body, BodyInventory state) {
        TagValueOutput output = TagValueOutput.createWithContext(
            ProblemReporter.DISCARDING, body.level().registryAccess());
        ContainerHelper.saveAllItems(output, state.storage);
        output.putInt("SelectedSlot", Math.max(0, Math.min(8, state.selectedSlot)));
        output.putBoolean("Initialized", state.initialized);
        body.getPersistentData().put(PERSISTED_KEY, output.buildResult());
    }

    private static void persist(Mob body, BodyInventory state) {
        writePersistent(body, state);

        // The live dedicated-server acceptance verifies an actual non-empty
        // ItemStack and selected-slot round trip through entity persistent data.
        // The temporary probe item is removed immediately and is never exposed
        // in the player's inventory projection or retained on the Mob.
        if (Boolean.getBoolean("freakyfriday.ci.bookInteractionTrace")
                && DEBUG_PERSISTENCE_VERIFIED.add(body.getUUID())) {
            ItemStack[] original = new ItemStack[state.storage.size()];
            for (int slot = 0; slot < original.length; slot++)
                original[slot] = state.storage.get(slot).copy();
            int originalSelected = state.selectedSlot;
            boolean originalInitialized = state.initialized;
            boolean roundTripPassed;
            try {
                state.storage.set(35, new ItemStack(Items.DIAMOND, 3));
                state.selectedSlot = 5;
                state.initialized = true;
                writePersistent(body, state);
                BodyInventory restored = load(body);
                roundTripPassed = restored.initialized
                    && restored.selectedSlot == 5
                    && restored.storage.get(35).getCount() == 3
                    && ItemStack.matches(restored.storage.get(35), new ItemStack(Items.DIAMOND, 3));
            } finally {
                for (int slot = 0; slot < original.length; slot++)
                    state.storage.set(slot, original[slot]);
                state.selectedSlot = originalSelected;
                state.initialized = originalInitialized;
                writePersistent(body, state);
            }
            if (!roundTripPassed) {
                throw new IllegalStateException(
                    "Mob body inventory failed its persistent ItemStack/selected-slot round trip.");
            }
            LOGGER.info("[FFINV-PERSIST] round-trip ok body={} nonEmptyItemStack=true selectedSlot=true",
                body.getUUID());
        }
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
        persist(body, state);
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

        persist(body, state);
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
        persist(body, state);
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
