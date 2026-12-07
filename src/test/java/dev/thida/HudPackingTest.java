package dev.thida;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

class HudPackingTest {
  @Test
  void dockFollowsCurrentBondWidthAndReflowsWithScreenWidth() {
    var widths = List.of(40, 40, 40);
    var full = HudPacking.flow(widths, 248, 0, 4, 36, 6);
    var wideBond = new ThidaHudLayout.Bounds(8, 8, 130, 55, 1f);
    var wide = ThidaHudLayout.dockEffects(240, 260, wideBond, widths, 6, 36, full, 1, List.of(wideBond));
    assertEquals(144, wide.bounds().x());
    assertEquals(40, wide.flow().cells().get(2).y());

    var shortBond = new ThidaHudLayout.Bounds(8, 8, 88, 55, 1f);
    var compact = ThidaHudLayout.dockEffects(240, 260, shortBond, widths, 6, 36, full, 1, List.of(shortBond));
    assertEquals(102, compact.bounds().x());
    assertEquals(0, compact.flow().cells().get(2).y());

    var narrow = ThidaHudLayout.dockEffects(180, 260, wideBond, widths, 6, 36, full, 1, List.of(wideBond));
    assertEquals(wideBond.bottom() + 6, narrow.bounds().y());
    assertFalse(narrow.bounds().overlaps(wideBond));
  }

  @Test
  void cooldownMovesRightOnlyWhenItOverlaps() {
    var bond = new ThidaHudLayout.Bounds(8, 8, 130, 82, 1f);
    var cards = new HudPacking.Flow(160, 40, List.of());
    var beside = ThidaHudLayout.placeEffects(420, 240, 8, 20, cards, 1, List.of(bond));
    assertEquals(bond.right() + 6, beside.x());
    assertEquals(20, beside.y());
    assertEquals(1f, beside.scale());
    assertFalse(beside.overlaps(bond));

    var clear = ThidaHudLayout.placeEffects(420, 240, 157, 20, cards, 1, List.of(bond));
    assertEquals(157, clear.x());
  }

  @Test
  void cooldownFallsBelowWhenRightLaneCannotFit() {
    var bond = new ThidaHudLayout.Bounds(8, 8, 132, 55, 1f);
    var cards = new HudPacking.Flow(116, 36, List.of());
    var below = ThidaHudLayout.placeEffects(220, 240, 8, 8, cards, 1, List.of(bond));
    assertEquals(8, below.x());
    assertEquals(bond.bottom() + 6, below.y());
    assertFalse(below.overlaps(bond));
    assertTrue(below.right() <= 216);
  }

  @Test
  void gridKeepsColumnsAlignedAndShrinksWithContent() {
    var grid = HudPacking.grid(List.of(80, 110, 100, 75), 248, 5, 4, 23, 2);
    assertEquals(grid.cells().get(0).x(), grid.cells().get(2).x());
    assertEquals(grid.cells().get(1).x(), grid.cells().get(3).x());
    assertEquals(grid.cells().get(0).width(), grid.cells().get(3).width());
    assertEquals(234, grid.width());
    assertEquals(60, grid.height());
    assertEquals(90, HudPacking.grid(List.of(80), 248, 5, 4, 23, 2).width());
    assertEquals(0, HudPacking.grid(List.of(), 248, 5, 4, 23, 2).height());
  }

  @Test
  void scaledWidthLeavesScreenMargin() {
    for (double scale : new double[] {.6, .9, 1, 1.4})
      for (int screen : new int[] {160, 320, 427, 854})
        assertTrue(HudPacking.available(screen, scale, 248) * scale <= screen - 12 + .001);
  }

  @Test
  void wrapsAndReleasesUnusedRows() {
    var many = HudPacking.flow(List.of(85, 85, 85), 190, 5, 4, 23, 6);
    assertEquals(60, many.height());
    assertEquals(184, many.width());
    assertEquals(32, many.cells().get(2).y());
    var one = HudPacking.flow(List.of(85), 190, 5, 4, 23, 6);
    assertEquals(95, one.width());
    assertEquals(33, one.height());
    assertEquals(0, HudPacking.flow(List.of(), 190, 5, 4, 23, 6).height());
  }

  @Test
  void oversizedChipAndColumnPreferenceStayInsidePanel() {
    var flow = HudPacking.flow(List.of(999, 30, 40), 150, 5, 4, 23, 1);
    assertEquals(150, flow.width());
    for (var c : flow.cells()) {
      assertTrue(c.x() >= 5);
      assertTrue(c.x() + c.width() <= flow.width() - 5);
      assertTrue(c.y() + 23 <= flow.height() - 5);
    }
    assertEquals(87, flow.height());
  }

  @Test
  void longContentIsCappedAndNarrowScreensWinOverMinimum() {
    assertEquals(224, HudPacking.limit(800, 158, 224));
    assertEquals(158, HudPacking.limit(80, 158, 224));
    assertEquals(100, HudPacking.limit(800, 158, 100));
  }
}
