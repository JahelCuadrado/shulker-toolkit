package com.einsteinmods.shulkertoolkit.gametest;

import com.einsteinmods.shulkertoolkit.core.CraftDepth;
import com.einsteinmods.shulkertoolkit.core.PickMode;
import com.einsteinmods.shulkertoolkit.core.PlayerPreferences;
import com.einsteinmods.shulkertoolkit.pick.BoxContents;
import com.einsteinmods.shulkertoolkit.server.EnderChestSync;
import com.einsteinmods.shulkertoolkit.server.ServerPlayerSessions;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.HashedStack;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundSelectTradePacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerSynchronizer;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.inventory.RemoteSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.component.LodestoneTracker;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.GameType;

/**
 * Selecting a trade tops up the payment slots from boxes, and what is left goes back to them.
 * Trades are selected through vanilla {@code ServerGamePacketListenerImpl#handleSelectTrade}. Every
 * test checks that no item is lost or copied. Players get fresh UUIDs.
 */
public final class TradeFromBoxesGameTest {
  /** Trades every test merchant offers, by index. */
  private static final int SELL_IRON = 0;

  private static final int SELL_PAPER = 1;
  private static final int BUY_WITH_TWO_ITEMS = 2;
  private static final int SELL_PICKAXE = 3;
  private static final int SELL_COMPASS = 4;
  private static final int SELL_SWIFTNESS_POTION = 5;

  private static final int PAYMENT_SLOT = 0;
  private static final int SECOND_PAYMENT_SLOT = 1;
  private static final int RESULT_SLOT = 2;

  private static final int LAST_MENU_SLOT = 38;

  private static final int MENU_ID = 1;
  private static final int IRON_PRICE = 4;
  private static final int PAPER_PRICE = 24;
  private static final int EMERALD_PRICE = 5;
  private static final int BOOK_PRICE = 1;
  private static final int MAX_USES = 100;
  private static final int TRADE_XP = 1;
  private static final float PRICE_MULTIPLIER = 0.0F;

  private static final int FULL_STACK = 64;
  private static final int REST = 36;
  private static final int STORED = FULL_STACK + REST;
  private static final int LOOSE = 20;
  private static final int LOOSE_SLOT = 0;
  private static final int BOX_SLOT = 9;
  private static final int OTHER_BOX_SLOT = 12;
  private static final int ENDER_ITEM_SLOT = 10;
  private static final int ENDER_SLOT = 1;
  private static final int DAMAGE = 7;
  private static final String RENAMED = "Renamed";
  private static final double DROP_RANGE = 3.0;

  @GameTest
  public void storedItemsFillThePaymentSlot(GameTestHelper helper) {
    ServerPlayer player = CraftFromBoxesGameTest.player(helper, CraftDepth.SHALLOW);
    player.getInventory().setItem(BOX_SLOT, box(Items.IRON_INGOT));
    MerchantMenu menu = openVillager(helper, player);

    select(player, SELL_IRON);

    assertPayment(helper, menu, PAYMENT_SLOT, Items.IRON_INGOT, FULL_STACK);
    assertInBox(helper, player, BOX_SLOT, Items.IRON_INGOT, REST);
    helper.assertTrue(
        menu.getSlot(RESULT_SLOT).getItem().is(Items.EMERALD), "the trade is ready to take");
    assertTotal(helper, player, menu, Items.IRON_INGOT, STORED);
    helper.succeed();
  }

  @GameTest
  public void aWanderingTraderTakesStoredItemsToo(GameTestHelper helper) {
    ServerPlayer player = CraftFromBoxesGameTest.player(helper, CraftDepth.SHALLOW);
    player.getInventory().setItem(BOX_SLOT, box(Items.IRON_INGOT));
    MerchantMenu menu =
        open(player, helper.spawn(EntityTypes.WANDERING_TRADER, ShulkerFixtures.TARGET));

    select(player, SELL_IRON);

    assertPayment(helper, menu, PAYMENT_SLOT, Items.IRON_INGOT, FULL_STACK);
    assertInBox(helper, player, BOX_SLOT, Items.IRON_INGOT, REST);
    helper.succeed();
  }

