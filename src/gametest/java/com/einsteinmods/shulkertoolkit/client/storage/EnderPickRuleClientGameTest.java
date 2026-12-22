package com.einsteinmods.shulkertoolkit.client.storage;

import com.einsteinmods.shulkertoolkit.client.ClientShulkerState;
import com.einsteinmods.shulkertoolkit.client.ShulkerToolkitClient;
import com.einsteinmods.shulkertoolkit.client.compat.litematica.MaterialListCounts;
import com.einsteinmods.shulkertoolkit.client.config.ClientPreferences;
import com.einsteinmods.shulkertoolkit.client.mixin.AbstractContainerScreenAccessor;
import com.einsteinmods.shulkertoolkit.core.CraftDepth;
import com.einsteinmods.shulkertoolkit.core.PinnedLayout;
import com.einsteinmods.shulkertoolkit.server.ServerPlayerSessions;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import java.util.List;
import java.util.function.Function;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;

/**
 * The pickaxe rule on the real client and integrated server: without a pickaxe the ender window
 * does not open and the notice shows; with one it opens and wears one point, once, through clicks,
 * a menu switch and the windows of boxes inside it; it survives the pickaxe breaking; closing the
 * last window ends the opening on the server; an opening the server refuses closes, a refusal of an
 * older one does not; a window opened while the rule was off pays on its first use. Looking and
 * shulker box windows stay free.
 *
 * <p>Runs muted, at 30 FPS, in a 640 x 360 window at GUI scale 1 (see {@code build.gradle}).
 */
public final class EnderPickRuleClientGameTest implements FabricClientGameTest {
  private static final int ENDER_ITEM_SLOT = 9;
  private static final int BOX_ITEM_SLOT = 12;
  private static final int PICKAXE_SLOT = 20;
  private static final int DIAMOND_CELL = 0;
  private static final int BOX_CELL = 1;
  private static final int EMPTY_CELL = 2;
  private static final int DIAMONDS = 5;

  /** The diamonds and the box. */
  private static final int ENDER_STACKS = 2;

  private static final int HALF_SLOT = 8;

  /** A right click as menu clicks number it, not as the mouse does. */
  private static final int MENU_SECONDARY_BUTTON = 1;

  private static final int SERVER_TIMEOUT_TICKS = 40;

  /** Enough for a message to reach the server and its answer to come back. */
  private static final int ROUND_TRIP_TICKS = 5;

  private static final int WINDOW_TITLE_Y = 8;

  @Override
  public void runTest(ClientGameTestContext context) {
    ClientShulkerState state = ShulkerToolkitClient.state();
    ClientPreferences original = context.computeOnClient(mc -> state.preferences());
    try (TestSingleplayerContext world = context.worldBuilder().create()) {
      world.getConnection().waitForChunksRender();
      TestServerContext server = world.getServer();
      server.runOnServer(minecraftServer -> player(minecraftServer).setGameMode(GameType.SURVIVAL));
      context.runOnClient(mc -> state.update(pickaxeRule(original, true)));
      context.waitTicks(ROUND_TRIP_TICKS);

      withoutAPickaxeTheNoticeShows(context, server);
      openingWearsOnceAcrossClicksAndScreens(context, server);
      theOpeningLastsUntilItsLastWindow(context, server);
      theWindowSurvivesThePickaxe(context, server);
      aRefusedOpeningCloses(context, server);
      aLateRefusalLeavesTheNewOpening(context, server);
      aRefusedRightClickRestoresTheEnderChest(context, server);
      aShulkerBoxWindowWearsNothing(context, server);
      lookingNeedsNoPickaxeAndCountingDoes(context, server);
      anOffhandPickaxeBreakingCountsAsAnInventoryChange(context, server);
      turningTheRuleOnPaysTheOpenWindowOnUse(context, server, state, original);
      turningTheRuleOnWithoutAPickaxeClosesIt(context, server, state, original);
    } finally {
      context.runOnClient(mc -> state.update(original));
    }
  }

