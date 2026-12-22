package com.einsteinmods.shulkertoolkit.network;

import com.einsteinmods.shulkertoolkit.ShulkerToolkit;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Client → server, right after every {@link PlayerPreferencesPayload}: whether trades are paid from
 * the player's shulker boxes. On its own because 1.3 reads the format of that payload; for a client
 * that never sends this one, trades follow its crafting option.
 */
public record TradeOptionPayload(boolean enabled) implements CustomPacketPayload {
  public static final Type<TradeOptionPayload> TYPE =
      new Type<>(ShulkerToolkit.id("trade_from_boxes"));

  public static final StreamCodec<RegistryFriendlyByteBuf, TradeOptionPayload> CODEC =
      StreamCodec.composite(
          ByteBufCodecs.BOOL, TradeOptionPayload::enabled, TradeOptionPayload::new);

  @Override
  public Type<TradeOptionPayload> type() {
    return TYPE;
  }
}
