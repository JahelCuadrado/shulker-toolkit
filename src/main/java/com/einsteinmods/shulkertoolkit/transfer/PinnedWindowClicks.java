package com.einsteinmods.shulkertoolkit.transfer;

import com.einsteinmods.shulkertoolkit.core.PinnedAction;
import com.einsteinmods.shulkertoolkit.core.PinnedPaths;
import com.einsteinmods.shulkertoolkit.core.ServerPolicy;
import com.einsteinmods.shulkertoolkit.network.PinnedWindowClickPayload;
import com.einsteinmods.shulkertoolkit.server.EnderChestSync;
import com.einsteinmods.shulkertoolkit.server.ServerPlayerSessions;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.AbstractFurnaceMenu;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.CartographyTableMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.LoomMenu;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.SmithingMenu;
import net.minecraft.world.inventory.StonecutterMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ItemContainerContents;
import org.apache.commons.lang3.math.Fraction;
import org.jspecify.annotations.Nullable;

/**
 * Server side of pinned window clicks ({@link PinnedWindowClickPayload}), as vanilla {@code
 * ServerGamePacketListenerImpl#handleContainerClick} applies one menu click: the server finds the
 * container item again from the path (after vanilla's own refusals: spectators, dead players, a
 * menu no longer valid), checks every level (same item, a single one or ender chests, editable,
 * kind allowed), edits copies ({@link PinnedWindowEdit}), writes the result back up the path and
 * only then commits everything at once; vanilla's menu sync then sends the changed slots and
 * cursor. A click that fails a check changes nothing, so a box that moved, was dropped or changed
 * meanwhile can never duplicate items. Server thread only; work is bounded by the path (up to 6
 * levels) and the slots involved.
 */
public final class PinnedWindowClicks {
  private PinnedWindowClicks() {}

  /** Payload handler: only for clients with the mod, under the player's policy. */
  public static void handle(ServerPlayer player, PinnedWindowClickPayload payload) {
    if (TransferGate.clientHasMod(player)) {
      apply(player, payload, ServerPlayerSessions.policy(player.getUUID()));
    }
  }

  /**
   * Applies one click with {@code policy} (GameTests: mock players have no mod channels). The
   * pickaxe rule comes from the player's session ({@link EnderPickRule}), as its paid opening.
   *
   * @return whether the click passed every check (it may still have moved nothing)
   */
  public static boolean apply(
      Player player, PinnedWindowClickPayload payload, ServerPolicy policy) {
    AbstractContainerMenu menu = player.containerMenu;
    List<PinnedWindowClickPayload.Level> levels = payload.levels();
    int depth = levels.size();
    if (!policy.allowPinnedWindows()
        || menu.containerId != payload.containerId()
        || !supports(menu)
        || !PinnedPaths.isValidDepth(depth)
        || !payload.action().accepts(payload.button())) {
      return false;
    }
    if (player.isSpectator() || player.isDeadOrDying()) {
      menu.sendAllDataToRemote();
      return false;
    }
    if (!menu.stillValid(player)) {
      return false;
    }
    int rootIndex = levels.getFirst().index();
    if (!PinnedPaths.isValidIndex(rootIndex, menu.slots.size())) {
      return false;
    }
    Slot root = menu.getSlot(rootIndex);
    if (!root.allowModification(player)) {
      return false;
    }
    Chain chain = Chain.resolve(player, root.getItem(), levels, policy);
    if (chain == null) {
      return false;
    }
    if (chain.throughEnderChest() && !EnderPickRule.allowsWindowClick(player)) {
      EnderPickRule.refuseWindow(player);
      return false;
    }
    StorageKind kind = chain.kinds[depth - 1];
    ItemStack target = chain.stacks[depth - 1];
    PinnedWindowEdit edit =
        new PinnedWindowEdit(kind, kind.items(target, player), menu.getCarried());
    Commit commit = new Commit();
    if (payload.action() == PinnedAction.STACKED_ON_OTHER) {
      if (!stackedOnOther(player, payload, chain, edit, commit, policy.allowTransfer())) {
        return false;
      }
    } else if (!edit(player, menu, root, payload, edit, commit, policy.allowTransfer())) {
      return false;
    }
    if (edit.changed() && !writeBack(player, chain, levels, kind, target, edit, commit)) {
      return false;
    }
    return commit.apply(player, menu, root, edit.carried());
  }

