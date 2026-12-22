package com.einsteinmods.shulkertoolkit.gametest;

import com.einsteinmods.shulkertoolkit.core.CraftDepth;
import com.einsteinmods.shulkertoolkit.core.PickMode;
import com.einsteinmods.shulkertoolkit.core.PinnedAction;
import com.einsteinmods.shulkertoolkit.core.PlayerPreferences;
import com.einsteinmods.shulkertoolkit.core.ServerPolicy;
import com.einsteinmods.shulkertoolkit.network.PinnedWindowClickPayload;
import com.einsteinmods.shulkertoolkit.pick.ShulkerPick;
import com.einsteinmods.shulkertoolkit.server.EnderChestSync;
import com.einsteinmods.shulkertoolkit.server.ServerPlayerSessions;
import com.einsteinmods.shulkertoolkit.transfer.EnderPickRule;
import com.einsteinmods.shulkertoolkit.transfer.PinnedWindowClicks;
import com.einsteinmods.shulkertoolkit.transfer.StorageClicks;
import com.einsteinmods.shulkertoolkit.transfer.StorageKind;
import java.util.List;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.fabricmc.fabric.api.util.TriState;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.Tool;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;

/**
 * The rule that the carried ender chest needs a pickaxe with Silk Touch ({@link EnderPickRule}):
 * what counts as one, what is blocked without it, and the single wear of opening a window. The
 * player holds an ender chest with stone, planks and a shulker box, in a chest menu; messages are
 * applied by calling what their handlers call. Players get fresh UUIDs, and the forced policy goes
 * in through {@code ServerPlayerSessions#join}: {@code #start} is never called.
 */
public final class EnderPickRuleGameTest {
  private static final int CONTAINER_ID = 1;
  private static final int CHEST_SLOTS = 27;

  /** Inventory slots; in the menu, main inventory 9-35 follows the chest, then the hotbar. */
  private static final int ENDER_ITEM_SLOT = 9;

  private static final int BOX_ITEM_SLOT = 10;
  private static final int PICKAXE_SLOT = 20;
  private static final int LATER_SLOT = 21;
  private static final int HOTBAR_SLOT = 4;
  private static final int ENDER_MENU_SLOT = CHEST_SLOTS;
  private static final int BOX_MENU_SLOT = CHEST_SLOTS + 1;

  /** Ender chest slots. */
  private static final int STONE_SLOT = 0;

  private static final int PLANKS_SLOT = 1;
  private static final int INNER_BOX_SLOT = 2;
  private static final int EMPTY_ENDER_SLOT = 5;

  private static final int STONE_COUNT = 10;
  private static final int PLANKS_COUNT = 16;
  private static final int DIRT_COUNT = 13;
  private static final int CLICK_PAIRS = 5;
  private static final int COSTLY_DAMAGE = 3;

  /** The client's number of an opening. */
  private static final int OPENING = 7;

  private static final ResourceKey<Recipe<?>> CRAFTING_TABLE =
      ResourceKey.create(Registries.RECIPE, Identifier.withDefaultNamespace("crafting_table"));

  /** Every ender chest use on: its interactions, and crafting and picks at the deepest level. */
  private static final PlayerPreferences PREFERENCES =
      new PlayerPreferences(
          PickMode.FULL_STACK, true, true, true, false, false, true, CraftDepth.DEEPEST);

  private static final ServerPolicy FORCED =
      new ServerPolicy(true, true, true, true, true, true, true, true, true, true);

  @GameTest
  public void ruleOffNeedsAndWearsNothing(GameTestHelper helper) {
    ServerPlayer player = player(helper);
    ItemStack pickaxe = give(player, PICKAXE_SLOT, silkPickaxe(helper));

    EnderPickRule.openWindow(player, OPENING);
    assertEverythingWorks(helper, player);
    helper.assertTrue(pickaxe.getDamageValue() == 0, "nothing wears with the rule off");

    ServerPlayer without = player(helper);
    assertEverythingWorks(helper, without);
    helper.succeed();
  }

  @GameTest
  public void withoutAPickaxeNothingUsesTheEnderChest(GameTestHelper helper) {
    ServerPlayer player = player(helper);
    ServerPlayerSessions.updatePickaxeOption(player.getUUID(), true);

    EnderPickRule.openWindow(player, OPENING);
    assertNothingWorks(helper, player);
    helper.succeed();
  }