  private static void withoutAPickaxeTheNoticeShows(
      ClientGameTestContext context, TestServerContext server) {
    openInventory(context, server, ItemStack.EMPTY);
    middleClickEnderChest(context);
    expect(context.computeOnClient(mc -> PinnedWindows.isPickaxeNoticeShown()), "the notice shows");
    expect(!context.computeOnClient(EnderPickRuleClientGameTest::enderPinned), "no window opens");
    context.takeScreenshot("ender-chest-needs-pickaxe");
    close(context, server);
  }

  private static void openingWearsOnceAcrossClicksAndScreens(
      ClientGameTestContext context, TestServerContext server) {
    openInventory(context, server, silkPickaxe(server, 0));
    middleClickEnderChest(context);
    expect(context.computeOnClient(EnderPickRuleClientGameTest::enderPinned), "the window opens");
    server.waitFor(
        minecraftServer -> pickaxe(minecraftServer).getDamageValue() == 1, SERVER_TIMEOUT_TICKS);

    moveDiamonds(context, server, DIAMOND_CELL, EMPTY_CELL);

    openCraftingTable(context, server);
    expect(context.computeOnClient(EnderPickRuleClientGameTest::enderPinned), "the window follows");
    moveDiamonds(context, server, EMPTY_CELL, DIAMOND_CELL);
    expect(
        server.computeOnServer(minecraftServer -> pickaxe(minecraftServer).getDamageValue()) == 1,
        "clicks and the switch wear nothing more");

    close(context, server);
    server.waitFor(minecraftServer -> !openOnServer(minecraftServer), SERVER_TIMEOUT_TICKS);
  }

  /** The ender window closes, the window of a box inside it stays: still the same opening. */
  private static void theOpeningLastsUntilItsLastWindow(
      ClientGameTestContext context, TestServerContext server) {
    openInventory(context, server, silkPickaxe(server, 0));
    middleClickEnderChest(context);
    press(context, mc -> cellCentre(mc, BOX_CELL), InputConstants.MOUSE_BUTTON_MIDDLE);
    middleClickEnderChest(context);
    context.waitTicks(ROUND_TRIP_TICKS);
    expect(!context.computeOnClient(EnderPickRuleClientGameTest::enderPinned), "ender closed");
    expect(
        server.computeOnServer(EnderPickRuleClientGameTest::openOnServer),
        "the box inside it keeps the opening");

    // The box's window is now the first one: its title closes it.
    press(context, EnderPickRuleClientGameTest::titleOfFirst, InputConstants.MOUSE_BUTTON_MIDDLE);
    server.waitFor(minecraftServer -> !openOnServer(minecraftServer), SERVER_TIMEOUT_TICKS);
    expect(
        server.computeOnServer(minecraftServer -> pickaxe(minecraftServer).getDamageValue()) == 1,
        "one opening for both windows");
    close(context, server);
  }

  private static void theWindowSurvivesThePickaxe(
      ClientGameTestContext context, TestServerContext server) {
    openInventory(context, server, silkPickaxe(server, 1));
    middleClickEnderChest(context);
    server.waitFor(minecraftServer -> pickaxe(minecraftServer).isEmpty(), SERVER_TIMEOUT_TICKS);
    context.waitTicks(ROUND_TRIP_TICKS);
    expect(context.computeOnClient(EnderPickRuleClientGameTest::enderPinned), "it stays open");
    moveDiamonds(context, server, DIAMOND_CELL, EMPTY_CELL);
    close(context, server);
  }

  /** The client believes in a pickaxe the server does not have. */
  private static void aRefusedOpeningCloses(
      ClientGameTestContext context, TestServerContext server) {
    ItemStack pickaxe = silkPickaxe(server, 0);
    openInventory(context, server, ItemStack.EMPTY);
    context.runOnClient(mc -> mc.player.getInventory().setItem(PICKAXE_SLOT, pickaxe));
    middleClickEnderChest(context);
    context.waitTicks(ROUND_TRIP_TICKS);
    expect(!context.computeOnClient(EnderPickRuleClientGameTest::enderPinned), "refused: closed");
    expect(context.computeOnClient(mc -> PinnedWindows.isPickaxeNoticeShown()), "and it says why");
    context.runOnClient(mc -> mc.player.getInventory().setItem(PICKAXE_SLOT, ItemStack.EMPTY));
    close(context, server);
  }

