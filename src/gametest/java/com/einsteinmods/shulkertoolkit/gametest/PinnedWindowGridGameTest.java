package com.einsteinmods.shulkertoolkit.gametest;

import com.einsteinmods.shulkertoolkit.core.CraftDepth;
import com.einsteinmods.shulkertoolkit.core.PickMode;
import com.einsteinmods.shulkertoolkit.core.PinnedAction;
import com.einsteinmods.shulkertoolkit.core.PlayerPreferences;
import com.einsteinmods.shulkertoolkit.core.ServerPolicy;
import com.einsteinmods.shulkertoolkit.core.StorageGrid;
import com.einsteinmods.shulkertoolkit.network.PinnedWindowClickPayload;
import com.einsteinmods.shulkertoolkit.transfer.PinnedWindowClicks;
import com.einsteinmods.shulkertoolkit.transfer.StorageKind;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.GameType;

/**
 * Pinned windows used as an inventory grid ({@link PinnedWindowClicks}): container items on the
 * cursor over window slots. A mock player opens a chest menu; the window's item sits in the first
 * main inventory slot. Every test that moves items checks that the player still owns exactly as
 * many (cursor, inventory and ender chest, through boxes and bundles).
 */
public final class PinnedWindowGridGameTest {
  private static final int CONTAINER_ID = 1;

  /** Chest menu slots: 27 chest slots, then main inventory (inventory 9-35), then hotbar (0-8). */
  private static final int BOX_MENU_SLOT = 27;

  private static final int BOX_INVENTORY_SLOT = 9;
  private static final int FIRST_CELL = 0;
  private static final int SECOND_CELL = 1;
  private static final int THIRD_CELL = 2;
  private static final int FOURTH_CELL = 3;
  private static final int EMPTY_CELL = 5;
  private static final int CURSOR_DIRT = 10;
  private static final int HOTBAR_SLOT = 0;
  private static final int MAIN_SLOT = 20;
  private static final double DROP_REACH = 8.0;
  private static final int CHEST_ROWS = 3;
  private static final int ENDER_BOX_SLOT = 3;
  private static final int BUNDLE_FREE_PART = -1;
  private static final int DIRT_COUNT = 13;
  private static final int STONE_COUNT = 20;
  private static final int FULL_STACK = 64;
  private static final int QUARTER = 16;
  private static final int NEARLY_FULL = 60;
  private static final List<Integer> FOUR_CELLS = List.of(0, 1, 2, 3);
  private static final PlayerPreferences CONTAINER_INTERACTIONS_ON =
      new PlayerPreferences(
          PickMode.DEFAULT, true, true, true, false, false, true, CraftDepth.DEFAULT);

  @GameTest
  public void shulkerBoxOnTheCursorTakesACellAndGivesItBack(GameTestHelper helper) {
    Player player = playerWithWindow(helper, ShulkerFixtures.box(dirt()));
    player.containerMenu.setCarried(new ItemStack(Items.SHULKER_BOX));

    helper.assertTrue(stackedOnOther(player, FIRST_CELL), "the click must pass");
    helper.assertTrue(
        ShulkerFixtures.countInBox(player.containerMenu.getCarried(), Items.DIRT) == DIRT_COUNT,
        "the cursor box took the dirt");
    helper.assertTrue(windowSlots(player).get(FIRST_CELL).isEmpty(), "the cell is empty");
    expectOwned(helper, player, Items.DIRT, DIRT_COUNT);

    stackedOnOther(player, THIRD_CELL);

    helper.assertTrue(
        windowSlots(player).get(THIRD_CELL).getCount() == DIRT_COUNT, "the dirt came out there");
    expectOwned(helper, player, Items.DIRT, DIRT_COUNT);
    helper.succeed();
  }

