package com.einsteinmods.shulkertoolkit.client.storage;

import com.einsteinmods.shulkertoolkit.client.ClientShulkerState;
import com.einsteinmods.shulkertoolkit.core.ClickScheme;
import com.einsteinmods.shulkertoolkit.core.PinnedAction;
import com.einsteinmods.shulkertoolkit.transfer.PinnedWindowClicks;
import com.einsteinmods.shulkertoolkit.transfer.StorageClicks;
import com.einsteinmods.shulkertoolkit.transfer.StorageKind;
import com.einsteinmods.shulkertoolkit.transfer.TransferGate;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.Arrays;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Util;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * Mouse gestures in one pinned window that end on release, as over menu slots: with a container
 * item on the cursor, a click or a drag inserts from or extracts to the slots passed ({@code
 * StorageMouseActions}: same control scheme, options and single sound on release); with another
 * item, a drag spreads it over the slots passed (vanilla quick craft: even split, one each, or full
 * stacks in creative), previewed as vanilla's. Each window slot newly entered by a drag costs one
 * check (container items: and one click payload when it applies; quick craft: the previews are
 * rebuilt, one stack per slot); nothing runs between input events but the checks of the window
 * being drawn. Client thread only.
 */
final class PinnedWindowGestures {
  private static final int NONE = 0;
  private static final int CONTAINER = 1;
  private static final int QUICK_CRAFT = 2;
  private static final int DOUBLE_CLICK = 3;

  private static final boolean[] VISITED = new boolean[PinnedAction.MAX_CELLS];
  private static final int[] CELLS = new int[PinnedAction.MAX_CELLS];

  /** Quick craft: what each slot would hold, by slot, and the capped count shown in yellow. */
  private static final @Nullable ItemStack[] PREVIEWS = new ItemStack[PinnedAction.MAX_CELLS];

  private static final @Nullable String[] LABELS = new String[PinnedAction.MAX_CELLS];

  private static int mode = NONE;
  private static @Nullable PinnedWindow window;
  private static int mouseButton;
  private static @Nullable ClickAction containerAction;
  private static int quickCraftType;
  private static int visitedCount;
  private static int cellCount;

  /** The last press on a window slot, for double clicks (vanilla {@code MouseHandler} timing). */
  private static @Nullable PinnedWindow lastPressWindow;

  private static int lastPressCell = PinnedWindow.NO_CELL;
  private static int lastPressButton;
  private static long lastPressMillis;

  /** What the last Shift-click moved out, as vanilla's {@code lastQuickMoved}. */
  private static ItemStack lastQuickMoved = ItemStack.EMPTY;

  private PinnedWindowGestures() {}

  /** The window of the gesture in progress, or null. */
  static @Nullable PinnedWindow window() {
    return mode == NONE ? null : window;
  }

  /**
   * A left or right press on {@code over} with {@code carried} on the cursor.
   *
   * @return true when a gesture starts: the click is sent on release or by the drag
   */
  static boolean pressWithCarried(
      PinnedWindow over, int cell, int button, ItemStack carried, LocalPlayer player) {
    cancel();
    StorageKind kind = StorageKind.of(carried);
    if (kind == null
        || !kind.allowModification(carried)
        || !TransferGate.allows(player)
        || !TransferGate.allowsKind(player, kind)
        // The server refuses it there (it could move the window's own item): a plain click.
        || (kind == StorageKind.ENDER_CHEST && over.throughEnderChest())) {
      return false;
    }
    mode = CONTAINER;
    window = over;
    mouseButton = button;
    ClientShulkerState state = StorageInput.state();
    // Bundle windows have no fixed slots to pass: a single click only.
    if (over.kind() != StorageKind.BUNDLE && state != null && state.mouseDraggingAllowed()) {
      containerAction =
          StorageMouseActions.dragAction(button, over.stackAt(cell), kind, carried, player);
    }
    return true;
  }

  /**
   * Records a left or right press on {@code cell} of {@code over}.
   *
   * @return true when it is the second click of a left double click on the same slot of a chest
   *     window: the gesture then waits for the release (gather, or with Shift move all of an item)
   */
  static boolean press(PinnedWindow over, int cell, int button) {
    long now = Util.getMillis();
    boolean doubleClick =
        over == lastPressWindow
            && cell == lastPressCell
            && button == lastPressButton
            && now - lastPressMillis < MouseHandler.DOUBLE_CLICK_THRESHOLD_MS;
    lastPressWindow = over;
    lastPressCell = cell;
    lastPressButton = button;
    lastPressMillis = now;
    if (!doubleClick
        || cell == PinnedWindow.NO_CELL
        || button != InputConstants.MOUSE_BUTTON_LEFT
        || over.kind() == StorageKind.BUNDLE) {
      return false;
    }
    cancel();
    mode = DOUBLE_CLICK;
    window = over;
    mouseButton = button;
    return true;
  }

