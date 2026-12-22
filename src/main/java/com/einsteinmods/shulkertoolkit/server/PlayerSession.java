package com.einsteinmods.shulkertoolkit.server;

import com.einsteinmods.shulkertoolkit.core.PlayerPreferences;
import com.einsteinmods.shulkertoolkit.core.ServerPolicy;
import org.jspecify.annotations.Nullable;

/**
 * What the server knows about one connected player.
 *
 * @param policy features this player may use
 * @param preferences the player's last announced preferences (defaults until the first payload)
 * @param modClient whether the player's client has the mod: true once it sent its preferences
 * @param tradeOption the player's own option to pay trades from boxes; null until the client sends
 *     it (1.3 clients never do)
 * @param pickaxeOption the player's own option to need a pickaxe for the ender chest item
 * @param enderWindowOpen whether the player paid for the ender chest windows they have open ({@code
 *     EnderPickRule}); never true while the rule was off for them
 * @param enderOpening the client's number of its last opening, paid or not; 0 before the first
 */
public record PlayerSession(
    ServerPolicy policy,
    PlayerPreferences preferences,
    boolean modClient,
    @Nullable Boolean tradeOption,
    boolean pickaxeOption,
    boolean enderWindowOpen,
    int enderOpening) {
  public PlayerSession withPreferences(PlayerPreferences newPreferences) {
    return new PlayerSession(
        policy, newPreferences, true, tradeOption, pickaxeOption, enderWindowOpen, enderOpening);
  }

  public PlayerSession withTradeOption(boolean enabled) {
    return new PlayerSession(
        policy, preferences, modClient, enabled, pickaxeOption, enderWindowOpen, enderOpening);
  }

  /** Whether trades are paid from boxes: the player's option, or crafting's for a 1.3 client. */
  public boolean tradesFromBoxes() {
    return tradeOption == null ? preferences.craftFromBoxes() : tradeOption;
  }

  public PlayerSession withPickaxeOption(boolean enabled) {
    return new PlayerSession(
        policy, preferences, modClient, tradeOption, enabled, enderWindowOpen, enderOpening);
  }

  public PlayerSession withEnderWindow(boolean open, int opening) {
    return new PlayerSession(
        policy, preferences, modClient, tradeOption, pickaxeOption, open, opening);
  }
}