  /** Bundles on the cursor follow the bundle interactions option, as over a menu slot. */
  @GameTest
  public void bundleOnTheCursorNeedsItsOption(GameTestHelper helper) {
    Player player = playerWithWindow(helper, ShulkerFixtures.box(dirt()));
    player.containerMenu.setCarried(new ItemStack(Items.BUNDLE));

    helper.assertFalse(stackedOnOther(player, FIRST_CELL), "refused with the option off");
    helper.assertTrue(
        windowSlots(player).get(FIRST_CELL).getCount() == DIRT_COUNT, "the dirt stays");

    Player withOption =
        ShulkerFixtures.player(helper, GameType.SURVIVAL, CONTAINER_INTERACTIONS_ON);
    openWindow(withOption, ShulkerFixtures.box(dirt()));
    withOption.containerMenu.setCarried(new ItemStack(Items.BUNDLE));

    helper.assertTrue(stackedOnOther(withOption, FIRST_CELL), "passes with the option on");
    helper.assertTrue(
        ShulkerFixtures.countDeep(withOption.containerMenu.getCarried(), Items.DIRT) == DIRT_COUNT,
        "the bundle took the dirt");
    expectOwned(helper, withOption, Items.DIRT, DIRT_COUNT);
    helper.succeed();
  }

  /** The ender chest's writes wait for the whole click: they land only once it is committed. */
  @GameTest
  public void enderChestOnTheCursorTakesACellAndGivesItBack(GameTestHelper helper) {
    Player player = ShulkerFixtures.player(helper, GameType.SURVIVAL, CONTAINER_INTERACTIONS_ON);
    player.getEnderChestInventory().clearContent();
    openWindow(player, ShulkerFixtures.box(dirt()));
    player.containerMenu.setCarried(new ItemStack(Items.ENDER_CHEST));

    helper.assertTrue(stackedOnOther(player, FIRST_CELL), "the click must pass");
    helper.assertTrue(
        player.getEnderChestInventory().countItem(Items.DIRT) == DIRT_COUNT,
        "the dirt is in the ender chest");
    helper.assertTrue(windowSlots(player).get(FIRST_CELL).isEmpty(), "the cell is empty");
    expectOwned(helper, player, Items.DIRT, DIRT_COUNT);

    stackedOnOther(player, THIRD_CELL);

    helper.assertTrue(
        windowSlots(player).get(THIRD_CELL).getCount() == DIRT_COUNT, "the dirt came out there");
    helper.assertTrue(player.getEnderChestInventory().isEmpty(), "the ender chest is empty");
    expectOwned(helper, player, Items.DIRT, DIRT_COUNT);
    helper.succeed();
  }

  @GameTest
  public void enderChestOnTheCursorIsRefusedOverItsOwnWindow(GameTestHelper helper) {
    Player player = ShulkerFixtures.player(helper, GameType.SURVIVAL, CONTAINER_INTERACTIONS_ON);
    player.getEnderChestInventory().clearContent();
    player.getEnderChestInventory().setItem(FIRST_CELL, dirt());
    openWindow(player, new ItemStack(Items.ENDER_CHEST));
    player.containerMenu.setCarried(new ItemStack(Items.ENDER_CHEST));

    helper.assertFalse(stackedOnOther(player, FIRST_CELL), "refused");
    helper.assertTrue(
        player.getEnderChestInventory().getItem(FIRST_CELL).getCount() == DIRT_COUNT,
        "the ender chest keeps its dirt");
    expectOwned(helper, player, Items.DIRT, DIRT_COUNT);
    helper.succeed();
  }

  /** A box inside the ender chest could be the very stack the ender chest on the cursor moves. */
  @GameTest
  public void enderChestOnTheCursorIsRefusedOverABoxInsideIt(GameTestHelper helper) {
    Player player = ShulkerFixtures.player(helper, GameType.SURVIVAL, CONTAINER_INTERACTIONS_ON);
    player.getEnderChestInventory().clearContent();
    player.getEnderChestInventory().setItem(ENDER_BOX_SLOT, ShulkerFixtures.box(dirt()));
    openWindow(player, new ItemStack(Items.ENDER_CHEST));
    player.containerMenu.setCarried(new ItemStack(Items.ENDER_CHEST));

    boolean passed =
        PinnedWindowClicks.apply(
            player,
            new PinnedWindowClickPayload(
                CONTAINER_ID,
                List.of(
                    new PinnedWindowClickPayload.Level(BOX_MENU_SLOT, Items.ENDER_CHEST),
                    new PinnedWindowClickPayload.Level(ENDER_BOX_SLOT, Items.SHULKER_BOX)),
                PinnedAction.STACKED_ON_OTHER,
                FIRST_CELL,
                PinnedAction.SECONDARY_BUTTON),
            ServerPolicy.UNRESTRICTED);

    helper.assertFalse(passed, "refused");
    expectOwned(helper, player, Items.DIRT, DIRT_COUNT);
    helper.succeed();
  }

