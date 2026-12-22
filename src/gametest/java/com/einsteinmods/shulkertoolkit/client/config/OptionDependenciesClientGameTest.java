package com.einsteinmods.shulkertoolkit.client.config;

import com.einsteinmods.shulkertoolkit.client.ClientShulkerState;
import com.einsteinmods.shulkertoolkit.client.ShulkerToolkitClient;
import com.einsteinmods.shulkertoolkit.client.compat.litematica.LitematicaCompat;
import com.einsteinmods.shulkertoolkit.core.CraftDepth;
import com.einsteinmods.shulkertoolkit.core.PickMode;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

/**
 * Settings rows that do nothing under the edited values of others are greyed out at once, keep
 * their value, say why, and come back with Undo and Reset all. On the title screen.
 */
public final class OptionDependenciesClientGameTest implements FabricClientGameTest {
  private static final String KEY_PREFIX = "config.shulkertoolkit.";
  private static final String TOOLTIP = "item_storage_tooltip";
  private static final String CURSOR_TOOLTIP = "item_held_by_cursor_tooltip";
  private static final String COLORS = "item_storage_colors";
  private static final String WINDOWS = "pinned_windows";
  private static final String CRAFT = "craft_from_boxes";
  private static final String TRADE = "trade_from_boxes";
  private static final String PICK = "pick_mode";
  private static final String DEPTH = "craft_depth";
  private static final String PICKAXE = "require_silk_touch_pickaxe";
  private static final List<String> TOOLTIP_ROWS =
      List.of(
          "show_empty_boxes",
          "item_storage_highlight_sprite",
          CURSOR_TOOLTIP,
          "nested_item_tooltips",
          "vertical_tooltip_scrolling");
  private static final List<String> WINDOW_ROWS =
      List.of("pinned_window_sounds", "window_buttons", "max_pinned_windows");
  private static final String CONTENTS_KEY = "key.shulkertoolkit.toggle_item_storage_tooltip";
  private static final String CURSOR_KEY = "key.shulkertoolkit.toggle_item_held_by_cursor_tooltip";
  private static final int CHOSEN_WINDOWS = 5;

  /** At a 427 x 240 GUI: the widest option name, and the description pane. */
  private static final int NAME_WIDTH = 213;

  private static final int PANE_WIDTH = 128;
  private static final int PANE_HEIGHT = 153;
  private static final int NAME_GAP = 5;

  /** Options with a text of this change, each with the rows named above it when it is grey. */
  private static final Map<String, List<String>> TEXTS =
      Map.of(
          CRAFT,
          List.of(),
          TRADE,
          List.of(),
          PICK + ".off",
          List.of(),
          "group.from_boxes",
          List.of(),
          PICKAXE,
          List.of("ender_chest_interactions", WINDOWS, DEPTH),
          COLORS,
          List.of(TOOLTIP, WINDOWS),
          "window_buttons",
          List.of(WINDOWS),
          "vertical_tooltip_scrolling",
          List.of(TOOLTIP));

  @Override
  public void runTest(ClientGameTestContext context) {
    ClientShulkerState state = ShulkerToolkitClient.state();
    ClientPreferences original = context.computeOnClient(mc -> state.preferences());
    try {
      context.runOnClient(mc -> state.update(ClientPreferences.DEFAULTS));
      context.runOnClient(OptionDependenciesClientGameTest::textsFit);
      open(context, state);
      context.runOnClient(OptionDependenciesClientGameTest::depthNeedsAUser);
      context.runOnClient(OptionDependenciesClientGameTest::windowRowsNeedWindows);
      context.runOnClient(OptionDependenciesClientGameTest::tooltipRowsNeedTheGrid);
      context.runOnClient(OptionDependenciesClientGameTest::keysNeedTheirMode);
      context.runOnClient(OptionDependenciesClientGameTest::pickaxeNeedsAUseOfTheEnderChest);
      context.runOnClient(OptionDependenciesClientGameTest::undoAndResetReachGreyRows);

      context.runOnClient(
          mc -> {
            set(mc, CRAFT, false);
            set(mc, TRADE, false);
            set(mc, PICK, PickMode.OFF);
            set(mc, WINDOWS, false);
            list(mc).setScrollAmount(list(mc).maxScrollAmount() / 2.0);
          });
      context.waitTicks(2);
      context.takeScreenshot("settings-greyed-rows");
    } finally {
      context.runOnClient(
          mc -> {
            state.update(original);
            mc.gui.setScreen(null);
          });
    }
  }

