package dev.ward.application.rules;

import dev.ward.analysis.domain.rule.RuleDefinition;
import dev.ward.analysis.domain.rule.RulePreset;
import dev.ward.domain.config.WardException;
import java.util.List;

/** Lookups in the rule catalog that the {@code ward rules} use cases share. */
final class RuleCatalogQueries {
  private RuleCatalogQueries() {}

  static boolean matchesPreset(final RuleDefinition rule, final RulePreset preset) {
    if (preset == null) {
      return true;
    }
    return preset == RulePreset.NONE ? rule.presets().isEmpty() : preset.selects(rule);
  }

  static RuleDefinition rule(final String id, final List<RuleDefinition> catalog) {
    return catalog.stream()
        .filter(rule -> rule.id().equals(id))
        .findFirst()
        .orElseThrow(() -> new WardException(RuleIdSuggestion.unknown(id, catalog)));
  }
}
