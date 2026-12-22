package com.einsteinmods.shulkertoolkit.mixin;

import com.einsteinmods.shulkertoolkit.craft.TradeFromBoxes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MerchantContainer;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.Merchant;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Trades paid from shulker boxes. Vanilla {@code MerchantMenu#tryMoveItems} runs when a trade is
 * selected (server: {@code ServerGamePacketListenerImpl#handleSelectTrade}; client: its prediction
 * in {@code MerchantScreen}, where these hooks do nothing) and {@code
 * #moveFromInventoryToPaymentSlot} once per item of that trade; {@code #removed} on close. Never
 * per tick.
 */
@Mixin(MerchantMenu.class)
abstract class MerchantMenuMixin {
  @Shadow @Final private Merchant trader;
  @Shadow @Final private MerchantContainer tradeContainer;

  /** Before the first payment slot is read: the trade index is already checked there. */
  @Inject(
      method = "tryMoveItems",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lnet/minecraft/world/inventory/MerchantContainer;getItem(I)Lnet/minecraft/world/item/ItemStack;",
              ordinal = 0))
  private void shulkertoolkit$returnLeftovers(int newTradeIndex, CallbackInfo callback) {
    TradeFromBoxes.beforeTradeSelected(
        (AbstractContainerMenu) (Object) this, trader.getTradingPlayer(), tradeContainer);
  }

  @Inject(method = "moveFromInventoryToPaymentSlot", at = @At("TAIL"))
  private void shulkertoolkit$topUp(int paymentSlot, ItemCost cost, CallbackInfo callback) {
    TradeFromBoxes.topUp(trader.getTradingPlayer(), tradeContainer, paymentSlot, cost);
  }

  @Inject(method = "removed", at = @At("HEAD"))
  private void shulkertoolkit$returnLeftoversOnClose(Player player, CallbackInfo callback) {
    TradeFromBoxes.beforeRemoved(player, tradeContainer);
  }
}
