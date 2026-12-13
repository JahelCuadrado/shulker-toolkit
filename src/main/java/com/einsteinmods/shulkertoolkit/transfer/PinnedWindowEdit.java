package com.einsteinmods.shulkertoolkit.transfer;

import com.einsteinmods.shulkertoolkit.core.PinnedAction;
import com.einsteinmods.shulkertoolkit.core.StorageGrid;
import com.einsteinmods.shulkertoolkit.core.WindowSort;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.component.BundleContents;
import org.jspecify.annotations.Nullable;

/**
 * One click's working copy of a pinned window: copies of its slots and of the cursor stack, edited
 * with vanilla's click rules and written back only when the whole click is valid, so a rejected
 * click changes nothing. Shulker boxes and the ender chest are chests ({@code
 * AbstractContainerMenu#doClick} on a plain slot); bundles take what they can by weight and put it
 * first, as vanilla {@code BundleContents.Mutable#tryInsert}. Work is bounded by the window's
 * slots.
 */
final class PinnedWindowEdit {
  /** The slot a bundle window's free part sends (see {@code PinnedWindowClickPayload#slot}). */
  private static final int BUNDLE_FREE_PART = -1;

  private final StorageKind kind;
  private final List<ItemStack> slots;
  private ItemStack carried;
  private boolean changed;

  /**
   * @param items the window's slots (copied; bundles: newest first, no empty slots)
   * @param carried the cursor stack (copied)
   */
  PinnedWindowEdit(StorageKind kind, List<ItemStack> items, ItemStack carried) {
    this.kind = kind;
    this.slots = new ArrayList<>(items.size());
    for (ItemStack item : items) {
      slots.add(item.copy());
    }
    this.carried = carried.copy();
  }

  List<ItemStack> slots() {
    return slots;
  }

  ItemStack carried() {
    return carried;
  }

  boolean isBundle() {
    return kind == StorageKind.BUNDLE;
  }

  /** Whether any slot changed. */
  boolean changed() {
    return changed;
  }

  /** The bundle contents after the edit (bundles only). */
  BundleContents bundleContents() {
    List<ItemStackTemplate> templates = new ArrayList<>(slots.size());
    for (ItemStack stack : slots) {
      if (!stack.isEmpty()) {
        templates.add(ItemStackTemplate.fromNonEmptyStack(stack));
      }
    }
    return templates.isEmpty() ? BundleContents.EMPTY : new BundleContents(templates);
  }

  /**
   * Vanilla {@code AbstractContainerMenu#doClick} with {@code PICKUP}: take all or half, place all
   * or one, merge or swap. Bundles insert the cursor stack wherever the window is clicked. A right
   * click on a shulker box or bundle in a slot works on its contents instead ({@link #editInside}).
   *
   * @param selected the client's selection inside the clicked slot's item
   * @param transferAllowed the server's policy lets items move into and out of container items
   * @return false when {@code index} is not a slot of this window
   */
  boolean pickup(int index, boolean primary, int selected, Player player, boolean transferAllowed) {
    if (kind == StorageKind.BUNDLE) {
      return pickupBundle(index, primary);
    }
    if (index < 0 || index >= slots.size()) {
      return false;
    }
    ItemStack clicked = slots.get(index);
    if (!primary && transferAllowed && editInside(index, clicked, selected, player)) {
      return true;
    }
    if (clicked.isEmpty()) {
      if (!carried.isEmpty() && mayPlace(carried)) {
        int placed = Math.min(primary ? carried.getCount() : 1, StorageKind.maxCount(carried));
        set(index, carried.split(placed));
      }
    } else if (carried.isEmpty()) {
      int taken = primary ? clicked.getCount() : (clicked.getCount() + 1) / 2;
      carried = clicked.split(taken);
      set(index, clicked);
    } else if (mayPlace(carried)) {
      if (ItemStack.isSameItemSameComponents(clicked, carried)) {
        int room = StorageKind.maxCount(clicked) - clicked.getCount();
        int placed = Math.min(primary ? carried.getCount() : 1, room);
        if (placed > 0) {
          clicked.grow(placed);
          carried.shrink(placed);
          set(index, clicked);
        }
      } else if (carried.getCount() <= StorageKind.maxCount(carried)) {
        ItemStack previous = clicked;
        set(index, carried);
        carried = previous;
      }
    }
    return true;
  }