  /** Loose items go first; on close the stored part goes back to the box and the loose part not. */
  @GameTest
  public void looseItemsGoFirstAndTheBoxTopsUp(GameTestHelper helper) {
    ServerPlayer player = CraftFromBoxesGameTest.player(helper, CraftDepth.SHALLOW);
    player.getInventory().setItem(LOOSE_SLOT, new ItemStack(Items.IRON_INGOT, LOOSE));
    player.getInventory().setItem(BOX_SLOT, box(Items.IRON_INGOT));
    MerchantMenu menu = openVillager(helper, player);

    select(player, SELL_IRON);

    assertPayment(helper, menu, PAYMENT_SLOT, Items.IRON_INGOT, FULL_STACK);
    assertLoose(helper, player, Items.IRON_INGOT, 0);
    assertInBox(helper, player, BOX_SLOT, Items.IRON_INGOT, STORED - (FULL_STACK - LOOSE));

    player.doCloseContainer();

    assertLoose(helper, player, Items.IRON_INGOT, LOOSE);
    assertInBox(helper, player, BOX_SLOT, Items.IRON_INGOT, STORED);
    helper.succeed();
  }

  @GameTest
  public void bothItemsOfATradeComeFromBoxes(GameTestHelper helper) {
    ServerPlayer player = CraftFromBoxesGameTest.player(helper, CraftDepth.SHALLOW);
    player.getInventory().setItem(BOX_SLOT, box(Items.EMERALD));
    player.getInventory().setItem(OTHER_BOX_SLOT, box(Items.BOOK));
    MerchantMenu menu = openVillager(helper, player);

    select(player, BUY_WITH_TWO_ITEMS);

    assertPayment(helper, menu, PAYMENT_SLOT, Items.EMERALD, FULL_STACK);
    assertPayment(helper, menu, SECOND_PAYMENT_SLOT, Items.BOOK, FULL_STACK);
    assertInBox(helper, player, BOX_SLOT, Items.EMERALD, REST);
    assertInBox(helper, player, OTHER_BOX_SLOT, Items.BOOK, REST);

    player.doCloseContainer();

    assertInBox(helper, player, BOX_SLOT, Items.EMERALD, STORED);
    assertInBox(helper, player, OTHER_BOX_SLOT, Items.BOOK, STORED);
    helper.succeed();
  }

  @GameTest
  public void theEnderChestCountsFromLevelTwo(GameTestHelper helper) {
    ServerPlayer player = CraftFromBoxesGameTest.player(helper, CraftDepth.DEEP);
    player.getInventory().setItem(ENDER_ITEM_SLOT, new ItemStack(Items.ENDER_CHEST));
    player
        .getEnderChestInventory()
        .setItem(ENDER_SLOT, new ItemStack(Items.IRON_INGOT, FULL_STACK));
    MerchantMenu menu = openVillager(helper, player);
    EnderChestSync.sendContents(player);

    select(player, SELL_IRON);

    assertPayment(helper, menu, PAYMENT_SLOT, Items.IRON_INGOT, FULL_STACK);
    helper.assertTrue(
        player.getEnderChestInventory().getItem(ENDER_SLOT).isEmpty(),
        "taken from the ender chest");
    helper.assertTrue(
        EnderChestSync.hasPendingChange(player), "the ender chest change is sent to the client");

    player.doCloseContainer();

    helper.assertTrue(
        player.getEnderChestInventory().getItem(ENDER_SLOT).getCount() == FULL_STACK,
        "the leftovers are back in the ender chest");
    assertLoose(helper, player, Items.IRON_INGOT, 0);
    helper.succeed();
  }

  @GameTest
  public void underThePickaxeRuleTheEnderChestPaysOnlyWithThePickaxe(GameTestHelper helper) {
    ServerPlayer player = CraftFromBoxesGameTest.player(helper, CraftDepth.DEEP);
    ServerPlayerSessions.updatePickaxeOption(player.getUUID(), true);
    player.getInventory().setItem(ENDER_ITEM_SLOT, new ItemStack(Items.ENDER_CHEST));
    player
        .getEnderChestInventory()
        .setItem(ENDER_SLOT, new ItemStack(Items.IRON_INGOT, FULL_STACK));
    MerchantMenu menu = openVillager(helper, player);

    select(player, SELL_IRON);

    assertNoPayment(helper, menu);
    helper.assertTrue(
        player.getEnderChestInventory().getItem(ENDER_SLOT).getCount() == FULL_STACK,
        "without a pickaxe the ender chest is untouched");

    ItemStack pickaxe = EnderPickRuleGameTest.silkPickaxe(helper);
    player.getInventory().setItem(OTHER_BOX_SLOT, pickaxe);
    select(player, SELL_IRON);

    assertPayment(helper, menu, PAYMENT_SLOT, Items.IRON_INGOT, FULL_STACK);
    helper.assertTrue(pickaxe.getDamageValue() == 0, "a trade wears nothing");
    helper.succeed();
  }

