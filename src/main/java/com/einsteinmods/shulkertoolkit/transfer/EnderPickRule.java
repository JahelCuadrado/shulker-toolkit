package com.einsteinmods.shulkertoolkit.transfer;

import com.einsteinmods.shulkertoolkit.network.EnderPickPayload;
import com.einsteinmods.shulkertoolkit.server.EnderChestSync;
import com.einsteinmods.shulkertoolkit.server.ServerPlayerSessions;
import java.util.function.BooleanSupplier;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.stats.Stats;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.component.Tool;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;

/**
 * The optional rule "using the carried ender chest needs a pickaxe with Silk Touch": the one place
 * that says whether it is active for a player, whether they carry such a pickaxe, and that wears
 * it. Both sides ask here, so the client's prediction matches the server.
 *
 * <p>Clicks, crafting, picks and counts only need the pickaxe ({@link #allowsUse}). Opening an
 * ender window also wears it, once ({@link #openWindow}); clicks in that window then need the
 * opening, not the pickaxe, which may have broken on it ({@link #allowsWindowClick}).
 *
 * <p>Cost: with the rule off, one supplier call (client) or map lookup (server) per action; active,
 * one pass over 37 slots per action. Never per tick. Measured on the server with every slot a
 * pickaxe without Silk Touch, the longest pass: the rule alone 2.6 ns off, 0.45 µs on (pickaxe in
 * the offhand, the last slot read, or absent); a right click on the ender chest item 0.16 µs off,
 * 0.63 µs on with the pickaxe and 0.46 µs refused; a {@code DepthStorage} 0.03 µs off, 0.50 µs on
 * (2026-12-22, dev-only harness, M-series Mac).
 */
public final class EnderPickRule {
  /** {@link #pickaxeSlot} result when the player carries no valid pickaxe. */
  public static final int NO_SLOT = -1;

  /** What mining a block costs a pickaxe whose {@code Tool} component is missing. */
  private static final int DEFAULT_WEAR = 1;

  /** Any ender chest slot: {@link EnderChestSync#sendSlot} is sent for its side effect. */
  private static final int ANY_ENDER_SLOT = 0;

  /** Vanilla {@code LivingEntity#breakItem}: volume, pitch and particles of a broken item. */
  private static final float BREAK_VOLUME = 0.8F;

  private static final float BREAK_PITCH = 0.8F;
  private static final float BREAK_PITCH_RANGE = 0.4F;
  private static final int BREAK_PARTICLES = 5;
  private static final double BREAK_PARTICLE_DROP = 0.3;
  private static final double BREAK_PARTICLE_SPREAD = 0.1;
  private static final double BREAK_PARTICLE_SPEED = 0.05;

  /** Set by the client entrypoint; a dedicated server never asks for a client player. */
  private static BooleanSupplier clientRequires = () -> false;

  private EnderPickRule() {}

  public static void installClientCheck(BooleanSupplier requires) {
    clientRequires = requires;
  }

  /**
   * Whether the rule binds {@code player} now: required by server or player, not in creative nor
   * for a spectator, who only looks (the server refuses all their clicks).
   */
  public static boolean isActive(Player player) {
    boolean required =
        player.level().isClientSide()
            ? clientRequires.getAsBoolean()
            : ServerPlayerSessions.requiresPickaxe(player.getUUID());
    return required && !player.hasInfiniteMaterials() && !player.isSpectator();
  }

  /** Whether {@code player} may use the carried ender chest: rule off, or a valid pickaxe. */
  public static boolean allowsUse(Player player) {
    return !isActive(player) || pickaxeSlot(player) != NO_SLOT;
  }