  /**
   * A right click on the shulker box or bundle in slot {@code index}, as on a menu slot ({@link
   * StorageClicks#otherStackedOnMe}): takes a stack out or puts the cursor stack in, on a slot of
   * its own whose item goes back to the window. Takes the stack the client selected with the wheel
   * over that slot (else the default one). Not an ender chest, whose contents are not in the
   * window.
   *
   * @return false when the click stays a plain pickup
   */
  private boolean editInside(int index, ItemStack clicked, int selected, Player player) {
    StorageKind clickedKind = StorageKind.of(clicked);
    // A held container item decides, as on a menu slot; the window cannot let it act.
    if (clickedKind == null
        || StorageKind.of(carried) != null
        || clickedKind == StorageKind.ENDER_CHEST
        || !clickedKind.allowModification(clicked)
        || !TransferGate.allowsKind(player, clickedKind)) {
      return false;
    }
    Slot cell = new Slot(new SimpleContainer(clicked), 0, 0, 0, Slot.Section.CONTAINER);
    SlotAccess cursor = SlotAccess.of(() -> carried, stack -> carried = stack);
    boolean known = selected >= 0 && selected < clickedKind.items(clicked, player).size();
    StorageStates.of(player).setSelectedItem(known ? selected : StorageGrid.NO_ITEM);
    if (!StorageClicks.otherStackedOnMe(
        clickedKind, clicked, carried, cell, ClickAction.SECONDARY, player, cursor)) {
      return false;
    }
    set(index, cell.getItem());
    return true;
  }

  /**
   * The container item on the cursor clicked onto slot {@code index}, as onto a menu slot ({@link
   * StorageClicks#stackedOnOther}, same control scheme and options): on a slot of its own over a
   * copy of the window slot, which refuses what the window refuses, the result going back to the
   * window. Bundle windows: {@code index} -1 (the free part) is an empty slot whose result goes in
   * by weight; a click that would overfill the bundle is refused. The ender chest's contents are
   * edited only through its staged copies ({@code PinnedWindowClicks}). A click the cursor item
   * does not handle stays a plain {@link #pickup}, as on a menu slot.
   *
   * @param selected the client's selection inside the cursor item
   * @return false when the click may not happen (nothing may be applied)
   */
  boolean stackedOnOther(
      int index, boolean primary, int selected, Player player, StorageClicks.HeldEffects held) {
    StorageKind carriedKind = StorageKind.of(carried);
    boolean bundle = kind == StorageKind.BUNDLE;
    if (carriedKind == null
        || !carriedKind.allowModification(carried)
        || !TransferGate.allowsKind(player, carriedKind)
        || index >= slots.size()
        || (index < 0 && (!bundle || index != BUNDLE_FREE_PART))) {
      return false;
    }
    ItemStack before = index < 0 ? ItemStack.EMPTY : slots.get(index);
    Slot cell = new CellSlot(before.copy());
    boolean known = selected >= 0 && selected < carriedKind.items(carried, player).size();
    StorageStates.of(player).setSelectedItem(known ? selected : StorageGrid.NO_ITEM);
    if (!StorageClicks.stackedOnOther(
        carriedKind,
        carried,
        cell,
        primary ? ClickAction.PRIMARY : ClickAction.SECONDARY,
        player,
        held)) {
      // Not this button's job (a left click with the default scheme): a plain click, as vanilla.
      return pickup(index, primary, selected, player, true);
    }
    ItemStack after = cell.getItem();
    if (ItemStack.matches(before, after)) {
      return true;
    }
    if (!bundle) {
      set(index, after);
      return true;
    }
    if (index < 0) {
      return insertIntoBundle(after.copy()) == after.getCount();
    }
    if (after.isEmpty()) {
      slots.remove(index);
    } else {
      slots.set(index, after);
    }
    changed = true;
    return PinnedWindowClicks.withinWeight(bundleContents());
  }

