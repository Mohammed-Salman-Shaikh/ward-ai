package dev.ward.infrastructure.rule.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.analysis.application.rule.DuplicateCodeFindings;
import dev.ward.analysis.application.rule.FrontendSupport;
import dev.ward.analysis.application.rule.TypeFactsRun;
import dev.ward.analysis.domain.ir.AnalysisFinding;
import dev.ward.analysis.domain.ir.AnalysisLanguage;
import dev.ward.analysis.domain.ir.SourceUnit;
import dev.ward.analysis.domain.port.TypeFacts;
import dev.ward.analysis.domain.port.WorkLimit;
import dev.ward.analysis.domain.rule.DuplicateCodeRule;
import dev.ward.analysis.domain.rule.RuleDefinition;
import dev.ward.analysis.domain.types.UnitTypeFacts;
import dev.ward.analysis.frontend.antlr.AntlrLanguageFrontend;
import dev.ward.infrastructure.analysis.GateFrontends;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * The duplicate-code stage tokenizes files on the work limit and reports its steps (#868): the
 * findings must not depend on the number of threads, and a listener hears the stage.
 */
class ParallelDuplicateCodeTest {
  private static final int FILES = 60;
  private static final int THREADS = 4;
  private static final int BLOCK_LINES = 40;

  @Test
  void oneThreadAndSeveralThreadsGiveTheSameFindingsInTheSameOrder() {
    final List<SourceUnit> units = units();
    final List<RuleDefinition> rules = rules();

    final List<AnalysisFinding> serial =
        DuplicateCodeFindings.findings(rules, units, frontends(), new WorkLimit(1), step -> {});
    final List<AnalysisFinding> parallel =
        DuplicateCodeFindings.findings(
            rules,
            units,
            frontends(),
            new WorkLimit(THREADS),
            step -> {}
        );

    assertThat(serial).isNotEmpty();
    assertThat(parallel).containsExactlyElementsOf(serial);
  }

  @Test
  void theStageReportsItsStepsWithoutSourceText() {
    final List<String> steps = new ArrayList<>();

    DuplicateCodeFindings.findings(
        rules(),
        units(),
        frontends(),
        new WorkLimit(THREADS),
        steps::add
    );

    assertThat(steps).hasSize(2);
    assertThat(steps.get(0)).contains("duplicate code").contains(FILES + " files");
    assertThat(steps.get(1)).contains("duplicate code").contains("comparing");
  }

  private static List<RuleDefinition> rules() {
    return CatalogRuleDefinitions.shipped().stream()
        .filter(DuplicateCodeRule::isDuplicateRule)
        .filter(rule -> rule.languages().contains(AnalysisLanguage.PYTHON))
        .toList();
  }

  /** Files that all share one long block, so the clones span many files. */
  private static List<SourceUnit> units() {
    final StringBuilder block = new StringBuilder();
    for (int line = 0; line < BLOCK_LINES; line++) {
      block.append("    value").append(line).append(" = compute(").append(line).append(")\n");
    }
    final List<SourceUnit> units = new ArrayList<>();
    for (int file = 0; file < FILES; file++) {
      final String text = "def f" + file + "(x):\n" + block + "    return x + " + file + "\n";
      units.add(new SourceUnit("pkg/m" + file + ".py", AnalysisLanguage.PYTHON, text));
    }
    return units;
  }

  private static List<FrontendSupport> frontends() {
    final TypeFacts none = (unit, spans, kinds) -> UnitTypeFacts.none();
    final Map<AnalysisLanguage, TypeFacts> sources = new EnumMap<>(AnalysisLanguage.class);
    for (final AnalysisLanguage language : AnalysisLanguage.values()) {
      sources.put(language, none);
    }
    return new TypeFactsRun(sources).withTypes(GateFrontends.create(new AntlrLanguageFrontend()));
  }
}
