package dev.thida;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.client.renderer.item.ItemPropertyFunction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

/** Spell models use the caster's existing HUD snapshot and the linked doll's item identity. */
@EventBusSubscriber(modid = "thida", value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
final class ThidaDollModels {
  private static final ResourceLocation SPELL_STATE =
      ResourceLocation.fromNamespaceAndPath("thida", "spell_state");
  static final int PLAIN = 0, LINKED = 1, PAUSED = 2, COOLDOWN = 3, FIRST_SPELL = 4;

  private record Portrait(String doll, int state) {}

  // These local stacks exist solely to draw HUD portraits, including editor samples.
  private static final Map<Portrait, ItemStack> PORTRAITS = new HashMap<>();
  private static final Map<ItemStack, Integer> PORTRAIT_STATES = new IdentityHashMap<>();

  private ThidaDollModels() {}

  @SubscribeEvent
  static void register(FMLClientSetupEvent event) {
    event.enqueueWork(
        () -> {
          for (String doll : new String[] {"narotra_doll", "nilakan_doll"}) {
            ItemPropertyFunction resolve =
                (stack, level, holder, seed) -> {
                  Integer portrait = PORTRAIT_STATES.get(stack);
                  if (portrait != null) return portrait;
                  var player = Minecraft.getInstance().player;
                  if (player == null || holder != null && holder != player) return 0;
                  var item = ThidaItemData.read(stack);
                  if (!item.hasUUID("thida_passive_instance")) return 0;
                  return ThidaHudState.dollVisualState(
                      player.getStringUUID(), doll, item.getUUID("thida_passive_instance"));
                };
            ItemProperties.register(ThidaMod.ABILITIES.get(doll).get(), SPELL_STATE, resolve);
          }
        });
  }

  static void draw(GuiGraphics graphics, String doll, int state, int x, int y, int size) {
    var stack =
        PORTRAITS.computeIfAbsent(
            new Portrait(doll, state),
            portrait -> {
              var result = new ItemStack(ThidaMod.ABILITIES.get(portrait.doll()).get());
              PORTRAIT_STATES.put(result, portrait.state());
              return result;
            });
    draw(graphics, stack, x, y, size);
  }

  static void draw(GuiGraphics graphics, ItemStack stack, int x, int y, int size) {
    var pose = graphics.pose();
    pose.pushPose();
    try {
      pose.translate(x, y, 0);
      float scale = size / 16f;
      pose.scale(scale, scale, 1);
      graphics.renderFakeItem(stack, 0, 0);
    } finally {
      pose.popPose();
    }
  }
}