  /** A refusal of an older opening arrives after the player opened again, and paid. */
  private static void aLateRefusalLeavesTheNewOpening(
      ClientGameTestContext context, TestServerContext server) {
    openInventory(context, server, silkPickaxe(server, 0));
    middleClickEnderChest(context);
    context.waitTicks(ROUND_TRIP_TICKS);
    int opening =
        server.computeOnServer(
            minecraftServer ->
                ServerPlayerSessions.enderOpening(player(minecraftServer).getUUID()));
    context.runOnClient(mc -> PinnedWindows.closeRefusedEnderWindows(true, opening - 1));
    expect(context.computeOnClient(EnderPickRuleClientGameTest::enderPinned), "it stays open");
    expect(server.computeOnServer(EnderPickRuleClientGameTest::openOnServer), "and paid");
    moveDiamonds(context, server, DIAMOND_CELL, EMPTY_CELL);
    close(context, server);
    server.waitFor(minecraftServer -> !openOnServer(minecraftServer), SERVER_TIMEOUT_TICKS);
  }

  /** The client saw a pickaxe the server does not have, and moved the item out of its copy. */
  private static void aRefusedRightClickRestoresTheEnderChest(
      ClientGameTestContext context, TestServerContext server) {
    ItemStack pickaxe = silkPickaxe(server, 0);
    openInventory(context, server, ItemStack.EMPTY);
    int predicted =
        context.computeOnClient(
            mc -> {
              mc.player.getInventory().setItem(PICKAXE_SLOT, pickaxe);
              mc.gameMode.handleContainerInput(
                  mc.player.containerMenu.containerId,
                  enderSlot(mc).index,
                  MENU_SECONDARY_BUTTON,
                  ContainerInput.PICKUP,
                  mc.player);
              return enderStacks(mc);
            });
    expect(predicted == ENDER_STACKS - 1, "the client predicted the take, left " + predicted);
    context.waitTicks(ROUND_TRIP_TICKS);
    expect(
        context.computeOnClient(EnderPickRuleClientGameTest::enderStacks) == ENDER_STACKS,
        "the server sent the ender chest again");
    context.runOnClient(mc -> mc.player.getInventory().setItem(PICKAXE_SLOT, ItemStack.EMPTY));
    close(context, server);
  }

  private static void aShulkerBoxWindowWearsNothing(
      ClientGameTestContext context, TestServerContext server) {
    openInventory(context, server, silkPickaxe(server, 0));
    press(
        context, mc -> slotCentre(mc, slot(mc, BOX_ITEM_SLOT)), InputConstants.MOUSE_BUTTON_MIDDLE);
    context.waitTicks(ROUND_TRIP_TICKS);
    expect(
        context.computeOnClient(mc -> PinnedWindows.isPinned(slot(mc, BOX_ITEM_SLOT))),
        "the shulker box window opens");
    expect(
        server.computeOnServer(minecraftServer -> pickaxe(minecraftServer).getDamageValue()) == 0,
        "and wears nothing");
    close(context, server);
  }

  /**
   * The contents tooltip stays free; Litematica's material list counts the ender chest only with a
   * pickaxe. Its amounts need Litematica's classes, which are not here: only whether the ender
   * chest is counted.
   */
  private static void lookingNeedsNoPickaxeAndCountingDoes(
      ClientGameTestContext context, TestServerContext server) {
    openInventory(context, server, ItemStack.EMPTY);
    double[] ender = context.computeOnClient(EnderPickRuleClientGameTest::enderSlotCentre);
    context.getInput().setCursorPos(ender[0], ender[1]);
    context.waitTick();
    expect(
        context.computeOnClient(mc -> enderSlot(mc).getItem().getTooltipImage().isPresent()),
        "the contents show without a pickaxe");
    context.takeScreenshot("ender-chest-contents-without-pickaxe");
    expect(!context.computeOnClient(mc -> MaterialListCounts.countsEnderChest()), "not counted");
    close(context, server);

    openInventory(context, server, silkPickaxe(server, 0));
    expect(context.computeOnClient(mc -> MaterialListCounts.countsEnderChest()), "counted");
    close(context, server);
  }