  @GameTest
  public void withAPickaxeEverythingWorksAndOnlyOpeningWears(GameTestHelper helper) {
    ServerPlayer player = player(helper);
    ServerPlayerSessions.updatePickaxeOption(player.getUUID(), true);
    ItemStack pickaxe = give(player, PICKAXE_SLOT, silkPickaxe(helper));

    assertDirectUsesWork(helper, player);
    helper.assertTrue(pickaxe.getDamageValue() == 0, "clicks, picks and crafting wear nothing");

    refill(player);
    EnderPickRule.openWindow(player, OPENING);
    helper.assertTrue(pickaxe.getDamageValue() == 1, "opening wears one point");
    for (int pair = 0; pair < CLICK_PAIRS; pair++) {
      helper.assertTrue(clickEnderWindow(player, STONE_SLOT), "take click " + pair);
      helper.assertTrue(clickEnderWindow(player, STONE_SLOT), "put click " + pair);
    }
    // What a menu switch or a repeated message would look like: the opening is already paid.
    openChest(player);
    EnderPickRule.openWindow(player, OPENING);
    helper.assertTrue(clickEnderWindow(player, STONE_SLOT), "a click after the switch");
    helper.assertTrue(
        pickaxe.getDamageValue() == 1, "still one point, got " + pickaxe.getDamageValue());
    helper.succeed();
  }

  @GameTest
  public void closingEndsTheOpeningAndReopeningWearsAgain(GameTestHelper helper) {
    ServerPlayer player = player(helper);
    ServerPlayerSessions.updatePickaxeOption(player.getUUID(), true);
    ItemStack pickaxe = give(player, PICKAXE_SLOT, silkPickaxe(helper));

    EnderPickRule.openWindow(player, OPENING);
    EnderPickRule.closeWindow(player);
    helper.assertFalse(clickEnderWindow(player, STONE_SLOT), "closed: the click is refused");
    EnderPickRule.openWindow(player, OPENING);
    helper.assertTrue(clickEnderWindow(player, STONE_SLOT), "opened again");
    helper.assertTrue(pickaxe.getDamageValue() == 2, "two openings, two points");
    helper.succeed();
  }

  @GameTest
  public void respawnAndLeavingForgetTheOpening(GameTestHelper helper) {
    ServerPlayer player = player(helper);
    ServerPlayerSessions.updatePickaxeOption(player.getUUID(), true);
    give(player, PICKAXE_SLOT, silkPickaxe(helper));

    EnderPickRule.openWindow(player, OPENING);
    helper.assertTrue(
        ServerPlayerSessions.enderWindowOpen(player.getUUID()), "the opening is remembered");
    ServerPlayerEvents.AFTER_RESPAWN.invoker().afterRespawn(player, player, false);
    helper.assertFalse(
        ServerPlayerSessions.enderWindowOpen(player.getUUID()), "respawn forgets the opening");

    EnderPickRule.openWindow(player, OPENING);
    ServerPlayerSessions.remove(player.getUUID());
    ServerPlayerSessions.join(player.getUUID(), false);
    helper.assertFalse(
        ServerPlayerSessions.enderWindowOpen(player.getUUID()), "leaving forgets the opening");
    helper.succeed();
  }

  /** In the main inventory, the hand and the offhand, whose break effects take different paths. */
  @GameTest
  public void theLastPointBreaksThePickaxeAndTheWindowStaysUsable(GameTestHelper helper) {
    for (int slot : new int[] {PICKAXE_SLOT, HOTBAR_SLOT, Inventory.SLOT_OFFHAND}) {
      ServerPlayer player = player(helper);
      ServerPlayerSessions.updatePickaxeOption(player.getUUID(), true);
      player.getInventory().setSelectedSlot(HOTBAR_SLOT);
      ItemStack pickaxe = give(player, slot, silkPickaxe(helper));
      pickaxe.setDamageValue(pickaxe.getMaxDamage() - 1);

      EnderPickRule.openWindow(player, OPENING);

      helper.assertTrue(
          player.getInventory().getItem(slot).isEmpty(), "the pickaxe breaks in slot " + slot);
      helper.assertTrue(
          clickEnderWindow(player, STONE_SLOT), "the window still works, slot " + slot);
      helper.assertTrue(
          directClick(player) == TriState.DEFAULT, "direct clicks need another pickaxe");
    }
    helper.succeed();
  }

