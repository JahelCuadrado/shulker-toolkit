package com.einsteinmods.shulkertoolkit.craft;

import com.einsteinmods.shulkertoolkit.core.CraftScope;
import com.einsteinmods.shulkertoolkit.pick.DepthStorage;
import com.einsteinmods.shulkertoolkit.pick.WantedItem;
import com.einsteinmods.shulkertoolkit.server.PlayerSession;
import com.einsteinmods.shulkertoolkit.server.ServerPlayerSessions;
import com.einsteinmods.shulkertoolkit.transfer.StorageKind;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MerchantContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.ItemCost;
import org.jspecify.annotations.Nullable;

/**
 * Selecting a trade of a villager or a wandering trader tops up its payment slots with items stored
 * where the player's depth level reaches, under its own option and the same policy and depth as
 * {@link CraftFromBoxes}. Vanilla {@code MerchantMenu#tryMoveItems} moves the old payment back to
 * the inventory, then calls {@code #moveFromInventoryToPaymentSlot} per item of the trade, which
 * fills the slot up to one stack with loose items; {@link #topUp} continues from there. What it
 * took is noted in a {@link CraftLedger} held by the {@link MerchantContainer}, and what the trades
 * did not consume goes back to its source before vanilla empties the slots into the inventory
 * (another trade selected, or the menu closed).
 *
 * <p>The server acts alone: the client predicts vanilla's moves and the menu's sync corrects it.
 *
 * <p>Cost (measured 2026-12-22, dev-only GameTest harness, M-series Mac, JDK 25; 5 rounds of 20,000
 * trade clicks per case, packets not included): with 9 full shulker boxes in the inventory, the
 * trade's item in the last slot of the last one, and 27 full boxes in the ender chest, a click that
 * returns a stack to its box and takes it again is 2.4 / 1.9 µs at levels 1 / 3; one that finds
 * nothing, so reads everything, 1.0 / 15.9 µs (36 µs at level 3 when all those boxes are full of
 * bundles); 0.25 µs with the option off. Paid only on a click on a trade, by the player who
 * clicked; a payment slot change without a ledger costs an {@code instanceof} and a null check.
 * Nothing per tick or frame.
 *
 * <p>Network: a click on a trade while the slots still hold something taken from boxes sends the
 * whole menu again to that player (one packet with its 39 slots, box contents included; see {@link
 * #beforeTradeSelected}). A click without such leftovers, and closing, send only changed slots.
 */
public final class TradeFromBoxes {
  private static final int FIRST_PAYMENT_SLOT = 0;
  private static final int SECOND_PAYMENT_SLOT = 1;

  private TradeFromBoxes() {}

  /**
   * Hook for the end of {@code MerchantMenu#moveFromInventoryToPaymentSlot}: fills {@code slot} up
   * to one stack with the plain item the trade asks for, {@link ItemCost#itemStack()}: the item
   * with exactly the components of the trade's own predicate. Most trades ask for none, so {@link
   * ItemCost#test} would also accept an enchanted, renamed or damaged item or a lodestone compass;
   * nothing like that leaves a closed box. Loose items follow vanilla's rule, and a loose variant
   * already in the slot is not added to.
   */
  public static void topUp(
      @Nullable Player trading, MerchantContainer payment, int slot, ItemCost cost) {
    ItemStack held = payment.getItem(slot);
    if (!held.isEmpty() && held.getCount() >= payment.getMaxStackSize(held)) {
      return;
    }
    if (!(trading instanceof ServerPlayer player)
        || !(payment instanceof CraftLedgerHolder holder)) {
      return;
    }
    CraftScope scope = scopeFor(player);
    ItemStack asked = cost.itemStack();
    if (scope == null || !cost.test(asked)) {
      return;
    }
    WantedItem wanted = WantedItem.of(asked);
    if (!held.isEmpty() && !wanted.matches(held)) {
      return;
    }
    DepthStorage storage = new DepthStorage(player, scope);
    int count = held.getCount();
    for (int source = 0; source < storage.sources() && count < wanted.maxStackSize(); source++) {
      if (!holds(storage, source, wanted)) {
        continue;
      }
      @Nullable StorageKind kind = storage.containerKind(source);
      ItemStack taken = storage.take(source, wanted, wanted.maxStackSize() - count);
      if (!taken.isEmpty()) {
        CraftLedger.of(holder).record(source, kind, WantedItem.of(taken), taken.getCount());
        count += taken.getCount();
      }
    }
    if (count > held.getCount()) {
      payment.setItem(slot, wanted.createStack(count));
    }
  }

