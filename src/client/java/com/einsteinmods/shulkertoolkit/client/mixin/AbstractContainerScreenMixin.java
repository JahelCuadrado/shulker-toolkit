package com.einsteinmods.shulkertoolkit.client.mixin;

import com.einsteinmods.shulkertoolkit.client.storage.StorageMouseActions;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The player closing a container screen: vanilla {@code AbstractContainerScreen#onClose} tells the
 * hovered slot's actions it is no longer hovered (26.4: {@code SlotWidget#onStopHovering}, the
 * bundle's only), so the container item actions hear it here. Once per close.
 */
@Mixin(AbstractContainerScreen.class)
abstract class AbstractContainerScreenMixin {
  @Inject(method = "onClose", at = @At("HEAD"))
  private void shulkertoolkit$stopHovering(CallbackInfo ci) {
    StorageMouseActions.screenClosed((AbstractContainerScreen<?>) (Object) this);
  }
}
