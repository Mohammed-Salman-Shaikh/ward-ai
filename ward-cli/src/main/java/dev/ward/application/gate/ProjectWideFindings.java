package dev.ward.application.gate;

import dev.ward.analysis.application.rule.DependencySnapshot;
import dev.ward.analysis.application.rule.DuplicateCodeFindings;
import dev.ward.analysis.application.rule.FrontendSupport;
import dev.ward.analysis.application.rule.RuleEngine;
import dev.ward.analysis.application.rule.UnusedDefinitionFindings;
import dev.ward.analysis.domain.ir.AnalysisFinding;
import dev.ward.analysis.domain.ir.SourceUnit;
import dev.ward.analysis.domain.port.DependencySupport;
import dev.ward.analysis.domain.rule.ProjectFiles;
import dev.ward.analysis.domain.rule.RuleDefinition;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * The findings that are facts about the whole run: the architecture, duplicate code, unused
 * definitions and the whole-project checks. They are computed after the per-file rules, over every
 * unit, and never stored per file.
 */
final class ProjectWideFindings {
  private final RuleEngine engine;
  private final List<DependencySupport> dependencies;
  private final Consumer<String> progress;

  ProjectWideFindings(
      final RuleEngine engine,
      final List<DependencySupport> dependencies,
      final Consumer<String> progress
  ) {
    this.engine = engine;
    this.dependencies = List.copyOf(dependencies);
    this.progress = progress;
  }

  /** Returns the whole-run findings of {@code rules} over {@code units}. */
  List<AnalysisFinding> of(
      final List<RuleDefinition> rules,
      final DependencySnapshot snapshot,
      final List<SourceUnit> units,
      final List<FrontendSupport> frontends,
      final ProjectFiles files
  ) {
    final List<AnalysisFinding> findings =
        new ArrayList<>(ArchitectureRun.findings(rules, snapshot, units));
    findings.addAll(
        DuplicateCodeFindings.findings(rules, units, frontends, engine.limit(), progress)
    );
    findings.addAll(
        UnusedDefinitionFindings.findings(rules, snapshot.summaries(), moduleOf(), files)
    );
    findings.addAll(engine.runProject(units, frontends, rules, files));
    return findings;
  }

  /**
   * The module of a file, as the first dependency adapter that knows the file's module names it.
   */
  private Function<String, Optional<String>> moduleOf() {
    return path ->
        dependencies.stream()
            .map(support -> support.resolver().moduleOf(path))
            .flatMap(Optional::stream)
            .findFirst();
  }
}
