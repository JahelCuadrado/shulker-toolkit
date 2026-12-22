package com.einsteinmods.shulkertoolkit.client;

import com.einsteinmods.shulkertoolkit.client.config.ClientPreferences;
import com.einsteinmods.shulkertoolkit.client.config.ClientSettingsFile;
import com.einsteinmods.shulkertoolkit.config.JsonConfigFile;
import com.einsteinmods.shulkertoolkit.core.CraftScope;
import com.einsteinmods.shulkertoolkit.core.ServerPolicy;
import com.einsteinmods.shulkertoolkit.network.EnderPickPayload;
import com.einsteinmods.shulkertoolkit.network.PlayerPreferencesPayload;
import com.einsteinmods.shulkertoolkit.network.TradeOptionPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import org.jspecify.annotations.Nullable;

/**
 * The player's saved preferences plus the policy of the current server. Server-backed features are
 * off until a server with the mod sends its policy, so servers without the mod never receive the
 * mod's packets. Client thread only.
 */
public final class ClientShulkerState {
  private final JsonConfigFile<ClientSettingsFile> file;
  private ClientPreferences preferences;
  private @Nullable ServerPolicy serverPolicy;

  /** Whether the server knows the pickaxe rule, and whether it forces it on this player. */
  private boolean pickaxeRuleSupported;

  private boolean pickaxeRuleForced;

  public ClientShulkerState(JsonConfigFile<ClientSettingsFile> file) {
    this.file = file;
    this.preferences = file.load().toPreferences();
  }

  public ClientPreferences preferences() {
    return preferences;
  }

  /** Persists new preferences and, when connected to a server with the mod, sends its part. */
  public void update(ClientPreferences newPreferences) {
    preferences = newPreferences;
    file.save(ClientSettingsFile.from(preferences));
    sendPreferences();
    sendPickaxeOption();
  }

  /**
   * First message of a server with the mod, on join. What the last one said of the pickaxe rule no
   * longer holds: a proxy can switch servers without a disconnect. A server that knows the rule
   * sends it right after ({@link #onPickaxePolicy}).
   */
  public void onServerPolicy(ServerPolicy policy) {
    serverPolicy = policy;
    pickaxeRuleSupported = false;
    pickaxeRuleForced = false;
    sendPreferences();
  }

  /** The server knows the pickaxe rule and forces it or not; answers with the player's option. */
  public void onPickaxePolicy(boolean required) {
    pickaxeRuleSupported = true;
    pickaxeRuleForced = required;
    sendPickaxeOption();
  }

  public void onDisconnect() {
    serverPolicy = null;
    pickaxeRuleSupported = false;
    pickaxeRuleForced = false;
  }

  /** Policy of the current server, or null when not connected or the server has no mod. */
  public @Nullable ServerPolicy serverPolicy() {
    return serverPolicy;
  }

  /** Container item clicks: predicted only once a server with the mod allowed them. */
  public boolean transferAllowed() {
    return serverPolicy != null && serverPolicy.allowTransfer();
  }

  /** Whether the server takes items out of shulker boxes for this player's picks. */
  public boolean pickAllowed() {
    return serverPolicy != null && serverPolicy.allowPick();
  }

  public boolean enderPreviewAllowed() {
    return serverPolicy != null && serverPolicy.allowEnderPreview();
  }

  /**
   * Whether using the ender chest item needs a pickaxe with Silk Touch: the server forces it, or
   * the player wants it and the server applies it. Same rule as the server's {@code
   * ServerPlayerSessions#requiresPickaxe}.
   */
  public boolean silkTouchPickaxeRequired() {
    return pickaxeRuleForced || (pickaxeRuleSupported && preferences.requireSilkTouchPickaxe());
  }

  /** Whether the current server forces the pickaxe rule, whatever the player's option. */
  public boolean silkTouchPickaxeForced() {
    return pickaxeRuleForced;
  }

  /** Dragging a container item over slots (needs transfer allowed too). */
  public boolean mouseDraggingAllowed() {
    return serverPolicy != null && serverPolicy.allowMouseDragging();
  }

  /** Moving one item per click or notch while its key is held. */
  public boolean singleItemMovementAllowed() {
    return serverPolicy != null && serverPolicy.allowSingleItemMovement();
  }

  /**
   * Where the recipe book takes ingredients from, or null when the server lacks the mod, forbids
   * it, or the player turned it off.
   */
  public @Nullable CraftScope craftScope() {
    return serverPolicy == null
        ? null
        : CraftScope.resolve(
            serverPolicy.allowCraftFromBoxes(),
            preferences.craftFromBoxes(),
            preferences.craftDepth(),
            serverPolicy.allowEnderPreview());
  }

  /**
   * Where the pick from boxes, take-out requests and Litematica's material list look, or null when
   * the server lacks the mod or forbids picks. Same rule as the server's {@code ShulkerPick#scope}.
   */
  public @Nullable CraftScope pickScope() {
    return serverPolicy == null
        ? null
        : CraftScope.resolve(
            serverPolicy.allowPick(),
            true,
            preferences.craftDepth(),
            serverPolicy.allowEnderPreview());
  }

  /** Pinned windows: the server checks each of their clicks. */
  public boolean pinnedWindowsAllowed() {
    return serverPolicy != null && serverPolicy.allowPinnedWindows();
  }

  private void sendPickaxeOption() {
    if (pickaxeRuleSupported && ClientPlayNetworking.canSend(EnderPickPayload.RULE)) {
      ClientPlayNetworking.send(EnderPickPayload.rule(preferences.requireSilkTouchPickaxe()));
    }
  }

  private void sendPreferences() {
    if (serverPolicy != null && ClientPlayNetworking.canSend(PlayerPreferencesPayload.TYPE)) {
      ClientPlayNetworking.send(new PlayerPreferencesPayload(preferences.toPlayer()));
    }
    if (serverPolicy != null && ClientPlayNetworking.canSend(TradeOptionPayload.TYPE)) {
      ClientPlayNetworking.send(new TradeOptionPayload(preferences.tradeFromBoxes()));
    }
  }
}