  @GameTest
  public void theEnderChestDoesNotCountInLevelOne(GameTestHelper helper) {
    ServerPlayer player = CraftFromBoxesGameTest.player(helper, CraftDepth.SHALLOW);
    player.getInventory().setItem(ENDER_ITEM_SLOT, new ItemStack(Items.ENDER_CHEST));
    player
        .getEnderChestInventory()
        .setItem(ENDER_SLOT, new ItemStack(Items.IRON_INGOT, FULL_STACK));
    MerchantMenu menu = openVillager(helper, player);

    select(player, SELL_IRON);

    assertNoPayment(helper, menu);
    helper.assertTrue(
        player.getEnderChestInventory().getItem(ENDER_SLOT).getCount() == FULL_STACK,
        "the ender chest is untouched");
    helper.succeed();
  }

  @GameTest
  public void anotherTradeReturnsLeftoversToTheirBox(GameTestHelper helper) {
    ServerPlayer player = CraftFromBoxesGameTest.player(helper, CraftDepth.SHALLOW);
    player.getInventory().setItem(BOX_SLOT, box(Items.IRON_INGOT));
    player.getInventory().setItem(OTHER_BOX_SLOT, box(Items.PAPER));
    MerchantMenu menu = openVillager(helper, player);

    select(player, SELL_IRON);
    select(player, SELL_PAPER);

    assertInBox(helper, player, BOX_SLOT, Items.IRON_INGOT, STORED);
    assertLoose(helper, player, Items.IRON_INGOT, 0);
    assertPayment(helper, menu, PAYMENT_SLOT, Items.PAPER, FULL_STACK);
    assertInBox(helper, player, OTHER_BOX_SLOT, Items.PAPER, REST);
    helper.succeed();
  }

  /**
   * A trade nothing can pay leaves no payment and no stale result behind. The first trade is the
   * one to check: with its index as the hint, vanilla looks for a result among all trades.
   */
  @GameTest
  public void aTradeThatCannotBePaidEmptiesPaymentAndResult(GameTestHelper helper) {
    ServerPlayer player = CraftFromBoxesGameTest.player(helper, CraftDepth.SHALLOW);
    player.getInventory().setItem(BOX_SLOT, box(Items.PAPER));
    MerchantMenu menu = openVillager(helper, player);

    select(player, SELL_PAPER);
    assertPayment(helper, menu, PAYMENT_SLOT, Items.PAPER, FULL_STACK);
    select(player, SELL_IRON);

    assertNoPayment(helper, menu);
    helper.assertTrue(menu.getSlot(RESULT_SLOT).getItem().isEmpty(), "no result without payment");
    assertInBox(helper, player, BOX_SLOT, Items.PAPER, STORED);
    helper.succeed();
  }

  @GameTest
  public void selectingTheSameTradeAgainKeepsTheTotals(GameTestHelper helper) {
    ServerPlayer player = CraftFromBoxesGameTest.player(helper, CraftDepth.SHALLOW);
    player.getInventory().setItem(LOOSE_SLOT, new ItemStack(Items.IRON_INGOT, LOOSE));
    player.getInventory().setItem(BOX_SLOT, box(Items.IRON_INGOT));
    MerchantMenu menu = openVillager(helper, player);

    select(player, SELL_IRON);
    select(player, SELL_IRON);

    assertPayment(helper, menu, PAYMENT_SLOT, Items.IRON_INGOT, FULL_STACK);
    assertInBox(helper, player, BOX_SLOT, Items.IRON_INGOT, STORED - (FULL_STACK - LOOSE));
    assertLoose(helper, player, Items.IRON_INGOT, 0);
    helper.succeed();
  }

  @GameTest
  public void aFullInventoryLosesNothing(GameTestHelper helper) {
    ServerPlayer player = CraftFromBoxesGameTest.player(helper, CraftDepth.SHALLOW);
    fillInventory(player);
    player.getInventory().setItem(BOX_SLOT, box(Items.IRON_INGOT));
    player.getInventory().setItem(OTHER_BOX_SLOT, box(Items.PAPER));
    MerchantMenu menu = openVillager(helper, player);

    select(player, SELL_IRON);
    assertPayment(helper, menu, PAYMENT_SLOT, Items.IRON_INGOT, FULL_STACK);
    select(player, SELL_PAPER);
    assertPayment(helper, menu, PAYMENT_SLOT, Items.PAPER, FULL_STACK);
    assertTotal(helper, player, menu, Items.IRON_INGOT, STORED);
    assertTotal(helper, player, menu, Items.PAPER, STORED);
    player.doCloseContainer();

    assertInBox(helper, player, BOX_SLOT, Items.IRON_INGOT, STORED);
    assertInBox(helper, player, OTHER_BOX_SLOT, Items.PAPER, STORED);
    helper.assertTrue(dropped(player, Items.IRON_INGOT) == 0, "no iron dropped");
    helper.assertTrue(dropped(player, Items.PAPER) == 0, "no paper dropped");
    helper.succeed();
  }