  /**
   * The inventory index of the pickaxe that counts and wears: the first one with Silk Touch in the
   * hotbar, then the main inventory, then the offhand. Never one inside a container.
   */
  public static int pickaxeSlot(Player player) {
    Inventory inventory = player.getInventory();
    for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
      if (isValidPickaxe(inventory.getItem(slot))) {
        return slot;
      }
    }
    return isValidPickaxe(inventory.getItem(Inventory.SLOT_OFFHAND))
        ? Inventory.SLOT_OFFHAND
        : NO_SLOT;
  }

  private static boolean isValidPickaxe(ItemStack stack) {
    if (!stack.is(ItemTags.PICKAXES)) {
      return false;
    }
    ItemEnchantments enchantments =
        stack.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
    for (Holder<Enchantment> enchantment : enchantments.keySet()) {
      if (enchantment.is(Enchantments.SILK_TOUCH)) {
        return true;
      }
    }
    return false;
  }

  /**
   * The client opened its first window through the ender chest: checks the pickaxe again, wears it
   * and remembers the opening until {@link #closeWindow}. A repeated message costs nothing; without
   * a pickaxe the client is told to close the window.
   *
   * @param opening the client's number for this opening, sent back in a refusal
   */
  public static void openWindow(ServerPlayer player, int opening) {
    boolean paid = ServerPlayerSessions.enderWindowOpen(player.getUUID());
    boolean pays = !paid && isActive(player) && !player.isDeadOrDying();
    int slot = pays ? pickaxeSlot(player) : NO_SLOT;
    ServerPlayerSessions.setEnderWindow(player.getUUID(), paid || slot != NO_SLOT, opening);
    if (slot != NO_SLOT) {
      wear(player, slot);
    } else if (pays) {
      refuseWindow(player);
    }
  }

  /** The last window through the ender chest closed, or the player respawned. */
  public static void closeWindow(ServerPlayer player) {
    ServerPlayerSessions.setEnderWindow(
        player.getUUID(), false, ServerPlayerSessions.enderOpening(player.getUUID()));
  }

  /** Server: whether a click in a window through the ender chest may act. */
  static boolean allowsWindowClick(Player player) {
    return !isActive(player) || ServerPlayerSessions.enderWindowOpen(player.getUUID());
  }

  /**
   * Tells the client that its ender windows have no opening on the server (a stale inventory, or a
   * client that never opened one), so it closes them. Names the last opening the client told: a
   * refusal still on its way when the player opens again is about an older one, and the client
   * ignores it. Clients of 1.3.0 and older only see their clicks do nothing.
   */
  static void refuseWindow(Player player) {
    if (player instanceof ServerPlayer serverPlayer
        && serverPlayer.connection != null
        && ServerPlayNetworking.canSend(serverPlayer, EnderPickPayload.WINDOW)) {
      ServerPlayNetworking.send(
          serverPlayer,
          EnderPickPayload.window(
              pickaxeSlot(player) == NO_SLOT, ServerPlayerSessions.enderOpening(player.getUUID())));
    }
  }

  /** Wears the pickaxe as vanilla {@code Item#mineBlock} does for one block. */
  private static void wear(ServerPlayer player, int slot) {
    Inventory inventory = player.getInventory();
    ItemStack pickaxe = inventory.getItem(slot);
    Tool tool = pickaxe.get(DataComponents.TOOL);
    int damage = tool == null ? DEFAULT_WEAR : tool.damagePerBlock();
    if (slot == inventory.getSelectedSlot()) {
      pickaxe.hurtAndBreak(damage, player, EquipmentSlot.MAINHAND);
    } else if (slot == Inventory.SLOT_OFFHAND) {
      pickaxe.hurtAndBreak(damage, player, EquipmentSlot.OFFHAND);
      // Most menus have no offhand slot, so the menu sync would leave the client's copy stale.
      player.connection.send(inventory.createInventoryUpdatePacket(slot));
      if (pickaxe.isEmpty()) {
        // That packet does not count as an inventory change on the client, an ender chest slot
        // does: the "+" marker and an open recipe book then see that the pickaxe is gone.
        EnderChestSync.sendSlot(player, ANY_ENDER_SLOT);
      }
    } else {
      pickaxe.hurtAndBreak(
          damage, player.level(), player, broken -> playBreakOutsideHands(player, broken));
    }
  }

  /**
   * What vanilla {@code ServerPlayer#onEquippedItemBroken} shows and counts, for an item in no
   * hand: its entity event would draw whatever the hand holds.
   */
  private static void playBreakOutsideHands(ServerPlayer player, ItemStack broken) {
    Holder<SoundEvent> sound = broken.get(DataComponents.BREAK_SOUND);
    if (sound != null) {
      float pitch = BREAK_PITCH + player.getRandom().nextFloat() * BREAK_PITCH_RANGE;
      player.level().playSound(null, player, sound, player.getSoundSource(), BREAK_VOLUME, pitch);
    }
    player
        .level()
        .sendParticles(
            new ItemParticleOption(ParticleTypes.ITEM, ItemStackTemplate.fromNonEmptyStack(broken)),
            player.getX(),
            player.getEyeY() - BREAK_PARTICLE_DROP,
            player.getZ(),
            BREAK_PARTICLES,
            BREAK_PARTICLE_SPREAD,
            BREAK_PARTICLE_SPREAD,
            BREAK_PARTICLE_SPREAD,
            BREAK_PARTICLE_SPEED);
    player.awardStat(Stats.ITEM_BROKEN.get(broken.getItem()));
  }
}
