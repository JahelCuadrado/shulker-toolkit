package com.einsteinmods.shulkertoolkit.gametest;

import com.einsteinmods.shulkertoolkit.core.CraftDepth;
import com.einsteinmods.shulkertoolkit.core.PickMode;
import com.einsteinmods.shulkertoolkit.core.PlayerPreferences;
import com.einsteinmods.shulkertoolkit.server.EnderChestSync;
import com.einsteinmods.shulkertoolkit.server.ServerPlayerSessions;
import com.einsteinmods.shulkertoolkit.transfer.StorageKind;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractCraftingMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.GameType;

/**
 * What crafting from boxes took goes back where it came from when vanilla empties the grid: {@code
 * ServerPlaceRecipe#clearGrid} (another recipe, the same one again, a ghost recipe) and {@code
 * AbstractContainerMenu#clearContainer} (closing the inventory or the crafting table). Every test
 * checks that no item is lost or copied. Players get fresh UUIDs; {@code
 * ServerPlayerSessions#start} is never called.
 */
public final class CraftLeftoversGameTest {
  private static final ResourceKey<Recipe<?>> CRAFTING_TABLE = recipe("crafting_table");

  /** Needs coal and a stick, which no test player has: placing it clears the grid. */
  private static final ResourceKey<Recipe<?>> TORCH = recipe("torch");

  private static final ResourceKey<Recipe<?>> RED_SHULKER_BOX = recipe("red_shulker_box");

  private static final int STORED_PLANKS = 64;
  private static final int GRID_SLOTS = 4;
  private static final int SECOND_PLACEMENT_PER_SLOT = 2;
  private static final int SECOND_PLACEMENT_PLANKS = SECOND_PLACEMENT_PER_SLOT * GRID_SLOTS;
  private static final int MAX_CRAFT_STORED_PLANKS = 50;
  private static final int MAX_CRAFT_PER_SLOT = 12;
  private static final int FULL_STACK = 64;
  private static final int BOX_SLOT = 9;
  private static final int ENDER_ITEM_SLOT = 10;
  private static final int OTHER_BOX_SLOT = 12;
  private static final int MOVED_BOX_SLOT = 20;
  private static final int DYE_SLOT = 0;
  private static final int ENDER_SLOT = 1;
  private static final int CRAFTING_MENU_ID = 1;
  private static final int CRAFTING_TABLE_FREE_SLOT = 8;
  private static final boolean SINGLE_CRAFT = false;
  private static final boolean MAX_CRAFT = true;

  @GameTest
  public void leftoversGoBackToTheirBoxWhenAnotherRecipeClearsTheGrid(GameTestHelper helper) {
    ServerPlayer player = CraftFromBoxesGameTest.player(helper, CraftDepth.SHALLOW);
    ItemStack box = CraftFromBoxesGameTest.planksBox();
    player.getInventory().setItem(BOX_SLOT, box);
    int before = total(player, Items.OAK_PLANKS);

    place(helper, player, CRAFTING_TABLE, SINGLE_CRAFT);
    place(helper, player, TORCH, SINGLE_CRAFT);

    assertInBox(helper, player, BOX_SLOT, STORED_PLANKS);
    assertNoLoose(helper, player, Items.OAK_PLANKS);
    assertConserved(helper, player, Items.OAK_PLANKS, before);
    helper.succeed();
  }

  @GameTest
  public void placingTheSameRecipeAgainKeepsLeftoversInTheBox(GameTestHelper helper) {
    ServerPlayer player = CraftFromBoxesGameTest.player(helper, CraftDepth.SHALLOW);
    player.getInventory().setItem(BOX_SLOT, CraftFromBoxesGameTest.planksBox());
    int before = total(player, Items.OAK_PLANKS);

    place(helper, player, CRAFTING_TABLE, SINGLE_CRAFT);
    place(helper, player, CRAFTING_TABLE, SINGLE_CRAFT);

    assertInBox(helper, player, BOX_SLOT, STORED_PLANKS - SECOND_PLACEMENT_PLANKS);
    assertNoLoose(helper, player, Items.OAK_PLANKS);
    assertConserved(helper, player, Items.OAK_PLANKS, before);
    helper.succeed();
  }

