package dev.thida;

import java.util.Arrays;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;

/** Local skill feedback resolved through the mod's sound resources. */
final class ThidaSpellSounds {
  private static final Map<String, ResourceLocation> CUES =
      Arrays.stream(ThidaSpell.values())
          .collect(
              Collectors.toUnmodifiableMap(
                  ThidaSpell::id,
                  spell -> ResourceLocation.fromNamespaceAndPath("thida", "spell." + spell.id())));

  private ThidaSpellSounds() {}

  static void play(ThidaEffectEvent event) {
    var player = Minecraft.getInstance().player;
    if (player != null) play(cue(event, player.getUUID()));
  }

  static ResourceLocation cue(ThidaEffectEvent event, UUID listener) {
    boolean owner = listener.equals(event.owner());
    boolean target = listener.equals(event.target());
    boolean manaRecipient = event.anchor() == ThidaEffectEvent.Anchor.TARGET ? target : owner;
    if (!owner && !target || event.phase() == ThidaEffectEvent.Phase.SYNC) return null;
    return switch (event.phase()) {
      case ONE_SHOT -> switch (event.event()) {
        case "SPELL_CAST" -> owner ? CUES.get(event.spell()) : null;
        case "NAROTRA_MANA_RESTORED" -> manaRecipient ? skill("narotra_mana") : null;
        case "NAROTRA_DEBUFF_CLEANSED" -> owner ? skill("narotra_cleanse") : null;
        case "NILAKAN_DEBUFF_CLEANSED" -> owner ? skill("nilakan_cleanse") : null;
        case "PARASITE_SUMMONED" -> owner ? skill("parasite_summoned") : null;
        case "HEART_DEATH_PREVENTED" -> skill("heart_rescue");
        case "RUEN_MEMBER_SELECTED" -> owner
            ? skill("outside".equals(event.spell()) ? "ruen_outside" : "ruen_inside") : null;
        case "LINK_ENDED", "PARASITE_BROKEN", "HEART_ENDED" -> endCue(event);
        default -> null;
      };
      case START -> switch (event.event()) {
        case "NAROTRA_LINKED" -> owner ? skill("narotra_linked") : null;
        case "NILAKAN_LINKED" -> owner ? skill("nilakan_linked") : null;
        case "PARASITE_LINKED" -> skill("parasite_linked");
        case "HEART_LINKED" -> skill("heart_linked");
        case "RUEN_DOMAIN_STARTED" -> owner ? skill("ruen_started") : null;
        default -> null;
      };
      case STOP -> endCue(event);
      case SYNC -> null;
    };
  }

  private static ResourceLocation endCue(ThidaEffectEvent event) {
    return switch (event.reason()) {
      case "AUDIENCE_CHANGED", "UNAVAILABLE", "OWNER_OFFLINE", "TARGET_OFFLINE", "HEART_STARTED" -> null;
      default -> switch (event.event()) {
        case "LINK_ENDED" -> skill("thread_released");
        case "PARASITE_BROKEN" -> skill("parasite_broken");
        case "HEART_ENDED" -> skill("heart_ended");
        case "RUEN_DOMAIN_ENDED" -> skill("ruen_ended");
        default -> null;
      };
    };
  }

  static void ready() {
    play(skill("ready"));
  }

  private static ResourceLocation skill(String name) {
    return ResourceLocation.fromNamespaceAndPath("thida", "skill." + name);
  }

  private static void play(ResourceLocation cue) {
    if (cue == null || !ThidaHudConfig.SOUNDS.get()) return;
    float volume = ThidaHudConfig.VOLUME.get().floatValue();
    if (volume <= 0) return;
    Minecraft.getInstance()
        .getSoundManager()
        .play(
            new SimpleSoundInstance(
                cue,
                SoundSource.PLAYERS,
                volume,
                1.0f,
                SoundInstance.createUnseededRandom(),
                false,
                0,
                SoundInstance.Attenuation.NONE,
                0,
                0,
                0,
                true));
  }
}