  /** In a menu without an offhand slot, where only the mod's own message tells the client. */
  private static void anOffhandPickaxeBreakingCountsAsAnInventoryChange(
      ClientGameTestContext context, TestServerContext server) {
    ItemStack pickaxe = silkPickaxe(server, 1);
    openInventory(context, server, ItemStack.EMPTY);
    close(context, server);
    server.runOnServer(
        minecraftServer ->
            player(minecraftServer).getInventory().setItem(Inventory.SLOT_OFFHAND, pickaxe.copy()));
    context.waitTicks(ROUND_TRIP_TICKS);
    openCraftingTable(context, server);
    int before = context.computeOnClient(mc -> mc.player.getInventory().getTimesChanged());
    middleClickEnderChest(context);
    context.waitTicks(ROUND_TRIP_TICKS);
    expect(
        context.computeOnClient(
            mc -> mc.player.getInventory().getItem(Inventory.SLOT_OFFHAND).isEmpty()),
        "the pickaxe broke");
    expect(
        context.computeOnClient(mc -> mc.player.getInventory().getTimesChanged()) > before,
        "and the client knows its inventory changed");
    close(context, server);
  }

  /** As a window opened in creative, or as a spectator, and used in survival. */
  private static void turningTheRuleOnPaysTheOpenWindowOnUse(
      ClientGameTestContext context,
      TestServerContext server,
      ClientShulkerState state,
      ClientPreferences original) {
    openWithTheRuleOff(context, server, state, original, silkPickaxe(server, 0));
    moveDiamonds(context, server, DIAMOND_CELL, EMPTY_CELL);
    expect(
        server.computeOnServer(minecraftServer -> pickaxe(minecraftServer).getDamageValue()) == 0,
        "rule off: nothing wears");

    context.runOnClient(mc -> state.update(pickaxeRule(original, true)));
    moveDiamonds(context, server, EMPTY_CELL, DIAMOND_CELL);
    expect(context.computeOnClient(EnderPickRuleClientGameTest::enderPinned), "it stays open");
    expect(
        server.computeOnServer(minecraftServer -> pickaxe(minecraftServer).getDamageValue()) == 1,
        "and its first use pays the opening, once");
    close(context, server);
  }

  private static void turningTheRuleOnWithoutAPickaxeClosesIt(
      ClientGameTestContext context,
      TestServerContext server,
      ClientShulkerState state,
      ClientPreferences original) {
    openWithTheRuleOff(context, server, state, original, ItemStack.EMPTY);
    context.runOnClient(mc -> state.update(pickaxeRule(original, true)));
    press(context, mc -> cellCentre(mc, DIAMOND_CELL), InputConstants.MOUSE_BUTTON_LEFT);
    context.waitTicks(ROUND_TRIP_TICKS);
    expect(!context.computeOnClient(EnderPickRuleClientGameTest::enderPinned), "closed on use");
    expect(context.computeOnClient(mc -> PinnedWindows.isPickaxeNoticeShown()), "and it says why");
    expect(
        server.computeOnServer(
            minecraftServer -> player(minecraftServer).containerMenu.getCarried().isEmpty()),
        "and nothing moved");
    close(context, server);
  }

  private static void openWithTheRuleOff(
      ClientGameTestContext context,
      TestServerContext server,
      ClientShulkerState state,
      ClientPreferences original,
      ItemStack pickaxe) {
    context.runOnClient(mc -> state.update(pickaxeRule(original, false)));
    openInventory(context, server, pickaxe);
    middleClickEnderChest(context);
    expect(context.computeOnClient(EnderPickRuleClientGameTest::enderPinned), "the window opens");
  }

  /** Takes the diamonds out of cell {@code from} and puts them in {@code to}, on the server. */
  private static void moveDiamonds(
      ClientGameTestContext context, TestServerContext server, int from, int to) {
    press(context, mc -> cellCentre(mc, from), InputConstants.MOUSE_BUTTON_LEFT);
    server.waitFor(
        minecraftServer -> player(minecraftServer).containerMenu.getCarried().is(Items.DIAMOND),
        SERVER_TIMEOUT_TICKS);
    context.waitTicks(ROUND_TRIP_TICKS);
    press(context, mc -> cellCentre(mc, to), InputConstants.MOUSE_BUTTON_LEFT);
    server.waitFor(
        minecraftServer ->
            player(minecraftServer).getEnderChestInventory().getItem(to).is(Items.DIAMOND),
        SERVER_TIMEOUT_TICKS);
    context.waitTicks(ROUND_TRIP_TICKS);
  }

