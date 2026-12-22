package com.einsteinmods.shulkertoolkit.client.storage;

import com.einsteinmods.shulkertoolkit.network.EnderPickPayload;
import com.einsteinmods.shulkertoolkit.transfer.EnderPickRule;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.world.entity.player.Player;

/**
 * The client's side of the paid ender window opening ({@link EnderPickRule}): one opening covers
 * every pinned window whose path passes through the ender chest, from the first to the last, also
 * while they move to another screen. The server wears the pickaxe when it hears of the opening.
 * Told by {@link PinnedWindows} on pins and unpins only; with the rule off it sends nothing. Client
 * thread only.
 */
final class EnderWindowPass {
  private static boolean open;

  /** Numbers the openings, so a refusal of an older one is told apart; 0 before the first. */
  private static int opening;

  private EnderWindowPass() {}

  /** Whether a window through the ender chest may open: already paid, or the rule allows it. */
  static boolean allowsOpening(Player player) {
    return open || EnderPickRule.allowsUse(player);
  }

  /**
   * A window through the ender chest opened, or is used without a paid opening (it opened in
   * creative, or before the rule was turned on): the first one under the rule is paid.
   */
  static void opened(Player player) {
    if (!open && EnderPickRule.isActive(player)) {
      open = true;
      opening++;
      send(true);
    }
  }

  static boolean isOpen() {
    return open;
  }

  /** The last window through the ender chest closed. */
  static void closed() {
    if (open) {
      open = false;
      send(false);
    }
  }

  /**
   * The server refused opening {@code refused}: it holds none, so there is nothing to tell it.
   *
   * @return false when the player has opened again since: the answer to that one is still to come
   */
  static boolean refused(int refused) {
    if (refused != opening) {
      return false;
    }
    open = false;
    return true;
  }

  /** No server, or another one: it knows no opening. */
  static void reset() {
    open = false;
    opening = 0;
  }

  private static void send(boolean opened) {
    if (ClientPlayNetworking.canSend(EnderPickPayload.WINDOW)) {
      ClientPlayNetworking.send(EnderPickPayload.window(opened, opening));
    }
  }
}