  /** A click the cursor box does not handle (left, default scheme) is a plain click, as vanilla. */
  @GameTest
  public void unhandledClickStaysAPlainClick(GameTestHelper helper) {
    Player player = playerWithWindow(helper, new ItemStack(Items.ENDER_CHEST));
    player.getEnderChestInventory().clearContent();
    player.containerMenu.setCarried(ShulkerFixtures.box(dirt()));

    helper.assertTrue(
        click(player, PinnedAction.STACKED_ON_OTHER, FIRST_CELL, PinnedAction.PRIMARY_BUTTON),
        "the click must pass");

    helper.assertTrue(player.containerMenu.getCarried().isEmpty(), "the box left the cursor");
    helper.assertTrue(
        player.getEnderChestInventory().getItem(FIRST_CELL).is(Items.SHULKER_BOX),
        "the box is in the ender chest");
    expectOwned(helper, player, Items.DIRT, DIRT_COUNT);
    helper.succeed();
  }

  /** A bundle window gives a cell to the cursor box, and takes it back on its free part. */
  @GameTest
  public void shulkerBoxOnTheCursorOverABundleWindow(GameTestHelper helper) {
    ItemStack bundle = new ItemStack(Items.BUNDLE);
    bundle.set(
        DataComponents.BUNDLE_CONTENTS,
        new BundleContents(
            List.of(ItemStackTemplate.fromNonEmptyStack(new ItemStack(Items.STONE, STONE_COUNT)))));
    Player player = playerWithWindow(helper, bundle);
    player.containerMenu.setCarried(new ItemStack(Items.SHULKER_BOX));

    helper.assertTrue(stackedOnOther(player, FIRST_CELL), "the click must pass");
    helper.assertTrue(
        ShulkerFixtures.countInBox(player.containerMenu.getCarried(), Items.STONE) == STONE_COUNT,
        "the cursor box took the stone");
    expectOwned(helper, player, Items.STONE, STONE_COUNT);

    helper.assertTrue(stackedOnOther(player, BUNDLE_FREE_PART), "the free part takes it back");
    helper.assertTrue(
        ShulkerFixtures.countDeep(window(player), Items.STONE) == STONE_COUNT,
        "the stone is back in the bundle");
    expectOwned(helper, player, Items.STONE, STONE_COUNT);
    helper.succeed();
  }

  /** Vanilla quick craft: 64 stone dragged with the left button over four slots, 16 each. */
  @GameTest
  public void leftDragSplitsTheStackEvenly(GameTestHelper helper) {
    Player player = playerWithWindow(helper, new ItemStack(Items.SHULKER_BOX));
    player.containerMenu.setCarried(new ItemStack(Items.STONE, FULL_STACK));

    helper.assertTrue(distribute(player, PinnedAction.PRIMARY_BUTTON, FOUR_CELLS), "must pass");

    for (int cell : FOUR_CELLS) {
      helper.assertTrue(windowSlots(player).get(cell).getCount() == QUARTER, "16 in " + cell);
    }
    helper.assertTrue(player.containerMenu.getCarried().isEmpty(), "nothing left on the cursor");
    expectOwned(helper, player, Items.STONE, FULL_STACK);
    helper.succeed();
  }

  @GameTest
  public void rightDragPlacesOneEach(GameTestHelper helper) {
    Player player = playerWithWindow(helper, new ItemStack(Items.SHULKER_BOX));
    player.containerMenu.setCarried(new ItemStack(Items.STONE, FULL_STACK));

    distribute(player, PinnedAction.SECONDARY_BUTTON, FOUR_CELLS);

    for (int cell : FOUR_CELLS) {
      helper.assertTrue(windowSlots(player).get(cell).getCount() == 1, "one in " + cell);
    }
    helper.assertTrue(
        player.containerMenu.getCarried().getCount() == FULL_STACK - FOUR_CELLS.size(),
        "the rest stays on the cursor");
    expectOwned(helper, player, Items.STONE, FULL_STACK);
    helper.succeed();
  }

