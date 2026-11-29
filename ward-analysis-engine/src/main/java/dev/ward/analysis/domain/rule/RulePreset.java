package dev.ward.analysis.domain.rule;

import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * A named set of rules that {@code ward-rules.toml} can select. A rule row lists the presets it
 * belongs to in {@code presets}. {@link #STRICT} selects every rule of {@link #STANDARD} too, and
 * {@link #NONE} selects nothing, so a team builds its own set from {@code include}. {@link #AGENT}
 * is listed by no row: it is computed from the rule's category.
 */
public enum RulePreset {
  /** Selects no rule. */
  NONE,
  /** The rules of Checkstyle's {@code google_checks.xml} and Ward's own checks, and equivalents. */
  STANDARD,
  /** Every rule of {@link #STANDARD} and the stricter ones. */
  STRICT,
  /**
   * For code written by coding agents: the rules of {@link #STRICT} in the categories of {@link
   * #AGENT_STRICT_CATEGORIES}, where agents fail, and the rules of {@link #STANDARD} elsewhere.
   */
  AGENT;

  /** The categories in which {@link #AGENT} selects as {@link #STRICT}: defects, not taste. */
  public static final Set<String> AGENT_STRICT_CATEGORIES =
      Set.of("security", "secrets", "correctness", "null-safety", "error-handling", "concurrency");

  /**
   * The categories in which {@link #AGENT} selects as {@link #STANDARD}: style and minor
   * maintainability. A rule without a category is on this side too.
   */
  public static final Set<String> AGENT_STANDARD_CATEGORIES =
      Set.of(
          "style",
          "naming",
          "docs",
          "complexity",
          "duplication",
          "dead-code",
          "performance",
          "accessibility",
          "architecture",
          "angular",
          "experimental"
      );

  /** Returns the preset named {@code key} in lower case, such as {@code "standard"}. */
  public static Optional<RulePreset> byKey(final String key) {
    for (final RulePreset preset : values()) {
      if (preset.key().equals(key)) {
        return Optional.of(preset);
      }
    }
    return Optional.empty();
  }

  /** Returns the name used in rule rows and in {@code ward-rules.toml}. */
  public String key() {
    return name().toLowerCase(Locale.ROOT);
  }

  /** Returns whether this preset selects {@code rule}, from its presets and its category. */
  public boolean selects(final RuleDefinition rule) {
    return selects(rule.presets(), rule.category());
  }

  /** Returns whether a rule without a category that lists {@code listed} belongs to this preset. */
  public boolean selects(final Set<RulePreset> listed) {
    return selects(listed, "");
  }

  /** Returns whether a rule of {@code category} that lists {@code listed} belongs to this preset. */
  public boolean selects(final Set<RulePreset> listed, final String category) {
    return switch (this) {
      case STRICT -> listed.contains(STANDARD) || listed.contains(STRICT);
      case STANDARD -> listed.contains(STANDARD);
      case AGENT ->
          (AGENT_STRICT_CATEGORIES.contains(category) ? STRICT : STANDARD).selects(listed);
      default -> false;
    };
  }
}
