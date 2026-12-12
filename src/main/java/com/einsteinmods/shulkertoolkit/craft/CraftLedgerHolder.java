package com.einsteinmods.shulkertoolkit.craft;

import org.jspecify.annotations.Nullable;

/**
 * A crafting menu's {@link CraftLedger} ({@code AbstractCraftingMenuMixin}): null until crafting
 * from boxes first takes something for this menu, and again once it is given back or forgotten.
 * Server only; client menus never get one.
 */
public interface CraftLedgerHolder {
  @Nullable CraftLedger shulkertoolkit$ledger();

  void shulkertoolkit$setLedger(@Nullable CraftLedger ledger);
}