  @GameTest
  public void onlyAPickaxeWithSilkTouchOutsideContainersCounts(GameTestHelper helper) {
    ServerPlayer player = player(helper);
    ServerPlayerSessions.updatePickaxeOption(player.getUUID(), true);
    ItemStack silkShovel = silkTouch(helper, new ItemStack(Items.DIAMOND_SHOVEL));
    for (ItemStack invalid :
        List.of(
            new ItemStack(Items.DIAMOND_PICKAXE),
            silkShovel,
            ShulkerFixtures.box(silkPickaxe(helper)))) {
      give(player, PICKAXE_SLOT, invalid);
      EnderPickRule.openWindow(player, OPENING);
      helper.assertFalse(clickEnderWindow(player, STONE_SLOT), invalid + " must not count");
      helper.assertTrue(directClick(player) == TriState.DEFAULT, invalid + " must not count");
    }
    give(player, PICKAXE_SLOT, ItemStack.EMPTY);
    player.getEnderChestInventory().setItem(EMPTY_ENDER_SLOT, silkPickaxe(helper));
    helper.assertFalse(EnderPickRule.allowsUse(player), "nor one inside the ender chest");
    helper.succeed();
  }

  @GameTest
  public void theFirstPickaxeWearsHotbarFirstOffhandLast(GameTestHelper helper) {
    ServerPlayer player = player(helper);
    give(player, HOTBAR_SLOT - 1, new ItemStack(Items.DIAMOND_PICKAXE));
    give(player, Inventory.SLOT_OFFHAND, silkPickaxe(helper));
    helper.assertTrue(
        EnderPickRule.pickaxeSlot(player) == Inventory.SLOT_OFFHAND, "the offhand counts");
    give(player, LATER_SLOT, silkPickaxe(helper));
    helper.assertTrue(EnderPickRule.pickaxeSlot(player) == LATER_SLOT, "inventory before offhand");
    give(player, PICKAXE_SLOT, silkPickaxe(helper));
    helper.assertTrue(EnderPickRule.pickaxeSlot(player) == PICKAXE_SLOT, "in slot order");
    give(player, HOTBAR_SLOT, silkPickaxe(helper));
    helper.assertTrue(EnderPickRule.pickaxeSlot(player) == HOTBAR_SLOT, "hotbar first");
    helper.succeed();
  }

  /** What mining one block costs is the item's own ({@code Tool#damagePerBlock}). */
  @GameTest
  public void openingWearsWhatMiningOneBlockCosts(GameTestHelper helper) {
    ServerPlayer player = player(helper);
    ServerPlayerSessions.updatePickaxeOption(player.getUUID(), true);
    ItemStack pickaxe = silkPickaxe(helper);
    pickaxe.set(DataComponents.TOOL, new Tool(List.of(), 1.0F, COSTLY_DAMAGE, true));
    give(player, PICKAXE_SLOT, pickaxe);

    EnderPickRule.openWindow(player, OPENING);

    helper.assertTrue(pickaxe.getDamageValue() == COSTLY_DAMAGE, "got " + pickaxe.getDamageValue());
    helper.succeed();
  }

  /** Such a pickaxe can come from a data pack or a command; mining with it would cost nothing. */
  @GameTest
  public void aPickaxeWithoutAToolComponentWearsOnePoint(GameTestHelper helper) {
    ServerPlayer player = player(helper);
    ServerPlayerSessions.updatePickaxeOption(player.getUUID(), true);
    ItemStack pickaxe = silkPickaxe(helper);
    pickaxe.remove(DataComponents.TOOL);
    give(player, PICKAXE_SLOT, pickaxe);

    EnderPickRule.openWindow(player, OPENING);

    helper.assertTrue(pickaxe.getDamageValue() == 1, "got " + pickaxe.getDamageValue());
    helper.succeed();
  }

  @GameTest
  public void spectatorsAndDeadPlayersPayNothingAndGetNoOpening(GameTestHelper helper) {
    ServerPlayer spectator = player(helper);
    spectator.setGameMode(GameType.SPECTATOR);
    ServerPlayer dead = player(helper);
    dead.setHealth(0.0F);
    for (ServerPlayer player : List.of(spectator, dead)) {
      ServerPlayerSessions.updatePickaxeOption(player.getUUID(), true);
      ItemStack pickaxe = give(player, PICKAXE_SLOT, silkPickaxe(helper));

      EnderPickRule.openWindow(player, OPENING);

      helper.assertTrue(pickaxe.getDamageValue() == 0, "nothing wears");
      helper.assertFalse(
          ServerPlayerSessions.enderWindowOpen(player.getUUID()), "and no opening is granted");
    }
    helper.succeed();
  }

