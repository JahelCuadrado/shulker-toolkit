package com.einsteinmods.shulkertoolkit.core;

import org.jspecify.annotations.Nullable;

/**
 * What a click in a pinned window does, as the vanilla container inputs it mirrors ({@code
 * ContainerInput}). Each has a stable network {@link #id()} and the buttons it accepts.
 */
public enum PinnedAction {
  /** Vanilla {@code PICKUP}: button 0 takes or places all, button 1 half or one. */
  PICKUP(0),
  /** Vanilla {@code QUICK_MOVE} on a window slot: its stack goes to the player inventory. */
  QUICK_MOVE_OUT(1),
  /** Vanilla {@code QUICK_MOVE} on a player inventory slot: its stack goes into the window. */
  QUICK_MOVE_IN(2),
  /** Vanilla {@code SWAP}: a window slot and a hotbar slot (buttons 0-8) or the offhand (40). */
  SWAP(3),
  /**
   * Vanilla {@code QUICK_CRAFT} ended on several window slots (the payload's cells): button 0
   * splits the cursor stack evenly, 1 places one in each, 2 (creative) fills each with a full
   * stack.
   */
  DISTRIBUTE(4),
  /**
   * A container item on the cursor clicked onto a window slot: inserts from it or extracts to it.
   */
  STACKED_ON_OTHER(5),
  /** Vanilla {@code PICKUP_ALL} (double click): the cursor gathers its item from the window. */
  PICKUP_ALL(6),
  /** Vanilla Shift + double click: the payload's cells (one item) go to the player inventory. */
  QUICK_MOVE_ALL(7),
  /** Vanilla {@code THROW}: button 0 drops one item of the slot, 1 the whole stack. */
  THROW(8),
  /** Merges the window's stacks and orders them ({@code WindowSort}). */
  SORT(9),
  /** Moves every inventory stack of an item the window already holds into it. */
  STACK_IN(10),
  /** Button 0 moves the whole window to the inventory; 1 the whole inventory into the window. */
  MOVE_ALL(11);

  /** Vanilla {@code AbstractContainerMenu#isContainerClickButton}: 0 primary, 1 secondary. */
  public static final int PRIMARY_BUTTON = 0;

  public static final int SECONDARY_BUTTON = 1;

  /** Vanilla {@code AbstractContainerMenu#QUICKCRAFT_TYPE_CLONE}: full stacks, creative only. */
  public static final int CLONE_BUTTON = 2;

  /** Window slots one payload may list: a bundle shows up to 64 stacks, a chest 27. */
  public static final int MAX_CELLS = 64;

  /** Hotbar slots and the offhand slot, as vanilla {@code Inventory} numbers them. */
  public static final int HOTBAR_SLOTS = 9;

  public static final int OFFHAND_BUTTON = 40;

  private final int id;

  PinnedAction(int id) {
    this.id = id;
  }

  public int id() {
    return id;
  }

  /** The action with {@code id}, or null for an unknown one. */
  public static @Nullable PinnedAction fromId(int id) {
    for (PinnedAction action : values()) {
      if (action.id == id) {
        return action;
      }
    }
    return null;
  }

  /** Whether {@code button} is one this action accepts. */
  public boolean accepts(int button) {
    return switch (this) {
      case PICKUP, STACKED_ON_OTHER, THROW, MOVE_ALL ->
          button == PRIMARY_BUTTON || button == SECONDARY_BUTTON;
      case DISTRIBUTE ->
          button == PRIMARY_BUTTON || button == SECONDARY_BUTTON || button == CLONE_BUTTON;
      case QUICK_MOVE_OUT, QUICK_MOVE_IN, PICKUP_ALL, QUICK_MOVE_ALL, SORT, STACK_IN ->
          button == PRIMARY_BUTTON;
      case SWAP -> (button >= 0 && button < HOTBAR_SLOTS) || button == OFFHAND_BUTTON;
    };
  }
}
