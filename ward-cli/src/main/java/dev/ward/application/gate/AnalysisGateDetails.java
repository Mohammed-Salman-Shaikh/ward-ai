package dev.ward.application.gate;

import dev.ward.analysis.domain.rule.RuleCapability;
import dev.ward.analysis.domain.rule.RuleDefinition;
import dev.ward.analysis.domain.rule.RuleExecutionError;
import dev.ward.analysis.domain.rule.RuleNotRun;
import dev.ward.analysis.domain.rule.RuleRunResult;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** The detail lines of a {@code ward} gate run: what did not run, and why. */
final class AnalysisGateDetails {
  private AnalysisGateDetails() {}

  /** One line per unit or rule that did not run, without source text. */
  static String of(final RuleRunResult run, final List<RuleDefinition> rules) {
    final List<String> lines = new ArrayList<>();
    for (final RuleExecutionError error : run.executionErrors()) {
      lines.add(errorLine(error));
    }
    run.notRun()
        .forEach(skipped -> lines.add(skipped.ruleId() + " not run: " + reason(skipped, rules)));
    return String.join("\n", lines);
  }

  private static String reason(final RuleNotRun skipped, final List<RuleDefinition> rules) {
    return skipped.missing() == RuleCapability.TYPES
        ? noTypeResolver(skipped.ruleId(), rules)
        : "its frontend lacks " + skipped.missing();
  }

  /** Names the languages of the rule that have no native type resolver registered yet. */
  private static String noTypeResolver(final String ruleId, final List<RuleDefinition> rules) {
    final String languages =
        rules.stream()
            .filter(rule -> rule.id().equals(ruleId))
            .flatMap(rule -> rule.languages().stream())
            .map(Enum::name)
            .sorted()
            .collect(Collectors.joining(", "));
    return languages.contains("JAVA") || languages.contains("KOTLIN")
        ? "no JDK was found (looked at JAVA_HOME, java on PATH and java_home on macOS), so JDK"
            + " types are unknown; set JAVA_HOME"
        : "no native type resolver is registered for " + languages + " yet";
  }

  static String errorLine(final RuleExecutionError error) {
    final String subject =
        Stream.of(error.path(), error.ruleId())
            .filter(Objects::nonNull)
            .collect(Collectors.joining(" "));
    return subject + ": " + error.reason();
  }
}