  /**
   * The client predicted a click the server refuses (it saw a pickaxe the server no longer has): it
   * gets the ender chest again. A send clears the change waiting for the tick's end, which shows it
   * here: fake players have no mod channels.
   */
  @GameTest
  public void aRefusedDirectClickSendsTheEnderChestAgain(GameTestHelper helper) {
    ServerPlayer player = player(helper);
    ServerPlayerSessions.updatePickaxeOption(player.getUUID(), true);

    EnderChestSync.onChanged(player);
    directClick(player);
    helper.assertFalse(EnderChestSync.hasPendingChange(player), "refused by the rule: sent");

    EnderChestSync.onChanged(player);
    leftClick(player);
    helper.assertTrue(
        EnderChestSync.hasPendingChange(player), "a pickup edits nothing: not sent again");

    ServerPlayerSessions.updatePreferences(player.getUUID(), PlayerPreferences.DEFAULTS);
    directClick(player);
    helper.assertTrue(
        EnderChestSync.hasPendingChange(player), "interactions off: the client predicted nothing");
    EnderChestSync.sendContents(player);
    helper.succeed();
  }

  @GameTest
  public void theServerForcesTheRuleOnPlayersWithItOff(GameTestHelper helper) {
    ServerPlayer player = player(helper);
    ServerPlayerSessions.join(player.getUUID(), false, FORCED);
    ServerPlayerSessions.updatePreferences(player.getUUID(), PREFERENCES);
    ServerPlayerSessions.updatePickaxeOption(player.getUUID(), false);

    EnderPickRule.openWindow(player, OPENING);
    assertNothingWorks(helper, player);

    ItemStack pickaxe = give(player, PICKAXE_SLOT, silkPickaxe(helper));
    EnderPickRule.openWindow(player, OPENING);
    helper.assertTrue(clickEnderWindow(player, STONE_SLOT), "with a pickaxe the window works");
    helper.assertTrue(pickaxe.getDamageValue() == 1, "and opening it wore one point");
    helper.succeed();
  }

  @GameTest
  public void theHostIsNotForcedButMayChooseTheRule(GameTestHelper helper) {
    ServerPlayer host = player(helper);
    ServerPlayerSessions.join(host.getUUID(), true, FORCED);
    helper.assertFalse(EnderPickRule.isActive(host), "the server file never applies to the host");
    ServerPlayerSessions.updatePickaxeOption(host.getUUID(), true);
    helper.assertTrue(EnderPickRule.isActive(host), "the host's own option does");
    helper.succeed();
  }

  @GameTest
  public void clicksInAWindowThatWasNeverOpenedAreRefused(GameTestHelper helper) {
    ServerPlayer player = player(helper);
    ServerPlayerSessions.updatePickaxeOption(player.getUUID(), true);
    ItemStack pickaxe = give(player, PICKAXE_SLOT, silkPickaxe(helper));

    helper.assertFalse(clickEnderWindow(player, STONE_SLOT), "the ender window");
    helper.assertFalse(clickBoxInsideEnder(player), "a box window inside it");
    helper.assertTrue(player.containerMenu.getCarried().isEmpty(), "nothing on the cursor");
    helper.assertTrue(
        player.getEnderChestInventory().getItem(STONE_SLOT).getCount() == STONE_COUNT,
        "nothing left the ender chest");
    helper.assertTrue(pickaxe.getDamageValue() == 0, "a refused click wears nothing");

    EnderPickRule.openWindow(player, OPENING);
    helper.assertTrue(clickBoxInsideEnder(player), "the opening covers the box inside it");
    helper.succeed();
  }