  /**
   * The menus of the screens that show pinned windows (inventory, crafting, chests, furnaces and
   * the work stations), subclasses included (Handy Tables' portable stations). A window click only
   * touches its box's slot, the cursor and player inventory slots, so a station's result slot is
   * never involved: it refuses items ({@code mayPlace} false), so it can be no window's slot
   * ({@code allowModification}), and it is not a player inventory slot.
   */
  public static boolean supports(AbstractContainerMenu menu) {
    return menu instanceof InventoryMenu
        || menu instanceof CraftingMenu
        || menu instanceof ChestMenu
        || menu instanceof ShulkerBoxMenu
        || menu instanceof AbstractFurnaceMenu
        || menu instanceof StonecutterMenu
        || menu instanceof LoomMenu
        || menu instanceof CartographyTableMenu
        || menu instanceof SmithingMenu
        || menu instanceof GrindstoneMenu
        || menu instanceof AnvilMenu;
  }

  /** The click on the working copy; side effects outside it are only recorded in {@code commit}. */
  private static boolean edit(
      Player player,
      AbstractContainerMenu menu,
      Slot root,
      PinnedWindowClickPayload payload,
      PinnedWindowEdit edit,
      Commit commit,
      boolean transferAllowed) {
    int slot = payload.slot();
    // If-chains instead of enum switches: no synthetic switch-map class in the jar.
    PinnedAction action = payload.action();
    if (action == PinnedAction.PICKUP) {
      return edit.pickup(
          slot,
          payload.button() == PinnedAction.PRIMARY_BUTTON,
          payload.selected(),
          player,
          transferAllowed);
    }
    if (action == PinnedAction.QUICK_MOVE_OUT) {
      if (!PinnedPaths.isValidIndex(slot, edit.slots().size())) {
        return false;
      }
      moveOut(player, menu, root, edit, List.of(slot), commit);
      return true;
    }
    if (action == PinnedAction.QUICK_MOVE_ALL) {
      if (!sameItemCells(edit, payload.cells())) {
        return false;
      }
      moveOut(player, menu, root, edit, payload.cells(), commit);
      return true;
    }
    if (action == PinnedAction.PICKUP_ALL) {
      return edit.pickupAll(slot);
    }
    if (action == PinnedAction.THROW) {
      if (!PinnedPaths.isValidIndex(slot, edit.slots().size())
          || !menu.getCarried().isEmpty()
          || !player.canDropItems()) {
        return false;
      }
      ItemStack stack = edit.slots().get(slot);
      commit.drop =
          edit.takeOut(
              slot, payload.button() == PinnedAction.PRIMARY_BUTTON ? 1 : stack.getCount());
      return true;
    }
    if (action == PinnedAction.QUICK_MOVE_IN) {
      if (!PinnedPaths.isValidIndex(slot, menu.slots.size())) {
        return false;
      }
      Slot source = menu.getSlot(slot);
      if (!isPlayerInventory(player, source) || source == root || !source.mayPickup(player)) {
        return false;
      }
      commit.addTake(source, edit.insert(source.getItem()));
      return true;
    }
    if (action == PinnedAction.SORT) {
      return edit.sort();
    }
    if (action == PinnedAction.STACK_IN) {
      insertFromInventory(player, menu, root, edit, commit, 0, true);
      return true;
    }
    if (action == PinnedAction.MOVE_ALL) {
      if (payload.button() == PinnedAction.SECONDARY_BUTTON) {
        insertFromInventory(player, menu, root, edit, commit, Inventory.SELECTION_SIZE, false);
        return true;
      }
      List<Integer> cells = new ArrayList<>(edit.slots().size());
      for (int cell = 0; cell < edit.slots().size(); cell++) {
        cells.add(cell);
      }
      moveOut(player, menu, root, edit, cells, commit);
      return true;
    }
    if (action == PinnedAction.DISTRIBUTE) {
      return edit.distribute(payload.cells(), payload.button(), player, transferAllowed);
    }
    if (action != PinnedAction.SWAP) {
      return false;
    }
    int button = payload.button();
    Inventory inventory = player.getInventory();
    if (root.container == inventory && root.getContainerSlot() == button) {
      // The box itself would swap into its own window.
      return false;
    }
    ItemStack outgoing = inventory.getItem(button);
    ItemStack hotbar = edit.swap(slot, outgoing);
    Slot hotbarSlot = inventorySlot(player, menu, button);
    if (hotbar == null || !swapAllowed(player, hotbarSlot, outgoing, hotbar)) {
      return false;
    }
    commit.hotbarButton = button;
    commit.hotbarStack = hotbar;
    if (hotbarSlot != null) {
      commit.hotbarSlot = hotbarSlot;
      commit.hotbarTaken = outgoing.getCount();
    }
    return true;
  }