  /**
   * Hook for {@code MerchantMenu#tryMoveItems} once it knows the trade exists, before it moves the
   * old payment to the inventory. The client already predicted that move on its own copy, into
   * slots the server now leaves alone and would never send: the whole menu is sent again.
   */
  public static void beforeTradeSelected(
      AbstractContainerMenu menu, @Nullable Player trading, MerchantContainer payment) {
    if (ledgerOf(payment) == null || trading == null) {
      return;
    }
    returnLeftovers(trading, payment);
    payment.setChanged();
    menu.sendAllDataToRemote();
  }

  /**
   * Hook for the start of {@code MerchantMenu#removed}, which puts the payment in the inventory, or
   * drops it when the player is dead or disconnected (then nothing goes back, as vanilla).
   */
  public static void beforeRemoved(Player player, MerchantContainer payment) {
    if (ledgerOf(payment) != null
        && player.isAlive()
        && player instanceof ServerPlayer serverPlayer
        && !serverPlayer.hasDisconnected()) {
      returnLeftovers(player, payment);
    }
  }

  /**
   * Hook for {@code MerchantContainer#updateSellItem}, which every payment change reaches: what
   * left the slots (consumed by a trade or taken out by hand) is not owed any more, so items the
   * player puts in later stay vanilla.
   */
  public static void onPaymentChanged(MerchantContainer payment) {
    CraftLedger ledger = ledgerOf(payment);
    if (ledger == null) {
      return;
    }
    ItemStack first = payment.getItem(FIRST_PAYMENT_SLOT);
    ItemStack second = payment.getItem(SECOND_PAYMENT_SLOT);
    if (first.isEmpty() && second.isEmpty()) {
      forget(payment);
    } else {
      ledger.limitTo(first, second);
    }
  }

  /** Where this player's trades are paid from, or null for vanilla. Server side only. */
  private static @Nullable CraftScope scopeFor(Player player) {
    PlayerSession session = ServerPlayerSessions.modClientSession(player.getUUID());
    return session == null
        ? null
        : CraftScope.resolve(
            session.policy().allowCraftFromBoxes(),
            session.tradesFromBoxes(),
            session.preferences().craftDepth(),
            session.policy().allowEnderPreview());
  }

  /** Shrinks the payment stacks in place by what goes back to storage. */
  private static void returnLeftovers(Player player, MerchantContainer payment) {
    CraftLedger ledger = ledgerOf(payment);
    if (ledger != null) {
      CraftScope scope = scopeFor(player);
      CraftLeftovers.giveBack(player, scope, ledger, payment.getItem(FIRST_PAYMENT_SLOT));
      CraftLeftovers.giveBack(player, scope, ledger, payment.getItem(SECOND_PAYMENT_SLOT));
      forget(payment);
    }
  }

  private static boolean holds(DepthStorage storage, int source, WantedItem wanted) {
    int entries = storage.entries(source);
    for (int entry = 0; entry < entries; entry++) {
      if (storage.matchingCount(source, entry, wanted) > 0) {
        return true;
      }
    }
    return false;
  }

  private static @Nullable CraftLedger ledgerOf(MerchantContainer payment) {
    return payment instanceof CraftLedgerHolder holder ? holder.shulkertoolkit$ledger() : null;
  }

  private static void forget(MerchantContainer payment) {
    if (payment instanceof CraftLedgerHolder holder) {
      holder.shulkertoolkit$setLedger(null);
    }
  }
}
