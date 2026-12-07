package dev.thida;

import com.mojang.logging.LogUtils;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderFrameEvent;

/** Opt-in client-only samples in a disposable world. No gameplay requests are sent. */
@EventBusSubscriber(modid = "thida", value = Dist.CLIENT)
public final class HudPreviewSmoke {
  private static long started, next;
  private static boolean opening;
  private static int frames, stage;
  private static int mode;

  @SubscribeEvent
  public static void frame(RenderFrameEvent.Post event) {
    if (!Boolean.getBoolean("thida.hudPreview")) return;
    var mc = Minecraft.getInstance();
    long now = System.nanoTime();
    if (started == 0) started = now;
    if (now - started > 240_000_000_000L) {
      mc.stop();
      return;
    }
    if (!opening && mc.getOverlay() == null && mc.screen instanceof TitleScreen && ++frames > 40) {
      opening = true;
      mc.createWorldOpenFlows().openWorld("hud-preview", () -> mc.setScreen(new TitleScreen()));
    }
    if (mc.player == null || mc.level == null || mc.getOverlay() != null) return;
    ThidaHudState.accept(sample(mc));
    if (now < next) return;
    next = now + 2_000_000_000L;
    try {
      switch (stage++) {
        case 0 -> {
          var hpProbe = new CompoundTag();
          for (int max : new int[] {100, 999, 1000, 9999, 1000000}) {
            hpProbe.putFloat("maxHp", max);
            for (int hp : new int[] {1, 10, 100, max}) {
              String label = hp + " / " + max;
              require(
                  ThidaGui.width(label) <= ThidaBondHud.numberWidth(hpProbe),
                  "HP digits fit: " + label);
            }
          }
          hpProbe.putFloat("maxHp", 100);
          LogUtils.getLogger()
              .info(
                  "THIDA_HP_FONT_FIT: text={} reserved={} digit1={} digit8={}",
                  ThidaGui.width("100 / 100"),
                  ThidaBondHud.numberWidth(hpProbe),
                  ThidaGui.width("1"),
                  ThidaGui.width("8"));
          LogUtils.getLogger()
              .info(
                  "THIDA_FONT_METRICS: default={} thida={}",
                  mc.font.width("ความเร็ว ทดสอบ"),
                  ThidaGui.width("ความเร็ว ทดสอบ"));
          mc.getWindow().setWindowed(1280, 720);
          mc.options.guiScale().set(2);
          mc.resizeDisplay();
          mc.setScreen(null);
          var server = mc.getSingleplayerServer();
          if (server != null)
            server.execute(
                () -> {
                  var player = server.getPlayerList().getPlayer(mc.player.getUUID());
                  if (player != null)
                    player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                });
        }
        case 1 -> captureChecked(mc, "fixed-hud-many.png");
        case 2 -> mode = 1;
        case 3 -> captureChecked(mc, "fixed-hud-single.png");
        case 4 -> mode = 2;
        case 5 -> captureChecked(mc, "fixed-hud-leftovers.png");
        case 6 -> mode = 3;
        case 7 -> captureChecked(mc, "fixed-hud-save-used.png");
        case 8 -> mode = 4;
        case 9 -> captureChecked(mc, "fixed-hud-no-bonds.png");
        case 10 -> {
          mode = 0;
          mc.options.guiScale().set(3);
          mc.resizeDisplay();
        }
        case 11 -> captureChecked(mc, "fixed-hud-gui3.png");
        case 12 -> {
          mc.getWindow().setWindowed(854, 480);
          mc.options.guiScale().set(2);
          mc.resizeDisplay();
        }
        case 13 -> {
          captureChecked(mc, "fixed-hud-small.png");
          LogUtils.getLogger().info("THIDA_HUD_PREVIEW_PASS: live rows, no bonds, GUI2/3, resize");
          mc.setScreen(new FontTooltipPreview());
        }
        case 14 -> {
          capture(mc, "font-tooltip.png");
          mc.setScreen(null);
          ThidaClient.openMenu();
        }
        case 15 -> {
          capture(mc, "font-menu.png");
          mc.setScreen(null);
          mc.options.hideGui = true;
          var server = mc.getSingleplayerServer();
          if (server != null) server.execute(() -> server.overworld().setDayTime(6000));
          mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
          mc.player.setXRot(12);
          previewDolls(mc, "narotra_doll", "nilakan_doll");
        }
        case 16 -> {
          capture(mc, "grip-narotra-main.png");
          previewDolls(mc, "nilakan_doll", "narotra_doll");
        }
        case 17 -> {
          capture(mc, "grip-nilakan-main.png");
          previewDolls(mc, "parasite_doll", "nilakan_doll");
        }
        case 18 -> {
          capture(mc, "grip-parasite-reference.png");
          mc.options.hideGui = false;
          mc.options.setCameraType(CameraType.FIRST_PERSON);
          mc.stop();
        }
      }
    } catch (RuntimeException | AssertionError failure) {
      LogUtils.getLogger().error("THIDA_HUD_PREVIEW_FAILED", failure);
      mc.stop();
    }
  }