  /**
   * The number a refusal names: always the last opening the client told, whatever became of it, so
   * the client can tell a refusal that arrives late from one of its newest opening.
   */
  @GameTest
  public void theServerKeepsTheNumberOfTheLastOpening(GameTestHelper helper) {
    ServerPlayer player = player(helper);
    ServerPlayerSessions.updatePickaxeOption(player.getUUID(), true);
    helper.assertTrue(ServerPlayerSessions.enderOpening(player.getUUID()) == 0, "none yet");

    EnderPickRule.openWindow(player, OPENING);
    helper.assertTrue(
        ServerPlayerSessions.enderOpening(player.getUUID()) == OPENING, "refused: no pickaxe");
    ItemStack pickaxe = give(player, PICKAXE_SLOT, silkPickaxe(helper));
    EnderPickRule.openWindow(player, OPENING + 1);
    EnderPickRule.closeWindow(player);
    helper.assertTrue(
        ServerPlayerSessions.enderOpening(player.getUUID()) == OPENING + 1, "closing keeps it");

    player.setGameMode(GameType.CREATIVE);
    EnderPickRule.openWindow(player, OPENING + 2);
    helper.assertTrue(
        ServerPlayerSessions.enderOpening(player.getUUID()) == OPENING + 2, "not paid, still told");
    helper.assertTrue(pickaxe.getDamageValue() == 1, "one opening paid");
    helper.succeed();
  }

  @GameTest
  public void shulkerBoxWindowsNeedAndWearNothing(GameTestHelper helper) {
    ServerPlayer player = player(helper);
    ServerPlayerSessions.updatePickaxeOption(player.getUUID(), true);
    helper.assertTrue(clickBoxWindow(player, PinnedAction.PICKUP), "without a pickaxe");
    helper.assertTrue(clickBoxWindow(player, PinnedAction.PICKUP), "and back");

    ItemStack pickaxe = give(player, PICKAXE_SLOT, silkPickaxe(helper));
    helper.assertTrue(clickBoxWindow(player, PinnedAction.PICKUP), "with one");
    helper.assertTrue(pickaxe.getDamageValue() == 0, "a shulker box wears nothing");
    helper.succeed();
  }

  /** An ender chest on the cursor over a box's window: needs the pickaxe, wears nothing. */
  @GameTest
  public void enderChestOnTheCursorOverAWindowNeedsThePickaxe(GameTestHelper helper) {
    ServerPlayer player = player(helper);
    ServerPlayerSessions.updatePickaxeOption(player.getUUID(), true);
    player.containerMenu.setCarried(new ItemStack(Items.ENDER_CHEST));

    helper.assertFalse(clickBoxWindow(player, PinnedAction.STACKED_ON_OTHER), "refused without");
    helper.assertTrue(
        ShulkerFixtures.countInBox(box(player), Items.DIRT) == DIRT_COUNT,
        "the box keeps its dirt");

    ItemStack pickaxe = give(player, PICKAXE_SLOT, silkPickaxe(helper));
    helper.assertTrue(clickBoxWindow(player, PinnedAction.STACKED_ON_OTHER), "works with one");
    helper.assertTrue(
        ShulkerFixtures.countDeep(player.getEnderChestInventory(), Items.DIRT) == 2 * DIRT_COUNT,
        "the dirt went into the ender chest");
    helper.assertTrue(pickaxe.getDamageValue() == 0, "and the pickaxe is not worn");
    helper.succeed();
  }

  @GameTest
  public void creativeNeedsAndWearsNothing(GameTestHelper helper) {
    ServerPlayer player = player(helper);
    ServerPlayerSessions.join(player.getUUID(), false, FORCED);
    ServerPlayerSessions.updatePreferences(player.getUUID(), PREFERENCES);
    player.setGameMode(GameType.CREATIVE);
    helper.assertTrue(clickEnderWindow(player, STONE_SLOT), "no opening needed");

    ItemStack pickaxe = give(player, PICKAXE_SLOT, silkPickaxe(helper));
    EnderPickRule.openWindow(player, OPENING);
    helper.assertTrue(pickaxe.getDamageValue() == 0, "nothing wears");

    player.setGameMode(GameType.SURVIVAL);
    helper.assertFalse(
        clickEnderWindow(player, STONE_SLOT), "back in survival that window was never paid");
    helper.succeed();
  }

  @GameTest
  public void turningTheRuleOnOrOffAppliesToOpenWindows(GameTestHelper helper) {
    ServerPlayer player = player(helper);
    ItemStack pickaxe = give(player, PICKAXE_SLOT, silkPickaxe(helper));
    helper.assertTrue(clickEnderWindow(player, STONE_SLOT), "rule off");

    ServerPlayerSessions.updatePickaxeOption(player.getUUID(), true);
    helper.assertFalse(clickEnderWindow(player, STONE_SLOT), "turned on: not paid, refused");
    EnderPickRule.openWindow(player, OPENING);
    helper.assertTrue(clickEnderWindow(player, STONE_SLOT), "opened under the rule");

    ServerPlayerSessions.updatePickaxeOption(player.getUUID(), false);
    EnderPickRule.closeWindow(player);
    helper.assertTrue(clickEnderWindow(player, STONE_SLOT), "turned off: free again");
    helper.assertTrue(pickaxe.getDamageValue() == 1, "one opening paid");
    helper.succeed();
  }

