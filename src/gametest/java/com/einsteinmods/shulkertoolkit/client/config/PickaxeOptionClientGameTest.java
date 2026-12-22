package com.einsteinmods.shulkertoolkit.client.config;

import com.einsteinmods.shulkertoolkit.client.ClientShulkerState;
import com.einsteinmods.shulkertoolkit.client.ShulkerToolkitClient;
import com.einsteinmods.shulkertoolkit.core.ServerPolicy;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

/**
 * The settings row of the pickaxe rule while the server forces it: ticked, locked, and nothing done
 * on the screen changes the player's own value. On the title screen, with the server's messages
 * handed to the client state.
 */
public final class PickaxeOptionClientGameTest implements FabricClientGameTest {
  private static final String KEY_PREFIX = "config.shulkertoolkit.";
  private static final String PICKAXE = "require_silk_touch_pickaxe";
  private static final String OTHER_OPTION = "show_empty_boxes";

  /** GUI 427 x 240, the smallest usual one, and its description pane ({@code GeneralTab}). */
  private static final int SMALL_WIDTH = 854;

  private static final int SMALL_HEIGHT = 480;
  private static final int SMALL_GUI_SCALE = 2;

  /** Brings the pickaxe row to the middle of the list. */
  private static final int SCROLL_TO_ROW = 120;

  private static final int PANE_WIDTH = 128;
  private static final int PANE_HEIGHT = 153;
  private static final int NAME_GAP = 5;
  private static final int START_WIDTH = 640;
  private static final int START_HEIGHT = 360;
  private static final int START_GUI_SCALE = 1;

  @Override
  public void runTest(ClientGameTestContext context) {
    ClientShulkerState state = ShulkerToolkitClient.state();
    ClientPreferences original = context.computeOnClient(mc -> state.preferences());
    try {
      for (boolean own : new boolean[] {true, false}) {
        chooseOwnValue(context, state, own);
        theLockedRowKeepsTheOwnValue(context, state, own);
      }
      aNewServerForgetsTheRule(context, state);
      theForcedDescriptionFits(context, state);
    } finally {
      context.runOnClient(
          mc -> {
            state.onDisconnect();
            state.update(original);
            mc.gui.setScreen(null);
          });
    }
  }

  private static void chooseOwnValue(
      ClientGameTestContext context, ClientShulkerState state, boolean own) {
    context.runOnClient(mc -> state.onDisconnect());
    open(context, state);
    expect(context.computeOnClient(mc -> row(mc, PICKAXE).active), "not forced: the row is free");
    context.runOnClient(
        mc -> {
          row(mc, PICKAXE).setByPlayer(own);
          row(mc, OTHER_OPTION).setByPlayer(!row(mc, OTHER_OPTION).get());
        });
    click(context, mc -> button(mc, KEY_PREFIX + "save"));
    expect(
        context.computeOnClient(mc -> state.preferences().requireSilkTouchPickaxe()) == own,
        "the free row saves " + own);
  }

  private static void theLockedRowKeepsTheOwnValue(
      ClientGameTestContext context, ClientShulkerState state, boolean own) {
    context.runOnClient(mc -> state.onPickaxePolicy(true));
    open(context, state);
    context.takeScreenshot("pickaxe-rule-forced-own-" + own);
    expect(
        context.computeOnClient(
            mc ->
                !row(mc, PICKAXE).active
                    && row(mc, PICKAXE).valueText().equals(CommonComponents.OPTION_ON)),
        "ticked and locked");

    click(context, mc -> row(mc, PICKAXE));
    expect(context.computeOnClient(mc -> row(mc, PICKAXE).get()) == own, "a click does nothing");

    context.runOnClient(mc -> row(mc, OTHER_OPTION).setByPlayer(!row(mc, OTHER_OPTION).get()));
    click(context, mc -> button(mc, KEY_PREFIX + "save"));
    expect(
        context.computeOnClient(mc -> state.preferences().requireSilkTouchPickaxe()) == own,
        "saving another option keeps the own value " + own);

    click(context, mc -> button(mc, "controls.reset"));
    context.runOnClient(
        mc -> row(mc, OTHER_OPTION).setByPlayer(!state.preferences().showEmptyBoxes()));
    click(context, mc -> button(mc, KEY_PREFIX + "save"));
    expect(
        context.computeOnClient(mc -> state.preferences().requireSilkTouchPickaxe()) == own,
        "and so does Reset all: " + own);
    expect(context.computeOnClient(mc -> state.silkTouchPickaxeRequired()), "the rule stays on");
  }

  /** A proxy moves the player to a server that never heard of the rule, without a disconnect. */
  private static void aNewServerForgetsTheRule(
      ClientGameTestContext context, ClientShulkerState state) {
    context.runOnClient(
        mc -> {
          state.onPickaxePolicy(true);
          state.onServerPolicy(ServerPolicy.UNRESTRICTED);
        });
    expect(
        context.computeOnClient(
            mc -> !state.silkTouchPickaxeForced() && !state.silkTouchPickaxeRequired()),
        "the last server's rule is gone");
  }