  /** Names are cut and the pane clips, without a scroll: every language. */
  private static void textsFit(Minecraft mc) {
    List<String> tooBig = new ArrayList<>();
    mc.getResourceManager()
        .listResources("lang", id -> id.getNamespace().equals("shulkertoolkit"))
        .forEach(
            (id, resource) -> {
              JsonObject texts;
              try (Reader reader = resource.openAsReader()) {
                texts = JsonParser.parseReader(reader).getAsJsonObject();
              } catch (IOException failure) {
                throw new UncheckedIOException(failure);
              }
              TEXTS.forEach(
                  (option, reasons) -> {
                    String name = text(texts, option.equals(PICK + ".off") ? PICK : option);
                    StringBuilder description = new StringBuilder();
                    for (String reason : reasons) {
                      description.append(text(texts, reason)).append(": XXXX\n");
                    }
                    description
                        .append(reasons.isEmpty() ? "" : "\n")
                        .append(reasons.size() > 1 ? "" : text(texts, option + ".description"));
                    Component title = Component.literal(name).withStyle(ChatFormatting.BOLD);
                    int lines =
                        mc.font.split(title, PANE_WIDTH).size()
                            + mc.font
                                .split(Component.literal(description.toString()), PANE_WIDTH)
                                .size();
                    int height = lines * mc.font.lineHeight + NAME_GAP;
                    if (mc.font.width(name) > NAME_WIDTH || height > PANE_HEIGHT) {
                      tooBig.add(id.getPath() + " " + option + " " + height);
                    }
                  });
            });
    expect(tooBig.isEmpty(), "too big: " + tooBig);
  }

  private static String text(JsonObject texts, String key) {
    return texts.get(KEY_PREFIX + key).getAsString();
  }

  /** Each of the three switches is enough to keep the level; Litematica always reads it. */
  private static void depthNeedsAUser(Minecraft mc) {
    boolean litematica = LitematicaCompat.isInstalled();
    expectActive(mc, DEPTH, true);
    set(mc, CRAFT, false);
    set(mc, TRADE, false);
    expectActive(mc, DEPTH, true);
    set(mc, PICK, PickMode.OFF);
    expectActive(mc, DEPTH, litematica);
    set(mc, TRADE, true);
    expectActive(mc, DEPTH, true);
    set(mc, TRADE, false);
    set(mc, CRAFT, true);
    expectActive(mc, DEPTH, true);
    set(mc, TRADE, true);
    set(mc, PICK, PickMode.DEFAULT);
  }

  private static void windowRowsNeedWindows(Minecraft mc) {
    set(mc, "max_pinned_windows", CHOSEN_WINDOWS);
    set(mc, WINDOWS, false);
    WINDOW_ROWS.forEach(row -> expectActive(mc, row, false));
    OptionControl<?> maximum = row(mc, "max_pinned_windows");
    expect(maximum.get().equals(CHOSEN_WINDOWS), "a grey row keeps its value");
    String windows = Component.translatable(KEY_PREFIX + WINDOWS).getString();
    expect(
        maximum.description().getString().startsWith(windows),
        "it says which option greys it out: " + maximum.description().getString());
    set(mc, WINDOWS, true);
    WINDOW_ROWS.forEach(row -> expectActive(mc, row, true));
    expect(
        maximum.description().equals(maximum.ownDescription()), "and its own description is back");
  }

  private static void tooltipRowsNeedTheGrid(Minecraft mc) {
    set(mc, TOOLTIP, ShowMode.NEVER);
    TOOLTIP_ROWS.forEach(row -> expectActive(mc, row, false));
    expectActive(mc, COLORS, true);
    set(mc, WINDOWS, false);
    expectActive(mc, COLORS, false);
    set(mc, WINDOWS, true);
    set(mc, TOOLTIP, ShowMode.ALWAYS);
    TOOLTIP_ROWS.forEach(row -> expectActive(mc, row, true));
  }

