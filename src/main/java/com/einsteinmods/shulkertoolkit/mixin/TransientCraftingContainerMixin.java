package com.einsteinmods.shulkertoolkit.mixin;

import com.einsteinmods.shulkertoolkit.craft.CraftLeftovers;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Forgets what crafting from boxes put in a grid once the grid is empty. Vanilla {@code
 * TransientCraftingContainer#setItem} and {@code #removeItem} are what every grid change goes
 * through (clicks, shift-clicks, crafting a result, recipe placement); both tell the menu with
 * {@code AbstractContainerMenu#slotsChanged}. One {@code instanceof} and a null check per change.
 */
@Mixin(TransientCraftingContainer.class)
abstract class TransientCraftingContainerMixin {
  @Shadow @Final private AbstractContainerMenu menu;

  @Inject(method = "setItem", at = @At("TAIL"))
  private void shulkertoolkit$afterSet(int slot, ItemStack itemStack, CallbackInfo callback) {
    CraftLeftovers.onGridChanged(menu, (Container) (Object) this);
  }

  @Inject(method = "removeItem", at = @At("TAIL"))
  private void shulkertoolkit$afterRemove(
      int slot, int count, CallbackInfoReturnable<ItemStack> callback) {
    CraftLeftovers.onGridChanged(menu, (Container) (Object) this);
  }
}
