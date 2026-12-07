package dev.thida;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid = "thida", value = Dist.CLIENT)
public final class ThidaClient {
  public static final KeyMapping OPEN_MENU = key("open_doll_menu", GLFW.GLFW_KEY_1);
  public static final KeyMapping SUMMON = key("summon_parasite", GLFW.GLFW_KEY_2);
  public static final KeyMapping HEART = key("heart_bond", GLFW.GLFW_KEY_3);
  public static final KeyMapping ULTIMATE = key("ruen_saneha", GLFW.GLFW_KEY_4);
  private static RuenPick ruenPick;

  static {
    ThidaClientEffects.installConfirmation(ThidaClient::confirmation);
    ThidaClientEffects.installSoundCue(ThidaSpellSounds::play);
  }

  private static KeyMapping key(String id, int code) {
    return new KeyMapping(
        "key.thida." + id,
        KeyConflictContext.IN_GAME,
        InputConstants.Type.KEYSYM,
        code,
        "key.categories.thida");
  }

  @EventBusSubscriber(modid = "thida", value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
  public static final class KeyRegistration {
    @SubscribeEvent
    public static void register(RegisterKeyMappingsEvent e) {
      e.register(OPEN_MENU);
      e.register(SUMMON);
      e.register(HEART);
      e.register(ULTIMATE);
    }

    @SubscribeEvent
    public static void hideBleedBadges(
        net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent event) {
      event.registerMobEffect(
          new net.neoforged.neoforge.client.extensions.common.IClientMobEffectExtensions() {
            @Override
            public boolean isVisibleInInventory(
                net.minecraft.world.effect.MobEffectInstance effect) {
              return false;
            }

            @Override
            public boolean isVisibleInGui(net.minecraft.world.effect.MobEffectInstance effect) {
              return false;
            }
          },
          ThidaMod.SPELL_BLEED,
          ThidaMod.HEART_BLEED);
    }
  }

  private static void request(String action, String doll, int spell) {
    var n = new CompoundTag();
    n.putString("action", action);
    n.putString("doll", doll);
    n.putInt("spell", spell);
    net.neoforged.neoforge.network.PacketDistributor.sendToServer(new ThidaNetwork.SkillAction(n));
  }

  private static void drainConflicts(KeyMapping key) {
    var mc = Minecraft.getInstance();
    for (var other : mc.options.keyMappings)
      if (other != key && other.same(key)) {
        while (other.consumeClick()) {}
        other.setDown(false);
      }
  }

  @SubscribeEvent
  public static void tick(ClientTickEvent.Pre event) {
    var mc = Minecraft.getInstance();
    if (mc.player == null) {
      ruenPick = null;
      return;
    }
    if (ruenPick != null && !ruenPick.valid(mc)) ruenPick = null;
    if (mc.screen != null) {
      ruenPick = null;
      return;
    }
    if (!ThidaHudConfig.INPUT_V7.get()) {
      if (OPEN_MENU.getKey().getValue() == GLFW.GLFW_KEY_R) {
        OPEN_MENU.setKey(InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_1));
        KeyMapping.resetMapping();
        mc.options.save();
      }
      ThidaHudConfig.INPUT_V7.set(true);
      ThidaHudConfig.INPUT_V7.save();
    }
    while (OPEN_MENU.consumeClick()) {
      drainConflicts(OPEN_MENU);
      openMenu();
    }
    while (SUMMON.consumeClick()) {
      drainConflicts(SUMMON);
      request("summon", "", 0);
    }
    while (HEART.consumeClick()) {
      drainConflicts(HEART);
      request("heart", "", 0);
    }
    if (ULTIMATE.consumeClick()) {
      while (ULTIMATE.consumeClick()) {}
      drainConflicts(ULTIMATE);
      ruenPick = null;
      var state = ThidaHudState.snapshot();
      if (mc.screen == null && state.getBoolean("thida")) {
        if (state.hasUUID("ruenActivation") && ThidaHudState.remaining(state.getLong("domain")) > 0)
          openRuenWheel(mc, state);
        else request("ruen_start", "", 0);
      }
    }
  }

