package dev.thida;

import net.minecraft.nbt.CompoundTag;

/** Clientbound display data only. No client classes are referenced by the dedicated server. */
public final class ThidaHudState {
  private static CompoundTag latest = new CompoundTag();
  private static CompoundTag ruenRoster = new CompoundTag();
  private static CompoundTag ruenFeedback = new CompoundTag();
  private static int ageTicks;
  private static long revision;

  public static void accept(CompoundTag snapshot) {
    latest = snapshot == null ? new CompoundTag() : snapshot.copy();
    ageTicks = 0;
    revision++;
  }

  public static void acceptRuen(CompoundTag roster) {
    ruenRoster = roster == null ? new CompoundTag() : roster;
    if (roster == null) ruenFeedback = new CompoundTag();
    else if (!roster.getString("feedback").isEmpty()) ruenFeedback = roster;
  }

  static CompoundTag ruenRoster() {
    return ruenRoster;
  }

  static String takeRuenFeedback(java.util.UUID activation) {
    if (!ruenFeedback.hasUUID("activation")
        || !activation.equals(ruenFeedback.getUUID("activation"))) return "";
    String result = ruenFeedback.getString("feedback");
    ruenFeedback = new CompoundTag();
    return result;
  }

  public static CompoundTag snapshot() {
    return latest.copy();
  }

  public static long revision() {
    return revision;
  }

  public static void tick() {
    ageTicks++;
  }

  public static long remaining(long ticks) {
    return Math.max(0, ticks - ageTicks);
  }

  /** Model override values, in the same order as the thresholds in the doll models. */
  static int dollVisualState(String player, String doll, java.util.UUID instance) {
    if (!latest.getBoolean("thida") || !player.equals(latest.getString("player"))) return 0;
    var bond = latest.getCompound(doll);
    if (!bond.hasUUID("itemInstance") || !instance.equals(bond.getUUID("itemInstance"))) return 0;
    var active = latest.getCompound("activeEffects");
    var cooldowns = latest.getCompound("cooldowns");
    boolean recovering = false;
    for (int spell = 0; spell < 3; spell++) {
      String key = doll + "_" + spell;
      if (remaining(active.getLong(key)) > 0) return 4 + spell;
      recovering |= remaining(cooldowns.getLong("cd_effect_" + key)) > 0;
    }
    if (!bond.getBoolean("available") || latest.getBoolean("dollsLocked")) return 2;
    return recovering ? 3 : 1;
  }

  public static String time(long ticks) {
    long seconds = (Math.max(0, ticks) + 19) / 20;
    return String.format(java.util.Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
  }

  private ThidaHudState() {}
}
