package dev.ward.infrastructure.rule.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.analysis.domain.rule.RuleDefinition;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * A constructor that calls an overridable method is one problem. The PMD and SpotBugs counterparts
 * share one row and one rule, so selecting rules by category reports the line once (#939).
 */
class RuleTwinsTest {
  private static final String CHECK = "check = \"constructor-calls-overridable-method\"";
  private static final String CLASS_WIDE = "methods = ";

  @Test
  void oneShippedRuleReportsAConstructorCallToAnOverridableMethod() {
    final List<String> ids =
        CatalogRuleDefinitions.shipped().stream()
            .filter(rule -> rule.body().contains(CHECK) && !rule.body().contains(CLASS_WIDE))
            .map(RuleDefinition::id)
            .toList();

    assertThat(ids).containsExactly("ward:java/constructor-calls-overridable-method");
  }
}
