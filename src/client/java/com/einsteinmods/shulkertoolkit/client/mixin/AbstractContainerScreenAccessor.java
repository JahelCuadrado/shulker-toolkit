package com.einsteinmods.shulkertoolkit.client.mixin;

import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.ContainerInput;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * What the container item mouse actions need from a container screen (Easy Shulker Boxes widens the
 * same members with a class tweaker).
 */
@Mixin(AbstractContainerScreen.class)
public interface AbstractContainerScreenAccessor {
  @Accessor("leftPos")
  int shulkertoolkit$leftPos();

  @Accessor("topPos")
  int shulkertoolkit$topPos();

  @Accessor("imageWidth")
  int shulkertoolkit$imageWidth();

  @Accessor("imageHeight")
  int shulkertoolkit$imageHeight();

  /** Vanilla {@code AbstractContainerScreen#slotClicked}: the widget's actions, then the click. */
  @Invoker("slotClicked")
  void shulkertoolkit$slotClicked(
      @Nullable SlotWidget slotWidget, int slotId, int buttonNum, ContainerInput input);
}