  /** The inventory screen, with an ender chest item, {@code pickaxe} and a filled ender chest. */
  private static void openInventory(
      ClientGameTestContext context, TestServerContext server, ItemStack pickaxe) {
    server.runOnServer(
        minecraftServer -> {
          ServerPlayer player = player(minecraftServer);
          player.getInventory().clearContent();
          player.getInventory().setItem(ENDER_ITEM_SLOT, new ItemStack(Items.ENDER_CHEST));
          player.getInventory().setItem(PICKAXE_SLOT, pickaxe.copy());
          player.getInventory().setItem(BOX_ITEM_SLOT, new ItemStack(Items.SHULKER_BOX));
          ItemStack box = new ItemStack(Items.SHULKER_BOX);
          box.set(
              DataComponents.CONTAINER,
              ItemContainerContents.fromItems(List.of(new ItemStack(Items.DIRT))));
          player.getEnderChestInventory().clearContent();
          player
              .getEnderChestInventory()
              .setItem(DIAMOND_CELL, new ItemStack(Items.DIAMOND, DIAMONDS));
          player.getEnderChestInventory().setItem(BOX_CELL, box);
        });
    context.waitTicks(ROUND_TRIP_TICKS);
    context.getInput().pressKey(options -> options.keyInventory);
    context.waitForScreen(InventoryScreen.class);
    context.waitTick();
  }

  private static void openCraftingTable(ClientGameTestContext context, TestServerContext server) {
    server.runOnServer(
        minecraftServer ->
            player(minecraftServer)
                .openMenu(
                    new SimpleMenuProvider(
                        (containerId, inventory, opener) ->
                            new CraftingMenu(containerId, inventory),
                        Component.translatable("container.crafting"))));
    context.waitForScreen(CraftingScreen.class);
    context.waitTicks(ROUND_TRIP_TICKS);
  }

  private static void middleClickEnderChest(ClientGameTestContext context) {
    press(
        context, EnderPickRuleClientGameTest::enderSlotCentre, InputConstants.MOUSE_BUTTON_MIDDLE);
  }

  private static void press(
      ClientGameTestContext context, Function<Minecraft, double[]> at, int button) {
    double[] position = context.computeOnClient(at::apply);
    context.getInput().setCursorPos(position[0], position[1]);
    context.waitTick();
    context.getInput().pressMouse(button);
    context.waitTick();
  }

  private static void close(ClientGameTestContext context, TestServerContext server) {
    context.runOnClient(mc -> mc.player.closeContainer());
    context.waitForScreen(null);
    server.waitFor(
        minecraftServer -> {
          ServerPlayer player = player(minecraftServer);
          return player.containerMenu == player.inventoryMenu;
        },
        SERVER_TIMEOUT_TICKS);
    context.waitTicks(ROUND_TRIP_TICKS);
  }

  private static ItemStack silkPickaxe(TestServerContext server, int pointsLeft) {
    return server.computeOnServer(
        minecraftServer -> {
          ItemStack pickaxe = new ItemStack(Items.DIAMOND_PICKAXE);
          pickaxe.enchant(
              minecraftServer
                  .registryAccess()
                  .lookupOrThrow(Registries.ENCHANTMENT)
                  .getOrThrow(Enchantments.SILK_TOUCH),
              1);
          if (pointsLeft > 0) {
            pickaxe.setDamageValue(pickaxe.getMaxDamage() - pointsLeft);
          }
          return pickaxe;
        });
  }

  private static ItemStack pickaxe(MinecraftServer minecraftServer) {
    return player(minecraftServer).getInventory().getItem(PICKAXE_SLOT);
  }

  private static boolean openOnServer(MinecraftServer minecraftServer) {
    return ServerPlayerSessions.enderWindowOpen(player(minecraftServer).getUUID());
  }

  private static boolean enderPinned(Minecraft minecraft) {
    return PinnedWindows.isPinned(enderSlot(minecraft));
  }

  private static int enderStacks(Minecraft minecraft) {
    int stacks = 0;
    for (ItemStack stack : minecraft.player.getEnderChestInventory().getItems()) {
      stacks += stack.isEmpty() ? 0 : 1;
    }
    return stacks;
  }

