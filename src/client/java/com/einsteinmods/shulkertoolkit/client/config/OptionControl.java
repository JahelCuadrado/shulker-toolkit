package com.einsteinmods.shulkertoolkit.client.config;

import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.WidgetSprites;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

/**
 * One option row in the style of a YACL controller: a button-shaped box with the name on the left
 * and the value (or a control) on the right. The name turns italic while the value differs from the
 * saved one.
 *
 * <p>Holds three values: the edited one, the saved one (Undo, "changed") and the default (Reset).
 * Player edits notify the listener; programmatic sets ({@link #setQuietly}) do not.
 *
 * <p>A row takes no input while it is locked (something outside this screen decides it) or while
 * other rows leave it without effect ({@link #dependOn}); its value is kept either way.
 *
 * @param <T> option value type; values are compared with {@link Object#equals}
 */
abstract class OptionControl<T> extends AbstractWidget implements DescribedOption {
  static final int HEIGHT = 20;
  static final int TEXT_COLOR = 0xFFFFFFFF;

  /** Name and value of a row that takes no input, as vanilla's inactive buttons. */
  private static final int INACTIVE_TEXT_COLOR = 0xFFA0A0A0;

  /** Shadow under drawn controls (tick box, slider), as YACL. */
  static final int CONTROL_SHADOW_COLOR = 0xFF404040;

  /** Gap between the box edges and the name / value. */
  static final int X_PADDING = 5;

  /** Minimum gap between the name and the value. */
  private static final int NAME_VALUE_GAP = 7;

  private static final String ELLIPSIS = "...";
  private static final WidgetSprites BACKGROUND =
      new WidgetSprites(
          Identifier.withDefaultNamespace("widget/button"),
          Identifier.withDefaultNamespace("widget/button_disabled"),
          Identifier.withDefaultNamespace("widget/button_highlighted"));

  protected final Font font;
  private final Component name;
  private final T defaultValue;
  private final Consumer<T> onPlayerChange;
  private T savedValue;
  private T value;
  private boolean locked;
  private @Nullable BooleanSupplier effective;
  private List<OptionControl<?>> deciders = List.of();

  /** The rows that leave this one without effect (one: and its description); null if none do. */
  private @Nullable Component inertDescription;

  OptionControl(Font font, Component name, T initial, T defaultValue, Consumer<T> onPlayerChange) {
    super(0, 0, 0, HEIGHT, name);
    this.font = font;
    this.name = name;
    this.defaultValue = defaultValue;
    this.onPlayerChange = onPlayerChange;
    this.savedValue = initial;
    this.value = initial;
  }

  @Override
  public Component name() {
    return name;
  }

  @Override
  public final Component description() {
    return inertDescription == null ? ownDescription() : inertDescription;
  }

  /** What the option does, whatever the other rows say. */
  protected abstract Component ownDescription();

  /**
   * Greys the row out while {@code condition}, read from the edited values of other rows, is false.
   * {@code shownDeciders} are those rows: their values open the description then, or replace it
   * when there are several.
   */
  final void dependOn(BooleanSupplier condition, OptionControl<?>... shownDeciders) {
    effective = condition;
    deciders = List.of(shownDeciders);
  }

  /** Reads {@link #dependOn}'s condition again; called when any row changes. */
  final void refreshAvailability() {
    boolean inert = effective != null && !effective.getAsBoolean();
    active = !locked && !inert;
    if (!inert || deciders.isEmpty()) {
      inertDescription = null;
      return;
    }
    MutableComponent text = Component.empty();
    for (OptionControl<?> decider : deciders) {
      text.append(CommonComponents.optionNameValue(decider.name(), decider.valueText()))
          .append("\n");
    }
    // Several reasons and the description would not fit the pane, which does not scroll.
    inertDescription = deciders.size() > 1 ? text : text.append("\n").append(ownDescription());
  }

  /** Something outside this screen decides the option. */
  protected final void lock() {
    locked = true;
    active = false;
  }

  final T get() {
    return value;
  }

  /** Sets the value without notifying the listener (presets, Undo, Reset all). */
  final void setQuietly(T newValue) {
    value = newValue;
  }

  /** Sets the value as a player edit: notifies the listener when it changes. */
  protected final void setByPlayer(T newValue) {
    if (!newValue.equals(value)) {
      value = newValue;
      onPlayerChange.accept(newValue);
    }
  }

  final boolean isChanged() {
    return !value.equals(savedValue);
  }

  final boolean isDefault() {
    return value.equals(defaultValue);
  }

  /** The row's reset button: a player edit back to the default. Not on an inactive row. */
  final void resetToDefault() {
    if (active) {
      setByPlayer(defaultValue);
    }
  }

  /** Reset all. A locked row keeps its value: the player cannot see it change. */
  final void resetQuietly() {
    if (!locked) {
      value = defaultValue;
    }
  }

  final void undo() {
    value = savedValue;
  }

  final void markSaved() {
    savedValue = value;
  }

  protected final int textColor() {
    return active ? TEXT_COLOR : INACTIVE_TEXT_COLOR;
  }

  /** Value as text: shown on the right (unless the control is drawn as a shape) and narrated. */
  protected abstract Component valueText();

  /** Width taken by the control on the right, so the name can be shortened to fit. */
  protected int controlWidth() {
    return font.width(valueText());
  }

  /** Draws the value or control on the right side of the box. */
  protected void extractControl(GuiGraphicsExtractor graphics, int textY) {
    Component text = valueText();
    graphics.text(font, text, getRight() - X_PADDING - font.width(text), textY, textColor(), true);
  }

  protected final int centerY() {
    return getY() + getHeight() / 2;
  }

  @Override
  protected void extractWidgetRenderState(
      GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
    graphics.blitSprite(
        RenderPipelines.GUI_TEXTURED,
        BACKGROUND.get(active, isHoveredOrFocused()),
        getX(),
        getY(),
        getWidth(),
        getHeight());
    int textY = centerY() - font.lineHeight / 2;
    int nameWidth = getWidth() - controlWidth() - X_PADDING - NAME_VALUE_GAP;
    graphics.text(font, fittedName(nameWidth), getX() + X_PADDING, textY, textColor(), true);
    extractControl(graphics, textY);
    handleCursor(graphics);
  }

  private Component fittedName(int maxWidth) {
    String text = name.getString();
    if (font.width(text) > maxWidth) {
      text = font.plainSubstrByWidth(text, Math.max(0, maxWidth - font.width(ELLIPSIS))) + ELLIPSIS;
    }
    MutableComponent fitted = Component.literal(text);
    return isChanged() ? fitted.withStyle(ChatFormatting.ITALIC) : fitted;
  }

  @Override
  protected void updateWidgetNarration(NarrationElementOutput output) {
    output.add(NarratedElementType.TITLE, CommonComponents.optionNameValue(name, valueText()));
    output.add(NarratedElementType.HINT, description());
  }
}
