package dev.thida;

import java.util.List;
import net.minecraft.client.Minecraft;

/** Shared bounds keep drawing and mouse hit boxes in the same coordinate space. */
final class ThidaHudLayout {
  static final int TOP_LEFT_MARGIN = 8;
  private static final int PANEL_GAP = 6;

  static int available(double scale, int cap) {
    return HudPacking.available(
        Minecraft.getInstance().getWindow().getGuiScaledWidth(), scale, cap);
  }

  record Bounds(int x, int y, int width, int height, float scale) {
    boolean contains(double mx, double my) {
      return mx >= x && my >= y && mx < x + width && my < y + height;
    }

    int right() {
      return x + width;
    }

    int bottom() {
      return y + height;
    }

    boolean overlaps(Bounds other) {
      return x < other.right() && right() > other.x && y < other.bottom() && bottom() > other.y;
    }
  }

  record Placement(HudPacking.Flow flow, Bounds bounds) {}

  static Placement dockEffects(
      int sw,
      int sh,
      Bounds bond,
      List<Integer> widths,
      int columns,
      int cardHeight,
      HudPacking.Flow fullFlow,
      double scale,
      List<Bounds> panels) {
    int right = bond.right() + PANEL_GAP;
    int laneWidth = Math.min(fullFlow.width(), (int) Math.floor((sw - 4 - right) / scale));
    // A row can wrap into the lane, but a single card must keep its full width.
    if (widths.stream().allMatch(width -> width <= laneWidth)) {
      var sideFlow = HudPacking.flow(widths, laneWidth, 0, 4, cardHeight, columns);
      var beside = fit(sw, sh, right, bond.y(), sideFlow.width(), sideFlow.height(), scale);
      if (beside.x() == right
          && beside.y() == bond.y()
          && beside.scale() >= scale - .001
          && panels.stream().noneMatch(beside::overlaps)) return new Placement(sideFlow, beside);
    }
    return new Placement(
        fullFlow, placeEffects(sw, sh, bond.x(), bond.bottom() + PANEL_GAP, fullFlow, scale, panels));
  }

  static Bounds fit(int x, int y, int width, int height, double requestedScale) {
    var window = Minecraft.getInstance().getWindow();
    return fit(
        window.getGuiScaledWidth(), window.getGuiScaledHeight(), x, y, width, height, requestedScale);
  }

  static Bounds placeEffects(
      int sw, int sh, int x, int y, HudPacking.Flow flow, double scale, List<Bounds> panels) {
    int width = Math.max(1, flow.width()), height = Math.max(1, flow.height());
    var preferred = fit(sw, sh, x, y, width, height, scale);
    var overlapping = panels.stream().filter(preferred::overlaps).toList();
    if (overlapping.isEmpty()) return preferred;

    int right = overlapping.stream().mapToInt(Bounds::right).max().orElseThrow();
    int bottom = overlapping.stream().mapToInt(Bounds::bottom).max().orElseThrow();
    var beside = fit(sw, sh, right + PANEL_GAP, preferred.y(), width, height, preferred.scale());
    if (beside.x() >= right + PANEL_GAP && panels.stream().noneMatch(beside::overlaps)) return beside;

    var below = fit(sw, sh, preferred.x(), bottom + PANEL_GAP, width, height, preferred.scale());
    if (panels.stream().noneMatch(below::overlaps)) return below;

    var topRight = fit(sw, sh, sw - preferred.width() - 4, 4, width, height, preferred.scale());
    if (panels.stream().noneMatch(topRight::overlaps)) return topRight;
    var topLeft = fit(sw, sh, 4, 4, width, height, preferred.scale());
    return panels.stream().noneMatch(topLeft::overlaps) ? topLeft : preferred;
  }

  private static Bounds fit(
      int sw, int sh, int x, int y, int width, int height, double requestedScale) {
    float scale =
        (float)
            Math.min(
                requestedScale,
                Math.min(
                    (sw - 8) / (double) Math.max(1, width),
                    Math.max(1, sh - 82) / (double) Math.max(1, height)));
    int w = Math.max(1, (int) Math.ceil(width * scale));
    int h = Math.max(1, (int) Math.ceil(height * scale));
    x = Math.clamp(x, 4, Math.max(4, sw - w - 4));
    y = Math.clamp(y, 4, Math.max(4, sh - h - 4));
    // Vanilla hotbar, hearts and food occupy the central bottom strip.
    if (x < sw / 2 + 110 && x + w > sw / 2 - 110 && y + h > sh - 74) y = Math.max(4, sh - 74 - h);
    // Prefer a side lane; only reduce scale further when neither side can hold the panel.
    if (x < sw / 2 + 12 && x + w > sw / 2 - 12 && y < sh / 2 + 12 && y + h > sh / 2 - 12) {
      if (w > sw / 2 - 18) {
        scale = (float) Math.min(scale, Math.max(1, sw / 2 - 18) / (double) Math.max(1, width));
        w = Math.max(1, (int) Math.ceil(width * scale));
        h = Math.max(1, (int) Math.ceil(height * scale));
      }
      x = x < sw / 2 ? 4 : sw - w - 4;
    }
    return new Bounds(x, y, w, h, scale);
  }

  private ThidaHudLayout() {}
}