  /** The pane clips what does not fit, without a scroll: every language, at the smallest GUI. */
  private static void theForcedDescriptionFits(
      ClientGameTestContext context, ClientShulkerState state) {
    context.runOnClient(mc -> state.onPickaxePolicy(true));
    context.getInput().resizeWindow(SMALL_WIDTH, SMALL_HEIGHT);
    setGuiScale(context, SMALL_GUI_SCALE);
    try {
      open(context, state);
      context.runOnClient(mc -> list(mc).setScrollAmount(SCROLL_TO_ROW));
      context.waitTick();
      double[] row = context.computeOnClient(mc -> centre(mc, row(mc, PICKAXE)));
      context.getInput().setCursorPos(row[0], row[1]);
      context.waitTicks(2);
      context.takeScreenshot("pickaxe-rule-forced-description");
      expect(
          context.computeOnClient(PickaxeOptionClientGameTest::tooTall).isEmpty(),
          "too tall in: " + context.computeOnClient(PickaxeOptionClientGameTest::tooTall));
    } finally {
      setGuiScale(context, START_GUI_SCALE);
      context.getInput().resizeWindow(START_WIDTH, START_HEIGHT);
      context.waitTick();
    }
  }

  /** The language files whose forced description is taller than the pane. */
  private static List<String> tooTall(Minecraft minecraft) {
    List<String> tooTall = new ArrayList<>();
    minecraft
        .getResourceManager()
        .listResources("lang", id -> id.getNamespace().equals("shulkertoolkit"))
        .forEach(
            (id, resource) -> {
              JsonObject texts;
              try (Reader reader = resource.openAsReader()) {
                texts = JsonParser.parseReader(reader).getAsJsonObject();
              } catch (IOException failure) {
                throw new UncheckedIOException(failure);
              }
              String option = KEY_PREFIX + PICKAXE;
              Component name =
                  Component.literal(texts.get(option).getAsString()).withStyle(ChatFormatting.BOLD);
              Component text =
                  Component.literal(
                      texts.get(option + ".forced").getAsString()
                          + "\n\n"
                          + texts.get(option + ".description").getAsString());
              int lines =
                  minecraft.font.split(name, PANE_WIDTH).size()
                      + minecraft.font.split(text, PANE_WIDTH).size();
              if (lines * minecraft.font.lineHeight + NAME_GAP > PANE_HEIGHT) {
                tooTall.add(id.getPath());
              }
            });
    return tooTall;
  }

  private static void setGuiScale(ClientGameTestContext context, int scale) {
    context.runOnClient(
        mc -> {
          mc.options.guiScale().set(scale);
          mc.resizeGui();
        });
    context.waitTick();
  }

  private static void open(ClientGameTestContext context, ClientShulkerState state) {
    context.runOnClient(
        mc ->
            mc.gui.setScreen(
                new ShulkerToolkitSettingsScreen(null, state, ShulkerToolkitClient.keyMappings())));
    context.waitForScreen(ShulkerToolkitSettingsScreen.class);
    context.waitTick();
  }

  private static void click(
      ClientGameTestContext context, Function<Minecraft, AbstractWidget> target) {
    double[] centre = context.computeOnClient(mc -> centre(mc, target.apply(mc)));
    context.getInput().setCursorPos(centre[0], centre[1]);
    context.waitTick();
    context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
    context.waitTick();
  }

  private static double[] centre(Minecraft minecraft, AbstractWidget widget) {
    Window window = minecraft.getWindow();
    double scale = (double) window.getScreenWidth() / window.getGuiScaledWidth();
    return new double[] {
      (widget.getX() + widget.getWidth() / 2) * scale,
      (widget.getY() + widget.getHeight() / 2) * scale
    };
  }

  private static TickBoxControl row(Minecraft minecraft, String key) {
    Component name = Component.translatable(KEY_PREFIX + key);
    for (SettingsList.Row row : list(minecraft).children()) {
      if (row.children().getFirst() instanceof TickBoxControl control
          && control.name().equals(name)) {
        return control;
      }
    }
    throw new AssertionError("no row " + key);
  }

  private static SettingsList list(Minecraft minecraft) {
    for (GuiEventListener child : screen(minecraft).children()) {
      if (child instanceof SettingsList list) {
        return list;
      }
    }
    throw new AssertionError("no options list");
  }

  private static AbstractWidget button(Minecraft minecraft, String key) {
    Component message = Component.translatable(key);
    for (GuiEventListener child : screen(minecraft).children()) {
      if (child instanceof Button button && button.getMessage().equals(message)) {
        return button;
      }
    }
    throw new AssertionError("no button " + key);
  }

  private static ShulkerToolkitSettingsScreen screen(Minecraft minecraft) {
    if (minecraft.gui.screen() instanceof ShulkerToolkitSettingsScreen screen) {
      return screen;
    }
    throw new AssertionError("the settings screen is not open");
  }

  private static void expect(boolean condition, String message) {
    if (!condition) {
      throw new AssertionError(message);
    }
  }
}
