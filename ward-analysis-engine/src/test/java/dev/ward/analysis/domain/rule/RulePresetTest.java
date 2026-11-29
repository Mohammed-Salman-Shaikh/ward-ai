package dev.ward.analysis.domain.rule;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;
import org.junit.jupiter.api.Test;

/** The agent preset selects as strict in the defect categories and as standard elsewhere (#795). */
class RulePresetTest {
  private static final Set<RulePreset> STRICT_ONLY = Set.of(RulePreset.STRICT);
  private static final Set<RulePreset> BOTH = Set.of(RulePreset.STANDARD, RulePreset.STRICT);
  private static final String SECURITY = "security";
  private static final String STYLE = "style";

  @Test
  void agentSelectsAStrictOnlyRuleOfADefectCategory() {
    assertThat(RulePreset.AGENT.selects(STRICT_ONLY, SECURITY)).isTrue();
    assertThat(RulePreset.AGENT.selects(STRICT_ONLY, "correctness")).isTrue();
    assertThat(RulePreset.AGENT.selects(STRICT_ONLY, "null-safety")).isTrue();
    assertThat(RulePreset.AGENT.selects(STRICT_ONLY, "error-handling")).isTrue();
  }

  @Test
  void agentLeavesOutAStrictOnlyRuleOfAStyleCategory() {
    assertThat(RulePreset.AGENT.selects(STRICT_ONLY, STYLE)).isFalse();
    assertThat(RulePreset.AGENT.selects(STRICT_ONLY, "docs")).isFalse();
    assertThat(RulePreset.AGENT.selects(STRICT_ONLY, "")).isFalse();
    assertThat(RulePreset.AGENT.selects(STRICT_ONLY)).isFalse();
  }

  @Test
  void agentKeepsEveryStandardRuleAndNoUnlistedOne() {
    assertThat(RulePreset.AGENT.selects(BOTH, STYLE)).isTrue();
    assertThat(RulePreset.AGENT.selects(BOTH, SECURITY)).isTrue();
    assertThat(RulePreset.AGENT.selects(Set.of(), SECURITY)).isFalse();
  }

  @Test
  void theOtherPresetsIgnoreTheCategory() {
    assertThat(RulePreset.STRICT.selects(STRICT_ONLY, STYLE)).isTrue();
    assertThat(RulePreset.STANDARD.selects(STRICT_ONLY, SECURITY)).isFalse();
    assertThat(RulePreset.NONE.selects(BOTH, SECURITY)).isFalse();
  }

  @Test
  void noCategoryIsOnBothSides() {
    assertThat(RulePreset.AGENT_STRICT_CATEGORIES)
        .doesNotContainAnyElementsOf(RulePreset.AGENT_STANDARD_CATEGORIES);
    assertThat(RulePreset.byKey("agent")).contains(RulePreset.AGENT);
  }
}