  /**
   * A container item on the cursor clicked onto a window slot ({@link
   * PinnedWindowEdit#stackedOnOther}). An ender chest on the cursor edits staged copies of the
   * ender inventory, committed with the click; it is refused over a window reached through the
   * ender chest (its own window, or a box inside it), where it could move the window's own item.
   */
  private static boolean stackedOnOther(
      Player player,
      PinnedWindowClickPayload payload,
      Chain chain,
      PinnedWindowEdit edit,
      Commit commit,
      boolean transferAllowed) {
    if (!transferAllowed) {
      return false;
    }
    boolean primary = payload.button() == PinnedAction.PRIMARY_BUTTON;
    if (StorageKind.of(edit.carried()) != StorageKind.ENDER_CHEST) {
      return edit.stackedOnOther(
          payload.slot(), primary, payload.selected(), player, commit.heldEffects);
    }
    if (chain.throughEnderChest()) {
      return false;
    }
    List<ItemStack> live = player.getEnderChestInventory().getItems();
    List<ItemStack> staged = new ArrayList<>(live.size());
    for (ItemStack stack : live) {
      staged.add(stack.copy());
    }
    StorageStates.State state = StorageStates.of(player);
    state.setStagedEnder(staged);
    try {
      if (!edit.stackedOnOther(
          payload.slot(), primary, payload.selected(), player, commit.heldEffects)) {
        return false;
      }
    } finally {
      state.setStagedEnder(null);
    }
    commit.enderSlots = staged;
    return true;
  }

  /**
   * The open menu's slot showing inventory index {@code inventoryIndex}, or null when the menu has
   * none (the offhand outside the inventory screen). One pass over the menu's slots.
   */
  public static @Nullable Slot inventorySlot(
      Player player, AbstractContainerMenu menu, int inventoryIndex) {
    Inventory inventory = player.getInventory();
    for (int index = 0; index < menu.slots.size(); index++) {
      Slot slot = menu.getSlot(index);
      if (slot.container == inventory && slot.getContainerSlot() == inventoryIndex) {
        return slot;
      }
    }
    return null;
  }

  /**
   * Whether the menu's own rules for {@code slot} let a number-key swap take {@code outgoing} out
   * of it and put {@code incoming} in ({@code Slot#mayPickup}, {@code Slot#mayPlace}), as vanilla
   * checks the slot a swap targets. A mod slot can refuse here (a locked slot); without a menu slot
   * there is nothing to ask. Both sides: the client does not send a refused swap.
   */
  public static boolean swapAllowed(
      Player player, @Nullable Slot slot, ItemStack outgoing, ItemStack incoming) {
    return slot == null
        || ((outgoing.isEmpty() || slot.mayPickup(player))
            && (incoming.isEmpty() || slot.mayPlace(incoming)));
  }