  /** The box is gone and nothing has room: vanilla drops the leftovers, all of them, once. */
  @GameTest
  public void aFullInventoryWithoutTheBoxDropsLeftoversAsVanilla(GameTestHelper helper) {
    ServerPlayer player = CraftFromBoxesGameTest.player(helper, CraftDepth.SHALLOW);
    fillInventory(player);
    player.getInventory().setItem(BOX_SLOT, box(Items.IRON_INGOT));
    openVillager(helper, player);

    select(player, SELL_IRON);
    player.getInventory().setItem(BOX_SLOT, new ItemStack(Items.COBBLESTONE, FULL_STACK));
    player.doCloseContainer();

    assertLoose(helper, player, Items.IRON_INGOT, 0);
    helper.assertTrue(
        dropped(player, Items.IRON_INGOT) == FULL_STACK, "the whole payment is dropped once");
    helper.succeed();
  }

  /** What a trade consumed never comes back. */
  @GameTest
  public void onlyWhatATradeLeftGoesBack(GameTestHelper helper) {
    ServerPlayer player = CraftFromBoxesGameTest.player(helper, CraftDepth.SHALLOW);
    player.getInventory().setItem(BOX_SLOT, box(Items.IRON_INGOT));
    MerchantMenu menu = openVillager(helper, player);

    select(player, SELL_IRON);
    menu.quickMoveStack(player, RESULT_SLOT);
    assertPayment(helper, menu, PAYMENT_SLOT, Items.IRON_INGOT, FULL_STACK - IRON_PRICE);
    player.doCloseContainer();

    assertInBox(helper, player, BOX_SLOT, Items.IRON_INGOT, STORED - IRON_PRICE);
    assertLoose(helper, player, Items.IRON_INGOT, 0);
    assertLoose(helper, player, Items.EMERALD, 1);
    helper.succeed();
  }

  /** Items added by hand to a partly spent payment are not taken for the spent ones. */
  @GameTest
  public void handPlacedItemsNeverReplaceConsumedOnes(GameTestHelper helper) {
    ServerPlayer player = CraftFromBoxesGameTest.player(helper, CraftDepth.SHALLOW);
    player.getInventory().setItem(BOX_SLOT, box(Items.IRON_INGOT));
    MerchantMenu menu = openVillager(helper, player);

    select(player, SELL_IRON);
    menu.quickMoveStack(player, RESULT_SLOT);
    menu.getSlot(PAYMENT_SLOT).safeInsert(new ItemStack(Items.IRON_INGOT, IRON_PRICE));
    assertPayment(helper, menu, PAYMENT_SLOT, Items.IRON_INGOT, FULL_STACK);
    player.doCloseContainer();

    assertInBox(helper, player, BOX_SLOT, Items.IRON_INGOT, STORED - IRON_PRICE);
    assertLoose(helper, player, Items.IRON_INGOT, IRON_PRICE);
    helper.succeed();
  }

  @GameTest
  public void handPlacedPaymentAfterEmptyingStaysVanilla(GameTestHelper helper) {
    ServerPlayer player = CraftFromBoxesGameTest.player(helper, CraftDepth.SHALLOW);
    player.getInventory().setItem(BOX_SLOT, box(Items.IRON_INGOT));
    MerchantMenu menu = openVillager(helper, player);

    select(player, SELL_IRON);
    ItemStack taken = menu.getSlot(PAYMENT_SLOT).remove(FULL_STACK);
    menu.getSlot(PAYMENT_SLOT).setByPlayer(taken);
    player.doCloseContainer();

    assertInBox(helper, player, BOX_SLOT, Items.IRON_INGOT, REST);
    assertLoose(helper, player, Items.IRON_INGOT, FULL_STACK);
    helper.succeed();
  }

  /** Special variants in earlier slots stay in the box; the plain item behind them is paid. */
  @GameTest
  public void specialVariantsStayInTheBox(GameTestHelper helper) {
    ServerPlayer player = CraftFromBoxesGameTest.player(helper, CraftDepth.SHALLOW);
    ItemStack plainPickaxe = new ItemStack(Items.IRON_PICKAXE);
    ItemStack plainCompass = new ItemStack(Items.COMPASS, LOOSE);
    List<ItemStack> special =
        List.of(enchantedPickaxe(helper), damagedPickaxe(), renamed(1), lodestoneCompass());
    List<ItemStack> stored = new ArrayList<>(special);
    stored.add(plainPickaxe);
    stored.add(plainCompass);
    player.getInventory().setItem(BOX_SLOT, ShulkerFixtures.box(stored.toArray(ItemStack[]::new)));
    MerchantMenu menu = openVillager(helper, player);

    select(player, SELL_PICKAXE);
    assertPaymentIs(helper, menu, plainPickaxe);
    select(player, SELL_COMPASS);
    assertPaymentIs(helper, menu, plainCompass);

    assertBoxStarts(helper, player, special);
    helper.succeed();
  }

