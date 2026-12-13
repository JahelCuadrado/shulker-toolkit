package com.einsteinmods.shulkertoolkit.client.storage;

import com.einsteinmods.shulkertoolkit.client.mixin.AbstractContainerScreenAccessor;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.components.inventory.SlotGroup;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.jspecify.annotations.Nullable;

/**
 * Menu slots under the mouse of a container screen. Vanilla {@code
 * AbstractContainerScreen#getHoveredSlot} only answers while the mouse is the last input (keyboard
 * slot navigation); these answer by position alone, as vanilla's own lookup did before it: the area
 * of a slot widget ({@code SlotWidget}, 18x18 from one pixel before the slot). No allocation; one
 * pass over the menu's slots per call.
 */
final class ScreenSlots {
  /** Item size inside a slot, and the border around it that also counts as the slot. */
  private static final int ITEM_SIZE = 16;

  private static final int BORDER = 1;

  private ScreenSlots() {}

  /** The active slot at ({@code x}, {@code y}), or null. */
  static @Nullable Slot at(
      AbstractContainerScreen<?> screen,
      AbstractContainerScreenAccessor access,
      double x,
      double y) {
    List<Slot> slots = screen.getMenu().slots;
    for (int index = 0; index < slots.size(); index++) {
      Slot slot = slots.get(index);
      if (slot.isActive() && contains(access, slot, x, y)) {
        return slot;
      }
    }
    return null;
  }

  /** The active slot under the mouse pointer, or null. */
  static @Nullable Slot hovered(
      AbstractContainerScreen<?> screen, AbstractContainerScreenAccessor access) {
    Minecraft minecraft = Minecraft.getInstance();
    return at(
        screen,
        access,
        minecraft.mouseHandler.getScaledXPos(minecraft.getWindow()),
        minecraft.mouseHandler.getScaledYPos(minecraft.getWindow()));
  }

  /** Whether ({@code x}, {@code y}) is over {@code slot}'s widget. */
  static boolean contains(AbstractContainerScreenAccessor access, Slot slot, double x, double y) {
    double slotX = x - access.shulkertoolkit$leftPos();
    double slotY = y - access.shulkertoolkit$topPos();
    return slotX >= slot.x - BORDER
        && slotX < slot.x + ITEM_SIZE + BORDER
        && slotY >= slot.y - BORDER
        && slotY < slot.y + ITEM_SIZE + BORDER;
  }

  /** The screen's widget of {@code slot}, for vanilla {@code slotClicked}; input events only. */
  static @Nullable SlotWidget widgetOf(AbstractContainerScreen<?> screen, Slot slot) {
    List<? extends GuiEventListener> children = screen.children();
    for (int index = 0; index < children.size(); index++) {
      if (children.get(index) instanceof SlotGroup group) {
        List<SlotWidget> widgets = group.children();
        for (int widget = 0; widget < widgets.size(); widget++) {
          if (widgets.get(widget).slot() == slot) {
            return widgets.get(widget);
          }
        }
      }
    }
    return null;
  }
}
