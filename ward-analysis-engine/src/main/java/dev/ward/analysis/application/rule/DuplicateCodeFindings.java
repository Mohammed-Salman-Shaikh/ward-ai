package dev.ward.analysis.application.rule;

import dev.ward.analysis.domain.ir.AnalysisFinding;
import dev.ward.analysis.domain.ir.AnalysisLanguage;
import dev.ward.analysis.domain.ir.FlowStep;
import dev.ward.analysis.domain.ir.SourceUnit;
import dev.ward.analysis.domain.port.WorkLimit;
import dev.ward.analysis.domain.rule.CloneDetector;
import dev.ward.analysis.domain.rule.DuplicateCodeOptions;
import dev.ward.analysis.domain.rule.DuplicateCodeRule;
import dev.ward.analysis.domain.rule.DuplicateTokens;
import dev.ward.analysis.domain.rule.DuplicatedShare;
import dev.ward.analysis.domain.rule.RuleDefinition;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.function.Consumer;

/**
 * Runs the duplicate-code rules over the whole project. A duplicate is a fact about several files,
 * so the rules run once per run, after the per-unit cache, like the cycle rule. Each language is
 * compared with its own tokens only.
 */
public final class DuplicateCodeFindings {
  private DuplicateCodeFindings() {}

  /**
   * The findings of every duplicate-code rule among {@code rules}, over the units of its language.
   *
   * @throws NullPointerException if a list is missing
   */
  public static List<AnalysisFinding> findings(
      final List<RuleDefinition> rules,
      final List<SourceUnit> units,
      final List<FrontendSupport> frontends
  ) {
    return findings(rules, units, frontends, WorkLimit.serial(), step -> {});
  }

  /**
   * Like {@link #findings(List, List, List)}, tokenizing the files on {@code limit} and telling
   * {@code progress} when each stage starts. The result does not depend on the limit.
   *
   * @throws NullPointerException if an argument is missing
   */
  public static List<AnalysisFinding> findings(
      final List<RuleDefinition> rules,
      final List<SourceUnit> units,
      final List<FrontendSupport> frontends,
      final WorkLimit limit,
      final Consumer<String> progress
  ) {
    Objects.requireNonNull(units, "units");
    Objects.requireNonNull(frontends, "frontends");
    Objects.requireNonNull(limit, "limit");
    Objects.requireNonNull(progress, "progress");
    final List<AnalysisFinding> findings = new ArrayList<>();
    for (final RuleDefinition rule : rules) {
      if (DuplicateCodeRule.isDuplicateRule(rule)) {
        findings.addAll(ruleFindings(rule, units, frontends, limit, progress));
      }
    }
    return List.copyOf(findings);
  }

  private static List<AnalysisFinding> ruleFindings(
      final RuleDefinition rule,
      final List<SourceUnit> units,
      final List<FrontendSupport> frontends,
      final WorkLimit limit,
      final Consumer<String> progress
  ) {
    final AnalysisLanguage language = rule.languages().iterator().next();
    final FrontendSupport frontend =
        frontends.stream()
            .filter(support -> support.language() == language)
            .findFirst()
            .orElse(null);
    if (frontend == null) {
      return List.of();
    }
    final DuplicateCodeOptions options = DuplicateCodeOptions.parse(rule.body());
    final SortedMap<String, List<DuplicateTokens.Token>> files =
        tokensByFile(units, frontend, options, limit, progress);
    progress.accept("duplicate code: comparing " + files.size() + " files with " + rule.id());
    final List<AnalysisFinding> findings = new ArrayList<>();
    final List<CloneDetector.Clone> clones = CloneDetector.detect(files, options.minTokens());
    for (final CloneDetector.Clone clone : clones) {
      findings.add(finding(rule, clone));
    }
    final DuplicatedShare share = DuplicatedShare.of(files, clones);
    if (share.exceeds(options.maxDuplicatedPercent())) {
      findings.add(shareFinding(rule, options, share, clones.get(0)));
    }
    return findings;
  }

  private static SortedMap<String, List<DuplicateTokens.Token>> tokensByFile(
      final List<SourceUnit> units,
      final FrontendSupport frontend,
      final DuplicateCodeOptions options,
      final WorkLimit limit,
      final Consumer<String> progress
  ) {
    final AnalysisLanguage language = frontend.language();
    final List<SourceUnit> own =
        units.stream().filter(unit -> unit.language() == language).toList();
    progress.accept("duplicate code: tokenizing " + own.size() + " files");
    final List<List<DuplicateTokens.Token>> tokens =
        limit.map(
            own,
            unit -> DuplicateTokens.of(frontend.frontend().parse(unit).tree(), language, options)
        );
    final SortedMap<String, List<DuplicateTokens.Token>> files = new TreeMap<>();
    for (int index = 0; index < own.size(); index++) {
      files.put(own.get(index).path(), tokens.get(index));
    }
    return files;
  }

  /** The project-level finding, placed at the start of the file of the first clone. */
  private static AnalysisFinding shareFinding(
      final RuleDefinition rule,
      final DuplicateCodeOptions options,
      final DuplicatedShare share,
      final CloneDetector.Clone first
  ) {
    return new AnalysisFinding(
        rule.id(),
        rule.severity(),
        "duplicated code covers "
            + share.percent()
            + "% of the tokens ("
            + share.duplicatedTokens()
            + " of "
            + share.totalTokens()
            + "), above the maximum of "
            + options.maxDuplicatedPercent()
            + "%",
        first.copies().get(0).path(),
        1,
        1,
        null,
        List.of(),
        null,
        List.of()
    );
  }

  private static AnalysisFinding finding(
      final RuleDefinition rule,
      final CloneDetector.Clone clone
  ) {
    final List<CloneDetector.Copy> copies = clone.copies();
    final List<FlowStep> steps = new ArrayList<>();
    for (int index = 0; index < copies.size(); index++) {
      final CloneDetector.Copy copy = copies.get(index);
      steps.add(
          new FlowStep(
              copy.span(),
              "copy " + (index + 1) + " of " + copies.size() + " of the duplicated code",
              copy.path()
          )
      );
    }
    final CloneDetector.Copy first = copies.get(0);
    return new AnalysisFinding(
        rule.id(),
        rule.severity(),
        "duplicated code of "
            + clone.length()
            + " tokens, also found at "
            + (copies.size() - 1)
            + " other place(s)",
        first.path(),
        first.span().startLine(),
        first.span().startColumn(),
        null,
        steps,
        null,
        List.of()
    );
  }
}
