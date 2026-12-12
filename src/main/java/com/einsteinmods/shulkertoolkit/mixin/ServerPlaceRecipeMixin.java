package com.einsteinmods.shulkertoolkit.mixin;

import com.einsteinmods.shulkertoolkit.craft.CraftFromBoxes;
import com.einsteinmods.shulkertoolkit.craft.CraftLeftovers;
import net.minecraft.core.Holder;
import net.minecraft.recipebook.ServerPlaceRecipe;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Takes recipe book ingredients out of shulker boxes when vanilla {@code
 * ServerPlaceRecipe#moveItemToGrid} would find no loose stack ({@code
 * Inventory#findSlotMatchingCraftingIngredient} returns -1, which aborts the placement). Runs once
 * per grid slot and loose stack on a recipe click; never per tick.
 *
 * <p>Gives back what that took when vanilla {@code ServerPlaceRecipe#clearGrid} empties the grid
 * (before every placement and for a ghost recipe): it copies each grid slot, hands the copy to
 * {@code Inventory#placeItemBackInInventory} and sets what is left back in the slot. Once per grid
 * slot and recipe click.
 */
@Mixin(ServerPlaceRecipe.class)
abstract class ServerPlaceRecipeMixin {
  @Shadow @Final private Inventory inventory;

  @Inject(method = "moveItemToGrid", at = @At("HEAD"), cancellable = true)
  private void shulkertoolkit$moveFromBoxes(
      Slot target, Holder<Item> item, int count, CallbackInfoReturnable<Integer> callback) {
    int remaining = CraftFromBoxes.moveFromBoxes(inventory, target, item, count);
    if (remaining != CraftFromBoxes.NOT_HANDLED) {
      callback.setReturnValue(remaining);
    }
  }

  @ModifyArg(
      method = "clearGrid",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lnet/minecraft/world/entity/player/Inventory;placeItemBackInInventory(Lnet/minecraft/world/item/ItemStack;ZLnet/minecraft/util/Prediction;)V"),
      index = 0)
  private ItemStack shulkertoolkit$returnToBoxes(ItemStack stack) {
    return CraftLeftovers.beforePlaceBack(inventory, stack);
  }

  @Inject(method = "clearGrid", at = @At("TAIL"))
  private void shulkertoolkit$forgetReturned(CallbackInfo callback) {
    CraftLeftovers.afterGridCleared(inventory);
  }
}
