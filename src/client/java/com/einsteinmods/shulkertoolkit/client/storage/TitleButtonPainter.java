package com.einsteinmods.shulkertoolkit.client.storage;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.ARGB;

/**
 * Draws a pinned window's title row button with fills, no texture: a beveled square with clipped
 * corners whose face is the window's panel colour a little lighter, and a glyph given as
 * rectangles. Plain int arithmetic: no allocation per frame.
 */
final class TitleButtonPainter {
  /** Outer size of a button: one outline pixel, one bevel pixel, a 10 pixel face. */
  static final int SIZE = 14;

  /** Where a glyph's 8x8 box starts inside the button: one pixel of air inside the face. */
  private static final int GLYPH_INSET = 3;

  private static final int GLYPH_RECT = 4;

  /** The face of vanilla's container panels, which the window tint multiplies. */
  private static final int PANEL_FACE = 0xFFC6C6C6;

  private static final int WHITE = 0xFFFFFFFF;
  private static final int OUTLINE = 0xFF000000;
  private static final int DARK_GLYPH = 0xFF262626;

  /** How far the face, its light edge and its hovered face move towards white, in 1/256. */
  private static final int FACE_LIGHTEN = 64;

  private static final int HOVERED_LIGHTEN = 128;
  private static final int LIGHT_EDGE_LIGHTEN = 160;

  /** How dark the shadow edge is against the face, in 1/255 ({@link ARGB#scaleRGB(int, int)}). */
  private static final int SHADOW_SCALE = 112;

  /** Faces darker than this (0-255 luma) get a white glyph, as tinted titles are white. */
  private static final int DARK_FACE_LUMA = 140;

  private static final int LUMA_RED = 77;
  private static final int LUMA_GREEN = 150;
  private static final int LUMA_BLUE = 29;
  private static final int CHANNEL_MAX = 255;
  private static final int SHIFT_256 = 8;

  private TitleButtonPainter() {}

  /**
   * Paints one button at ({@code left}, {@code top}) for a window whose panel is tinted {@code
   * tint} (-1 for none); {@code glyph} holds (left, top, right, bottom) rectangles in its 8x8 box.
   */
  static void paint(
      GuiGraphicsExtractor graphics, int left, int top, int[] glyph, int tint, boolean hovered) {
    int panel = ARGB.multiply(PANEL_FACE, tint);
    int face = towardWhite(panel, hovered ? HOVERED_LIGHTEN : FACE_LIGHTEN);
    int right = left + SIZE;
    int bottom = top + SIZE;
    int outline = hovered ? WHITE : OUTLINE;
    // Outline with clipped corners, then the inner corner pixels.
    graphics.fill(left + 2, top, right - 2, top + 1, outline);
    graphics.fill(left + 2, bottom - 1, right - 2, bottom, outline);
    graphics.fill(left, top + 2, left + 1, bottom - 2, outline);
    graphics.fill(right - 1, top + 2, right, bottom - 2, outline);
    graphics.fill(left + 1, top + 1, left + 2, top + 2, outline);
    graphics.fill(right - 2, top + 1, right - 1, top + 2, outline);
    graphics.fill(left + 1, bottom - 2, left + 2, bottom - 1, outline);
    graphics.fill(right - 2, bottom - 2, right - 1, bottom - 1, outline);
    // Bevel: light top and left, shadow bottom and right, as vanilla slots and buttons.
    int lightEdge = towardWhite(panel, LIGHT_EDGE_LIGHTEN);
    int shadowEdge = ARGB.scaleRGB(face, SHADOW_SCALE);
    graphics.fill(left + 2, top + 1, right - 2, top + 2, lightEdge);
    graphics.fill(left + 1, top + 2, left + 2, bottom - 2, lightEdge);
    graphics.fill(left + 2, bottom - 2, right - 2, bottom - 1, shadowEdge);
    graphics.fill(right - 2, top + 2, right - 1, bottom - 2, shadowEdge);
    graphics.fill(left + 2, top + 2, right - 2, bottom - 2, face);
    int glyphColor = luma(face) < DARK_FACE_LUMA ? WHITE : DARK_GLYPH;
    int glyphLeft = left + GLYPH_INSET;
    int glyphTop = top + GLYPH_INSET;
    for (int rect = 0; rect < glyph.length; rect += GLYPH_RECT) {
      graphics.fill(
          glyphLeft + glyph[rect],
          glyphTop + glyph[rect + 1],
          glyphLeft + glyph[rect + 2],
          glyphTop + glyph[rect + 3],
          glyphColor);
    }
  }

  private static int towardWhite(int color, int amount) {
    return ARGB.color(
        lighten(ARGB.red(color), amount),
        lighten(ARGB.green(color), amount),
        lighten(ARGB.blue(color), amount));
  }

  private static int lighten(int channel, int amount) {
    return channel + (((CHANNEL_MAX - channel) * amount) >> SHIFT_256);
  }

  private static int luma(int color) {
    return (LUMA_RED * ARGB.red(color)
            + LUMA_GREEN * ARGB.green(color)
            + LUMA_BLUE * ARGB.blue(color))
        >> SHIFT_256;
  }
}
