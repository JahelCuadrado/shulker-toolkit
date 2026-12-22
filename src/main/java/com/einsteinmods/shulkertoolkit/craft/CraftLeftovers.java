package com.einsteinmods.shulkertoolkit.craft;

import com.einsteinmods.shulkertoolkit.core.CraftScope;
import com.einsteinmods.shulkertoolkit.pick.DepthStorage;
import com.einsteinmods.shulkertoolkit.pick.PickupIntoBoxes;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.AbstractCraftingMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * Gives back what crafting from boxes took ({@link CraftLedger}) when vanilla empties the grid into
 * the inventory, within the player's current scope: {@code ServerPlaceRecipe#clearGrid} (before
 * every recipe book placement, the same recipe again and a ghost recipe included) and {@code
 * AbstractContainerMenu#clearContainer} (from {@code InventoryMenu#removed} and {@code
 * CraftingMenu#removed}). For each grid stack, at most what the ledger still owes of that item
 * goes, in this order: to the container it came from ({@link DepthStorage#store}: the same slot
 * still holds that kind of container and it has room), to a shulker box in the inventory holding
 * the item, to one with an empty slot ({@link PickupIntoBoxes#storeOverflowInBoxes}); the rest, and
 * everything placed by hand, goes on to vanilla's {@code Inventory#placeItemBackInInventory}. The
 * ledger is forgotten after each return and once the grid is empty, so later hand-placed items stay
 * vanilla.
 *
 * <p>Inventory boxes change in place: the open menu's slot sync sends them, and on a menu close
 * vanilla {@code ServerPlayer#doCloseContainer} hands the closed menu's synced state to the
 * inventory menu ({@code AbstractContainerMenu#transferState}), which then sends the difference.
 * Ender chest changes are sent as a take sends them.
 *
 * <p>Cost: only on those two events, and only for a menu with a ledger (a player who crafted from
 * boxes in it); otherwise one {@code instanceof} and a null check. With a ledger: up to 9 grid
 * stacks × its entries, plus one pass over 36 inventory slots for items whose container is gone.
 * Server thread only.
 */
public final class CraftLeftovers {
  private CraftLeftovers() {}

  /**
   * Hook on the stack {@code ServerPlaceRecipe#clearGrid} hands to {@code
   * Inventory#placeItemBackInInventory} (a copy of one grid slot; what is left of it is set back in
   * the slot, then the grid is cleared): stores what the open menu's ledger owes and returns the
   * same stack, shrunk.
   */
  public static ItemStack beforePlaceBack(Inventory inventory, ItemStack stack) {
    Player player = inventory.player;
    CraftLedger ledger = ledgerOf(player.containerMenu);
    if (ledger != null) {
      giveBack(player, CraftFromBoxes.scopeFor(player), ledger, stack);
    }
    return stack;
  }

  /** Hook at the end of {@code ServerPlaceRecipe#clearGrid}: the grid is empty now. */
  public static void afterGridCleared(Inventory inventory) {
    forget(inventory.player.containerMenu);
  }

  /**
   * Hook at the start of {@code AbstractContainerMenu#clearContainer}: stores what the ledger owes
   * from {@code container} when it is the menu's grid and vanilla would put its items in the
   * inventory ({@code AbstractContainerMenu#dropOrPlaceInInventory}; a player leaving the server
   * gets them dropped, as vanilla). Shrinks the grid stacks in place; vanilla then takes them out.
   */
  public static void beforeClearContainer(
      AbstractContainerMenu menu, Player player, Container container) {
    CraftLedger ledger = ledgerOf(menu);
    if (ledger == null || !(menu instanceof AbstractCraftingMenu crafting)) {
      return;
    }
    if (placesBackInInventory(player)) {
      List<Slot> grid = crafting.getInputGridSlots();
      for (int index = 0; index < grid.size(); index++) {
        Slot slot = grid.get(index);
        if (slot.container == container) {
          giveBack(player, CraftFromBoxes.scopeFor(player), ledger, slot.getItem());
        }
      }
    }
    forget(menu);
  }

  /**
   * Hook after a grid slot changes ({@code TransientCraftingContainer#setItem}, {@code
   * #removeItem}): an empty grid owes nothing any more, so what the player puts in by hand later
   * stays vanilla. One {@code instanceof} and a null check per change without a ledger.
   */
  public static void onGridChanged(AbstractContainerMenu menu, Container grid) {
    if (ledgerOf(menu) != null && grid.isEmpty()) {
      forget(menu);
    }
  }

  /**
   * Stores in containers what {@code ledger} owes of {@code stack}'s item, at most {@code stack}'s
   * count, and shrinks {@code stack} by what was stored. Only into storage the player's scope reads
   * now: after the option, the depth or the carried ender chest changed, a placement that counted
   * the grid must still find the items ({@code ServerPlaceRecipe#moveItemToGrid} returns -1 and
   * leaves the grid half placed otherwise). With the feature off ({@code scope} null), everything
   * stays vanilla. Shared with {@link TradeFromBoxes}, whose payment slots work the same way.
   */
  static void giveBack(
      Player player, @Nullable CraftScope scope, CraftLedger ledger, ItemStack stack) {
    if (stack.isEmpty() || scope == null) {
      return;
    }
    @Nullable DepthStorage storage = null;
    int elsewhere = 0;
    List<CraftLedger.Entry> entries = ledger.entries();
    for (int index = 0; index < entries.size(); index++) {
      CraftLedger.Entry entry = entries.get(index);
      int owed = Math.min(entry.count(), stack.getCount() - elsewhere);
      if (owed <= 0 || !entry.item().matches(stack)) {
        continue;
      }
      entry.settle(owed);
      if (storage == null) {
        storage = new DepthStorage(player, scope);
      }
      elsewhere += owed - storage.store(entry.source(), entry.kind(), stack, owed);
    }
    if (elsewhere > 0 && stack.getItem().canFitInsideContainerItems()) {
      ItemStack portion = stack.copyWithCount(elsewhere);
      PickupIntoBoxes.storeOverflowInBoxes(player.getInventory().getNonEquipmentItems(), portion);
      stack.shrink(elsewhere - portion.getCount());
    }
  }

  /** Vanilla {@code AbstractContainerMenu#dropOrPlaceInInventory}'s test for the inventory. */
  private static boolean placesBackInInventory(Player player) {
    return player instanceof ServerPlayer serverPlayer
        && !(serverPlayer.isRemoved()
            && serverPlayer.getRemovalReason() != Entity.RemovalReason.CHANGED_DIMENSION)
        && !serverPlayer.hasDisconnected();
  }

  private static @Nullable CraftLedger ledgerOf(AbstractContainerMenu menu) {
    return menu instanceof CraftLedgerHolder holder ? holder.shulkertoolkit$ledger() : null;
  }

  private static void forget(AbstractContainerMenu menu) {
    if (menu instanceof CraftLedgerHolder holder) {
      holder.shulkertoolkit$setLedger(null);
    }
  }
}
