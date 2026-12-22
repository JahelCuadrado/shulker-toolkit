package com.einsteinmods.shulkertoolkit.network;

import com.einsteinmods.shulkertoolkit.ShulkerToolkit;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Every message of the rule that the ender chest item needs a pickaxe with Silk Touch ({@code
 * EnderPickRule}): two types, each sent both ways. One class for the four, to save jar size. Not
 * part of {@link ServerPolicyPayload} or {@link PlayerPreferencesPayload}, whose formats 1.3.0
 * reads.
 *
 * <ul>
 *   <li>{@link #RULE}, server → client, on join right after {@link ServerPolicyPayload}: {@code
 *       flag} is whether the server forces the rule on this player. Its arrival also says the
 *       server knows the rule; until then the player's option does nothing.
 *   <li>{@link #RULE}, client → server, in answer and when the player saves the settings: {@code
 *       flag} is the player's own option.
 *   <li>{@link #WINDOW}, client → server, only under the rule: {@code flag} is whether the first
 *       window through the ender chest opened (the server wears the pickaxe) or the last one
 *       closed.
 *   <li>{@link #WINDOW}, server → client: the server holds no paid opening, so those windows must
 *       close; {@code flag} is whether the pickaxe is what is missing.
 * </ul>
 *
 * @param type {@link #RULE} or {@link #WINDOW}
 * @param flag see above
 * @param opening {@link #WINDOW}: the client's number of the opening; from the server, the last one
 *     it heard of (the client ignores a refusal of an older one). {@link #RULE}: 0
 */
public record EnderPickPayload(Type<EnderPickPayload> type, boolean flag, int opening)
    implements CustomPacketPayload {
  public static final Type<EnderPickPayload> RULE =
      new Type<>(ShulkerToolkit.id("ender_pick_rule"));
  public static final Type<EnderPickPayload> WINDOW = new Type<>(ShulkerToolkit.id("ender_window"));

  public static final StreamCodec<RegistryFriendlyByteBuf, EnderPickPayload> RULE_CODEC =
      codec(RULE);
  public static final StreamCodec<RegistryFriendlyByteBuf, EnderPickPayload> WINDOW_CODEC =
      codec(WINDOW);

  public static EnderPickPayload rule(boolean flag) {
    return new EnderPickPayload(RULE, flag, 0);
  }

  public static EnderPickPayload window(boolean flag, int opening) {
    return new EnderPickPayload(WINDOW, flag, opening);
  }

  private static StreamCodec<RegistryFriendlyByteBuf, EnderPickPayload> codec(
      Type<EnderPickPayload> type) {
    return StreamCodec.composite(
        ByteBufCodecs.BOOL,
        EnderPickPayload::flag,
        ByteBufCodecs.VAR_INT,
        EnderPickPayload::opening,
        (flag, opening) -> new EnderPickPayload(type, flag, opening));
  }
}