  @GameTest
  public void closingTheInventoryReturnsLeftoversToTheirBox(GameTestHelper helper) {
    ServerPlayer player = CraftFromBoxesGameTest.player(helper, CraftDepth.SHALLOW);
    player.getInventory().setItem(BOX_SLOT, CraftFromBoxesGameTest.planksBox());
    int before = total(player, Items.OAK_PLANKS);

    place(helper, player, CRAFTING_TABLE, SINGLE_CRAFT);
    player.doCloseContainer();

    assertInBox(helper, player, BOX_SLOT, STORED_PLANKS);
    assertNoLoose(helper, player, Items.OAK_PLANKS);
    assertConserved(helper, player, Items.OAK_PLANKS, before);
    helper.succeed();
  }

  /** Also: a stick put in the grid by hand goes back to the inventory, as vanilla. */
  @GameTest
  public void closingTheCraftingTableReturnsLeftoversToTheirBox(GameTestHelper helper) {
    ServerPlayer player = CraftFromBoxesGameTest.player(helper, CraftDepth.SHALLOW);
    player.getInventory().setItem(BOX_SLOT, CraftFromBoxesGameTest.planksBox());
    CraftingMenu table =
        new CraftingMenu(
            CRAFTING_MENU_ID,
            player.getInventory(),
            ContainerLevelAccess.create(
                helper.getLevel(), helper.absolutePos(ShulkerFixtures.TARGET)));
    player.containerMenu = table;
    int before = total(player, Items.OAK_PLANKS);

    place(helper, player, CRAFTING_TABLE, SINGLE_CRAFT);
    helper.assertTrue(
        gridCount(player, Items.OAK_PLANKS) == GRID_SLOTS, "the table grid holds the planks");
    table.getInputGridSlots().get(CRAFTING_TABLE_FREE_SLOT).set(new ItemStack(Items.STICK));
    player.doCloseContainer();

    assertInBox(helper, player, BOX_SLOT, STORED_PLANKS);
    assertNoLoose(helper, player, Items.OAK_PLANKS);
    assertConserved(helper, player, Items.OAK_PLANKS, before);
    helper.assertTrue(
        player.getInventory().countItem(Items.STICK) == 1
            && ShulkerFixtures.countInBox(player.getInventory().getItem(BOX_SLOT), Items.STICK)
                == 0,
        "the hand-placed stick goes back to the inventory, not to the box");
    helper.succeed();
  }

  @GameTest
  public void leftoversGoBackToABundleInTheInventory(GameTestHelper helper) {
    ServerPlayer player = CraftFromBoxesGameTest.player(helper, CraftDepth.SHALLOW);
    player.getInventory().setItem(BOX_SLOT, CraftFromBoxesGameTest.planksBundle());

    assertReturnsTo(
        helper,
        player,
        () -> player.getInventory().getItem(BOX_SLOT),
        "the inventory bundle",
        false);
    helper.succeed();
  }