  @GameTest
  public void onlySpecialVariantsStoredPayNothing(GameTestHelper helper) {
    ServerPlayer player = CraftFromBoxesGameTest.player(helper, CraftDepth.SHALLOW);
    List<ItemStack> special =
        List.of(
            enchantedPickaxe(helper), damagedPickaxe(), renamed(FULL_STACK), lodestoneCompass());
    player.getInventory().setItem(BOX_SLOT, ShulkerFixtures.box(special.toArray(ItemStack[]::new)));
    MerchantMenu menu = openVillager(helper, player);

    for (int trade : new int[] {SELL_PICKAXE, SELL_COMPASS, SELL_IRON}) {
      select(player, trade);
      assertNoPayment(helper, menu);
    }

    assertBoxStarts(helper, player, special);
    helper.succeed();
  }

  @GameTest
  public void aSmallSpecialStackDoesNotBlockTheTrade(GameTestHelper helper) {
    ServerPlayer player = CraftFromBoxesGameTest.player(helper, CraftDepth.SHALLOW);
    ItemStack iron = new ItemStack(Items.IRON_INGOT, FULL_STACK);
    player.getInventory().setItem(BOX_SLOT, ShulkerFixtures.box(renamed(1), iron));
    MerchantMenu menu = openVillager(helper, player);

    select(player, SELL_IRON);

    assertPaymentIs(helper, menu, iron);
    assertBoxStarts(helper, player, List.of(renamed(1)));
    helper.succeed();
  }

  /** A loose variant is vanilla's to use, and nothing plain can be added to it. */
  @GameTest
  public void aLooseSpecialVariantIsNotToppedUp(GameTestHelper helper) {
    ServerPlayer player = CraftFromBoxesGameTest.player(helper, CraftDepth.SHALLOW);
    player.getInventory().setItem(LOOSE_SLOT, renamed(LOOSE));
    player
        .getInventory()
        .setItem(
            BOX_SLOT,
            ShulkerFixtures.box(renamed(LOOSE), new ItemStack(Items.IRON_INGOT, FULL_STACK)));
    MerchantMenu menu = openVillager(helper, player);

    select(player, SELL_IRON);

    assertPaymentIs(helper, menu, renamed(LOOSE));
    assertInBox(helper, player, BOX_SLOT, Items.IRON_INGOT, LOOSE + FULL_STACK);
    helper.succeed();
  }

  /** A trade that asks for components is paid with exactly that item. */
  @GameTest
  public void aCostWithComponentsIsPaidWithExactlyThatItem(GameTestHelper helper) {
    ServerPlayer player = CraftFromBoxesGameTest.player(helper, CraftDepth.SHALLOW);
    ItemStack swiftness = PotionContents.createItemStack(Items.POTION, Potions.SWIFTNESS);
    ItemStack renamedSwiftness = swiftness.copy();
    renamedSwiftness.set(DataComponents.CUSTOM_NAME, Component.literal(RENAMED));
    List<ItemStack> others =
        List.of(PotionContents.createItemStack(Items.POTION, Potions.STRENGTH), renamedSwiftness);
    player
        .getInventory()
        .setItem(BOX_SLOT, ShulkerFixtures.box(others.getFirst(), others.getLast(), swiftness));
    MerchantMenu menu = openVillager(helper, player);

    select(player, SELL_SWIFTNESS_POTION);
    assertPaymentIs(helper, menu, swiftness);
    assertBoxStarts(helper, player, others);
    player.doCloseContainer();

    assertInBox(helper, player, BOX_SLOT, Items.POTION, others.size() + 1);
    assertLoose(helper, player, Items.POTION, 0);
    helper.succeed();
  }

