package dev.ward.analysis.application.rule;

import dev.ward.analysis.domain.ir.AnalysisLanguage;
import dev.ward.analysis.domain.ir.SourceUnit;
import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.domain.port.AnalysisFailedException;
import dev.ward.analysis.domain.port.FileWork;
import dev.ward.analysis.domain.port.FindingSuppression;
import dev.ward.analysis.domain.rule.CompiledRule;
import dev.ward.analysis.domain.rule.DependencyView;
import dev.ward.analysis.domain.rule.FactNeed;
import dev.ward.analysis.domain.rule.RuleExecutionError;
import dev.ward.analysis.domain.rule.RuleMatch;
import dev.ward.analysis.domain.rule.UnitViews;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Runs the prepared per-file rules of one engine run over its units, rule by rule or file by file.
 * Both orders record the same findings and errors. Safe for the threads of one run: nothing here
 * changes during the run except the graphs that {@link RelatedFlows} gathers, which are safe to
 * share, and each call works on trees and a collector of its own. The type-fact sources are asked
 * under one lock ({@link LockedTypeSources}).
 */
final class UnitRuns {
  private final Map<AnalysisLanguage, FrontendSupport> support;
  private final List<PreparedRule> prepared;
  private final Map<AnalysisLanguage, List<FactNeed>> needs;
  private final Set<String> nodeKinds;
  private final DependencySnapshot snapshot;
  private final RelatedFlows related;
  private final FileWork fileWork;

  UnitRuns(
      final Map<AnalysisLanguage,
      FrontendSupport> support,
      final List<PreparedRule> prepared,
      final DependencySnapshot snapshot,
      final FileWork fileWork
  ) {
    this.fileWork = fileWork;
    this.support = LockedTypeSources.of(support, fileWork);
    this.prepared = List.copyOf(prepared);
    this.needs = Map.copyOf(PreparedRule.needs(prepared));
    this.nodeKinds = PreparedRule.nodeKinds(prepared);
    this.snapshot = snapshot;
    this.related = new RelatedFlows(support, snapshot);
  }

  /** The trees and the collector that one call works on. */
  private record Work(UnitTrees trees, SharedNodes nodes, RuleRunCollector collector) {}

  /** Runs each rule on every unit, in rule order, over one set of trees and one collector. */
  RuleRunCollector ruleByRule(final List<SourceUnit> units) {
    final Work work = work();
    for (final PreparedRule rule : prepared) {
      units.stream()
          .filter(unit -> rule.runnable().contains(unit.language()))
          .forEach(unit -> rule.rule().ifPresent(compiled -> timed(compiled, unit, work)));
    }
    return work.collector();
  }

  /**
   * Runs every rule on {@code unit}, in rule order, with trees and a collector of its own, so the
   * trees of a unit are dropped when its rules are done.
   */
  RuleRunCollector fileByFile(final SourceUnit unit) {
    final Work work = work();
    prepared.stream()
        .filter(rule -> rule.runnable().contains(unit.language()))
        .flatMap(rule -> rule.rule().stream())
        .forEach(compiled -> timed(compiled, unit, work));
    return work.collector();
  }

  private Work work() {
    return new Work(
        new UnitTrees(support, needs),
        new SharedNodes(nodeKinds),
        new RuleRunCollector()
    );
  }

  private void timed(final CompiledRule rule, final SourceUnit unit, final Work work) {
    fileWork.time(
        unit.path(),
        FileWork.Phase.ANALYSIS,
        rule.definition().id(),
        () -> run(rule, unit, work)
    );
  }

  private void run(final CompiledRule rule, final SourceUnit unit, final Work work) {
    final RuleRunCollector collector = work.collector();
    final UnitTrees trees = work.trees();
    final Optional<SyntaxNode> root = trees.parse(unit, collector);
    if (root.isEmpty()) {
      return;
    }
    try {
      final DependencyView dependencies = view(rule, unit);
      final UnitViews views =
          new UnitViews(
              related.with(rule, unit, trees.flows(rule, unit, root.get(), collector)),
              trees.scopes(rule, unit, root.get(), dependencies, collector),
              trees.types(rule, unit, root.get(), collector),
              work.nodes().of(rule, unit, root.get())
          );
      final List<RuleMatch> matches = rule.matches(root.get(), dependencies, views, unit);
      report(rule, unit, root.get(), matches, collector);
    } catch (final AnalysisFailedException exception) {
      collector.recordError(
          new RuleExecutionError(rule.definition().id(), unit.path(), "the rule could not run")
      );
    } catch (final StackOverflowError overflow) {
      // A pattern that recurses on a very long text fails this rule on this unit, not the run.
      collector.recordError(
          new RuleExecutionError(
              rule.definition().id(),
              unit.path(),
              "the rule ran out of stack on this file"
          )
      );
    }
  }

  /** Records the matches that the unit's own declarations do not hide, as findings of the rule. */
  private void report(
      final CompiledRule rule,
      final SourceUnit unit,
      final SyntaxNode root,
      final List<RuleMatch> matches,
      final RuleRunCollector collector
  ) {
    if (matches.isEmpty()) {
      return;
    }
    final FindingSuppression.Declared declared =
        support.get(unit.language()).suppression().read(unit, root);
    final String id = rule.definition().id();
    matches.stream()
        .filter(match -> !declared.hides(id, match.span()))
        .forEach(match -> collector.finding(RuleFindings.of(rule.definition(), unit, match)));
  }

  /** Only a rule that reads {@code SYMBOLS} or {@code SCOPES} sees the files around the unit. */
  private DependencyView view(final CompiledRule rule, final SourceUnit unit) {
    if (!rule.definition().capability().readsDependencies()) {
      return DependencyView.NONE;
    }
    return snapshot.view(unit.path());
  }
}
