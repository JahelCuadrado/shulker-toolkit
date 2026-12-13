package com.einsteinmods.shulkertoolkit.client.mixin;

import com.einsteinmods.shulkertoolkit.client.storage.StorageIndicator;
import com.einsteinmods.shulkertoolkit.client.storage.StorageMouseActions;
import com.einsteinmods.shulkertoolkit.client.storage.StorageScreenHooks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.inventory.ContainerInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Slot hooks of Easy Shulker Boxes' {@code AbstractContainerScreenMixin}, on the widget that holds
 * them since 26.4. Vanilla {@code SlotWidget#extractWidgetRenderState} draws one slot's item and
 * decorations, so the slot is noted around it for the "+" indicator (a screen read, an {@code
 * instanceof} and two field writes per slot per frame). {@code SlotWidget#clickSlot} runs before
 * every slot click of every container screen, the creative screen's client-side ones included, so
 * the control scheme is current for the click and its prediction, and the container item actions
 * hear the click as vanilla's bundle actions do.
 */
@Mixin(SlotWidget.class)
abstract class SlotWidgetMixin {
  @Inject(method = "extractWidgetRenderState", at = @At("HEAD"))
  private void shulkertoolkit$noteSlot(GuiGraphicsExtractor graphics, CallbackInfo ci) {
    AbstractContainerScreen<?> screen =
        Minecraft.getInstance().gui.screen() instanceof AbstractContainerScreen<?> container
            ? container
            : null;
    StorageIndicator.setSlotBeingDrawn(screen, ((SlotWidget) (Object) this).slot());
  }

  @Inject(method = "extractWidgetRenderState", at = @At("RETURN"))
  private void shulkertoolkit$forgetSlot(GuiGraphicsExtractor graphics, CallbackInfo ci) {
    StorageIndicator.setSlotBeingDrawn(null, null);
  }

  @Inject(method = "clickSlot", at = @At("HEAD"))
  private void shulkertoolkit$slotClicked(ContainerInput containerInput, CallbackInfo ci) {
    LocalPlayer player = Minecraft.getInstance().player;
    if (player != null) {
      StorageScreenHooks.sendControlScheme(player);
    }
    StorageMouseActions.slotClicked(((SlotWidget) (Object) this).slot(), containerInput);
  }
}