  /**
   * A stored stack that spells out a default component (only commands or other mods write one) does
   * not equal the plain item, so it stays; plain items beside it are paid and return as usual.
   */
  @GameTest
  public void redundantDefaultComponentsStayInTheBox(GameTestHelper helper) {
    ServerPlayer player = CraftFromBoxesGameTest.player(helper, CraftDepth.SHALLOW);
    ItemStack iron = new ItemStack(Items.IRON_INGOT, FULL_STACK);
    ItemStack box = ShulkerFixtures.box(iron);
    List<Optional<ItemStackTemplate>> slots = new ArrayList<>();
    slots.add(
        Optional.of(
            new ItemStackTemplate(
                iron.typeHolder(),
                LOOSE,
                DataComponentPatch.builder()
                    .set(DataComponents.MAX_STACK_SIZE, FULL_STACK)
                    .build())));
    slots.add(Optional.of(ItemStackTemplate.fromNonEmptyStack(iron)));
    BoxContents.setSlots(box, slots);
    player.getInventory().setItem(BOX_SLOT, box);
    MerchantMenu menu = openVillager(helper, player);

    select(player, SELL_IRON);
    assertPayment(helper, menu, PAYMENT_SLOT, Items.IRON_INGOT, FULL_STACK);
    assertInBox(helper, player, BOX_SLOT, Items.IRON_INGOT, LOOSE);
    player.doCloseContainer();

    assertInBox(helper, player, BOX_SLOT, Items.IRON_INGOT, LOOSE + FULL_STACK);
    assertLoose(helper, player, Items.IRON_INGOT, 0);
    helper.succeed();
  }

  @GameTest
  public void optionOffIsVanilla(GameTestHelper helper) {
    assertVanilla(
        helper,
        ShulkerFixtures.player(
            helper,
            GameType.SURVIVAL,
            new PlayerPreferences(
                PickMode.DEFAULT, true, false, false, false, false, CraftDepth.DEEPEST)));
    helper.succeed();
  }

  /** Trading has its own option: crafting from boxes on does not pay trades. */
  @GameTest
  public void tradingOffIsVanillaWithCraftingOn(GameTestHelper helper) {
    ServerPlayer player = CraftFromBoxesGameTest.player(helper, CraftDepth.DEEPEST);
    ServerPlayerSessions.updateTradeOption(player.getUUID(), false);

    assertVanilla(helper, player);
    helper.succeed();
  }

  /** And crafting off leaves trades paying from boxes and giving leftovers back. */
  @GameTest
  public void tradingWorksWithCraftingOff(GameTestHelper helper) {
    ServerPlayer player =
        ShulkerFixtures.player(
            helper,
            GameType.SURVIVAL,
            new PlayerPreferences(
                PickMode.OFF, true, false, false, false, false, CraftDepth.SHALLOW));
    ServerPlayerSessions.updateTradeOption(player.getUUID(), true);
    player.getInventory().setItem(BOX_SLOT, box(Items.IRON_INGOT));
    MerchantMenu menu = openVillager(helper, player);

    select(player, SELL_IRON);
    assertPayment(helper, menu, PAYMENT_SLOT, Items.IRON_INGOT, FULL_STACK);
    player.doCloseContainer();

    assertLoose(helper, player, Items.IRON_INGOT, 0);
    helper.succeed();
  }

  @GameTest
  public void playerWithoutTheModIsVanilla(GameTestHelper helper) {
    assertVanilla(helper, ShulkerFixtures.playerWithoutMod(helper, GameType.SURVIVAL));
    helper.succeed();
  }

  /** Vanilla {@code MerchantMenu#removed} drops the payment of a dead player: so do leftovers. */
  @GameTest
  public void aDeadPlayerDropsThePaymentAsVanilla(GameTestHelper helper) {
    ServerPlayer player = CraftFromBoxesGameTest.player(helper, CraftDepth.SHALLOW);
    player.getInventory().setItem(BOX_SLOT, box(Items.IRON_INGOT));
    openVillager(helper, player);

    select(player, SELL_IRON);
    player.setHealth(0.0F);
    player.doCloseContainer();

    assertInBox(helper, player, BOX_SLOT, Items.IRON_INGOT, REST);
    helper.assertTrue(
        dropped(player, Items.IRON_INGOT) == FULL_STACK, "the whole payment is dropped");
    helper.succeed();
  }

  /**
   * The client runs vanilla {@code MerchantMenu#tryMoveItems} on its own copy first, so it moves
   * the old payment to an inventory slot the server never touches: the server must send that slot
   * too.
   */
  @GameTest
  public void theClientsPredictionIsCorrected(GameTestHelper helper) {
    ServerPlayer player = CraftFromBoxesGameTest.player(helper, CraftDepth.SHALLOW);
    player.getInventory().setItem(BOX_SLOT, box(Items.IRON_INGOT));
    MerchantMenu menu = openVillager(helper, player);
    ClientCopy client = new ClientCopy();
    menu.setSynchronizer(client);

    select(player, SELL_IRON);
    assertPayment(helper, menu, PAYMENT_SLOT, Items.IRON_INGOT, FULL_STACK);
    menu.broadcastChanges();
    client.slots.set(LAST_MENU_SLOT, client.slots.get(PAYMENT_SLOT));
    client.slots.set(PAYMENT_SLOT, ItemStack.EMPTY);
    select(player, SELL_PAPER);
    menu.broadcastChanges();

    for (int slot = 0; slot < menu.slots.size(); slot++) {
      helper.assertTrue(
          ItemStack.matches(client.slots.get(slot), menu.getSlot(slot).getItem()),
          "the client shows " + client.slots.get(slot) + " in slot " + slot);
    }
    helper.succeed();
  }