  /** A slot that would overflow is capped at a full stack; what it refuses stays on the cursor. */
  @GameTest
  public void dragCapsAFullishSlot(GameTestHelper helper) {
    Player player =
        playerWithWindow(helper, ShulkerFixtures.box(new ItemStack(Items.STONE, NEARLY_FULL)));
    player.containerMenu.setCarried(new ItemStack(Items.STONE, FULL_STACK));

    distribute(player, PinnedAction.PRIMARY_BUTTON, List.of(FIRST_CELL, THIRD_CELL));

    helper.assertTrue(windowSlots(player).get(FIRST_CELL).getCount() == FULL_STACK, "capped");
    helper.assertTrue(windowSlots(player).get(THIRD_CELL).getCount() == FULL_STACK / 2, "half");
    expectOwned(helper, player, Items.STONE, FULL_STACK + NEARLY_FULL);
    helper.succeed();
  }

  @GameTest
  public void dragIsRefusedInBundlesAndOnRepeatedSlots(GameTestHelper helper) {
    Player player = playerWithWindow(helper, new ItemStack(Items.SHULKER_BOX));
    player.containerMenu.setCarried(new ItemStack(Items.STONE, FULL_STACK));

    helper.assertFalse(
        distribute(player, PinnedAction.PRIMARY_BUTTON, List.of(FIRST_CELL, FIRST_CELL)),
        "a repeated slot is refused");
    helper.assertFalse(
        distribute(player, PinnedAction.CLONE_BUTTON, FOUR_CELLS), "full stacks need creative");

    Player bundlePlayer = playerWithWindow(helper, new ItemStack(Items.BUNDLE));
    bundlePlayer.containerMenu.setCarried(new ItemStack(Items.STONE, FULL_STACK));
    helper.assertFalse(
        distribute(bundlePlayer, PinnedAction.PRIMARY_BUTTON, FOUR_CELLS), "bundles refuse it");
    expectOwned(helper, player, Items.STONE, FULL_STACK);
    expectOwned(helper, bundlePlayer, Items.STONE, FULL_STACK);
    helper.succeed();
  }

  /** Vanilla double click: stacks that are not full first, then full ones, up to a full stack. */
  @GameTest
  public void doubleClickGathersTheItemOntoTheCursor(GameTestHelper helper) {
    Player player =
        playerWithWindow(
            helper,
            ShulkerFixtures.box(
                dirt(),
                new ItemStack(Items.STONE, STONE_COUNT),
                dirt(),
                new ItemStack(Items.DIRT, FULL_STACK)));
    player.containerMenu.setCarried(new ItemStack(Items.DIRT, CURSOR_DIRT));
    int total = CURSOR_DIRT + 2 * DIRT_COUNT + FULL_STACK;

    helper.assertTrue(
        click(player, PinnedAction.PICKUP_ALL, EMPTY_CELL, PinnedAction.PRIMARY_BUTTON), "passes");

    helper.assertTrue(player.containerMenu.getCarried().getCount() == FULL_STACK, "a full stack");
    helper.assertTrue(
        windowSlots(player).get(FIRST_CELL).isEmpty()
            && windowSlots(player).get(THIRD_CELL).isEmpty(),
        "the partial stacks went first");
    helper.assertTrue(
        windowSlots(player).get(FOURTH_CELL).getCount() == total - FULL_STACK,
        "the full stack gave the rest");
    expectOwned(helper, player, Items.DIRT, total);
    expectOwned(helper, player, Items.STONE, STONE_COUNT);
    helper.succeed();
  }

  /** Vanilla Shift + double click: every stack of the item goes to the inventory. */
  @GameTest
  public void shiftDoubleClickMovesEveryStackOfTheItem(GameTestHelper helper) {
    Player player =
        playerWithWindow(
            helper, ShulkerFixtures.box(dirt(), new ItemStack(Items.STONE, STONE_COUNT), dirt()));

    helper.assertFalse(
        click(
            player,
            PinnedAction.QUICK_MOVE_ALL,
            FIRST_CELL,
            PinnedAction.PRIMARY_BUTTON,
            List.of(FIRST_CELL, SECOND_CELL)),
        "two items are refused");
    helper.assertTrue(
        click(
            player,
            PinnedAction.QUICK_MOVE_ALL,
            FIRST_CELL,
            PinnedAction.PRIMARY_BUTTON,
            List.of(FIRST_CELL, THIRD_CELL)),
        "passes");

    helper.assertTrue(
        player.getInventory().countItem(Items.DIRT) == 2 * DIRT_COUNT, "the dirt is out");
    helper.assertTrue(
        ShulkerFixtures.countInBox(window(player), Items.STONE) == STONE_COUNT, "the stone stays");
    expectOwned(helper, player, Items.DIRT, 2 * DIRT_COUNT);
    helper.succeed();
  }