  private static void assertEverythingWorks(GameTestHelper helper, ServerPlayer player) {
    helper.assertTrue(clickEnderWindow(player, STONE_SLOT), "window: take");
    helper.assertTrue(clickEnderWindow(player, STONE_SLOT), "window: put back");
    assertDirectUsesWork(helper, player);
  }

  private static void assertDirectUsesWork(GameTestHelper helper, ServerPlayer player) {
    helper.assertTrue(directClick(player) == TriState.TRUE, "right click takes out");
    helper.assertFalse(player.containerMenu.getCarried().isEmpty(), "onto the cursor");
    refill(player);
    helper.assertTrue(pick(player).succeeded(), "pick block");
    refill(player);
    helper.assertTrue(takeOut(player).succeeded(), "take-out request");
    refill(player);
    placeCraftingTable(helper, player);
    helper.assertTrue(gridPlanks(player) > 0, "crafting from the ender chest");
    refill(player);
  }

  private static void assertNothingWorks(GameTestHelper helper, ServerPlayer player) {
    helper.assertFalse(clickEnderWindow(player, STONE_SLOT), "window");
    helper.assertTrue(directClick(player) == TriState.DEFAULT, "right click stays vanilla");
    helper.assertTrue(player.containerMenu.getCarried().isEmpty(), "nothing on the cursor");
    helper.assertFalse(pick(player).succeeded(), "pick block");
    helper.assertFalse(takeOut(player).succeeded(), "take-out request");
    placeCraftingTable(helper, player);
    helper.assertTrue(gridPlanks(player) == 0, "crafting");
    helper.assertTrue(
        ShulkerFixtures.countDeep(player.getEnderChestInventory(), Items.STONE) == STONE_COUNT
            && ShulkerFixtures.countDeep(player.getEnderChestInventory(), Items.OAK_PLANKS)
                == PLANKS_COUNT,
        "the ender chest keeps everything");
  }

  /** In survival, a chest open, carrying an ender chest item and a shulker box with dirt. */
  private static ServerPlayer player(GameTestHelper helper) {
    ServerPlayer player = ShulkerFixtures.player(helper, GameType.SURVIVAL, PREFERENCES);
    openChest(player);
    refill(player);
    player
        .getInventory()
        .setItem(BOX_ITEM_SLOT, ShulkerFixtures.box(new ItemStack(Items.DIRT, DIRT_COUNT)));
    return player;
  }

  private static void openChest(ServerPlayer player) {
    player.containerMenu =
        ChestMenu.threeRows(CONTAINER_ID, player.getInventory(), new SimpleContainer(CHEST_SLOTS));
  }