  private static void keysNeedTheirMode(Minecraft mc) {
    expectActive(mc, CONTENTS_KEY, false);
    expectActive(mc, CURSOR_KEY, false);
    set(mc, CURSOR_TOOLTIP, ShowMode.KEY);
    expectActive(mc, CURSOR_KEY, true);
    set(mc, TOOLTIP, ShowMode.KEY);
    expectActive(mc, CONTENTS_KEY, true);
    set(mc, TOOLTIP, ShowMode.NEVER);
    expectActive(mc, CURSOR_KEY, false);
    set(mc, TOOLTIP, ShowMode.ALWAYS);
    set(mc, CURSOR_TOOLTIP, ShowMode.ALT);
  }

  private static void pickaxeNeedsAUseOfTheEnderChest(Minecraft mc) {
    set(mc, WINDOWS, false);
    expectActive(mc, PICKAXE, false);
    set(mc, DEPTH, CraftDepth.DEEP);
    expectActive(mc, PICKAXE, true);
    set(mc, DEPTH, CraftDepth.SHALLOW);
    set(mc, "ender_chest_interactions", true);
    expectActive(mc, PICKAXE, true);
  }

  /** From here every grey row must follow the row that greys it out. */
  private static void undoAndResetReachGreyRows(Minecraft mc) {
    press(mc, KEY_PREFIX + "undo");
    expectActive(mc, PICKAXE, true);
    WINDOW_ROWS.forEach(row -> expectActive(mc, row, true));

    set(mc, "max_pinned_windows", CHOSEN_WINDOWS);
    set(mc, WINDOWS, false);
    press(mc, KEY_PREFIX + "save");
    press(mc, "controls.reset");
    WINDOW_ROWS.forEach(row -> expectActive(mc, row, true));
    expect(
        row(mc, "max_pinned_windows").get().equals(ClientPreferences.DEFAULTS.maxPinnedWindows()),
        "Reset all reaches a grey row");
  }

  private static void open(ClientGameTestContext context, ClientShulkerState state) {
    context.runOnClient(
        mc ->
            mc.gui.setScreen(
                new ShulkerToolkitSettingsScreen(null, state, ShulkerToolkitClient.keyMappings())));
    context.waitForScreen(ShulkerToolkitSettingsScreen.class);
    context.waitTick();
  }

  /** A player edit; {@code value} must be of the row's type. */
  @SuppressWarnings("unchecked")
  private static <T> void set(Minecraft mc, String key, T value) {
    OptionControl<?> control = row(mc, key);
    expect(control.get().getClass() == value.getClass(), "wrong value type for " + key);
    ((OptionControl<T>) control).setByPlayer(value);
  }

  private static void expectActive(Minecraft mc, String key, boolean active) {
    expect(row(mc, key).active == active, key + " must be " + (active ? "free" : "grey"));
  }

  private static OptionControl<?> row(Minecraft mc, String key) {
    Component name = Component.translatable(key.startsWith("key.") ? key : KEY_PREFIX + key);
    for (SettingsList.Row row : list(mc).children()) {
      if (row.children().getFirst() instanceof OptionControl<?> control
          && control.name().equals(name)) {
        return control;
      }
    }
    throw new AssertionError("no row " + key);
  }

  private static SettingsList list(Minecraft mc) {
    for (GuiEventListener child : screen(mc).children()) {
      if (child instanceof SettingsList list) {
        return list;
      }
    }
    throw new AssertionError("no options list");
  }

  private static void press(Minecraft mc, String key) {
    Component message = Component.translatable(key);
    for (GuiEventListener child : screen(mc).children()) {
      if (child instanceof Button button && button.getMessage().equals(message)) {
        expect(button.active, key + " must be enabled");
        button.onPress(new KeyEvent(0, 0, 0, false));
        return;
      }
    }
    throw new AssertionError("no button " + key);
  }

  private static ShulkerToolkitSettingsScreen screen(Minecraft mc) {
    if (mc.gui.screen() instanceof ShulkerToolkitSettingsScreen screen) {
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
