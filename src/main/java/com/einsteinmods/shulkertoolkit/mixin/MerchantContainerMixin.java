package com.einsteinmods.shulkertoolkit.mixin;

import com.einsteinmods.shulkertoolkit.craft.CraftLedger;
import com.einsteinmods.shulkertoolkit.craft.CraftLedgerHolder;
import com.einsteinmods.shulkertoolkit.craft.TradeFromBoxes;
import net.minecraft.world.inventory.MerchantContainer;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Holds what trading from boxes put in the payment slots (one field, null unless it took something)
 * and keeps it in step with them: vanilla {@code MerchantContainer#setItem}, {@code #removeItem}
 * and {@code #setChanged} all call {@code #updateSellItem} when a payment slot changes. One {@code
 * instanceof} and a null check per change.
 */
@Mixin(MerchantContainer.class)
abstract class MerchantContainerMixin implements CraftLedgerHolder {
  @Unique private @Nullable CraftLedger shulkertoolkit$ledger;

  @Inject(method = "updateSellItem", at = @At("HEAD"))
  private void shulkertoolkit$onPaymentChanged(CallbackInfo callback) {
    TradeFromBoxes.onPaymentChanged((MerchantContainer) (Object) this);
  }

  @Override
  public @Nullable CraftLedger shulkertoolkit$ledger() {
    return shulkertoolkit$ledger;
  }

  @Override
  public void shulkertoolkit$setLedger(@Nullable CraftLedger ledger) {
    shulkertoolkit$ledger = ledger;
  }
}