  /** A Shift-click moved {@code stack} out of a window (empty: nothing). */
  static void quickMoved(ItemStack stack) {
    lastQuickMoved = stack;
  }

  /**
   * A press on {@code over} with an item on the cursor that no container item takes: starts a quick
   * craft (vanilla {@code AbstractContainerScreen#mouseClicked}), the type from the button.
   */
  static void pressQuickCraft(PinnedWindow over, int button) {
    cancel();
    mode = QUICK_CRAFT;
    window = over;
    mouseButton = button;
    quickCraftType =
        switch (button) {
          case InputConstants.MOUSE_BUTTON_RIGHT -> PinnedAction.SECONDARY_BUTTON;
          case InputConstants.MOUSE_BUTTON_MIDDLE -> PinnedAction.CLONE_BUTTON;
          default -> PinnedAction.PRIMARY_BUTTON;
        };
  }

  /** The mouse moved over {@code cell} of the gesture's window while pressed. */
  static void drag(int cell, ItemStack carried, LocalPlayer player) {
    PinnedWindow current = window;
    if (mode == NONE
        || current == null
        || cell < 0
        || cell >= PinnedAction.MAX_CELLS
        || VISITED[cell]) {
      return;
    }
    if (mode == QUICK_CRAFT) {
      addQuickCraft(current, cell, carried);
      return;
    }
    if (containerAction == null) {
      return;
    }
    StorageKind kind = StorageKind.of(carried);
    if (kind == null || !kind.allowModification(carried)) {
      cancel();
      return;
    }
    VISITED[cell] = true;
    visitedCount++;
    if (StorageMouseActions.dragApplies(
        containerAction, current.stackAt(cell), kind, carried, player)) {
      CELLS[cellCount++] = cell;
      PinnedWindows.send(current, PinnedAction.STACKED_ON_OTHER, cell, buttonNum(), List.of());
    }
  }

  /**
   * The press ended. A drag that clicked slots plays one sound; one that did not pass a second slot
   * is a single click on the slot under the mouse ({@code cell}, or the free part of a bundle
   * window when {@code inWindow}).
   */
  static void release(
      int button,
      int cell,
      boolean inWindow,
      boolean shift,
      ItemStack carried,
      LocalPlayer player) {
    PinnedWindow current = window;
    int gesture = mode;
    ClickAction action = containerAction;
    List<Integer> cells = cells();
    boolean clicked = cellCount > 0;
    boolean passed = visitedCount > 1;
    cancel();
    if (gesture == NONE || current == null || button != mouseButton) {
      return;
    }
    if (gesture == QUICK_CRAFT) {
      releaseQuickCraft(current, cells, cell);
      return;
    }
    if (gesture == DOUBLE_CLICK) {
      releaseDoubleClick(current, cell, shift);
      return;
    }
    if (clicked) {
      StorageClicks.playSound(player, action == ClickAction.SECONDARY);
      return;
    }
    boolean onSlot =
        cell != PinnedWindow.NO_CELL || (inWindow && current.kind() == StorageKind.BUNDLE);
    if (passed || !onSlot) {
      return;
    }
    PinnedWindows.send(current, PinnedAction.STACKED_ON_OTHER, cell, buttonNum(), List.of());
    playClickSound(current.stackAt(cell), carried, player);
  }

  /** Whether {@code drawn} shows quick craft previews ({@link #preview}). */
  static boolean previewing(PinnedWindow drawn) {
    return mode == QUICK_CRAFT && window == drawn;
  }

  /** What slot {@code cell} would hold after the quick craft, or null when it takes no part. */
  static @Nullable ItemStack preview(int cell) {
    return cell < PinnedAction.MAX_CELLS ? PREVIEWS[cell] : null;
  }

  /** The count drawn instead of the preview's own, when the slot caps it; null otherwise. */
  static @Nullable String label(int cell) {
    return LABELS[cell];
  }

  /** Container drags: the slots clicked so far in {@code drawn}, highlighted as vanilla's. */
  static int highlightCount(PinnedWindow drawn) {
    return mode == CONTAINER && window == drawn ? cellCount : 0;
  }

  static int highlightCell(int index) {
    return CELLS[index];
  }

  /** Drops the gesture (the window closed or the screen changed). */
  static void cancel() {
    if (visitedCount > 0 || cellCount > 0) {
      Arrays.fill(VISITED, false);
      Arrays.fill(PREVIEWS, null);
      Arrays.fill(LABELS, null);
    }
    mode = NONE;
    window = null;
    containerAction = null;
    visitedCount = 0;
    cellCount = 0;
  }