  /**
   * Builds the edited item and every item above it, from the target up to the menu slot. An ender
   * chest stops the climb: its contents live in the player, so the items above it do not change.
   *
   * @return false when a bundle above would exceed its weight (bundle in bundle)
   */
  private static boolean writeBack(
      Player player,
      Chain chain,
      List<PinnedWindowClickPayload.Level> levels,
      StorageKind kind,
      ItemStack target,
      PinnedWindowEdit edit,
      Commit commit) {
    if (kind == StorageKind.ENDER_CHEST) {
      commit.enderSlots = edit.slots();
      return true;
    }
    ItemStack child = target.copy();
    if (kind == StorageKind.SHULKER_BOX) {
      child.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(edit.slots()));
    } else {
      child.set(DataComponents.BUNDLE_CONTENTS, edit.bundleContents());
    }
    for (int level = levels.size() - 2; level >= 0; level--) {
      int index = levels.get(level + 1).index();
      List<ItemStack> siblings = chain.items.get(level);
      StorageKind parentKind = chain.kinds[level];
      if (parentKind == StorageKind.ENDER_CHEST) {
        commit.enderSlot = index;
        commit.enderStack = child;
        return true;
      }
      ItemStack parent = chain.stacks[level].copy();
      if (parentKind == StorageKind.SHULKER_BOX) {
        List<ItemStack> items = new ArrayList<>(siblings);
        items.set(index, child);
        parent.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(items));
      } else {
        BundleContents contents = replaced(siblings, index, child);
        if (!withinWeight(contents)) {
          return false;
        }
        parent.set(DataComponents.BUNDLE_CONTENTS, contents);
      }
      child = parent;
    }
    commit.rootStack = child;
    return true;
  }

  private static BundleContents replaced(List<ItemStack> items, int index, ItemStack child) {
    List<ItemStackTemplate> templates = new ArrayList<>(items.size());
    for (int slot = 0; slot < items.size(); slot++) {
      ItemStack stack = slot == index ? child : items.get(slot);
      if (!stack.isEmpty()) {
        templates.add(ItemStackTemplate.fromNonEmptyStack(stack));
      }
    }
    return new BundleContents(templates);
  }

  /**
   * Vanilla {@code AbstractContainerMenu#canItemQuickReplace} ignoring size: whether a drag or a
   * double click with {@code stack} may use a slot holding {@code current}. Both sides.
   */
  public static boolean quickReplaces(ItemStack current, ItemStack stack) {
    return current.isEmpty()
        || (ItemStack.isSameItemSameComponents(stack, current)
            && current.getCount() <= stack.getMaxStackSize());
  }

  /** Whether {@code contents} weigh at most a full bundle. */
  static boolean withinWeight(BundleContents contents) {
    Fraction weight = contents.weight().result().orElse(null);
    return weight != null && weight.compareTo(Fraction.ONE) <= 0;
  }

  /**
   * Moves inventory stacks into the window through their menu slots, from inventory index {@code
   * first} on (0: the hotbar too; {@code Inventory#SELECTION_SIZE}: the main inventory), the box's
   * own slot excluded: with {@code presentOnly} only items the window already holds (the stack in
   * button), else everything that fits (move all, Shift). Each take is checked in the commit.
   */
  private static void insertFromInventory(
      Player player,
      AbstractContainerMenu menu,
      Slot root,
      PinnedWindowEdit edit,
      Commit commit,
      int first,
      boolean presentOnly) {
    for (int index = 0; index < menu.slots.size(); index++) {
      Slot slot = menu.getSlot(index);
      ItemStack stack = slot.getItem();
      if (slot != root
          && isPlayerInventory(player, slot)
          && slot.getContainerSlot() >= first
          && !stack.isEmpty()
          && slot.mayPickup(player)
          && (!presentOnly || edit.holds(stack))) {
        commit.addTake(slot, edit.insert(stack));
      }
    }
  }

  /**
   * Whether {@code cells} are distinct slots of the window and every stack in them is the same item
   * (vanilla Shift + double click moves the stacks of one item).
   */
  private static boolean sameItemCells(PinnedWindowEdit edit, List<Integer> cells) {
    if (edit.isBundle() || cells.isEmpty()) {
      return false;
    }
    ItemStack first = ItemStack.EMPTY;
    for (int index = 0; index < cells.size(); index++) {
      int cell = cells.get(index);
      if (!PinnedPaths.isValidIndex(cell, edit.slots().size())
          || cells.subList(0, index).contains(cell)) {
        return false;
      }
      ItemStack stack = edit.slots().get(cell);
      if (first.isEmpty()) {
        first = stack;
      } else if (!stack.isEmpty() && !ItemStack.isSameItemSameComponents(first, stack)) {
        return false;
      }
    }
    return true;
  }

  /**
   * Takes {@code cells} out of the window for the player inventory, each as much as fits after the
   * ones before: simulated on copies of the slots {@link #moveToInventory} fills, in its order, so
   * the commit puts exactly what left the window (the box's own slot excluded).
   */
  private static void moveOut(
      Player player,
      AbstractContainerMenu menu,
      Slot root,
      PinnedWindowEdit edit,
      List<Integer> cells,
      Commit commit) {
    List<Slot> targets = new ArrayList<>();
    for (int index = menu.slots.size() - 1; index >= 0; index--) {
      Slot slot = menu.getSlot(index);
      if (slot != root && isPlayerInventory(player, slot)) {
        targets.add(slot);
      }
    }
    ItemStack[] simulated = new ItemStack[targets.size()];
    for (int index = 0; index < simulated.length; index++) {
      simulated[index] = targets.get(index).getItem().copy();
    }
    for (int cell : cells) {
      ItemStack taken = edit.takeOut(cell, fit(targets, simulated, edit.slots().get(cell)));
      if (!taken.isEmpty()) {
        commit.toInventory.add(taken);
      }
    }
  }

  /**
   * Puts as much of {@code stack} as fits into the simulated slots, as {@code Slot#safeInsert} from
   * {@link #moveToInventory} would: onto stacks of the same item, then into empty slots.
   *
   * @return how many fitted
   */
  private static int fit(List<Slot> targets, ItemStack[] simulated, ItemStack stack) {
    int remaining = stack.getCount();
    for (int pass = 0; pass < 2 && remaining > 0; pass++) {
      boolean merge = pass == 0;
      for (int index = 0; index < simulated.length && remaining > 0; index++) {
        ItemStack current = simulated[index];
        Slot slot = targets.get(index);
        if (current.isEmpty() != merge
            && (!merge || ItemStack.isSameItemSameComponents(current, stack))
            && slot.mayPlace(stack)) {
          int moved = Math.min(remaining, slot.getMaxStackSize(stack) - current.getCount());
          if (moved > 0) {
            simulated[index] = stack.copyWithCount(current.getCount() + moved);
            remaining -= moved;
          }
        }
      }
    }
    return stack.getCount() - remaining;
  }

  /**
   * Puts {@code stack} in the player inventory as vanilla {@code ChestMenu#quickMoveStack} moves a
   * chest stack: onto stacks of the same item, then into empty slots, both from the last slot.
   */
  private static void moveToInventory(
      Player player, AbstractContainerMenu menu, Slot root, ItemStack stack) {
    for (int pass = 0; pass < 2 && !stack.isEmpty(); pass++) {
      boolean merge = pass == 0;
      for (int index = menu.slots.size() - 1; index >= 0 && !stack.isEmpty(); index--) {
        Slot slot = menu.getSlot(index);
        if (slot != root
            && isPlayerInventory(player, slot)
            && slot.getItem().isEmpty() != merge
            && (!merge || ItemStack.isSameItemSameComponents(slot.getItem(), stack))) {
          slot.safeInsert(stack);
        }
      }
    }
  }

  /** A hotbar or main inventory slot (not armour, offhand or crafting). */
  private static boolean isPlayerInventory(Player player, Slot slot) {
    return slot.container == player.getInventory()
        && slot.getContainerSlot() < Inventory.INVENTORY_SIZE;
  }

  /**
   * The checked path: each level's stack and kind, and the slots of every level above the target.
   */
  private static final class Chain {
    private final ItemStack[] stacks;
    private final StorageKind[] kinds;
    private final List<List<ItemStack>> items;

    private Chain(ItemStack[] stacks, StorageKind[] kinds, List<List<ItemStack>> items) {
      this.stacks = stacks;
      this.kinds = kinds;
      this.items = items;
    }

    /** Whether the path passes through the ender chest (its own window or an item inside it). */
    boolean throughEnderChest() {
      for (StorageKind level : kinds) {
        if (level == StorageKind.ENDER_CHEST) {
          return true;
        }
      }
      return false;
    }

    static @Nullable Chain resolve(
        Player player,
        ItemStack rootStack,
        List<PinnedWindowClickPayload.Level> levels,
        ServerPolicy policy) {
      int depth = levels.size();
      ItemStack[] stacks = new ItemStack[depth];
      StorageKind[] kinds = new StorageKind[depth];
      List<List<ItemStack>> items = new ArrayList<>(depth);
      ItemStack stack = rootStack;
      for (int level = 0; level < depth; level++) {
        if (level > 0) {
          List<ItemStack> parentItems = kinds[level - 1].items(stacks[level - 1], player);
          items.add(parentItems);
          int index = levels.get(level).index();
          if (!PinnedPaths.isValidIndex(index, parentItems.size())) {
            return null;
          }
          stack = parentItems.get(index);
        }
        StorageKind kind = StorageKind.of(stack);
        if (kind == null
            || stack.getItem() != levels.get(level).item()
            || !kind.viewable(stack)
            || (kind == StorageKind.ENDER_CHEST && !policy.allowEnderPreview())) {
          return null;
        }
        stacks[level] = stack;
        kinds[level] = kind;
      }
      return new Chain(stacks, kinds, items);
    }
  }

  /** Everything a click changes outside its working copy, applied only once it is valid. */
  private static final class Commit {
    private @Nullable ItemStack rootStack;
    private @Nullable List<ItemStack> enderSlots;
    private int enderSlot = -1;
    private @Nullable ItemStack enderStack;
    private final List<ItemStack> toInventory = new ArrayList<>();
    private @Nullable ItemStack drop;
    private final Slot[] takeSlots = new Slot[Inventory.INVENTORY_SIZE];
    private final int[] takeCounts = new int[Inventory.INVENTORY_SIZE];
    private int takes;
    private int hotbarButton = -1;
    private @Nullable ItemStack hotbarStack;
    private @Nullable Slot hotbarSlot;
    private int hotbarTaken;
    private boolean takesOverflowed;

    /** Sound and sync of a container item on the cursor, played only once the click commits. */
    private final StorageClicks.HeldEffects heldEffects = new StorageClicks.HeldEffects();

    /**
     * Applies the click. Takes from inventory slots go first (Shift-click, stack in and move all
     * sources, the swapped hotbar slot): a slot may give back less than asked (a mod's slot that
     * keeps part of its stack, as Handy Tables' locked station slot), and the box already holds the
     * whole amount, so a short take is undone and the click refused before anything else changes.
     *
     * @return false when a slot gave less than the box took or the takes overflowed (nothing
     *     changed)
     */
    boolean apply(Player player, AbstractContainerMenu menu, Slot root, ItemStack carried) {
      if (takesOverflowed || !takeAll()) {
        return false;
      }
      if (hotbarSlot != null && hotbarTaken > 0 && !take(hotbarSlot, hotbarTaken)) {
        return false;
      }
      SimpleContainer enderChest = player.getEnderChestInventory();
      boolean enderChanged = false;
      if (enderSlots != null) {
        for (int slot = 0; slot < enderSlots.size(); slot++) {
          if (!ItemStack.matches(enderChest.getItem(slot), enderSlots.get(slot))) {
            enderChest.setItem(slot, enderSlots.get(slot));
            enderChanged = true;
          }
        }
      }
      if (enderStack != null) {
        enderChest.setItem(enderSlot, enderStack);
        enderChanged = true;
      }
      if (rootStack != null) {
        root.set(rootStack);
      }
      menu.setCarried(carried);
      for (ItemStack stack : toInventory) {
        moveToInventory(player, menu, root, stack);
      }
      if (drop != null && !drop.isEmpty()) {
        // Vanilla THROW; the server's swing, as no prediction showed one.
        player.drop(drop, true, Prediction.SERVER_ONLY);
        player.handleCreativeModeItemDrop(drop);
      }
      if (hotbarStack != null) {
        player.getInventory().setItem(hotbarButton, hotbarStack);
      }
      menu.broadcastChanges();
      if (enderChanged && player instanceof ServerPlayer serverPlayer) {
        EnderChestSync.sendContents(serverPlayer);
      }
      heldEffects.replay(player);
      return true;
    }

    /**
     * Records a take of {@code count} from inventory slot {@code slot} (none when 0). More takes
     * than the player inventory has slots (a menu showing inventory slots twice) refuse the click.
     */
    void addTake(Slot slot, int count) {
      if (count <= 0) {
        return;
      }
      if (takes == takeSlots.length) {
        takesOverflowed = true;
        return;
      }
      takeSlots[takes] = slot;
      takeCounts[takes] = count;
      takes++;
    }

    /** Every recorded take, or none: a short one puts back all the slots taken before it. */
    private boolean takeAll() {
      ItemStack[] before = new ItemStack[takes];
      for (int index = 0; index < takes; index++) {
        Slot slot = takeSlots[index];
        before[index] = slot.getItem().copy();
        if (slot.remove(takeCounts[index]).getCount() != takeCounts[index]) {
          for (int undone = 0; undone <= index; undone++) {
            takeSlots[undone].set(before[undone]);
          }
          return false;
        }
        slot.setChanged();
      }
      return true;
    }

    private static boolean take(Slot from, int count) {
      ItemStack before = from.getItem().copy();
      if (from.remove(count).getCount() == count) {
        from.setChanged();
        return true;
      }
      from.set(before);
      return false;
    }
  }
}