  @GameTest
  public void leftoversGoBackToABundleInABox(GameTestHelper helper) {
    ServerPlayer player = CraftFromBoxesGameTest.player(helper, CraftDepth.DEEP);
    player
        .getInventory()
        .setItem(BOX_SLOT, ShulkerFixtures.box(CraftFromBoxesGameTest.planksBundle()));

    assertReturnsTo(
        helper,
        player,
        () -> player.getInventory().getItem(BOX_SLOT),
        "the bundle in the box",
        false);
    ItemStack bundle =
        player
            .getInventory()
            .getItem(BOX_SLOT)
            .getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY)
            .nonEmptyItemCopyStream()
            .findFirst()
            .orElse(ItemStack.EMPTY);
    helper.assertTrue(
        bundle.is(Items.BUNDLE)
            && ShulkerFixtures.countDeep(bundle, Items.OAK_PLANKS) == GRID_SLOTS,
        "the planks are inside the bundle, not loose in the box");
    helper.succeed();
  }

  @GameTest
  public void leftoversGoBackToALooseEnderChestSlot(GameTestHelper helper) {
    ServerPlayer player = CraftFromBoxesGameTest.player(helper, CraftDepth.DEEP);
    player.getInventory().setItem(ENDER_ITEM_SLOT, new ItemStack(Items.ENDER_CHEST));
    player
        .getEnderChestInventory()
        .setItem(ENDER_SLOT, new ItemStack(Items.OAK_PLANKS, GRID_SLOTS));

    assertReturnsTo(
        helper,
        player,
        () -> player.getEnderChestInventory().getItem(ENDER_SLOT),
        "its slot",
        true);
    helper.succeed();
  }

  @GameTest
  public void leftoversGoBackToABoxInTheEnderChest(GameTestHelper helper) {
    ServerPlayer player = CraftFromBoxesGameTest.player(helper, CraftDepth.DEEP);
    player.getInventory().setItem(ENDER_ITEM_SLOT, new ItemStack(Items.ENDER_CHEST));
    player
        .getEnderChestInventory()
        .setItem(ENDER_SLOT, ShulkerFixtures.box(new ItemStack(Items.OAK_PLANKS, GRID_SLOTS)));

    assertReturnsTo(
        helper,
        player,
        () -> player.getEnderChestInventory().getItem(ENDER_SLOT),
        "the ender chest box",
        true);
    helper.succeed();
  }

  @GameTest
  public void leftoversGoBackToABundleInAnEnderChestBox(GameTestHelper helper) {
    ServerPlayer player = CraftFromBoxesGameTest.player(helper, CraftDepth.DEEPEST);
    player.getInventory().setItem(ENDER_ITEM_SLOT, new ItemStack(Items.ENDER_CHEST));
    player
        .getEnderChestInventory()
        .setItem(ENDER_SLOT, ShulkerFixtures.box(CraftFromBoxesGameTest.planksBundle()));

    assertReturnsTo(
        helper,
        player,
        () -> player.getEnderChestInventory().getItem(ENDER_SLOT),
        "the bundle in the ender chest box",
        true);
    helper.succeed();
  }

  /**
   * The ender chest item is put away while the grid holds planks from an ender chest box: placing
   * the recipe again (which counted the grid) must not send them out of reach, or it would stop
   * half placed. They go to the inventory box instead and the whole recipe is placed.
   */
  @GameTest
  public void leftoversNeverGoToStorageOutOfReach(GameTestHelper helper) {
    ServerPlayer player = CraftFromBoxesGameTest.player(helper, CraftDepth.DEEP);
    player.getInventory().setItem(ENDER_ITEM_SLOT, new ItemStack(Items.ENDER_CHEST));
    ItemStack enderBox = CraftFromBoxesGameTest.planksBox();
    player.getEnderChestInventory().setItem(ENDER_SLOT, enderBox);

    place(helper, player, CRAFTING_TABLE, SINGLE_CRAFT);
    player.getInventory().setItem(ENDER_ITEM_SLOT, ItemStack.EMPTY);
    player
        .getInventory()
        .setItem(BOX_SLOT, ShulkerFixtures.box(new ItemStack(Items.OAK_PLANKS, GRID_SLOTS)));
    int before = total(player, Items.OAK_PLANKS);
    place(helper, player, CRAFTING_TABLE, SINGLE_CRAFT);

    helper.assertTrue(
        gridCount(player, Items.OAK_PLANKS) == SECOND_PLACEMENT_PLANKS,
        "the second placement is complete");
    for (Slot slot : gridSlots(player)) {
      helper.assertTrue(
          slot.getItem().getCount() == SECOND_PLACEMENT_PER_SLOT,
          "every grid slot holds " + SECOND_PLACEMENT_PER_SLOT + " planks");
    }
    helper.assertTrue(
        ShulkerFixtures.countInBox(enderBox, Items.OAK_PLANKS) == STORED_PLANKS - GRID_SLOTS,
        "nothing went back to the unreachable ender chest box");
    assertInBox(helper, player, BOX_SLOT, 0);
    assertNoLoose(helper, player, Items.OAK_PLANKS);
    assertConserved(helper, player, Items.OAK_PLANKS, before);
    helper.succeed();
  }

  /** The option turned off while the grid holds planks from a box: closing is vanilla. */
  @GameTest
  public void optionTurnedOffAfterPlacingReturnsLeftoversToTheInventory(GameTestHelper helper) {
    ServerPlayer player = CraftFromBoxesGameTest.player(helper, CraftDepth.SHALLOW);
    player.getInventory().setItem(BOX_SLOT, CraftFromBoxesGameTest.planksBox());
    int before = total(player, Items.OAK_PLANKS);

    place(helper, player, CRAFTING_TABLE, SINGLE_CRAFT);
    ServerPlayerSessions.updatePreferences(
        player.getUUID(),
        new PlayerPreferences(
            PickMode.DEFAULT, true, false, false, false, false, CraftDepth.SHALLOW));
    player.doCloseContainer();

    assertInBox(helper, player, BOX_SLOT, STORED_PLANKS - GRID_SLOTS);
    helper.assertTrue(
        loose(player, Items.OAK_PLANKS) == GRID_SLOTS, "the planks go back to the inventory");
    assertConserved(helper, player, Items.OAK_PLANKS, before);
    helper.succeed();
  }

  @GameTest
  public void aMovedBoxStillGetsItsLeftovers(GameTestHelper helper) {
    ServerPlayer player = CraftFromBoxesGameTest.player(helper, CraftDepth.SHALLOW);
    ItemStack box = CraftFromBoxesGameTest.planksBox();
    player.getInventory().setItem(BOX_SLOT, box);
    int before = total(player, Items.OAK_PLANKS);

    place(helper, player, CRAFTING_TABLE, SINGLE_CRAFT);
    player.getInventory().setItem(BOX_SLOT, ItemStack.EMPTY);
    player.getInventory().setItem(MOVED_BOX_SLOT, box);
    place(helper, player, TORCH, SINGLE_CRAFT);

    assertInBox(helper, player, MOVED_BOX_SLOT, STORED_PLANKS);
    assertNoLoose(helper, player, Items.OAK_PLANKS);
    assertConserved(helper, player, Items.OAK_PLANKS, before);
    helper.succeed();
  }

  @GameTest
  public void aRemovedBoxSendsLeftoversToAnotherBoxHoldingThem(GameTestHelper helper) {
    ServerPlayer player = CraftFromBoxesGameTest.player(helper, CraftDepth.SHALLOW);
    player
        .getInventory()
        .setItem(BOX_SLOT, ShulkerFixtures.box(new ItemStack(Items.OAK_PLANKS, GRID_SLOTS)));
    player
        .getInventory()
        .setItem(OTHER_BOX_SLOT, ShulkerFixtures.box(new ItemStack(Items.OAK_PLANKS, GRID_SLOTS)));
    int before = total(player, Items.OAK_PLANKS);

    place(helper, player, CRAFTING_TABLE, SINGLE_CRAFT);
    player.getInventory().setItem(BOX_SLOT, ItemStack.EMPTY);
    place(helper, player, TORCH, SINGLE_CRAFT);

    assertInBox(helper, player, OTHER_BOX_SLOT, 2 * GRID_SLOTS);
    assertNoLoose(helper, player, Items.OAK_PLANKS);
    assertConserved(helper, player, Items.OAK_PLANKS, before);
    helper.succeed();
  }

  @GameTest
  public void aFullBoxSendsLeftoversToABoxWithAnEmptySlot(GameTestHelper helper) {
    ServerPlayer player = CraftFromBoxesGameTest.player(helper, CraftDepth.SHALLOW);
    ItemStack box = ShulkerFixtures.box(new ItemStack(Items.OAK_PLANKS, GRID_SLOTS));
    player.getInventory().setItem(BOX_SLOT, box);
    player.getInventory().setItem(OTHER_BOX_SLOT, ShulkerFixtures.box());
    int before = total(player, Items.OAK_PLANKS);

    place(helper, player, CRAFTING_TABLE, SINGLE_CRAFT);
    fillWithStone(box);
    place(helper, player, TORCH, SINGLE_CRAFT);

    assertInBox(helper, player, OTHER_BOX_SLOT, GRID_SLOTS);
    assertInBox(helper, player, BOX_SLOT, 0);
    assertNoLoose(helper, player, Items.OAK_PLANKS);
    assertConserved(helper, player, Items.OAK_PLANKS, before);
    helper.succeed();
  }

  @GameTest
  public void withoutRoomInAnyBoxLeftoversGoToTheInventory(GameTestHelper helper) {
    ServerPlayer player = CraftFromBoxesGameTest.player(helper, CraftDepth.SHALLOW);
    ItemStack box = ShulkerFixtures.box(new ItemStack(Items.OAK_PLANKS, GRID_SLOTS));
    player.getInventory().setItem(BOX_SLOT, box);
    int before = total(player, Items.OAK_PLANKS);

    place(helper, player, CRAFTING_TABLE, SINGLE_CRAFT);
    fillWithStone(box);
    player.doCloseContainer();

    helper.assertTrue(
        loose(player, Items.OAK_PLANKS) == GRID_SLOTS, "the planks go back to the inventory");
    assertConserved(helper, player, Items.OAK_PLANKS, before);
    helper.succeed();
  }

  /**
   * A shulker box taken from a loose ender chest slot, whose slot is now taken: it goes back to the
   * inventory, never into the inventory's box (which has room). The box in the inventory is named,
   * so vanilla never uses it for the recipe ({@code Inventory#isUsableForCrafting}).
   */
  @GameTest
  public void aShulkerBoxIngredientNeverGoesIntoABox(GameTestHelper helper) {
    ServerPlayer player = CraftFromBoxesGameTest.player(helper, CraftDepth.DEEP);
    ItemStack namedBox = ShulkerFixtures.box();
    namedBox.set(DataComponents.CUSTOM_NAME, Component.literal("storage"));
    player.getInventory().setItem(BOX_SLOT, namedBox);
    player.getInventory().setItem(DYE_SLOT, new ItemStack(Items.DYE.pick(DyeColor.RED)));
    player.getInventory().setItem(ENDER_ITEM_SLOT, new ItemStack(Items.ENDER_CHEST));
    player.getEnderChestInventory().setItem(ENDER_SLOT, new ItemStack(Items.SHULKER_BOX));
    int before = total(player, Items.SHULKER_BOX);

    place(helper, player, RED_SHULKER_BOX, SINGLE_CRAFT);
    helper.assertTrue(
        gridCount(player, Items.SHULKER_BOX) == 1, "the ender chest box went to the grid");
    player.getEnderChestInventory().setItem(ENDER_SLOT, new ItemStack(Items.STONE, FULL_STACK));
    player.doCloseContainer();

    helper.assertTrue(
        ShulkerFixtures.countDeep(namedBox, Items.SHULKER_BOX) == 1,
        "no shulker box went into the named box");
    helper.assertTrue(
        player.getInventory().countItem(Items.SHULKER_BOX) == 2,
        "the ingredient box is loose in the inventory");
    assertConserved(helper, player, Items.SHULKER_BOX, before);
    helper.succeed();
  }

  @GameTest
  public void handPlacedPlanksGoBackToTheInventory(GameTestHelper helper) {
    ServerPlayer player = CraftFromBoxesGameTest.player(helper, CraftDepth.SHALLOW);
    player.getInventory().setItem(BOX_SLOT, CraftFromBoxesGameTest.planksBox());

    place(helper, player, CRAFTING_TABLE, SINGLE_CRAFT);
    gridSlots(player).getFirst().getItem().grow(1);
    int before = total(player, Items.OAK_PLANKS);
    place(helper, player, TORCH, SINGLE_CRAFT);

    assertInBox(helper, player, BOX_SLOT, STORED_PLANKS);
    helper.assertTrue(loose(player, Items.OAK_PLANKS) == 1, "the hand-placed plank is loose");
    assertConserved(helper, player, Items.OAK_PLANKS, before);
    helper.succeed();
  }

  /** Planks moved out of the grid by hand and back: the box no longer owns them. */
  @GameTest
  public void anEmptiedGridForgetsWhatCameFromBoxes(GameTestHelper helper) {
    ServerPlayer player = CraftFromBoxesGameTest.player(helper, CraftDepth.SHALLOW);
    player.getInventory().setItem(BOX_SLOT, CraftFromBoxesGameTest.planksBox());
    int before = total(player, Items.OAK_PLANKS);

    place(helper, player, CRAFTING_TABLE, SINGLE_CRAFT);
    List<ItemStack> taken = new ArrayList<>();
    for (Slot slot : gridSlots(player)) {
      taken.add(slot.getItem());
      slot.set(ItemStack.EMPTY);
    }
    for (int index = 0; index < taken.size(); index++) {
      gridSlots(player).get(index).set(taken.get(index));
    }
    player.doCloseContainer();

    assertInBox(helper, player, BOX_SLOT, STORED_PLANKS - GRID_SLOTS);
    helper.assertTrue(
        loose(player, Items.OAK_PLANKS) == GRID_SLOTS, "the planks go back to the inventory");
    assertConserved(helper, player, Items.OAK_PLANKS, before);
    helper.succeed();
  }

  @GameTest
  public void maxCraftThenOneCraftReturnsTheRestToTheBox(GameTestHelper helper) {
    ServerPlayer player = CraftFromBoxesGameTest.player(helper, CraftDepth.SHALLOW);
    player
        .getInventory()
        .setItem(
            BOX_SLOT,
            ShulkerFixtures.box(new ItemStack(Items.OAK_PLANKS, MAX_CRAFT_STORED_PLANKS)));

    place(helper, player, CRAFTING_TABLE, MAX_CRAFT);
    helper.assertTrue(
        gridCount(player, Items.OAK_PLANKS) == GRID_SLOTS * MAX_CRAFT_PER_SLOT,
        "max craft fills the grid");
    Slot result = player.inventoryMenu.getResultSlot();
    ItemStack crafted = result.remove(result.getItem().getCount());
    result.onTake(player, crafted);
    player.doCloseContainer();

    assertInBox(helper, player, BOX_SLOT, MAX_CRAFT_STORED_PLANKS - GRID_SLOTS);
    assertNoLoose(helper, player, Items.OAK_PLANKS);
    helper.succeed();
  }

  @GameTest
  public void optionOffLeavesTheGridVanilla(GameTestHelper helper) {
    ServerPlayer player =
        ShulkerFixtures.player(
            helper,
            GameType.SURVIVAL,
            new PlayerPreferences(
                PickMode.DEFAULT, true, false, false, false, false, CraftDepth.DEFAULT));
    assertHandPlacedPlanksAreVanilla(helper, player);
    helper.succeed();
  }

  @GameTest
  public void playerWithoutTheModLeavesTheGridVanilla(GameTestHelper helper) {
    assertHandPlacedPlanksAreVanilla(
        helper, ShulkerFixtures.playerWithoutMod(helper, GameType.SURVIVAL));
    helper.succeed();
  }

  /** A box holding planks and planks put in the grid by hand: closing puts them loose. */
  private static void assertHandPlacedPlanksAreVanilla(GameTestHelper helper, ServerPlayer player) {
    player.getInventory().setItem(BOX_SLOT, CraftFromBoxesGameTest.planksBox());
    for (Slot slot : gridSlots(player)) {
      slot.set(new ItemStack(Items.OAK_PLANKS));
    }
    int before = total(player, Items.OAK_PLANKS);

    place(helper, player, TORCH, SINGLE_CRAFT);

    assertInBox(helper, player, BOX_SLOT, STORED_PLANKS);
    helper.assertTrue(
        loose(player, Items.OAK_PLANKS) == GRID_SLOTS, "the planks go back to the inventory");
    assertConserved(helper, player, Items.OAK_PLANKS, before);
  }

  /**
   * Places the crafting table recipe from the container {@code holder} gives, clears the grid with
   * another recipe and checks the planks are back in it, none loose, none lost; for an ender chest
   * container, that the change is sent to the client.
   */
  private static void assertReturnsTo(
      GameTestHelper helper,
      ServerPlayer player,
      Supplier<ItemStack> holder,
      String where,
      boolean inEnderChest) {
    int before = total(player, Items.OAK_PLANKS);
    place(helper, player, CRAFTING_TABLE, SINGLE_CRAFT);
    helper.assertTrue(
        gridCount(player, Items.OAK_PLANKS) == GRID_SLOTS
            && ShulkerFixtures.countDeep(holder.get(), Items.OAK_PLANKS) == 0,
        "the planks went from " + where + " to the grid");
    EnderChestSync.sendContents(player);

    place(helper, player, TORCH, SINGLE_CRAFT);

    helper.assertTrue(
        ShulkerFixtures.countDeep(holder.get(), Items.OAK_PLANKS) == GRID_SLOTS,
        "the planks must be back in " + where);
    assertNoLoose(helper, player, Items.OAK_PLANKS);
    assertConserved(helper, player, Items.OAK_PLANKS, before);
    if (inEnderChest) {
      helper.assertTrue(
          EnderChestSync.hasPendingChange(player), "the ender chest change is sent to the client");
    }
  }

  private static void place(
      GameTestHelper helper, ServerPlayer player, ResourceKey<Recipe<?>> key, boolean useMax) {
    RecipeHolder<?> recipe =
        helper
            .getLevel()
            .recipeAccess()
            .byKey(key)
            .orElseThrow(() -> helper.assertionException(Component.literal(key + " missing")));
    menu(player)
        .handlePlacement(
            useMax, player.isCreative(), recipe, helper.getLevel(), player.getInventory());
  }

  private static AbstractCraftingMenu menu(ServerPlayer player) {
    return player.containerMenu instanceof AbstractCraftingMenu crafting
        ? crafting
        : player.inventoryMenu;
  }

  private static List<Slot> gridSlots(ServerPlayer player) {
    return menu(player).getInputGridSlots();
  }

  private static int gridCount(ServerPlayer player, Item item) {
    int count = 0;
    for (Slot slot : gridSlots(player)) {
      count += ShulkerFixtures.countDeep(slot.getItem(), item);
    }
    return count;
  }

  /** What the player owns plus what the open grid holds. */
  private static int total(ServerPlayer player, Item item) {
    return ShulkerFixtures.countOwned(player, item) + gridCount(player, item);
  }

  /** Loose stacks of {@code item} in the hotbar and main inventory. */
  private static int loose(ServerPlayer player, Item item) {
    int count = 0;
    for (ItemStack stack : player.getInventory().getNonEquipmentItems()) {
      if (stack.is(item)) {
        count += stack.getCount();
      }
    }
    return count;
  }

  private static void assertInBox(
      GameTestHelper helper, ServerPlayer player, int slot, int planks) {
    ItemStack box = player.getInventory().getItem(slot);
    int inBox = ShulkerFixtures.countInBox(box, Items.OAK_PLANKS);
    helper.assertTrue(
        inBox == planks, "the box in slot " + slot + " must hold " + planks + ", got " + inBox);
  }

  private static void assertNoLoose(GameTestHelper helper, ServerPlayer player, Item item) {
    helper.assertTrue(loose(player, item) == 0, "no loose " + item + " in the inventory");
  }

  private static void assertConserved(
      GameTestHelper helper, ServerPlayer player, Item item, int before) {
    int after = total(player, item);
    helper.assertTrue(after == before, before + " " + item + " became " + after);
  }

  /** Replaces the box's contents with 27 full stacks of stone. */
  private static void fillWithStone(ItemStack box) {
    List<ItemStack> stone = new ArrayList<>();
    for (int slot = 0; slot < StorageKind.SHULKER_SLOTS; slot++) {
      stone.add(new ItemStack(Items.STONE, FULL_STACK));
    }
    box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(stone));
  }

  private static ResourceKey<Recipe<?>> recipe(String name) {
    return ResourceKey.create(Registries.RECIPE, Identifier.withDefaultNamespace(name));
  }
}