  /** Vanilla THROW: the drop key drops one item, with Control the whole stack. */
  @GameTest
  public void dropKeyThrowsOneThenTheStack(GameTestHelper helper) {
    Player player = ShulkerFixtures.player(helper, GameType.SURVIVAL, CONTAINER_INTERACTIONS_ON);
    openWindow(player, ShulkerFixtures.box(dirt()));

    helper.assertTrue(
        click(player, PinnedAction.THROW, FIRST_CELL, PinnedAction.PRIMARY_BUTTON), "passes");
    helper.assertTrue(
        windowSlots(player).get(FIRST_CELL).getCount() == DIRT_COUNT - 1, "one item left");
    helper.assertTrue(dropped(helper, player) == 1, "one item on the ground");

    click(player, PinnedAction.THROW, FIRST_CELL, PinnedAction.SECONDARY_BUTTON);

    helper.assertTrue(windowSlots(player).get(FIRST_CELL).isEmpty(), "the slot is empty");
    helper.assertTrue(
        ShulkerFixtures.countOwned(player, Items.DIRT) + dropped(helper, player) == DIRT_COUNT,
        "nothing lost or made");
    helper.succeed();
  }

  /** Sort merges the stacks of one item, then orders by item registry order, largest first. */
  @GameTest
  public void sortMergesThenOrders(GameTestHelper helper) {
    Player player =
        playerWithWindow(
            helper,
            ShulkerFixtures.box(
                new ItemStack(Items.DIRT, CURSOR_DIRT),
                new ItemStack(Items.STONE, STONE_COUNT),
                ItemStack.EMPTY,
                new ItemStack(Items.DIRT, NEARLY_FULL)));

    helper.assertTrue(click(player, PinnedAction.SORT, 0, PinnedAction.PRIMARY_BUTTON), "passes");

    List<ItemStack> slots = windowSlots(player);
    helper.assertTrue(slots.get(FIRST_CELL).is(Items.STONE), "stone comes first: " + slots);
    helper.assertTrue(
        slots.get(SECOND_CELL).is(Items.DIRT) && slots.get(SECOND_CELL).getCount() == FULL_STACK,
        "then a full stack of dirt: " + slots);
    helper.assertTrue(
        slots.get(THIRD_CELL).getCount() == CURSOR_DIRT + NEARLY_FULL - FULL_STACK,
        "then the rest of the dirt: " + slots);
    helper.assertTrue(slots.get(FOURTH_CELL).isEmpty(), "empty slots last");
    expectOwned(helper, player, Items.DIRT, CURSOR_DIRT + NEARLY_FULL);
    expectOwned(helper, player, Items.STONE, STONE_COUNT);

    Player bundlePlayer = playerWithWindow(helper, new ItemStack(Items.BUNDLE));
    helper.assertFalse(
        click(bundlePlayer, PinnedAction.SORT, 0, PinnedAction.PRIMARY_BUTTON),
        "bundles keep their order");
    helper.succeed();
  }

  /** Stack in takes only the items the window already holds, from the hotbar too. */
  @GameTest
  public void stackInTakesOnlyItemsTheWindowHolds(GameTestHelper helper) {
    Player player = playerWithWindow(helper, ShulkerFixtures.box(new ItemStack(Items.DIRT)));
    player.getInventory().setItem(HOTBAR_SLOT, dirt());
    player.getInventory().setItem(MAIN_SLOT, new ItemStack(Items.STONE, STONE_COUNT));

    helper.assertTrue(
        click(player, PinnedAction.STACK_IN, 0, PinnedAction.PRIMARY_BUTTON), "passes");

    helper.assertTrue(
        ShulkerFixtures.countInBox(window(player), Items.DIRT) == DIRT_COUNT + 1,
        "the dirt went in");
    helper.assertTrue(
        player.getInventory().getItem(MAIN_SLOT).getCount() == STONE_COUNT, "the stone stays");
    expectOwned(helper, player, Items.DIRT, DIRT_COUNT + 1);
    helper.succeed();
  }