  /**
   * Vanilla {@code AbstractContainerScreen#shouldAddSlotToQuickCraft}, then the previews as vanilla
   * {@code #updateQuickCrafting} sets them.
   */
  private static void addQuickCraft(PinnedWindow current, int cell, ItemStack carried) {
    if (carried.isEmpty()
        || (carried.getCount() <= cellCount && quickCraftType != PinnedAction.CLONE_BUTTON)
        || !PinnedWindowClicks.quickReplaces(current.stackAt(cell), carried)
        || !current.mayPlace(carried)) {
      return;
    }
    VISITED[cell] = true;
    CELLS[cellCount++] = cell;
    int maxSize = Math.min(carried.getMaxStackSize(), StorageKind.maxCount(carried));
    for (int index = 0; index < cellCount; index++) {
      int each = CELLS[index];
      ItemStack inCell = current.stackAt(each);
      PREVIEWS[each] = null;
      LABELS[each] = null;
      if (cellCount > 1 && PinnedWindowClicks.quickReplaces(inCell, carried)) {
        int newCount =
            AbstractContainerMenu.getQuickCraftPlaceCount(cellCount, quickCraftType, carried)
                + inCell.getCount();
        if (newCount > maxSize) {
          newCount = maxSize;
          LABELS[each] = ChatFormatting.YELLOW.toString() + maxSize;
        }
        PREVIEWS[each] = carried.copyWithCount(newCount);
      }
    }
  }

  /**
   * Vanilla {@code AbstractContainerScreen#mouseReleased} after a quick craft: several slots spread
   * the stack, one is a plain click with the drag's button, none a plain click where the mouse is.
   */
  private static void releaseQuickCraft(PinnedWindow current, List<Integer> cells, int cell) {
    if (cells.size() > 1) {
      PinnedWindows.send(current, PinnedAction.DISTRIBUTE, cells.getFirst(), quickCraftType, cells);
      return;
    }
    int target = cells.isEmpty() ? cell : cells.getFirst();
    if (target != PinnedWindow.NO_CELL && quickCraftType != PinnedAction.CLONE_BUTTON) {
      PinnedWindows.send(current, PinnedAction.PICKUP, target, quickCraftType, List.of());
    }
  }

  /**
   * Vanilla {@code AbstractContainerScreen#mouseReleased} after a double click: with Shift every
   * stack of the item the first click moved goes to the inventory, else the cursor gathers its
   * item.
   */
  private static void releaseDoubleClick(PinnedWindow current, int cell, boolean shift) {
    if (cell == PinnedWindow.NO_CELL) {
      return;
    }
    if (!shift) {
      PinnedWindows.send(
          current, PinnedAction.PICKUP_ALL, cell, PinnedAction.PRIMARY_BUTTON, List.of());
      return;
    }
    if (lastQuickMoved.isEmpty()) {
      return;
    }
    for (int each = 0; each < PinnedAction.MAX_CELLS; each++) {
      ItemStack stack = current.stackAt(each);
      if (!stack.isEmpty() && PinnedWindowClicks.quickReplaces(stack, lastQuickMoved)) {
        CELLS[cellCount++] = each;
      }
    }
    List<Integer> cells = cells();
    cellCount = 0;
    if (!cells.isEmpty()) {
      PinnedWindows.send(
          current, PinnedAction.QUICK_MOVE_ALL, cell, PinnedAction.PRIMARY_BUTTON, cells);
    }
  }

  private static List<Integer> cells() {
    Integer[] boxed = new Integer[cellCount];
    for (int index = 0; index < cellCount; index++) {
      boxed[index] = CELLS[index];
    }
    return List.of(boxed);
  }

  private static int buttonNum() {
    return mouseButton == InputConstants.MOUSE_BUTTON_RIGHT
        ? PinnedAction.SECONDARY_BUTTON
        : PinnedAction.PRIMARY_BUTTON;
  }

  /**
   * The sound a click on a menu slot plays as prediction ({@code StorageClicks#stackedOnOther}):
   * windows are not predicted, and the server's sound goes to the other players only.
   */
  private static void playClickSound(ItemStack other, ItemStack carried, LocalPlayer player) {
    StorageKind kind = StorageKind.of(carried);
    if (kind == null || StorageInput.singleItemMovement()) {
      return;
    }
    boolean primary = mouseButton != InputConstants.MOUSE_BUTTON_RIGHT;
    ClickScheme scheme = StorageInput.preferences().controlScheme();
    if (scheme.extracts(primary) && StorageClicks.extractsTo(kind, carried, other, player)) {
      StorageClicks.playSound(player, true);
    } else if (scheme.inserts(primary) && StorageClicks.insertsFrom(kind, carried, other, player)) {
      StorageClicks.playSound(player, false);
    }
  }
}