  /** The slots a client shows: what the server sent, over whatever the client predicted. */
  private static final class ClientCopy implements ContainerSynchronizer {
    private final List<ItemStack> slots = new ArrayList<>();

    @Override
    public void sendInitialData(
        AbstractContainerMenu container,
        List<ItemStack> slotItems,
        ItemStack carried,
        int[] dataSlots) {
      slots.clear();
      slots.addAll(slotItems);
    }

    @Override
    public void sendSlotChange(
        AbstractContainerMenu container, int slotIndex, ItemStack itemStack) {
      slots.set(slotIndex, itemStack);
    }

    @Override
    public void sendCarriedChange(AbstractContainerMenu container, ItemStack itemStack) {}

    @Override
    public void sendDataChange(AbstractContainerMenu container, int id, int value) {}

    @Override
    public RemoteSlot createSlot() {
      return new SentSlot();
    }
  }

  /** What the server last sent for one slot. */
  private static final class SentSlot implements RemoteSlot {
    private ItemStack sent = ItemStack.EMPTY;

    @Override
    public void force(ItemStack outgoing) {
      sent = outgoing.copy();
    }

    @Override
    public void receive(HashedStack incoming) {}

    @Override
    public boolean matches(ItemStack local) {
      return ItemStack.matches(sent, local);
    }
  }

  /** Only the loose iron is used and it goes back to the inventory; the box never changes. */
  private static void assertVanilla(GameTestHelper helper, ServerPlayer player) {
    player.getInventory().setItem(LOOSE_SLOT, new ItemStack(Items.IRON_INGOT, LOOSE));
    player.getInventory().setItem(BOX_SLOT, box(Items.IRON_INGOT));
    MerchantMenu menu = openVillager(helper, player);

    select(player, SELL_IRON);
    assertPayment(helper, menu, PAYMENT_SLOT, Items.IRON_INGOT, LOOSE);
    assertInBox(helper, player, BOX_SLOT, Items.IRON_INGOT, STORED);
    player.doCloseContainer();

    assertLoose(helper, player, Items.IRON_INGOT, LOOSE);
    assertInBox(helper, player, BOX_SLOT, Items.IRON_INGOT, STORED);
  }

  private static MerchantMenu openVillager(GameTestHelper helper, ServerPlayer player) {
    return open(player, helper.spawn(EntityTypes.VILLAGER, ShulkerFixtures.TARGET));
  }

  private static MerchantMenu open(ServerPlayer player, AbstractVillager merchant) {
    List<MerchantOffer> offers = merchant.getOffers();
    offers.clear();
    offers.add(offer(new ItemCost(Items.IRON_INGOT, IRON_PRICE), Optional.empty()));
    offers.add(offer(new ItemCost(Items.PAPER, PAPER_PRICE), Optional.empty()));
    offers.add(
        offer(
            new ItemCost(Items.EMERALD, EMERALD_PRICE),
            Optional.of(new ItemCost(Items.BOOK, BOOK_PRICE))));
    offers.add(offer(new ItemCost(Items.IRON_PICKAXE), Optional.empty()));
    offers.add(offer(new ItemCost(Items.COMPASS), Optional.empty()));
    offers.add(
        offer(
            new ItemCost(Items.POTION)
                .withComponents(
                    components ->
                        components.expect(
                            DataComponents.POTION_CONTENTS, new PotionContents(Potions.SWIFTNESS))),
            Optional.empty()));
    merchant.setTradingPlayer(player);
    MerchantMenu menu = new MerchantMenu(MENU_ID, player.getInventory(), merchant);
    player.containerMenu = menu;
    return menu;
  }

  private static MerchantOffer offer(ItemCost cost, Optional<ItemCost> secondCost) {
    return new MerchantOffer(
        cost, secondCost, new ItemStack(Items.EMERALD), MAX_USES, TRADE_XP, PRICE_MULTIPLIER);
  }

  private static void select(ServerPlayer player, int trade) {
    player.connection.handleSelectTrade(new ServerboundSelectTradePacket(trade));
  }

  private static ItemStack box(Item item) {
    return ShulkerFixtures.box(new ItemStack(item, FULL_STACK), new ItemStack(item, REST));
  }