  /**
   * Vanilla {@code AbstractContainerMenu#doClick} with {@code QUICK_CRAFT} ended on {@code cells}
   * (a drag with an item on the cursor): {@code type} 0 splits the cursor stack evenly, 1 places
   * one in each, 2 (creative) fills each; a cell that cannot take the item is skipped, and a single
   * cell is a plain {@link #pickup}. Chests only: a bundle has no fixed slots to drag over.
   *
   * @return false when a cell is not one of this window's or is repeated, or for a bundle
   */
  boolean distribute(List<Integer> cells, int type, Player player, boolean transferAllowed) {
    int size = cells.size();
    if (kind == StorageKind.BUNDLE
        || size == 0
        || (type == PinnedAction.CLONE_BUTTON && !player.hasInfiniteMaterials())) {
      return false;
    }
    for (int index = 0; index < size; index++) {
      int cell = cells.get(index);
      if (cell < 0 || cell >= slots.size() || cells.subList(0, index).contains(cell)) {
        return false;
      }
    }
    if (carried.isEmpty()) {
      return true;
    }
    if (size == 1) {
      return type == PinnedAction.CLONE_BUTTON
          || pickup(
              cells.getFirst(),
              type == PinnedAction.PRIMARY_BUTTON,
              StorageGrid.NO_ITEM,
              player,
              transferAllowed);
    }
    ItemStack source = carried.copy();
    int remaining = carried.getCount();
    int maxSize = Math.min(source.getMaxStackSize(), StorageKind.maxCount(source));
    for (int cell : cells) {
      ItemStack current = slots.get(cell);
      if (PinnedWindowClicks.quickReplaces(current, carried)
          && mayPlace(carried)
          && (type == PinnedAction.CLONE_BUTTON || carried.getCount() >= size)) {
        int carry = current.getCount();
        int newCount =
            Math.min(
                AbstractContainerMenu.getQuickCraftPlaceCount(size, type, source) + carry, maxSize);
        remaining -= newCount - carry;
        set(cell, source.copyWithCount(newCount));
      }
    }
    // Vanilla's count goes below zero after a creative fill: an empty cursor either way.
    carried = remaining > 0 ? source.copyWithCount(remaining) : ItemStack.EMPTY;
    return true;
  }

  /**
   * Vanilla {@code AbstractContainerMenu#doClick} with {@code PICKUP_ALL} (a double click on the
   * empty slot {@code index}) over this window's slots only: the cursor gathers its item, from
   * stacks that are not full first, up to a full stack. Chests only: a bundle keeps one stack of
   * each item.
   *
   * @return false when {@code index} is not a slot of this window, or for a bundle
   */
  boolean pickupAll(int index) {
    if (kind == StorageKind.BUNDLE || index < 0 || index >= slots.size()) {
      return false;
    }
    if (carried.isEmpty() || !slots.get(index).isEmpty()) {
      return true;
    }
    int max = carried.getMaxStackSize();
    for (int pass = 0; pass < 2; pass++) {
      for (int cell = 0; cell < slots.size() && carried.getCount() < max; cell++) {
        ItemStack target = slots.get(cell);
        if (!target.isEmpty()
            && PinnedWindowClicks.quickReplaces(target, carried)
            && (pass != 0 || target.getCount() != target.getMaxStackSize())) {
          int taken = Math.min(target.getCount(), max - carried.getCount());
          target.shrink(taken);
          carried.grow(taken);
          set(cell, target);
        }
      }
    }
    return true;
  }

  /**
   * Merges stacks of the same item (each up to a full stack, the first ones filled), then orders
   * them by {@link WindowSort}: item registry order (the creative inventory's), name, largest
   * first; empty slots go last. Chests only: a bundle's order is the order it gives items back.
   *
   * @return false for a bundle
   */
  boolean sort() {
    if (kind == StorageKind.BUNDLE) {
      return false;
    }
    List<ItemStack> merged = new ArrayList<>(slots.size());
    for (ItemStack stack : slots) {
      ItemStack rest = stack.copy();
      for (int index = 0; index < merged.size() && !rest.isEmpty(); index++) {
        ItemStack target = merged.get(index);
        if (ItemStack.isSameItemSameComponents(target, rest)) {
          int moved = Math.min(rest.getCount(), StorageKind.maxCount(target) - target.getCount());
          target.grow(moved);
          rest.shrink(moved);
        }
      }
      if (!rest.isEmpty()) {
        merged.add(rest);
      }
    }
    int size = merged.size();
    int[] itemOrder = new int[size];
    String[] names = new String[size];
    int[] counts = new int[size];
    for (int index = 0; index < size; index++) {
      ItemStack stack = merged.get(index);
      itemOrder[index] = BuiltInRegistries.ITEM.getId(stack.getItem());
      names[index] = stack.getHoverName().getString();
      counts[index] = stack.getCount();
    }
    int[] order = WindowSort.order(itemOrder, names, counts);
    for (int index = 0; index < slots.size(); index++) {
      ItemStack next = index < size ? merged.get(order[index]) : ItemStack.EMPTY;
      if (!ItemStack.matches(slots.get(index), next)) {
        set(index, next);
      }
    }
    return true;
  }

  /** Whether some slot holds {@code stack}'s item with the same components. */
  boolean holds(ItemStack stack) {
    for (ItemStack slot : slots) {
      if (ItemStack.isSameItemSameComponents(slot, stack)) {
        return true;
      }
    }
    return false;
  }

