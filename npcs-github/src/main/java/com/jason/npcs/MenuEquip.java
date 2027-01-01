package com.jason.npcs;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** Armadura, mao, escudo, mochila do NPC e inventario do jogador. */
public class MenuEquip extends AbstractContainerMenu {
    private final Container equipamentos;

    public MenuEquip(int id, Inventory invJogador, FriendlyByteBuf buf) {
        this(id, invJogador, new SimpleContainer(27), new SimpleContainer(6));
    }

    public MenuEquip(int id, Inventory invJogador, Container mochila, Container equipamentos) {
        super(NpcsMod.MENU_EQUIP.get(), id);
        this.equipamentos = equipamentos;
        // 0 mao, 1 escudo, 2 cabeca, 3 peito, 4 pernas, 5 pes
        addSlot(new Slot(equipamentos, 2, 8, 18));
        addSlot(new Slot(equipamentos, 3, 8, 36));
        addSlot(new Slot(equipamentos, 4, 8, 54));
        addSlot(new Slot(equipamentos, 5, 8, 72));
        addSlot(new Slot(equipamentos, 0, 100, 72));
        addSlot(new Slot(equipamentos, 1, 124, 72));
        for (int l = 0; l < 3; l++)
            for (int c = 0; c < 9; c++) addSlot(new Slot(mochila, c + l * 9, 8 + c * 18, 116 + l * 18));
        for (int l = 0; l < 3; l++)
            for (int c = 0; c < 9; c++) addSlot(new Slot(invJogador, c + l * 9 + 9, 8 + c * 18, 178 + l * 18));
        for (int c = 0; c < 9; c++) addSlot(new Slot(invJogador, c, 8 + c * 18, 236));
    }

    @Override public ItemStack quickMoveStack(Player jogador, int indice) {
        Slot slot = slots.get(indice);
        if (slot == null || !slot.hasItem()) return ItemStack.EMPTY;
        ItemStack pilha = slot.getItem();
        ItemStack copia = pilha.copy();
        if (indice < 33) {
            if (!moveItemStackTo(pilha, 33, 69, true)) return ItemStack.EMPTY;
        } else if (!moveItemStackTo(pilha, 6, 33, false)) return ItemStack.EMPTY;
        if (pilha.isEmpty()) slot.set(ItemStack.EMPTY); else slot.setChanged();
        return copia;
    }

    @Override public boolean stillValid(Player jogador) { return equipamentos.stillValid(jogador); }
}
