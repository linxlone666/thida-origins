package dev.thida;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;

@EventBusSubscriber(modid = "thida", value = Dist.CLIENT)
public final class ThidaHud {
  private static final int BADGE_HEIGHT = 43;
  private static CompoundTag previous;
  private static long revision = -1;

  public static String cooldown(String key) {
    long ticks =
        ThidaHudState.remaining(ThidaHudState.snapshot().getCompound("cooldowns").getLong(key));
    return ticks > 0
        ? ThidaHudState.time(ticks)
        : ThidaMessages.text("ui.thida.bondhud.drawrecipient.4");
  }

  @SubscribeEvent
  public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
    ThidaHudState.accept(new CompoundTag());
    ThidaHudState.acceptRuen(null);
    previous = null;
    revision = -1;
  }

  @SubscribeEvent
  public static void tick(ClientTickEvent.Post event) {
    Minecraft mc = Minecraft.getInstance();
    if (mc.player == null || mc.level == null || mc.isPaused()) return;
    ThidaHudState.tick();
    if (revision == ThidaHudState.revision()) return;
    revision = ThidaHudState.revision();
    CompoundTag next = ThidaHudState.snapshot();
    if (previous != null && previous.getString("player").equals(next.getString("player")))
      detectChanges(previous, next);
    previous = next;
  }

  private static void detectChanges(CompoundTag old, CompoundTag next) {
    if (!next.getBoolean("thida")) return;
    var before = old.getCompound("cooldowns");
    var after = next.getCompound("cooldowns");
    for (String key : before.getAllKeys())
      if (before.getLong(key) > 0 && after.getLong(key) == 0) {
        ThidaSpellSounds.ready();
        return;
      }
  }

  private record Badge(
      String icon,
      String doll,
      int spell,
      HudTimeline.Phase phase,
      long ticks,
      int total,
      boolean sustained) {}

  private static void add(
      List<Badge> badges,
      String icon,
      String doll,
      int spell,
      long active,
      long cd,
      int activeTotal,
      int cdTotal,
      boolean sustained) {
    HudTimeline.Phase phase = HudTimeline.phase(active, cd, sustained);
    if (phase != HudTimeline.Phase.HIDDEN)
      badges.add(
          new Badge(
              icon,
              doll,
              spell,
              phase,
              HudTimeline.shownTicks(active, cd),
              phase == HudTimeline.Phase.ACTIVE ? activeTotal : cdTotal,
              sustained));
  }

  @SubscribeEvent
  public static void render(RenderGuiEvent.Post event) {
    Minecraft mc = Minecraft.getInstance();
    if (mc.player == null
        || mc.options.hideGui
        || mc.getDebugOverlay().showDebugScreen()
        || mc.screen != null
        || !ThidaHudConfig.VISIBLE.get()) return;
    draw(event.getGuiGraphics(), ThidaHudState.snapshot());
  }

  private static ThidaHudLayout.Placement placement(List<Badge> badges) {
    var widths = new ArrayList<Integer>();
    int timerWidth = ThidaGui.width("888:88") + 8;
    for (var badge : badges)
      widths.add(Math.max(badge.spell() >= 0 ? 47 : 37, timerWidth));
    double scale = .9;
    int columns = 6;
    var flow =
        HudPacking.flow(widths, ThidaHudLayout.available(scale, 248), 0, 4, BADGE_HEIGHT, columns);
    var recipient = ThidaBondHud.visibleRecipientBounds();
    var bond = ThidaBondHud.visibleBondBounds(recipient);
    var panels = new ArrayList<ThidaHudLayout.Bounds>(2);
    if (bond != null) panels.add(bond);
    if (recipient != null) panels.add(recipient);
    var window = Minecraft.getInstance().getWindow();
    int sw = window.getGuiScaledWidth(), sh = window.getGuiScaledHeight();
    if (bond != null)
      return ThidaHudLayout.dockEffects(
          sw, sh, bond, widths, columns, BADGE_HEIGHT, flow, scale, panels);
    int margin = ThidaHudLayout.TOP_LEFT_MARGIN;
    return new ThidaHudLayout.Placement(
        flow, ThidaHudLayout.placeEffects(sw, sh, margin, margin, flow, scale, panels));
  }

  private static List<Badge> badges(CompoundTag data) {
    List<Badge> badges = new ArrayList<>();
    if (data.getBoolean("thida")) {
      String[][] effects = {{"weak", "bleed", "vulnerable"}, {"shield", "cleanse", "heal_speed"}};
      String[] dolls = {"nilakan_doll", "narotra_doll"};
      for (int i = 0; i < 2; i++) {
        for (int mode = 0; mode < 3; mode++) {
          String key = dolls[i] + "_" + mode;
          add(
              badges,
              effects[i][mode],
              dolls[i],
              mode,
              ThidaHudState.remaining(data.getCompound("activeEffects").getLong(key)),
              ThidaGui.remaining(data, "cd_effect_" + key),
              mode == 1 ? 100 : data.getInt("effectDuration"),
              data.getInt("effectTotal"),
              false);
        }
        // Doll suspension and each spell cooldown have separate timelines.
        add(
            badges,
            i == 0 ? "nilakan" : "narotra",
            dolls[i],
            -1,
            0,
            ThidaGui.remaining(data, "cd_" + dolls[i]),
            0,
            data.getInt("releaseTotal"),
            false);
      }
      add(
          badges,
          "parasite",
          "parasite_doll",
          -1,
          0,
          ThidaGui.remaining(data, "cd_parasite_doll"),
          0,
          data.getInt("releaseTotal"),
          data.getBoolean("armed") || !data.getCompound("parasite").getString("id").isEmpty());
      add(
          badges,
          "heart",
          null,
          -1,
          0,
          ThidaGui.remaining(data, "cd_heart_doll"),
          0,
          data.getInt("releaseTotal"),
          !data.getCompound("heart").getString("id").isEmpty());
      add(
          badges,
          "domain",
          null,
          -1,
          ThidaHudState.remaining(data.getLong("domain")),
          ThidaGui.remaining(data, "cd_domain_talisman"),
          data.getInt("domainTotal"),
          data.getInt("domainCooldownTotal"),
          false);
      if (data.getInt("gaze") > 0)
        add(
            badges,
            "narotra",
            "narotra_doll",
            -1,
            data.getInt("gaze"),
            0,
            data.getInt("gazeRequired"),
            0,
            false);
    }
    if (!data.getString("guardian").isEmpty())
      add(badges, "heart", null, -1, 0, 0, 0, 0, true);
    add(
        badges,
        "shield",
        null,
        -1,
        ThidaHudState.remaining(data.getLong("invulnerable")),
        0,
        100,
        0,
        false);
    return badges;
  }

  static ThidaHudLayout.Bounds visibleEffectBounds() {
    var badges = badges(ThidaHudState.snapshot());
    return badges.isEmpty() ? null : placement(badges).bounds();
  }

  private static void draw(net.minecraft.client.gui.GuiGraphics g, CompoundTag data) {
    if (!data.getString("player").equals(Minecraft.getInstance().player.getStringUUID())) return;
    var badges = badges(data);
    if (badges.isEmpty()) return;
    var layout = placement(badges);
    var flow = layout.flow();
    var area = layout.bounds();
    g.pose().pushPose();
    g.pose().translate(area.x(), area.y(), 0);
    g.pose().scale(area.scale(), area.scale(), 1);
    for (int i = 0; i < badges.size(); i++) {
      Badge badge = badges.get(i);
      var cell = flow.cells().get(i);
      int bx = cell.x(), by = cell.y(), width = cell.width();
      boolean active = badge.phase() == HudTimeline.Phase.ACTIVE;
      int color = active ? ThidaHudTheme.ACTIVE : ThidaHudTheme.RESTING;
      ThidaHudTheme.panel(g, bx, by, width, BADGE_HEIGHT, color);
      drawPortrait(g, badge, bx, by, width, active);
      String timer = badge.sustained() ? "∞" : ThidaHudState.time(badge.ticks());
      ThidaGui.text(
          g,
          timer,
          bx + Math.max(2, (width - ThidaGui.width(timer)) / 2),
          by + 29,
          width - 4,
          color);
      float progress =
          badge.sustained()
              ? 1
              : active
                  ? badge.ticks() / (float) Math.max(1, badge.total())
                  : ThidaGui.progress(badge.ticks(), badge.total());
      ThidaHudTheme.bar(g, bx + 4, by + 38, width - 8, progress, color);
    }
    g.pose().popPose();
  }

  private static void drawPortrait(
      net.minecraft.client.gui.GuiGraphics g,
      Badge badge,
      int x,
      int y,
      int width,
      boolean active) {
    if (badge.doll() == null) {
      ThidaGui.icon(g, badge.icon(), x + (width - 16) / 2, y + 7, 1);
      return;
    }
    int state =
        badge.spell() >= 0 && active
            ? ThidaDollModels.FIRST_SPELL + badge.spell()
            : active ? ThidaDollModels.PLAIN : ThidaDollModels.COOLDOWN;
    int portraitWidth = badge.spell() >= 0 ? width - 12 : width;
    ThidaDollModels.draw(g, badge.doll(), state, x + (portraitWidth - 27) / 2, y + 2, 27);
    if (badge.spell() >= 0) {
      var pose = g.pose();
      pose.pushPose();
      pose.translate(x + width - 17, y + 12, 200);
      pose.scale(.75f, .75f, 1);
      ThidaGui.icon(g, badge.icon(), 0, 0, 1);
      pose.popPose();
    }
  }

  private ThidaHud() {}
}
