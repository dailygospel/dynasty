package dev.dynasty.mod.combat;

import com.mojang.serialization.Codec;
import dev.dynasty.mod.DynastyMod;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.protocol.game.ClientboundSetHeldSlotPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/** A sword made of light. It belongs to the hand that called it: nobody can lay it down, and when its time is over it is gone, wherever it is kept. */
public final class BoundBlade {
    /** Name in the combat data. */
    public static final String ID = "bound_blade";
    /** Game time at which it fades. */
    private static final DataComponentType<Long> FADES = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, DynastyMod.id("fades"),
            DataComponentType.<Long>builder().persistent(Codec.LONG).networkSynchronized(ByteBufCodecs.VAR_LONG).build());

    private BoundBlade() {
    }

    static void register() {
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            if (entity instanceof ItemEntity i && is(i.getItem())) {
                i.discard();
            }
        });
    }

    /**
     * @param stack anything
     * @return whether it is such a blade
     */
    public static boolean is(ItemStack stack) {
        return stack.has(FADES);
    }

    /**
     * @param stack a blade
     * @param now game time
     * @return ticks until it fades
     */
    public static long left(ItemStack stack, long now) {
        return stack.getOrDefault(FADES, now) - now;
    }

    private static int slot(ServerPlayer p) {
        Inventory i = p.getInventory();
        for (int s = 0; s < Inventory.getSelectionSize(); s++) {
            if (is(i.getItem(s))) {
                return s;
            }
        }
        if (i.getSelectedItem().isEmpty()) {
            return i.getSelectedSlot();
        }
        for (int s = 0; s < Inventory.getSelectionSize(); s++) {
            if (i.getItem(s).isEmpty()) {
                return s;
            }
        }
        return -1;
    }

    /**
     * @param p a player
     * @return whether there is a place on their belt for one
     */
    public static boolean fits(ServerPlayer p) {
        return slot(p) >= 0;
    }

    /**
     * Puts a blade into somebody's hand, in place of the one they may have already.
     *
     * @param p a player for whom it {@linkplain #fits fits}
     * @param ticks how long it lasts
     */
    public static void call(ServerPlayer p, int ticks) {
        int slot = slot(p);
        ItemStack blade = new ItemStack(DynastyItems.get(ID));
        blade.set(FADES, p.level().getGameTime() + ticks);
        p.getInventory().setItem(slot, blade);
        p.getInventory().setSelectedSlot(slot);
        p.connection.send(new ClientboundSetHeldSlotPacket(slot));
    }
}