  private static ItemStack renamed(int count) {
    ItemStack iron = new ItemStack(Items.IRON_INGOT, count);
    iron.set(DataComponents.CUSTOM_NAME, Component.literal(RENAMED));
    return iron;
  }

  private static ItemStack damagedPickaxe() {
    ItemStack pickaxe = new ItemStack(Items.IRON_PICKAXE);
    pickaxe.setDamageValue(DAMAGE);
    return pickaxe;
  }

  private static ItemStack enchantedPickaxe(GameTestHelper helper) {
    ItemStack pickaxe = new ItemStack(Items.IRON_PICKAXE);
    pickaxe.enchant(
        helper
            .getLevel()
            .registryAccess()
            .lookupOrThrow(Registries.ENCHANTMENT)
            .getOrThrow(Enchantments.EFFICIENCY),
        1);
    return pickaxe;
  }

  private static ItemStack lodestoneCompass() {
    ItemStack compass = new ItemStack(Items.COMPASS);
    compass.set(DataComponents.LODESTONE_TRACKER, new LodestoneTracker(Optional.empty(), true));
    return compass;
  }

  private static void fillInventory(ServerPlayer player) {
    for (int slot = 0; slot < player.getInventory().getNonEquipmentItems().size(); slot++) {
      player.getInventory().setItem(slot, new ItemStack(Items.COBBLESTONE, FULL_STACK));
    }
  }

  private static int dropped(ServerPlayer player, Item item) {
    int count = 0;
    for (ItemEntity entity :
        player
            .level()
            .getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(DROP_RANGE))) {
      count += ShulkerFixtures.countDeep(entity.getItem(), item);
    }
    return count;
  }

  private static void assertPayment(
      GameTestHelper helper, MerchantMenu menu, int slot, Item item, int count) {
    ItemStack payment = menu.getSlot(slot).getItem();
    helper.assertTrue(
        payment.is(item) && payment.getCount() == count,
        "payment slot " + slot + " must hold " + count + " " + item + ", got " + payment);
  }

  /** The first payment slot holds exactly {@code expected}, components and count included. */
  private static void assertPaymentIs(
      GameTestHelper helper, MerchantMenu menu, ItemStack expected) {
    ItemStack payment = menu.getSlot(PAYMENT_SLOT).getItem();
    helper.assertTrue(
        ItemStack.matches(payment, expected),
        "the payment must be "
            + expected
            + " "
            + expected.getComponentsPatch()
            + ", got "
            + payment
            + " "
            + payment.getComponentsPatch());
  }

  /** The box in {@link #BOX_SLOT} still holds {@code expected} in its first slots. */
  private static void assertBoxStarts(
      GameTestHelper helper, ServerPlayer player, List<ItemStack> expected) {
    List<ItemStack> stored =
        player
            .getInventory()
            .getItem(BOX_SLOT)
            .getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY)
            .nonEmptyItemCopyStream()
            .toList();
    for (int slot = 0; slot < expected.size(); slot++) {
      helper.assertTrue(
          slot < stored.size() && ItemStack.matches(stored.get(slot), expected.get(slot)),
          expected.get(slot) + " must stay in box slot " + slot + ", got " + stored);
    }
  }

  private static void assertNoPayment(GameTestHelper helper, MerchantMenu menu) {
    helper.assertTrue(
        menu.getSlot(PAYMENT_SLOT).getItem().isEmpty()
            && menu.getSlot(SECOND_PAYMENT_SLOT).getItem().isEmpty(),
        "the payment slots must be empty");
  }

  private static void assertInBox(
      GameTestHelper helper, ServerPlayer player, int slot, Item item, int count) {
    int inBox = ShulkerFixtures.countInBox(player.getInventory().getItem(slot), item);
    helper.assertTrue(
        inBox == count, "the box in slot " + slot + " must hold " + count + ", got " + inBox);
  }

  private static void assertLoose(
      GameTestHelper helper, ServerPlayer player, Item item, int count) {
    int loose = player.getInventory().countItem(item);
    helper.assertTrue(loose == count, count + " loose " + item + " expected, got " + loose);
  }

  /** What the player owns plus the payment slots. */
  private static void assertTotal(
      GameTestHelper helper, ServerPlayer player, MerchantMenu menu, Item item, int expected) {
    int total =
        ShulkerFixtures.countOwned(player, item)
            + ShulkerFixtures.countDeep(menu.getSlot(PAYMENT_SLOT).getItem(), item)
            + ShulkerFixtures.countDeep(menu.getSlot(SECOND_PAYMENT_SLOT).getItem(), item);
    helper.assertTrue(total == expected, expected + " " + item + " became " + total);
  }
}
