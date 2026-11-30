package dev.ward.analysis.application.swift;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.analysis.application.rule.FrontendSupport;
import dev.ward.analysis.application.rule.RuleEngine;
import dev.ward.analysis.application.rule.UnusedDefinitionFindings;
import dev.ward.analysis.domain.ir.AnalysisFinding;
import dev.ward.analysis.domain.ir.AnalysisLanguage;
import dev.ward.analysis.domain.ir.FileSummary;
import dev.ward.analysis.domain.ir.SourceUnit;
import dev.ward.analysis.domain.rule.RuleDefinition;
import dev.ward.analysis.domain.rule.RuleMatcher;
import dev.ward.analysis.domain.rule.RuleRunResult;
import dev.ward.analysis.domain.swift.SwiftFileSummarizer;
import dev.ward.analysis.frontend.antlr.AntlrLanguageFrontend;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Runs one Swift rule over one fixture file, with the frontend the {@code ward} gate gives. */
final class SwiftRuleRun {
  private SwiftRuleRun() {}

  /**
   * The findings of {@code rule} on {@code file}, asserting that the engine ran the rule cleanly.
   */
  static List<AnalysisFinding> findings(
      final RuleMatcher matcher,
      final RuleDefinition rule,
      final Path file,
      final Path directory
  ) throws IOException {
    final RuleEngine engine = new RuleEngine(matcher);
    final List<SourceUnit> units = List.of(unit(file));
    final List<FrontendSupport> frontends = SwiftFixtureFrontends.forRule(rule, directory);
    final RuleRunResult result = engine.run(units, frontends, List.of(rule));
    assertThat(result.executionErrors()).as("execution errors of %s", rule.id()).isEmpty();
    assertThat(result.notRun()).as("rules not run: %s", rule.id()).isEmpty();
    final List<AnalysisFinding> all = new ArrayList<>(result.findings());
    all.addAll(engine.runProject(units, frontends, List.of(rule)));
    return all.stream().filter(finding -> finding.ruleId().equals(rule.id())).toList();
  }

  /** Whether the rule is a whole-run dead-code rule, which the engine does not run per unit. */
  static boolean isDeadCode(final RuleDefinition rule) {
    return UnusedDefinitionFindings.isUnusedDefinitionRule(rule);
  }

  /** A fixture is one file, so a definition is used when the file itself uses it. */
  static List<AnalysisFinding> unused(final RuleDefinition rule, final Path file)
      throws IOException {
    final SourceUnit unit = unit(file);
    final FileSummary summary =
        new SwiftFileSummarizer().summarize(unit, new AntlrLanguageFrontend().parse(unit).tree());
    return UnusedDefinitionFindings.findings(List.of(rule), Map.of(unit.path(), summary));
  }

  private static SourceUnit unit(final Path file) throws IOException {
    return new SourceUnit(
        file.getFileName().toString(),
        AnalysisLanguage.SWIFT,
        Files.readString(file, StandardCharsets.UTF_8)
    );
  }
}
