package com.einsteinmods.shulkertoolkit.craft;

import org.jspecify.annotations.Nullable;

/**
 * The {@link CraftLedger} of a crafting menu ({@code AbstractCraftingMenuMixin}) or of a merchant's
 * payment slots ({@code MerchantContainerMixin}): null until crafting or trading from boxes first
 * takes something for it, and again once that is given back or forgotten. Server only; client menus
 * never get one.
 */
public interface CraftLedgerHolder {
  @Nullable CraftLedger shulkertoolkit$ledger();

  void shulkertoolkit$setLedger(@Nullable CraftLedger ledger);
}
