package dev.ward.application.rules;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.ward.domain.buildpolicy.BuildRule;
import dev.ward.domain.config.WardException;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** {@code ward rules list}: the filters, and the selection that {@code --selected} reads. */
class RulesServiceListTest {
  private static final String BUILD = "ward:build/";
  private static final Path ROOT = Path.of("project");

  private final RuleFixtures.FakeSource source = new RuleFixtures.FakeSource();
  private final RuleFixtures.FakeFile file = new RuleFixtures.FakeFile();
  private RulesService service;

  @BeforeEach
  void service() {
    service = new RulesService(source, RuleFixtures.bodies(), file);
  }

  @Test
  void presetKeepsTheRulesThatThePresetSelects() {
    assertThat(ids(RuleFilter.parse("standard", null, null, false)))
        .containsExactly(RuleFixtures.METHOD, RuleFixtures.KOTLIN);
    assertThat(ids(RuleFilter.parse("strict", null, null, false)))
        .containsExactly(RuleFixtures.METHOD, RuleFixtures.FIELD, RuleFixtures.KOTLIN);
    assertThat(ids(RuleFilter.parse("none", null, null, false)))
        .containsExactly(RuleFixtures.STREAMS);
  }

  @Test
  void languageAndCategoryNarrowTheList() {
    assertThat(ids(RuleFilter.parse(null, "kotlin", null, false)))
        .containsExactly(RuleFixtures.KOTLIN);
    assertThat(ids(RuleFilter.parse(null, null, "architecture", false)))
        .containsExactly(RuleFixtures.FIELD, RuleFixtures.STREAMS);
  }

  @Test
  void selectedKeepsOnlyTheRulesTheFileSelects() {
    source.configured = Optional.of(RuleFixtures.configuration());

    assertThat(ids(RuleFilter.parse(null, null, null, true)))
        .containsExactly(RuleFixtures.FIELD, RuleFixtures.KOTLIN);
  }

  @Test
  void selectedWithoutAFileUsesTheStandardPreset() {
    assertThat(ids(RuleFilter.parse(null, null, null, true)))
        .containsExactly(RuleFixtures.METHOD, RuleFixtures.KOTLIN);
  }

  @Test
  void anUnknownFilterValueIsRefused() {
    assertThatThrownBy(() -> RuleFilter.parse("loud", null, null, false))
        .isInstanceOf(WardException.class)
        .hasMessageContaining("--preset")
        .hasMessageContaining("strict");
    assertThatThrownBy(() -> RuleFilter.parse(null, "cobol", null, false))
        .isInstanceOf(WardException.class)
        .hasMessageContaining("--language");
  }

  private List<String> ids(final RuleFilter filter) {
    return service.list(ROOT, filter).stream()
        .map(RuleView::id)
        .filter(id -> !id.startsWith(BUILD))
        .toList();
  }

  private List<String> buildIds(final RuleFilter filter) {
    return service.list(ROOT, filter).stream()
        .map(RuleView::id)
        .filter(id -> id.startsWith(BUILD))
        .toList();
  }

  @Test
  void theBuildRulesAreListedWithTheirCategoryAndPresets() {
    final List<RuleView> build =
        service.list(ROOT, RuleFilter.parse(null, null, "build", false));

    assertThat(build).extracting(RuleView::id).hasSize(BuildRule.values().length);
    assertThat(build).extracting(RuleView::id).contains("ward:build/no-dynamic-version");
    assertThat(build).allSatisfy(view -> assertThat(view.category()).isEqualTo("build"));
    assertThat(build)
        .filteredOn(view -> view.id().equals("ward:build/no-dynamic-version"))
        .singleElement()
        .satisfies(view -> assertThat(view.presets()).containsExactly("strict"));
    assertThat(build)
        .filteredOn(view -> view.id().equals("ward:build/require-upper-bound"))
        .singleElement()
        .satisfies(view -> assertThat(view.presets()).isEmpty());
  }

  @Test
  void presetFiltersTheBuildRules() {
    assertThat(buildIds(RuleFilter.parse("strict", null, null, false)))
        .contains("ward:build/no-dynamic-version")
        .doesNotContain("ward:build/dependency-convergence");
    assertThat(buildIds(RuleFilter.parse("agent", null, null, false)))
        .contains("ward:build/no-dynamic-version");
    assertThat(buildIds(RuleFilter.parse("standard", null, null, false))).isEmpty();
    assertThat(buildIds(RuleFilter.parse("none", null, null, false)))
        .containsExactly("ward:build/dependency-convergence", "ward:build/require-upper-bound");
  }

  @Test
  void aLanguageFilterKeepsNoBuildRule() {
    assertThat(buildIds(RuleFilter.parse(null, "java", null, false))).isEmpty();
  }

  @Test
  void anotherCategoryKeepsNoBuildRule() {
    assertThat(buildIds(RuleFilter.parse(null, null, "architecture", false))).isEmpty();
  }

  @Test
  void selectedKeepsTheBuildRulesTheFileSelects() {
    assertThat(buildIds(RuleFilter.parse(null, null, null, true)))
        .contains("ward:build/no-dynamic-version")
        .doesNotContain("ward:build/require-upper-bound");

    source.configured = Optional.of(RuleFixtures.configuration());
    assertThat(buildIds(RuleFilter.parse(null, null, null, true))).isEmpty();
  }

  @Test
  void showDescribesABuildRuleAndItsOptions() {
    final RuleView view = service.show("ward:build/minimum-build-tool-version");

    assertThat(view.category()).isEqualTo("build");
    assertThat(view.options()).extracting(RuleView.OptionView::name).contains("maven", "uv");
  }

  @Test
  void enableAcceptsABuildRuleId() {
    service.enable(ROOT, List.of("ward:build/dependency-convergence"));

    assertThat(file.written).contains("build.dependency-convergence");
  }
}