  private static double[] enderSlotCentre(Minecraft minecraft) {
    return slotCentre(minecraft, enderSlot(minecraft));
  }

  private static double[] slotCentre(Minecraft minecraft, Slot slot) {
    AbstractContainerScreenAccessor screen = accessor(minecraft);
    return toWindow(
        minecraft,
        screen.shulkertoolkit$leftPos() + slot.x + HALF_SLOT,
        screen.shulkertoolkit$topPos() + slot.y + HALF_SLOT);
  }

  /** The first window is at full size to the right of the screen, top-aligned with it. */
  private static double[] cellCentre(Minecraft minecraft, int cell) {
    return toWindow(
        minecraft,
        windowLeft(minecraft)
            + ContainerTooltip.BORDER
            + cell * ContainerTooltip.SLOT
            + ContainerTooltip.SLOT / 2,
        windowTop(minecraft) + ContainerTooltip.TITLED_TOP + ContainerTooltip.SLOT / 2);
  }

  private static double[] titleOfFirst(Minecraft minecraft) {
    return toWindow(
        minecraft, windowLeft(minecraft) + HALF_SLOT * 2, windowTop(minecraft) + WINDOW_TITLE_Y);
  }

  private static int windowLeft(Minecraft minecraft) {
    AbstractContainerScreenAccessor screen = accessor(minecraft);
    return screen.shulkertoolkit$leftPos() + screen.shulkertoolkit$imageWidth() + PinnedLayout.GAP;
  }

  private static int windowTop(Minecraft minecraft) {
    return Math.max(PinnedLayout.MARGIN, accessor(minecraft).shulkertoolkit$topPos());
  }

  private static double[] toWindow(Minecraft minecraft, int guiX, int guiY) {
    Window window = minecraft.getWindow();
    double scale = (double) window.getScreenWidth() / window.getGuiScaledWidth();
    return new double[] {guiX * scale, guiY * scale};
  }

  private static Slot enderSlot(Minecraft minecraft) {
    return slot(minecraft, ENDER_ITEM_SLOT);
  }

  private static Slot slot(Minecraft minecraft, int inventorySlot) {
    Player player = minecraft.player;
    if (minecraft.gui.screen() instanceof AbstractContainerScreen<?> screen) {
      for (Slot slot : screen.getMenu().slots) {
        if (slot.container == player.getInventory() && slot.getContainerSlot() == inventorySlot) {
          return slot;
        }
      }
    }
    throw new AssertionError("inventory slot " + inventorySlot + " is not on the screen");
  }

  private static AbstractContainerScreenAccessor accessor(Minecraft minecraft) {
    if ((Object) minecraft.gui.screen() instanceof AbstractContainerScreenAccessor access) {
      return access;
    }
    throw new AssertionError("no container screen");
  }

  /** With the ender chest interactions on and the depth level that reaches it. */
  private static ClientPreferences pickaxeRule(ClientPreferences preferences, boolean enabled) {
    return new ClientPreferences(
        preferences.itemStorageTooltip(),
        preferences.itemStorageColors(),
        preferences.itemStorageHighlightSprite(),
        preferences.verticalTooltipScrolling(),
        preferences.iconMarker(),
        preferences.singleItemMovement(),
        preferences.itemHeldByCursorTooltip(),
        preferences.controlScheme(),
        preferences.nestedItemTooltips(),
        preferences.bundleInteractions(),
        true,
        preferences.pickMode(),
        preferences.autoRefill(),
        preferences.litematicaAutoTakeOut(),
        preferences.pickupOverflowToBoxes(),
        preferences.pickupDirectToBox(),
        preferences.craftFromBoxes(),
        preferences.tradeFromBoxes(),
        CraftDepth.DEEPEST,
        preferences.pinnedWindows(),
        preferences.pinnedWindowSounds(),
        preferences.maxPinnedWindows(),
        preferences.showEmptyBoxes(),
        preferences.windowButtons(),
        enabled);
  }

  private static ServerPlayer player(MinecraftServer minecraftServer) {
    return minecraftServer.getPlayerList().getPlayers().getFirst();
  }

  private static void expect(boolean condition, String message) {
    if (!condition) {
      throw new AssertionError(message);
    }
  }
}
