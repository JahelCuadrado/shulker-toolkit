package com.einsteinmods.shulkertoolkit.client.config;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.SharedConstants;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** A row the server decides: it shows on, and nothing on the screen changes the player's value. */
class TickBoxControlTest {
  @BeforeAll
  static void bootstrap() {
    SharedConstants.tryDetectVersion();
    Bootstrap.bootStrap();
  }

  /** No font: only drawing needs it. */
  private static TickBoxControl tickBox(boolean value) {
    return new TickBoxControl(
        null, Component.literal("name"), Component.literal("text"), value, false, changed -> {});
  }

  @Test
  void aLockedRowKeepsThePlayersValueOnReset() {
    TickBoxControl locked = tickBox(true);
    locked.lockOn(Component.literal("reason"));

    locked.resetQuietly();
    locked.resetToDefault();

    assertTrue(locked.get());
    assertFalse(locked.isChanged());
  }

  @Test
  void aLockedRowShowsOnAndTakesNoInput() {
    TickBoxControl locked = tickBox(false);
    locked.lockOn(Component.literal("reason"));

    assertFalse(locked.active);
    assertTrue(locked.valueText().equals(CommonComponents.OPTION_ON));
    assertTrue(locked.description().getString().startsWith("reason"));
    assertFalse(locked.get());
  }

  @Test
  void anUnlockedRowResets() {
    TickBoxControl free = tickBox(true);

    free.resetQuietly();

    assertFalse(free.get());
  }
}