  /** Puts the ender chest item and contents back and clears what the last use moved out. */
  private static void refill(ServerPlayer player) {
    player.containerMenu.setCarried(ItemStack.EMPTY);
    for (Slot slot : player.inventoryMenu.getInputGridSlots()) {
      slot.set(ItemStack.EMPTY);
    }
    for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
      ItemStack stack = player.getInventory().getItem(slot);
      if (stack.is(Items.STONE) || stack.is(Items.OAK_PLANKS)) {
        player.getInventory().setItem(slot, ItemStack.EMPTY);
      }
    }
    player.getInventory().setItem(ENDER_ITEM_SLOT, new ItemStack(Items.ENDER_CHEST));
    SimpleContainer enderChest = player.getEnderChestInventory();
    enderChest.clearContent();
    enderChest.setItem(STONE_SLOT, new ItemStack(Items.STONE, STONE_COUNT));
    enderChest.setItem(PLANKS_SLOT, new ItemStack(Items.OAK_PLANKS, PLANKS_COUNT));
    enderChest.setItem(INNER_BOX_SLOT, ShulkerFixtures.box(new ItemStack(Items.DIRT, DIRT_COUNT)));
  }

  private static ItemStack give(ServerPlayer player, int slot, ItemStack stack) {
    player.getInventory().setItem(slot, stack);
    return stack;
  }

  private static ItemStack box(ServerPlayer player) {
    return player.getInventory().getItem(BOX_ITEM_SLOT);
  }

  static ItemStack silkPickaxe(GameTestHelper helper) {
    return silkTouch(helper, new ItemStack(Items.DIAMOND_PICKAXE));
  }

  private static ItemStack silkTouch(GameTestHelper helper, ItemStack stack) {
    stack.enchant(
        helper
            .getLevel()
            .registryAccess()
            .lookupOrThrow(Registries.ENCHANTMENT)
            .getOrThrow(Enchantments.SILK_TOUCH),
        1);
    return stack;
  }

  private static boolean clickEnderWindow(ServerPlayer player, int cell) {
    return click(player, PinnedAction.PICKUP, cell, level(ENDER_MENU_SLOT, Items.ENDER_CHEST));
  }

  private static boolean clickBoxInsideEnder(ServerPlayer player) {
    return click(
        player,
        PinnedAction.PICKUP,
        0,
        level(ENDER_MENU_SLOT, Items.ENDER_CHEST),
        level(INNER_BOX_SLOT, Items.SHULKER_BOX));
  }

  private static boolean clickBoxWindow(ServerPlayer player, PinnedAction action) {
    int button =
        action == PinnedAction.STACKED_ON_OTHER
            ? PinnedAction.SECONDARY_BUTTON
            : PinnedAction.PRIMARY_BUTTON;
    return PinnedWindowClicks.apply(
        player,
        new PinnedWindowClickPayload(
            CONTAINER_ID, List.of(level(BOX_MENU_SLOT, Items.SHULKER_BOX)), action, 0, button),
        ServerPolicy.UNRESTRICTED);
  }

  private static boolean click(
      ServerPlayer player,
      PinnedAction action,
      int cell,
      PinnedWindowClickPayload.Level... levels) {
    return PinnedWindowClicks.apply(
        player,
        new PinnedWindowClickPayload(
            CONTAINER_ID, List.of(levels), action, cell, PinnedAction.PRIMARY_BUTTON),
        ServerPolicy.UNRESTRICTED);
  }

  private static PinnedWindowClickPayload.Level level(int index, Item item) {
    return new PinnedWindowClickPayload.Level(index, item);
  }

  /** A right click with an empty cursor on the ender chest item. */
  private static TriState directClick(ServerPlayer player) {
    return click(player, ClickAction.SECONDARY);
  }

  /** A plain pickup of the ender chest item. */
  private static void leftClick(ServerPlayer player) {
    click(player, ClickAction.PRIMARY);
  }

  private static TriState click(ServerPlayer player, ClickAction action) {
    Slot slot = player.containerMenu.getSlot(ENDER_MENU_SLOT);
    return StorageClicks.decide(
        player.containerMenu,
        player,
        action,
        slot,
        slot.getItem(),
        ItemStack.EMPTY,
        null,
        StorageKind.ENDER_CHEST,
        true);
  }

  private static ShulkerPick.TakeOutResult pick(ServerPlayer player) {
    return ShulkerPick.pickIfAllowed(
        player, new ItemStack(Items.STONE), ServerPolicy.UNRESTRICTED, PREFERENCES);
  }

  private static ShulkerPick.TakeOutResult takeOut(ServerPlayer player) {
    return ShulkerPick.takeOutOnRequest(
        player, new ItemStack(Items.STONE), ServerPolicy.UNRESTRICTED, PREFERENCES);
  }

  /** The recipe book on the inventory's 2x2 grid, as {@code CraftFromBoxesGameTest}. */
  private static void placeCraftingTable(GameTestHelper helper, ServerPlayer player) {
    ChestMenu chest = (ChestMenu) player.containerMenu;
    player.containerMenu = player.inventoryMenu;
    RecipeHolder<?> recipe = helper.getLevel().recipeAccess().byKey(CRAFTING_TABLE).orElseThrow();
    player.inventoryMenu.handlePlacement(
        false, false, recipe, helper.getLevel(), player.getInventory());
    player.containerMenu = chest;
  }

  private static int gridPlanks(ServerPlayer player) {
    int planks = 0;
    for (Slot slot : player.inventoryMenu.getInputGridSlots()) {
      planks += slot.getItem().is(Items.OAK_PLANKS) ? slot.getItem().getCount() : 0;
    }
    return planks;
  }
}