  private static CompoundTag sample(Minecraft mc) {
    var data = new CompoundTag();
    data.putString("player", mc.player.getUUID().toString());
    data.putBoolean("thida", true);
    int i = 0;
    for (String kind : new String[] {"narotra_doll", "nilakan_doll", "parasite", "heart"}) {
      if (mode == 4 || mode == 1 && i > 0) break;
      var n = new CompoundTag();
      n.putString("id", mc.player.getUUID().toString());
      n.putString("name", i == 0 ? "Mai" : "LongTargetName_ผู้เล่นชื่อยาวมาก");
      n.putFloat("hp", i == 0 ? 100 : i == 1 ? 16 : 1234);
      n.putFloat("maxHp", i == 0 ? 100 : i == 1 ? 20 : 9999);
      n.putBoolean("available", i != 2);
      n.putString("status", i == 2 ? "ออฟไลน์" : "ทำงาน");
      data.put(kind, n);
      i++;
    }
    var recipient = new CompoundTag();
    recipient.putBoolean("active", mode != 2);
    recipient.putBoolean("used", mode == 3);
    if (mode != 3) recipient.putLong("ward", 3600);
    if (mode == 0 || mode == 2) {
      recipient.putLong("speed", 1000);
      recipient.putLong("invulnerable", 100);
    }
    data.put("recipient", recipient);
    var active = new CompoundTag();
    active.putLong("narotra_doll_0", 180);
    active.putLong("nilakan_doll_1", 80);
    data.put("activeEffects", active);
    var cds = new CompoundTag();
    cds.putLong("cd_heart_doll", 5800);
    data.put("cooldowns", cds);
    return data;
  }

  private static void captureChecked(Minecraft mc, String filename) {
    var recipient = ThidaBondHud.visibleRecipientBounds();
    var bond = ThidaBondHud.visibleBondBounds(recipient);
    var effects = ThidaHud.visibleEffectBounds();
    require(recipient != null && effects != null, "Sample statuses and cooldowns are visible");
    checkBounds(recipient, mc);
    checkBounds(effects, mc);
    require(!effects.overlaps(recipient), "Cooldowns clear the recipient HUD");
    if (bond == null) {
      require(mode == 4 && effects.x() == 8 && effects.y() == 8, "Without bonds, cards use the top-left");
    } else {
      checkBounds(bond, mc);
      require(bond.x() == 8 && bond.y() == 8, "Fixed bond anchor");
      require(!effects.overlaps(bond) && !bond.overlaps(recipient), "HUD panels stay separate");
    }
    capture(mc, filename);
  }

  private static void checkBounds(ThidaHudLayout.Bounds b, Minecraft mc) {
    require(
        b.x() >= 0
            && b.y() >= 0
            && b.x() + b.width() <= mc.getWindow().getGuiScaledWidth()
            && b.y() + b.height() <= mc.getWindow().getGuiScaledHeight(),
        "Inside screen");
    int cx = mc.getWindow().getGuiScaledWidth() / 2, cy = mc.getWindow().getGuiScaledHeight() / 2;
    require(!b.contains(cx, cy), "Crosshair visible");
  }

  private static void require(boolean ok, String message) {
    if (!ok) throw new AssertionError(message);
  }

  private static void capture(Minecraft mc, String name) {
    Screenshot.grab(mc.gameDirectory, name, mc.getMainRenderTarget(), message -> {});
  }

  private static void previewDolls(Minecraft mc, String main, String off) {
    mc.player.setItemInHand(
        InteractionHand.MAIN_HAND, new ItemStack(ThidaMod.ABILITIES.get(main).get()));
    mc.player.setItemInHand(
        InteractionHand.OFF_HAND, new ItemStack(ThidaMod.ABILITIES.get(off).get()));
  }

  private HudPreviewSmoke() {}

  private static final class FontTooltipPreview extends net.minecraft.client.gui.screens.Screen {
    private FontTooltipPreview() {
      super(net.minecraft.network.chat.Component.literal("Font preview"));
    }

    @Override
    public void render(net.minecraft.client.gui.GuiGraphics g, int mx, int my, float partial) {
      var mc = Minecraft.getInstance();
      g.fill(0, 0, width, height, 0xCC181622);
      ThidaGui.text(
          g, "ทดสอบฟอนต์ภาษาไทย สระ วรรณยุกต์ น้ำ ผึ้ง ผู้เล่น", 16, 16, width - 32, ThidaGui.TEXT);
      var stack =
          new net.minecraft.world.item.ItemStack(ThidaMod.ABILITIES.get("narotra_doll").get());
      var lines = net.minecraft.client.gui.screens.Screen.getTooltipFromItem(mc, stack);
      require(
          lines.getFirst().getStyle().getFont().equals(ThidaGui.FONT), "Thida tooltip font style");
      g.renderTooltip(mc.font, lines, java.util.Optional.empty(), 24, 48);
    }
  }
}
