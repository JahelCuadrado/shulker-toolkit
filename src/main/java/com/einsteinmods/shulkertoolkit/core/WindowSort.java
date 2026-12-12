package com.einsteinmods.shulkertoolkit.core;

/**
 * The order of a pinned window's stacks after its sort button: by item order (the caller passes the
 * item registry's, as the creative inventory lists items), then by name, then the largest stack
 * first; stacks equal in all three keep their order. Pure and side-agnostic: the caller passes
 * plain keys, one per stack. Runs on a button press only, over at most a window's slots (insertion
 * sort: stable, no boxing).
 */
public final class WindowSort {
  private WindowSort() {}

  /**
   * @param itemOrder each stack's item position (lower first)
   * @param names each stack's name
   * @param counts each stack's size
   * @return the stack indexes in display order
   * @throws IllegalArgumentException when the key arrays differ in length
   */
  public static int[] order(int[] itemOrder, String[] names, int[] counts) {
    int size = itemOrder.length;
    if (names.length != size || counts.length != size) {
      throw new IllegalArgumentException("Sort keys of different lengths");
    }
    int[] order = new int[size];
    for (int index = 0; index < size; index++) {
      int current = index;
      int position = index - 1;
      while (position >= 0 && compare(order[position], current, itemOrder, names, counts) > 0) {
        order[position + 1] = order[position];
        position--;
      }
      order[position + 1] = current;
    }
    return order;
  }

  private static int compare(int first, int second, int[] itemOrder, String[] names, int[] counts) {
    int byItem = Integer.compare(itemOrder[first], itemOrder[second]);
    if (byItem != 0) {
      return byItem;
    }
    int byName = names[first].compareTo(names[second]);
    return byName != 0 ? byName : Integer.compare(counts[second], counts[first]);
  }
}
