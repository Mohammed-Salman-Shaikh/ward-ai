package dev.ward.application.rules;

import dev.ward.analysis.domain.rule.RulePreset;
import dev.ward.application.rules.RuleView.OptionView;
import dev.ward.domain.buildpolicy.BuildRule;
import java.util.List;

/** Builds the {@link RuleView} of a {@code ward:build/*} rule, which the build-policy gate runs. */
final class BuildRuleViews {
  private static final String CATEGORY = "build";
  private static final String STRING = "string";

  private BuildRuleViews() {}

  /** Returns the view of {@code rule}: no language, category {@code build}, strict when it is. */
  static RuleView of(final BuildRule rule) {
    return new RuleView(
        rule.id(),
        List.of(),
        CATEGORY,
        rule.strict() ? List.of(RulePreset.STRICT.key()) : List.of(),
        rule.description(),
        rule.options().stream()
            .map(option -> new OptionView(option, STRING, null, null, null, List.of()))
            .toList()
    );
  }

  /** Returns whether {@code preset} selects {@code rule}: strict and agent take the strict rules. */
  static boolean matches(final BuildRule rule, final RulePreset preset) {
    return switch (preset) {
      case NONE -> !rule.strict();
      case STANDARD -> false;
      default -> rule.strict();
    };
  }
}
