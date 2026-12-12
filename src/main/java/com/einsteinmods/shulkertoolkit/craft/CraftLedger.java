package com.einsteinmods.shulkertoolkit.craft;

import com.einsteinmods.shulkertoolkit.pick.DepthStorage;
import com.einsteinmods.shulkertoolkit.pick.WantedItem;
import com.einsteinmods.shulkertoolkit.transfer.StorageKind;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * What crafting from boxes put in one menu's grid and where it came from: one entry per {@link
 * DepthStorage} source and item, with the count still owed back. Only what the mod took is here, so
 * what the player puts in the grid by hand goes back to the inventory as vanilla. Created on the
 * first take for a menu ({@link CraftLedgerHolder}); bounded by the grid (at most 9 slots, each
 * filled from a few sources). Server thread only.
 */
public final class CraftLedger {
  /** Grid slots of a crafting table: a single placement records at most this many sources. */
  private static final int TYPICAL_ENTRIES = 9;

  private final List<Entry> entries = new ArrayList<>(TYPICAL_ENTRIES);

  /**
   * Items of one kind taken from one source.
   *
   * @see DepthStorage#store
   */
  static final class Entry {
    private final int source;
    private final @Nullable StorageKind kind;
    private final WantedItem item;
    private int count;

    private Entry(int source, @Nullable StorageKind kind, WantedItem item, int count) {
      this.source = source;
      this.kind = kind;
      this.item = item;
      this.count = count;
    }

    int source() {
      return source;
    }

    /** The container kind the source held when taken from; null for a loose ender chest item. */
    @Nullable StorageKind kind() {
      return kind;
    }

    WantedItem item() {
      return item;
    }

    /** Items still owed back. */
    int count() {
      return count;
    }

    /** Counts {@code returned} of them as dealt with, whether they went back or elsewhere. */
    void settle(int returned) {
      count -= returned;
    }
  }

  /** The ledger of {@code holder}'s menu, created on first use. */
  static CraftLedger of(CraftLedgerHolder holder) {
    CraftLedger ledger = holder.shulkertoolkit$ledger();
    if (ledger == null) {
      ledger = new CraftLedger();
      holder.shulkertoolkit$setLedger(ledger);
    }
    return ledger;
  }

  /** Notes {@code count} of {@code item} taken from {@code source}. */
  void record(int source, @Nullable StorageKind kind, WantedItem item, int count) {
    for (int index = 0; index < entries.size(); index++) {
      Entry entry = entries.get(index);
      if (entry.source == source && entry.kind == kind && entry.item.equals(item)) {
        entry.count += count;
        return;
      }
    }
    entries.add(new Entry(source, kind, item, count));
  }

  /** Entries in the order they were taken. */
  List<Entry> entries() {
    return entries;
  }
}