  private record RuenPick(
      UUID activation, String side, net.minecraft.client.multiplayer.ClientLevel level) {
    boolean valid(Minecraft mc) {
      var data = ThidaHudState.snapshot();
      return mc.level == level
          && mc.player != null
          && mc.player.isAlive()
          && !mc.player.isSpectator()
          && data.hasUUID("ruenActivation")
          && data.getUUID("ruenActivation").equals(activation)
          && ThidaHudState.remaining(data.getLong("domain")) > 0;
    }
  }

  private static void openRuenWheel(Minecraft mc, CompoundTag state) {
    UUID activation = state.getUUID("ruenActivation");
    var rows = new ArrayList<Choice>();
    for (String side : List.of("inside", "outside")) {
      int count = ruenCount(state, side);
      rows.add(
          new Choice(
              "ruen_" + side,
              ruenText(side) + " " + count + "/" + ThidaRuenSaneha.CAPACITY,
              count >= ThidaRuenSaneha.CAPACITY ? ruenText("full") : "",
              () -> {
                mc.setScreen(null);
                armRuenAim(activation, side);
              }));
    }
    rows.add(
        new Choice(
            "roster",
            ruenText("open_roster"),
            "",
            () -> mc.setScreen(new ThidaRuenMenu(activation))));
    rows.add(
        new Choice(
            "unlink",
            ruenText("cancel"),
            "",
            () -> {
              ruenRequest("ruen_cancel", activation, "", null);
              mc.setScreen(null);
            }));
    mc.setScreen(new WheelScreen(null, ruenText("title"), rows));
  }

  private static String ruenText(String key) {
    return ThidaMessages.text("message.thida.ruen." + key);
  }

  private static int ruenCount(CompoundTag data, String side) {
    return data.getInt(side.equals("inside") ? "ruenInside" : "ruenOutside");
  }

  static void armRuenAim(UUID activation, String side) {
    var mc = Minecraft.getInstance();
    ruenPick = new RuenPick(activation, side, mc.level);
  }

  static void ruenRequest(String action, UUID activation, String side, UUID target) {
    var request = new CompoundTag();
    request.putString("action", action);
    request.putUUID("activation", activation);
    request.putString("side", side);
    if (target != null) request.putUUID("target", target);
    net.neoforged.neoforge.network.PacketDistributor.sendToServer(
        new ThidaNetwork.SkillAction(request));
  }

  private static net.minecraft.client.player.AbstractClientPlayer ruenAim(Minecraft mc) {
    var anchor = ThidaHudState.snapshot().getCompound("ruenAnchor");
    if (mc.player == null
        || mc.level == null
        || !mc.level.dimension().location().toString().equals(anchor.getString("dimension")))
      return null;
    var center = ThidaRuenSaneha.center(anchor);
    double reach = anchor.getDouble("reach");
    return ThidaRuenTargeting.aimed(
        mc.player,
        mc.level.players(),
        reach,
        target -> ThidaRuenTargeting.eligible(mc.player, target, center, reach));
  }

  @SubscribeEvent
  public static void renderRuenAim(net.neoforged.neoforge.client.event.RenderGuiEvent.Post event) {
    var mc = Minecraft.getInstance();
    if (ruenPick == null || mc.screen != null || mc.options.hideGui || !ruenPick.valid(mc)) return;
    var data = ThidaHudState.snapshot();
    int count = ruenCount(data, ruenPick.side());
    var target = count >= ThidaRuenSaneha.CAPACITY ? null : ruenAim(mc);
    var g = event.getGuiGraphics();
    String text =
        ruenText(ruenPick.side())
            + " "
            + count
            + "/"
            + ThidaRuenSaneha.CAPACITY
            + (count >= ThidaRuenSaneha.CAPACITY
                ? "  " + ruenText("full")
                : target == null
                    ? "  " + ruenText("aim")
                    : ": "
                        + target.getScoreboardName()
                        + (data.getCompound("ruenAssigned").contains(target.getStringUUID())
                            ? "  " + ruenText("assigned_short")
                            : ""));
    int room = Math.max(0, g.guiWidth() - 16);
    int w = Math.min(room, ThidaGui.width(text));
    ThidaGui.fittedText(g, text, (g.guiWidth() - w) / 2, g.guiHeight() / 2 + 12, w, ThidaGui.TEXT);
    String exit = ruenText("aim_exit");
    w = Math.min(room, ThidaGui.width(exit));
    ThidaGui.fittedText(g, exit, (g.guiWidth() - w) / 2, g.guiHeight() / 2 + 26, w, ThidaGui.MUTED);
  }

