package dev.thida;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.nbt.CompoundTag;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;

/** Faces resolve through the actual client player/PlayerInfo skin (including FragmentSkin). */
@EventBusSubscriber(modid = "thida", value = Dist.CLIENT)
public final class ThidaBondHud {
  private static final Map<UUID, PlayerSkin> SKINS = new HashMap<>();
  private static final int DETAIL_X = 57;
  private static final double RECIPIENT_SCALE = .9;

  private record Row(String kind, CompoundTag data) {}

  private ThidaBondHud() {}

  @SubscribeEvent
  public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
    SKINS.clear();
  }

  private static PlayerSkin skin(UUID id) {
    var mc = Minecraft.getInstance();
    if (mc.level != null
        && mc.level.getPlayerByUUID(id)
            instanceof net.minecraft.client.player.AbstractClientPlayer player)
      SKINS.put(id, player.getSkin());
    else if (mc.getConnection() != null && mc.getConnection().getPlayerInfo(id) != null)
      SKINS.put(id, mc.getConnection().getPlayerInfo(id).getSkin());
    return SKINS.getOrDefault(id, DefaultPlayerSkin.get(id));
  }

  private static ArrayList<Row> rows() {
    var result = new ArrayList<Row>();
    var state = ThidaHudState.snapshot();
    if (!state.getBoolean("thida")) return result;
    for (String kind : new String[] {"narotra_doll", "nilakan_doll", "parasite", "heart"}) {
      var n = state.getCompound(kind);
      if (!n.getString("id").isEmpty()) result.add(new Row(kind, n));
    }
    return result;
  }

  @SubscribeEvent
  public static void render(RenderGuiEvent.Post event) {
    var mc = Minecraft.getInstance();
    if (mc.player == null
        || mc.options.hideGui
        || mc.screen != null
        || !ThidaHudConfig.VISIBLE.get()) return;
    var statuses = recipientStatuses();
    var flow = recipientFlow(statuses);
    var recipient = statuses.isEmpty() ? null : recipientBounds(flow);
    drawBonds(event.getGuiGraphics(), rows(), recipient);
    if (recipient != null) drawRecipient(event.getGuiGraphics(), statuses, flow, recipient);
  }

  private static String icon(Row row) {
    return row.kind().replace("_doll", "");
  }

  static int numberWidth(CompoundTag n) {
    // Reserve by maximum HP magnitude; changing current HP cannot resize the card.
    int digits =
        Math.max(
            3,
            Math.min(
                7, Long.toString(Math.max(1, (long) Math.ceil(n.getFloat("maxHp")))).length()));
    int digitWidth = 0;
    for (int digit = 0; digit <= 9; digit++)
      digitWidth = Math.max(digitWidth, ThidaGui.width(Integer.toString(digit)));
    return digitWidth * digits * 2 + ThidaGui.width(" / ");
  }

  private static int bondWidth(List<Row> rows) {
    int wanted = ThidaGui.width(ThidaMessages.text("ui.thida.bondhud.drawbonds.4")) + 14;
    for (var row : rows) {
      int name = ThidaGui.width(row.data().getString("name"));
      int detail =
          ThidaGui.width(ThidaMessages.text("hud.thida.kind." + icon(row)))
              + 8
              + (row.data().getBoolean("available")
                  ? numberWidth(row.data())
                  : ThidaGui.width(row.data().getString("status")));
      wanted = Math.max(wanted, DETAIL_X + 7 + Math.max(name, detail));
    }
    return HudPacking.limit(wanted, 158, ThidaHudLayout.available(1, 232));
  }

  static ThidaHudLayout.Bounds visibleBondBounds(ThidaHudLayout.Bounds recipient) {
    var rows = rows();
    return rows.isEmpty() ? null : bondBounds(rows.size(), bondWidth(rows), recipient);
  }

  private static ThidaHudLayout.Bounds bondBounds(
      int rowCount, int width, ThidaHudLayout.Bounds recipient) {
    int height = 21 + rowCount * 34;
    int margin = ThidaHudLayout.TOP_LEFT_MARGIN;
    var window = Minecraft.getInstance().getWindow();
    // Keep the corner anchor by fitting to whichever side of the crosshair has more room.
    double scale = Math.min(1, Math.max(
        Math.max(1, window.getGuiScaledWidth() / 2 - 13 - margin) / (double) width,
        Math.max(1, window.getGuiScaledHeight() / 2 - 13 - margin) / (double) height));
    var area = ThidaHudLayout.fit(margin, margin, width, height, scale);
    if (recipient != null && area.overlaps(recipient) && recipient.y() > margin + 6)
      return ThidaHudLayout.fit(
          area.x(), area.y(), width, height,
          Math.min(area.scale(), (recipient.y() - area.y() - 6) / (double) height));
    return area;
  }

  private static void drawBonds(GuiGraphics g, List<Row> rows, ThidaHudLayout.Bounds recipient) {
    if (rows.isEmpty()) return;
    var mc = Minecraft.getInstance();
    int width = bondWidth(rows);
    var area = bondBounds(rows.size(), width, recipient);
    g.pose().pushPose();
    g.pose().translate(area.x(), area.y(), 0);
    g.pose().scale(area.scale(), area.scale(), 1);
    ThidaHudTheme.panel(g, 0, 0, width, 21 + rows.size() * 34, ThidaHudTheme.ACTIVE);
    ThidaGui.text(
        g, ThidaMessages.text("ui.thida.bondhud.drawbonds.4"), 7, 6, width - 14, ThidaHudTheme.INK);
    ThidaHudTheme.rule(g, 7, 17, width - 14);
    for (int i = 0; i < rows.size(); i++) {
      var row = rows.get(i);
      var n = row.data();
      int ry = 19 + i * 34;
      int room = width - DETAIL_X - 7;
      boolean available = n.getBoolean("available");
      if (row.kind().equals("heart")) {
        ThidaGui.icon(g, "heart", 11, ry + 7, 1);
      } else {
        String doll = row.kind().equals("parasite") ? "parasite_doll" : row.kind();
        int state = ThidaDollModels.PLAIN;
        if (ThidaTooltips.passive(doll)) {
          if (n.hasUUID("itemInstance"))
            state =
                ThidaHudState.dollVisualState(
                    mc.player.getStringUUID(), doll, n.getUUID("itemInstance"));
        }
        ThidaDollModels.draw(g, doll, state, 4, ry, 30);
      }
      try {
        g.fill(34, ry + 5, 54, ry + 25, 0xFF8B604A);
        PlayerFaceRenderer.draw(g, skin(UUID.fromString(n.getString("id"))), 35, ry + 6, 18);
      } catch (IllegalArgumentException ignored) {
      }
      ThidaGui.text(g, n.getString("name"), DETAIL_X, ry + 2, room, ThidaHudTheme.INK);
      String kind = ThidaMessages.text("hud.thida.kind." + icon(row));
      String value =
          available
              ? String.format(
                  java.util.Locale.ROOT, "%.0f / %.0f", n.getFloat("hp"), n.getFloat("maxHp"))
              : n.getString("status");
      if (!available && value.isBlank()) value = ThidaMessages.text("hud.thida.paused");
      int valueWidth =
          Math.min(Math.max(0, room - 30), available ? numberWidth(n) : ThidaGui.width(value));
      ThidaGui.text(
          g, kind, DETAIL_X, ry + 15, Math.max(0, room - 6 - valueWidth), ThidaHudTheme.SECONDARY);
      ThidaGui.fittedText(
          g,
          value,
          width - 7 - valueWidth,
          ry + 15,
          valueWidth,
          available ? ThidaHudTheme.ACTIVE : ThidaHudTheme.RESTING);
      if (available) {
        float health = n.getFloat("maxHp") > 0 ? n.getFloat("hp") / n.getFloat("maxHp") : 0;
        ThidaHudTheme.bar(g, DETAIL_X, ry + 28, Math.min(108, room), health, ThidaHudTheme.ACTIVE);
      } else {
        // Never present cached offline HP as a current measurement.
        ThidaGui.text(
            g,
            ThidaMessages.text("hud.thida.hp_unknown"),
            DETAIL_X,
            ry + 26,
            room,
            ThidaHudTheme.SECONDARY);
      }
    }
    g.pose().popPose();
  }

  private record Status(String icon, String label, long ticks) {}

  private static ArrayList<Status> recipientStatuses() {
    var data = ThidaHudState.snapshot().getCompound("recipient");
    var result = new ArrayList<Status>();
    if (data.getBoolean("active"))
      result.add(
          new Status(
              "heart",
              ThidaMessages.text(
                  data.getBoolean("used") ? "hud.thida.save_used" : "hud.thida.save_ready"),
              0));
    String[] keys = {"ward", "speed", "invulnerable"};
    String[] icons = {"ward", "speed", "shield"};
    for (int i = 0; i < keys.length; i++) {
      long ticks = ThidaHudState.remaining(data.getLong(keys[i]));
      if (ticks > 0)
        result.add(new Status(icons[i], ThidaMessages.text("hud.thida.status." + keys[i]), ticks));
    }
    return result;
  }

  private static HudPacking.Flow recipientFlow(List<Status> statuses) {
    var widths = new ArrayList<Integer>();
    for (var status : statuses)
      widths.add(
          26
              + ThidaGui.width(status.label())
              + (status.ticks() > 0 ? ThidaGui.width(" 888:88") : 0));
    return HudPacking.grid(widths, ThidaHudLayout.available(RECIPIENT_SCALE, 248), 5, 4, 23, 2);
  }

  static ThidaHudLayout.Bounds visibleRecipientBounds() {
    var statuses = recipientStatuses();
    return statuses.isEmpty() ? null : recipientBounds(recipientFlow(statuses));
  }

  private static ThidaHudLayout.Bounds recipientBounds(HudPacking.Flow flow) {
    var window = Minecraft.getInstance().getWindow();
    double scale = RECIPIENT_SCALE;
    int bottom = window.getGuiScaledHeight() - 80;
    int topLimit = window.getGuiScaledHeight() / 2 + 14;
    // At very small GUI sizes, fit between crosshair and the vanilla bars.
    if (bottom > topLimit)
      scale = Math.min(scale, (bottom - topLimit) / (double) Math.max(1, flow.height()));
    else scale = Math.min(scale, Math.max(1, bottom - 4) / (double) Math.max(1, flow.height()));
    scale = Math.min(scale, (window.getGuiScaledWidth() - 12) / (double) Math.max(1, flow.width()));
    int width = (int) Math.ceil(flow.width() * scale);
    int height = (int) Math.ceil(flow.height() * scale);
    return ThidaHudLayout.fit(
        (window.getGuiScaledWidth() - width) / 2,
        bottom - height,
        Math.max(1, flow.width()),
        Math.max(1, flow.height()),
        scale);
  }

  private static void drawRecipient(
      GuiGraphics g, List<Status> statuses, HudPacking.Flow flow, ThidaHudLayout.Bounds area) {
    g.pose().pushPose();
    g.pose().translate(area.x(), area.y(), 0);
    g.pose().scale(area.scale(), area.scale(), 1);
    for (int i = 0; i < statuses.size(); i++) {
      var s = statuses.get(i);
      var c = flow.cells().get(i);
      ThidaGui.icon(g, s.icon(), c.x() + 2, c.y() + 3, 1);
      int timerWidth = s.ticks() > 0 ? ThidaGui.width("888:88") : 0;
      ThidaHudTheme.floatingText(
          g,
          s.label(),
          c.x() + 22,
          c.y() + 7,
          c.width() - 24 - (timerWidth > 0 ? timerWidth + 4 : 0),
          false);
      if (timerWidth > 0)
        ThidaHudTheme.floatingText(
            g,
            ThidaHudState.time(s.ticks()),
            c.x() + c.width() - timerWidth - 2,
            c.y() + 7,
            timerWidth,
            true);
    }
    g.pose().popPose();
  }
}
