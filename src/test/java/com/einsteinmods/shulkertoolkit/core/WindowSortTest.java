package com.einsteinmods.shulkertoolkit.core;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class WindowSortTest {
  @Test
  void ordersByItemFirst() {
    assertArrayEquals(
        new int[] {1, 2, 0},
        WindowSort.order(new int[] {9, 1, 5}, new String[] {"a", "z", "m"}, new int[] {1, 1, 1}));
  }

  @Test
  void sameItemOrdersByNameThenLargestFirst() {
    assertArrayEquals(
        new int[] {2, 1, 0},
        WindowSort.order(
            new int[] {4, 4, 4}, new String[] {"Box", "Box", "Apple"}, new int[] {10, 64, 1}),
        "Apple first, then the boxes, the larger first");
  }

  @Test
  void equalStacksKeepTheirOrder() {
    assertArrayEquals(
        new int[] {0, 1, 2},
        WindowSort.order(new int[] {3, 3, 3}, new String[] {"a", "a", "a"}, new int[] {7, 7, 7}));
  }

  @Test
  void emptyWindowHasNoOrder() {
    assertArrayEquals(new int[0], WindowSort.order(new int[0], new String[0], new int[0]));
  }

  @Test
  void keysMustMatchInLength() {
    assertThrows(
        IllegalArgumentException.class,
        () -> WindowSort.order(new int[] {1}, new String[0], new int[] {1}));
  }
}