  @SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.HIGHEST)
  public static void selectRuenTarget(InputEvent.MouseButton.Pre event) {
    var mc = Minecraft.getInstance();
    if (ruenPick == null
        || mc.screen != null
        || mc.getOverlay() != null
        || !mc.mouseHandler.isMouseGrabbed()
        || event.getAction() != GLFW.GLFW_PRESS) return;
    var pick = ruenPick;
    if (!pick.valid(mc)) {
      ruenPick = null;
      return;
    }
    if (event.getButton() == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
      ruenPick = null;
      event.setCanceled(true);
      return;
    }
    if (event.getButton() != GLFW.GLFW_MOUSE_BUTTON_LEFT) return;
    event.setCanceled(true);
    mc.options.keyAttack.setDown(false);
    while (mc.options.keyAttack.consumeClick()) {}
    var data = ThidaHudState.snapshot();
    if (ruenCount(data, pick.side()) < ThidaRuenSaneha.CAPACITY) {
      var target = ruenAim(mc);
      if (target == null || data.getCompound("ruenAssigned").contains(target.getStringUUID()))
        return;
      // Send the click's facing before asking the server to resolve the ray.
      var player = mc.player;
      player.connection.send(
          new ServerboundMovePlayerPacket.Rot(
              player.getYRot(), player.getXRot(), player.onGround()));
      ruenRequest("ruen_pick_" + pick.side(), pick.activation(), "", target.getUUID());
    }
  }

  public static void openMenu() {
    var mc = Minecraft.getInstance();
    if (mc.player == null) return;
    var held = new ArrayList<String>();
    for (String id : new String[] {"narotra_doll", "nilakan_doll"})
      if (mc.player.getMainHandItem().is(ThidaMod.ABILITIES.get(id).get())
          || mc.player.getOffhandItem().is(ThidaMod.ABILITIES.get(id).get())) held.add(id);
    if (held.size() == 1) spells(held.getFirst());
    else
      mc.setScreen(
          new WheelScreen(null, ThidaMessages.text("power.thida.arts.name"), choices(held)));
  }

  private record Choice(String icon, String title, String reason, Runnable action) {}

  private static List<Choice> choices(List<String> held) {
    var rows = new ArrayList<Choice>();
    for (String kind : held)
      rows.add(
          new Choice(
              kind,
              kind.startsWith("narotra")
                  ? ThidaMessages.text("ui.thida.client.choices.1")
                  : ThidaMessages.text("ui.thida.client.choices.2"),
              "",
              () -> spells(kind)));
    if (held.isEmpty())
      rows.add(
          new Choice(
              "narotra_doll",
              ThidaMessages.text("ui.thida.client.choices.3"),
              ThidaMessages.text("ui.thida.client.choices.4"),
              () -> {}));
    return rows;
  }

  private static void spells(String kind) {
    request("select", kind, 0);
    var mc = Minecraft.getInstance();
    Screen parent = mc.screen;
    String[] names =
        kind.equals("narotra_doll")
            ? new String[] {
              ThidaMessages.text("ui.thida.client.spells.1"),
              ThidaMessages.text("ui.thida.client.spells.2"),
              ThidaMessages.text("ui.thida.client.spells.3")
            }
            : new String[] {
              ThidaMessages.text("ui.thida.client.spells.4"),
              ThidaMessages.text("ui.thida.client.spells.5"),
              ThidaMessages.text("ui.thida.client.spells.6")
            };
    String[] icons =
        kind.equals("narotra_doll")
            ? new String[] {"shield", "cleanse", "heal_speed"}
            : new String[] {"weak", "bleed", "vulnerable"};
    var rows = new ArrayList<Choice>();
    for (int i = 0; i < 3; i++) {
      final int spell = i;
      rows.add(new Choice(icons[i], names[i], kind + "_" + i, () -> request("cast", kind, spell)));
    }
    rows.add(
        new Choice(
            "unlink",
            ThidaMessages.text("ui.thida.client.spells.7"),
            "unlink:" + kind,
            () -> {
              request("unlink", kind, 0);
              mc.setScreen(parent);
            }));
    mc.setScreen(
        new WheelScreen(
            parent,
            kind.equals("narotra_doll")
                ? ThidaMessages.text("ui.thida.client.spells.8")
                : ThidaMessages.text("ui.thida.client.spells.9"),
            rows));
  }

  private static void confirmation(CompoundTag data) {
    var mc = Minecraft.getInstance();
    if (mc.player == null || !data.hasUUID("target")) return;
    boolean end = data.getString("kind").equals("heart_end");
    var rows = new ArrayList<Choice>();
    Screen previous = mc.screen;
    rows.add(
        new Choice(
            "heart",
            ThidaMessages.text("ui.thida.client.confirmation.1"),
            "",
            () -> confirm(data, true, previous)));
    rows.add(
        new Choice(
            "unlink",
            ThidaMessages.text("ui.thida.client.confirmation.2"),
            "",
            () -> confirm(data, false, previous)));
    mc.setScreen(
        new WheelScreen(
            previous,
            (end
                    ? ThidaMessages.text("ui.thida.client.confirmation.3")
                    : ThidaMessages.text("ui.thida.client.confirmation.4"))
                + data.getString("name")
                + "?",
            rows,
            () -> confirm(data, false, previous)));
  }

  private static void confirm(CompoundTag data, boolean accept, Screen previous) {
    var n = data.copy();
    n.putString("action", "confirm");
    n.putBoolean("accept", accept);
    net.neoforged.neoforge.network.PacketDistributor.sendToServer(new ThidaNetwork.SkillAction(n));
    Minecraft.getInstance().setScreen(previous);
  }

  private static final class WheelScreen extends Screen {
    private final Screen parent;
    private final List<Choice> rows;
    private int selected;
    private final Runnable cancel;

    WheelScreen(Screen parent, String title, List<Choice> rows) {
      this(parent, title, rows, null);
    }

    WheelScreen(Screen parent, String title, List<Choice> rows, Runnable cancel) {
      super(Component.literal(title));
      this.parent = parent;
      this.rows = rows;
      this.cancel = cancel;
    }

    @Override
    public boolean isPauseScreen() {
      return false;
    }

    @Override
    public void onClose() {
      clearAttack();
      if (cancel != null) cancel.run();
      else minecraft.setScreen(parent);
    }

    private void clearAttack() {
      minecraft.options.keyAttack.setDown(false);
      while (minecraft.options.keyAttack.consumeClick()) {}
    }

    private String reason(Choice choice) {
      var data = ThidaHudState.snapshot();
      if (choice.reason().startsWith("unlink:"))
        return data.getCompound(choice.reason().substring(7)).getString("id").isEmpty()
            ? ThidaMessages.text("ui.thida.client.reason.1")
            : "";
      if (choice.reason().startsWith("narotra_doll_")
          || choice.reason().startsWith("nilakan_doll_")) {
        if (!data.getBoolean("thida")) return ThidaMessages.text("ui.thida.client.reason.2");
        return data.getString("spellReason_" + choice.reason());
      }
      return choice.reason();
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
      if (vertical != 0) selected = Math.floorMod(selected + (vertical < 0 ? 1 : -1), rows.size());
      return true;
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
      clearAttack();
      if (button == 1) {
        onClose();
        return true;
      }
      if (button == 0) {
        var row = rows.get(selected);
        String reason = reason(row);
        if (reason.isEmpty()) row.action().run();
        else if (minecraft.player != null)
          minecraft.player.displayClientMessage(Component.literal(reason), true);
      }
      return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
      if (key == GLFW.GLFW_KEY_ESCAPE) {
        onClose();
        return true;
      }
      if (key >= GLFW.GLFW_KEY_0 && key <= GLFW.GLFW_KEY_9) return true;
      return super.keyPressed(key, scan, modifiers);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
      super.render(g, mouseX, mouseY, partial);
      int wanted = ThidaGui.width(title.getString()) + 20;
      var statuses = new ArrayList<String>();
      int listHeight = 0;
      for (var row : rows) {
        String why = reason(row);
        statuses.add(why);
        listHeight += why.isEmpty() ? 27 : 35;
        wanted = Math.max(wanted, ThidaGui.width(row.title()) + 48);
        if (!why.isEmpty()) wanted = Math.max(wanted, ThidaGui.width(why) + 57);
      }
      int w = HudPacking.limit(((wanted + 7) / 8) * 8, 180, Math.min(272, width - 16));
      int h = 51 + listHeight, x = (width - w) / 2, y = Math.max(8, (height - h) / 2);
      ThidaHudTheme.popup(g, x, y, w, h, 22);
      ThidaGui.text(g, title.getString(), x + 10, y + 8, w - 20, ThidaHudTheme.ON_DARK);
      int ry = y + 25;
      for (int i = 0; i < rows.size(); i++) {
        var row = rows.get(i);
        String reason = statuses.get(i);
        boolean available = reason.isEmpty();
        boolean active = i == selected;
        int tileHeight = available ? 24 : 32, iconY = ry + (tileHeight - 20) / 2;
        ThidaHudTheme.menuTile(g, x + 6, ry, w - 12, tileHeight, active, false, !available);
        if (ThidaTooltips.passive(row.icon())) {
          var player = minecraft.player;
          var item = ThidaMod.ABILITIES.get(row.icon()).get();
          if (player != null && player.getMainHandItem().is(item))
            ThidaDollModels.draw(g, player.getMainHandItem(), x + 8, iconY - 2, 24);
          else if (player != null && player.getOffhandItem().is(item))
            ThidaDollModels.draw(g, player.getOffhandItem(), x + 8, iconY - 2, 24);
          else ThidaDollModels.draw(g, row.icon(), ThidaDollModels.PLAIN, x + 8, iconY - 2, 24);
        } else {
          ThidaGui.icon(g, row.icon(), x + 12, iconY + 2, 1);
        }
        ThidaGui.text(
            g,
            (active ? "› " : "  ") + row.title(),
            x + 34,
            ry + (available ? 8 : 5),
            w - 48,
            active && available
                ? ThidaHudTheme.ACTIVE
                : available ? ThidaHudTheme.INK : ThidaHudTheme.SECONDARY);
        if (!available) ThidaGui.text(g, reason, x + 43, ry + 19, w - 57, ThidaHudTheme.RESTING);
        ry += tileHeight + 3;
      }
      ThidaHudTheme.rule(g, x + 9, ry + 1, w - 18);
      ThidaGui.fittedText(
          g,
          ThidaMessages.text("ui.thida.client.render.2"),
          x + 10,
          ry + 6,
          w - 20,
          ThidaHudTheme.SECONDARY);
    }
  }

  @SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.HIGH)
  public static void tooltip(net.neoforged.neoforge.event.entity.player.ItemTooltipEvent event) {
    String item = ThidaEvents.id(event.getItemStack());
    if (ThidaTooltips.passive(item) || item.equals("parasite_doll")) {
      var row =
          ThidaHudState.snapshot().getCompound(item.equals("parasite_doll") ? "parasite" : item);
      var tag = ThidaItemData.read(event.getItemStack());
      String token =
          item.equals("parasite_doll") ? "thida_parasite_instance" : "thida_passive_instance";
      boolean linked =
          tag.hasUUID(token)
              && row.hasUUID("itemInstance")
              && tag.getUUID(token).equals(row.getUUID("itemInstance"));
      event
          .getToolTip()
          .add(
              Component.literal(
                      linked
                          ? ThidaMessages.text("ui.thida.client.tooltip.1")
                              + row.getString("name")
                              + " · "
                              + row.getString("status")
                          : ThidaMessages.text("ui.thida.client.reason.1"))
                  .withStyle(
                      linked
                          ? net.minecraft.ChatFormatting.GREEN
                          : net.minecraft.ChatFormatting.DARK_GRAY));
    }
    if (!ThidaTooltips.passive(item) || !Screen.hasShiftDown()) return;
    var lines = event.getToolTip();
    for (int i = 0; i < lines.size(); i++)
      if (lines.get(i).getContents()
              instanceof net.minecraft.network.chat.contents.TranslatableContents text
          && text.getKey().equals(ThidaTooltips.MORE)) {
        lines.remove(i);
        var extra = new ArrayList<Component>();
        ThidaTooltips.appendDetails(item, extra);
        lines.addAll(i, extra);
        return;
      }
  }

  private ThidaClient() {}

  @SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.LOWEST)
  public static void tooltipFont(
      net.neoforged.neoforge.event.entity.player.ItemTooltipEvent event) {
    if (ThidaEvents.id(event.getItemStack()).isEmpty()) return;
    var lines = event.getToolTip();
    for (int i = 0; i < lines.size(); i++) lines.set(i, ThidaGui.styled(lines.get(i)));
  }
}