  /**
   * Takes up to {@code limit} items out of slot {@code index} for the player inventory.
   *
   * @return what came out (empty when nothing)
   */
  ItemStack takeOut(int index, int limit) {
    if (index < 0 || index >= slots.size() || limit <= 0) {
      return ItemStack.EMPTY;
    }
    ItemStack stack = slots.get(index);
    ItemStack taken = stack.split(Math.min(limit, stack.getCount()));
    if (!taken.isEmpty()) {
      set(index, stack);
    }
    return taken;
  }

  /**
   * Moves as much of {@code incoming} in as fits: onto stacks of the same item first, then into
   * empty slots (vanilla {@code AbstractContainerMenu#moveItemStackTo}); bundles by weight.
   *
   * @return items moved in ({@code incoming} is not changed)
   */
  int insert(ItemStack incoming) {
    if (incoming.isEmpty()) {
      return 0;
    }
    if (kind == StorageKind.BUNDLE) {
      return insertIntoBundle(incoming.copy());
    }
    if (!mayPlace(incoming)) {
      return 0;
    }
    int remaining = incoming.getCount();
    for (int index = 0; index < slots.size() && remaining > 0; index++) {
      ItemStack stack = slots.get(index);
      if (!stack.isEmpty() && ItemStack.isSameItemSameComponents(stack, incoming)) {
        int moved = Math.min(remaining, StorageKind.maxCount(stack) - stack.getCount());
        if (moved > 0) {
          stack.grow(moved);
          remaining -= moved;
          changed = true;
        }
      }
    }
    for (int index = 0; index < slots.size() && remaining > 0; index++) {
      if (slots.get(index).isEmpty()) {
        int moved = Math.min(remaining, StorageKind.maxCount(incoming));
        set(index, incoming.copyWithCount(moved));
        remaining -= moved;
      }
    }
    return incoming.getCount() - remaining;
  }

  /**
   * Vanilla {@code AbstractContainerMenu#doClick} with {@code SWAP}, the window slot as the target.
   * Chests only: a bundle has no fixed slots to swap with.
   *
   * @return the new stack of the hotbar slot, or null when nothing may move
   */
  @Nullable ItemStack swap(int index, ItemStack hotbar) {
    if (kind == StorageKind.BUNDLE || index < 0 || index >= slots.size()) {
      return null;
    }
    ItemStack target = slots.get(index);
    if (hotbar.isEmpty()) {
      if (target.isEmpty()) {
        return null;
      }
      set(index, ItemStack.EMPTY);
      return target;
    }
    if (!mayPlace(hotbar) || hotbar.getCount() > StorageKind.maxCount(hotbar)) {
      return null;
    }
    set(index, hotbar.copy());
    return target;
  }

  /** Bundles: insert the cursor stack (all or one); with an empty cursor, take all or half. */
  private boolean pickupBundle(int index, boolean primary) {
    if (!carried.isEmpty()) {
      int moved = insertIntoBundle(primary ? carried.copy() : carried.copyWithCount(1));
      carried.shrink(moved);
      return true;
    }
    if (index < 0 || index >= slots.size()) {
      // The free part of the window, or a slot that just emptied: nothing to take.
      return true;
    }
    ItemStack clicked = slots.get(index);
    int taken = primary ? clicked.getCount() : (clicked.getCount() + 1) / 2;
    carried = clicked.split(taken);
    if (clicked.isEmpty()) {
      slots.remove(index);
    }
    changed = true;
    return true;
  }

  /** Vanilla {@code BundleContents.Mutable#tryInsert}: by weight, the stack moves to the front. */
  private int insertIntoBundle(ItemStack incoming) {
    BundleContents.Mutable contents = bundleContents().asMutable();
    int moved = contents.tryInsert(incoming);
    if (moved > 0) {
      slots.clear();
      for (ItemStackTemplate template : contents.toImmutable().items()) {
        slots.add(template.create());
      }
      changed = true;
    }
    return moved;
  }

  /**
   * Whether {@code stack} may go in: an ender chest takes anything, as its vanilla slots; a shulker
   * box what vanilla {@code ShulkerBoxSlot#mayPlace} takes.
   */
  private boolean mayPlace(ItemStack stack) {
    return kind == StorageKind.ENDER_CHEST || stack.getItem().canFitInsideContainerItems();
  }

  /** A slot over one window slot's copy: it takes only what the window takes. */
  private final class CellSlot extends Slot {
    private CellSlot(ItemStack stack) {
      super(new SimpleContainer(stack), 0, 0, 0, Slot.Section.CONTAINER);
    }

    @Override
    public boolean mayPlace(ItemStack stack) {
      return PinnedWindowEdit.this.mayPlace(stack);
    }
  }

  private void set(int index, ItemStack stack) {
    slots.set(index, stack.isEmpty() ? ItemStack.EMPTY : stack);
    changed = true;
  }
}
