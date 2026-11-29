package dev.ward.domain.init;

import java.util.Map;

/** Opinionated, immutable quality configurations used by {@code ward init}. */
public enum QualityPreset {
  STANDARD("standard", new PresetRules(Map.of("LINE", 0.70), null, false)),
  STRICT("strict", new PresetRules(Map.of("LINE", 0.85, "BRANCH", 0.75), 60, true)),
  /**
   * For code written by coding agents: the test minimums and dependency gates of {@link #STRICT},
   * the rule selection of {@code RulePreset.AGENT}. Architecture cycles stay as in standard, since
   * the architecture category is on the standard side of that selection.
   */
  AGENT("agent", new PresetRules(Map.of("LINE", 0.85, "BRANCH", 0.75), 60, false));

  /** The languages whose toolchains offer {@link #AGENT}, for the message of the others. */
  public static final String AGENT_LANGUAGES =
      "Java, Kotlin, TypeScript, JavaScript, Python and Swift";

  private final String id;

  // Enum constants serialize by name, so their fields are never serialized.
  private final transient PresetRules rules;

  QualityPreset(final String id, final PresetRules rules) {
    this.id = id;
    this.rules = rules;
  }

  /** Returns the preset ID used in {@code ward.toml} and on the command line. */
  public String id() {
    return id;
  }

  /**
   * Returns whether {@code preset} sets the gates and tools of strict: the coverage and mutation
   * minimums, the strict type checks and the dependency policies. Strict and agent do.
   */
  public static boolean strictGates(final QualityPreset preset) {
    return preset == STRICT || preset == AGENT;
  }

  /** Returns the tool rules the preset writes. */
  public PresetRules rules() {
    return rules;
  }

  /** The tool rules a preset writes into rule files and the build. */
  public record PresetRules(
      Map<String,
      Double> jacocoMinimums,
      Integer mutationThreshold,
      boolean architectureCycles
  ) {
    /** Copies the collections. */
    public PresetRules {
      jacocoMinimums = Map.copyOf(jacocoMinimums);
    }
  }
}
