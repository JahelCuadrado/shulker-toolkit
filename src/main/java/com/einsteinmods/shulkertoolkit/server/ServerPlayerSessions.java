package com.einsteinmods.shulkertoolkit.server;

import com.einsteinmods.shulkertoolkit.core.PlayerPolicyResolver;
import com.einsteinmods.shulkertoolkit.core.PlayerPreferences;
import com.einsteinmods.shulkertoolkit.core.ServerPolicy;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * Policy and preferences of every connected player, keyed by UUID and removed on disconnect. A map
 * (not a player attachment): it is only touched on join, on a preferences payload and on rare
 * requests, and it needs no registration or persistence. Accessed only from the server thread
 * (connection events and payload handlers).
 */
public final class ServerPlayerSessions {
  private static final Map<UUID, PlayerSession> SESSIONS = new HashMap<>();
  private static ServerPolicy filePolicy = ServerPolicy.UNRESTRICTED;

  private ServerPlayerSessions() {}

  public static void start(ServerPolicy serverFilePolicy) {
    SESSIONS.clear();
    filePolicy = serverFilePolicy;
  }

  public static void stop() {
    SESSIONS.clear();
  }

  /** Records a joining player with default preferences and returns their policy. */
  public static ServerPolicy join(UUID playerId, boolean singleplayerOwner) {
    return join(playerId, singleplayerOwner, filePolicy);
  }

  /**
   * {@link #join(UUID, boolean)} under a given file policy (GameTests: {@link #start} would clear
   * the sessions of tests running in parallel).
   */
  public static ServerPolicy join(
      UUID playerId, boolean singleplayerOwner, ServerPolicy serverFilePolicy) {
    ServerPolicy policy = PlayerPolicyResolver.forPlayer(singleplayerOwner, serverFilePolicy);
    SESSIONS.put(
        playerId,
        new PlayerSession(policy, PlayerPreferences.DEFAULTS, false, null, false, false, 0));
    return policy;
  }

  public static void updatePreferences(UUID playerId, PlayerPreferences preferences) {
    SESSIONS.computeIfPresent(playerId, (id, session) -> session.withPreferences(preferences));
  }

  /** The player's own option to pay trades from boxes. */
  public static void updateTradeOption(UUID playerId, boolean enabled) {
    SESSIONS.computeIfPresent(playerId, (id, session) -> session.withTradeOption(enabled));
  }

  /** The player's own option to need a pickaxe for the ender chest item. */
  public static void updatePickaxeOption(UUID playerId, boolean enabled) {
    SESSIONS.computeIfPresent(playerId, (id, session) -> session.withPickaxeOption(enabled));
  }

  /** Whether the server or the player's option asks for the pickaxe; one map lookup. */
  public static boolean requiresPickaxe(UUID playerId) {
    PlayerSession session = SESSIONS.get(playerId);
    return session == null
        ? filePolicy.requireSilkTouchPickaxe()
        : session.pickaxeOption() || session.policy().requireSilkTouchPickaxe();
  }

  /** Whether the player paid for the ender chest windows they have open. */
  public static boolean enderWindowOpen(UUID playerId) {
    PlayerSession session = SESSIONS.get(playerId);
    return session != null && session.enderWindowOpen();
  }

  /** The client's number of its last ender chest opening; 0 before the first. */
  public static int enderOpening(UUID playerId) {
    PlayerSession session = SESSIONS.get(playerId);
    return session == null ? 0 : session.enderOpening();
  }

  public static void setEnderWindow(UUID playerId, boolean open, int opening) {
    SESSIONS.computeIfPresent(playerId, (id, session) -> session.withEnderWindow(open, opening));
  }

  public static void remove(UUID playerId) {
    SESSIONS.remove(playerId);
  }

  /** The player's policy; the file policy for players that have not joined (never more). */
  public static ServerPolicy policy(UUID playerId) {
    PlayerSession session = SESSIONS.get(playerId);
    return session == null ? filePolicy : session.policy();
  }

  /**
   * The session of a player whose client has the mod (it sent its preferences), or null. Gate for
   * server-side features that act on their own (pick from boxes, auto refill): players without the
   * mod get pure vanilla. One map lookup.
   */
  public static @Nullable PlayerSession modClientSession(UUID playerId) {
    PlayerSession session = SESSIONS.get(playerId);
    return session != null && session.modClient() ? session : null;
  }

  /** The player's preferences; defaults for players that have not sent any. */
  public static PlayerPreferences preferences(UUID playerId) {
    PlayerSession session = SESSIONS.get(playerId);
    return session == null ? PlayerPreferences.DEFAULTS : session.preferences();
  }
}