  /** Move all empties the window into the inventory; Shift fills it from the main inventory. */
  @GameTest
  public void moveAllOutThenIn(GameTestHelper helper) {
    Player player =
        playerWithWindow(
            helper, ShulkerFixtures.box(dirt(), new ItemStack(Items.STONE, STONE_COUNT)));

    helper.assertTrue(
        click(player, PinnedAction.MOVE_ALL, 0, PinnedAction.PRIMARY_BUTTON), "out passes");
    helper.assertTrue(windowSlots(player).stream().allMatch(ItemStack::isEmpty), "window empty");
    expectOwned(helper, player, Items.DIRT, DIRT_COUNT);
    expectOwned(helper, player, Items.STONE, STONE_COUNT);

    player.getInventory().clearContent();
    player.getInventory().setItem(BOX_INVENTORY_SLOT, ShulkerFixtures.box());
    player.getInventory().setItem(HOTBAR_SLOT, dirt());
    player.getInventory().setItem(MAIN_SLOT, new ItemStack(Items.STONE, STONE_COUNT));

    helper.assertTrue(
        click(player, PinnedAction.MOVE_ALL, 0, PinnedAction.SECONDARY_BUTTON), "in passes");
    helper.assertTrue(
        ShulkerFixtures.countInBox(window(player), Items.STONE) == STONE_COUNT,
        "the main inventory went in");
    helper.assertTrue(
        player.getInventory().getItem(HOTBAR_SLOT).getCount() == DIRT_COUNT, "the hotbar stays");
    helper.assertTrue(window(player).is(Items.SHULKER_BOX), "the box stays in its slot");
    expectOwned(helper, player, Items.DIRT, DIRT_COUNT);
    expectOwned(helper, player, Items.STONE, STONE_COUNT);
    helper.succeed();
  }

