package dev.thida;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class ThidaHudConfig {
  private static final ModConfigSpec.Builder B = new ModConfigSpec.Builder();
  public static final ModConfigSpec.BooleanValue VISIBLE = B.define("showHud", true);
  public static final ModConfigSpec.BooleanValue SOUNDS = B.define("cueSounds", true);
  public static final ModConfigSpec.DoubleValue VOLUME = B.defineInRange("cueVolume", 0.45, 0, 1);
  public static final ModConfigSpec.BooleanValue INPUT_V7 =
      B.define("inputDefaultsV7Migrated", false);
  public static final ModConfigSpec SPEC = B.build();

  private ThidaHudConfig() {}
}
