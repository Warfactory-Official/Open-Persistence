package com.norwood.openpersistence;

import com.norwood.openpersistence.platform.Services;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** Immutable copies; {@code armor} in {@link #ARMOR} order. */
public record Loadout(List<ItemStack> armor, List<ItemStack> worn) {

    private static final EquipmentSlot[] ARMOR =
            {EquipmentSlot.FEET, EquipmentSlot.LEGS, EquipmentSlot.CHEST, EquipmentSlot.HEAD};

    public static Loadout of(LivingEntity wearer) {
        List<ItemStack> armor = new ArrayList<>(ARMOR.length);
        for (EquipmentSlot slot : ARMOR) {
            armor.add(wearer.getItemBySlot(slot).copy());
        }
        return new Loadout(List.copyOf(armor), List.copyOf(Services.LOADOUT.worn(wearer)));
    }

    /** Player armour written to the inventory directly: no equip sound/event on offline players. */
    public void putOn(LivingEntity wearer) {
        for (int i = 0; i < ARMOR.length; i++) {
            ItemStack stack = armor.get(i).copy();
            if (wearer instanceof Player player) {
                player.getInventory().setItem(ARMOR[i].getIndex(Inventory.INVENTORY_SIZE), stack);
            } else {
                wearer.setItemSlot(ARMOR[i], stack);
            }
        }
        Services.LOADOUT.wear(wearer, worn);
    }

    /** Non-empty copies. */
    public List<ItemStack> stacks() {
        List<ItemStack> out = new ArrayList<>();
        nonEmptyCopies(armor, out);
        nonEmptyCopies(worn, out);
        return out;
    }

    /** Removes everything {@code owner} holds: worn gear, accessories, inventory (armour included). */
    public static List<ItemStack> strip(ServerPlayer owner) {
        List<ItemStack> out = new ArrayList<>();
        nonEmptyCopies(Services.LOADOUT.takeExtras(owner), out);
        Inventory inventory = owner.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.removeItemNoUpdate(i);
            if (!stack.isEmpty()) {
                out.add(stack);
            }
        }
        return out;
    }

    private static void nonEmptyCopies(List<ItemStack> from, List<ItemStack> to) {
        for (ItemStack stack : from) {
            if (!stack.isEmpty()) {
                to.add(stack.copy());
            }
        }
    }
}