  /**
   * A menu showing the inventory twice records more takes than the inventory has slots: the click
   * is refused whole rather than putting in items it never takes.
   */
  @GameTest
  public void tooManyTakesRefuseTheClick(GameTestHelper helper) {
    Player player = helper.makeMockPlayer(GameType.SURVIVAL);
    Inventory inventory = player.getInventory();
    player.containerMenu =
        new ChestMenu(
            MenuType.GENERIC_9x3,
            CONTAINER_ID,
            inventory,
            new SimpleContainer(StorageKind.SHULKER_SLOTS),
            CHEST_ROWS) {
          {
            for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
              addSlot(new Slot(inventory, slot, 0, 0, Slot.Section.INVENTORY));
            }
          }
        };
    for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
      inventory.setItem(slot, new ItemStack(Items.DIRT));
    }
    inventory.setItem(BOX_INVENTORY_SLOT, ShulkerFixtures.box(new ItemStack(Items.DIRT)));
    int owned = ShulkerFixtures.countOwned(player, Items.DIRT);

    helper.assertFalse(
        click(player, PinnedAction.STACK_IN, 0, PinnedAction.PRIMARY_BUTTON), "refused");

    expectOwned(helper, player, Items.DIRT, owned);
    helper.assertTrue(
        ShulkerFixtures.countInBox(window(player), Items.DIRT) == 1, "the box is unchanged");
    helper.succeed();
  }

  /** Every new action in a row on one box and the inventory: the totals never move. */
  @GameTest
  public void aMixedSequenceNeverDuplicates(GameTestHelper helper) {
    Player player =
        playerWithWindow(
            helper, ShulkerFixtures.box(dirt(), new ItemStack(Items.STONE, STONE_COUNT), dirt()));
    player.getInventory().setItem(HOTBAR_SLOT, new ItemStack(Items.DIRT, NEARLY_FULL));
    player.getInventory().setItem(MAIN_SLOT, new ItemStack(Items.STONE, STONE_COUNT));
    player.containerMenu.setCarried(new ItemStack(Items.DIRT, CURSOR_DIRT));
    int dirt = 2 * DIRT_COUNT + NEARLY_FULL + CURSOR_DIRT;
    int stone = 2 * STONE_COUNT;

    record Step(PinnedAction action, int cell, int button, List<Integer> cells) {}
    List<Step> steps =
        List.of(
            new Step(PinnedAction.DISTRIBUTE, EMPTY_CELL, 0, List.of(EMPTY_CELL, EMPTY_CELL + 1)),
            new Step(PinnedAction.PICKUP_ALL, EMPTY_CELL, 0, List.of()),
            new Step(PinnedAction.DISTRIBUTE, EMPTY_CELL, 1, FOUR_CELLS),
            new Step(PinnedAction.PICKUP, FOURTH_CELL, 0, List.of()),
            new Step(PinnedAction.SORT, 0, 0, List.of()),
            new Step(PinnedAction.STACK_IN, 0, 0, List.of()),
            new Step(PinnedAction.QUICK_MOVE_ALL, FIRST_CELL, 0, List.of(FIRST_CELL)),
            new Step(PinnedAction.MOVE_ALL, 0, 1, List.of()),
            new Step(PinnedAction.MOVE_ALL, 0, 0, List.of()),
            new Step(PinnedAction.MOVE_ALL, 0, 1, List.of()),
            new Step(PinnedAction.SORT, 0, 0, List.of()));

    for (Step step : steps) {
      boolean passed = click(player, step.action(), step.cell(), step.button(), step.cells());
      int dirtNow = ShulkerFixtures.countOwned(player, Items.DIRT);
      int stoneNow = ShulkerFixtures.countOwned(player, Items.STONE);
      helper.assertTrue(passed, step + " must pass");
      helper.assertTrue(
          dirtNow == dirt && stoneNow == stone,
          step + " left " + dirtNow + " dirt and " + stoneNow + " stone");
    }
    helper.succeed();
  }

  /** Items of the item entities around {@code player}. */
  private static int dropped(GameTestHelper helper, Player player) {
    int count = 0;
    for (ItemEntity entity :
        helper
            .getLevel()
            .getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(DROP_REACH))) {
      count += entity.getItem().getCount();
    }
    return count;
  }

  private static boolean distribute(Player player, int type, List<Integer> cells) {
    return click(player, PinnedAction.DISTRIBUTE, cells.getFirst(), type, cells);
  }

  private static ItemStack dirt() {
    return new ItemStack(Items.DIRT, DIRT_COUNT);
  }

  private static void expectOwned(GameTestHelper helper, Player player, Item item, int count) {
    int owned = ShulkerFixtures.countOwned(player, item);
    helper.assertTrue(owned == count, "the player must own " + count + ", owns " + owned);
  }

  private static Player playerWithWindow(GameTestHelper helper, ItemStack windowItem) {
    Player player = helper.makeMockPlayer(GameType.SURVIVAL);
    openWindow(player, windowItem);
    return player;
  }

  private static void openWindow(Player player, ItemStack windowItem) {
    player.containerMenu =
        ChestMenu.threeRows(
            CONTAINER_ID, player.getInventory(), new SimpleContainer(StorageKind.SHULKER_SLOTS));
    player.getInventory().setItem(BOX_INVENTORY_SLOT, windowItem);
  }

  private static ItemStack window(Player player) {
    return player.getInventory().getItem(BOX_INVENTORY_SLOT);
  }

  private static List<ItemStack> windowSlots(Player player) {
    NonNullList<ItemStack> slots = NonNullList.withSize(StorageKind.SHULKER_SLOTS, ItemStack.EMPTY);
    window(player)
        .getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY)
        .copyInto(slots);
    return slots;
  }

  private static boolean stackedOnOther(Player player, int cell) {
    return click(player, PinnedAction.STACKED_ON_OTHER, cell, PinnedAction.SECONDARY_BUTTON);
  }

  private static boolean click(Player player, PinnedAction action, int cell, int button) {
    return click(player, action, cell, button, List.of());
  }

  private static boolean click(
      Player player, PinnedAction action, int cell, int button, List<Integer> cells) {
    return PinnedWindowClicks.apply(
        player,
        new PinnedWindowClickPayload(
            CONTAINER_ID,
            List.of(new PinnedWindowClickPayload.Level(BOX_MENU_SLOT, window(player).getItem())),
            action,
            cell,
            button,
            StorageGrid.NO_ITEM,
            cells),
        ServerPolicy.UNRESTRICTED);
  }
}
