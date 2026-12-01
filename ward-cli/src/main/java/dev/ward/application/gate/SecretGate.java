package dev.ward.application.gate;

import dev.ward.analysis.application.rule.TextRules;
import dev.ward.analysis.domain.ir.AnalysisFindingOrder;
import dev.ward.analysis.domain.rule.RuleCapability;
import dev.ward.analysis.domain.rule.RuleDefinition;
import dev.ward.analysis.domain.rule.RuleExecutionError;
import dev.ward.analysis.domain.rule.RuleRunResult;
import dev.ward.analysis.domain.rule.check.SecretScanCheck;
import dev.ward.domain.config.GateConfiguration;
import dev.ward.domain.config.SecretsOptions;
import dev.ward.domain.gate.GateResult;
import dev.ward.domain.gate.QualityGate;
import dev.ward.domain.project.Project;
import dev.ward.domain.secrets.GitHistory;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Pattern;

/**
 * The {@code secrets} gate: runs the secret rules over the text files of the project, and over the
 * history when it is asked to. A file it cannot read is an execution
 * error, never a pass; a file too large to scan, and a rule over its work budget on a file, are
 * warnings that name them.
 */
public final class SecretGate implements QualityGate {
  private static final Logger LOGGER = Logger.getLogger(SecretGate.class.getName());
  private static final String TOOL = "secrets";

  private final String name;
  private final RuleSetup setup;
  private final AnalysisPorts ports;
  private final GitHistory history;
  private final SecretsOptions options;
  private final List<String> focus;

  SecretGate(
      final GateConfiguration check,
      final RuleSetup setup,
      final AnalysisPorts ports,
      final GitHistory history,
      final List<String> focus
  ) {
    this.name = check.name();
    this.setup = setup;
    this.ports = ports;
    this.history = history;
    this.options = check.secrets();
    this.focus = List.copyOf(focus);
  }

  @Override
  public String name() {
    return name;
  }

  @Override
  public GateResult execute(final Project project) {
    final RuleSet set = setup.resolve(project.root(), 0);
    final List<String> problems = new ArrayList<>(set.problems());
    final List<Pattern> excludedPaths = globs(problems);
    if (!problems.isEmpty()) {
      return AnalysisGateResults.configurationError(name, problems);
    }
    final List<RuleDefinition> rules =
        set.rules().stream().filter(rule -> rule.capability() == RuleCapability.TEXT).toList();
    final Predicate<String> excluded = SecretHistoryScan.excluding(excludedPaths);
    final TextRead read = ports.sources().readText(project.root(), focus, excluded);
    RuleRunResult run =
        new TextResultCache(ports.matcher(), ports.codec(), ports.engineVersion())
            .run(ports.caches().open(project.root()), read.files(), rules);
    run = merge(run, new RuleRunResult(List.of(), read.errors(), List.of()));
    if (options.scanHistory() && focus.isEmpty()) {
      run =
          merge(
              run,
              new SecretHistoryScan(history)
                  .scan(
                      project.root(),
                      options.historySince(),
                      new TextRules(ports.matcher(), rules),
                      excluded
                  )
          );
    }
    run = ExcludedFindings.drop(run, set);
    final List<RuleExecutionError> notScanned = new ArrayList<>(read.skipped());
    run = withoutOverBudget(run, notScanned);
    notScanned.forEach(SecretGate::logNotScanned);
    if (LOGGER.isLoggable(Level.FINE)) {
      LOGGER.fine(
          "event=secrets-run files="
              + read.files().size()
              + " rules="
              + rules.size()
              + " findings="
              + run.findings().size()
              + " errors="
              + run.executionErrors().size()
      );
    }
    return AnalysisGateResults.result(name, TOOL, run, rules, notScanned);
  }

  /** A rule over its work budget on a file is not an error: it is moved to {@code notScanned}. */
  private static RuleRunResult withoutOverBudget(
      final RuleRunResult run,
      final List<RuleExecutionError> notScanned
  ) {
    final List<RuleExecutionError> errors = new ArrayList<>();
    for (final RuleExecutionError error : run.executionErrors()) {
      (SecretScanCheck.OVER_BUDGET.equals(error.reason()) ? notScanned : errors).add(error);
    }
    return new RuleRunResult(run.findings(), errors, run.notRun());
  }

  private static void logNotScanned(final RuleExecutionError error) {
    LOGGER.log(
        Level.WARNING,
        "ward: not scanned {0} {1}: {2}",
        new Object[] {
            error.path(),
            error.ruleId() == null ? "(all rules)" : error.ruleId(),
            error.reason()
        }
    );
  }

  private List<Pattern> globs(final List<String> problems) {
    return SecretExcludes.compile(name, options, problems);
  }

  private static RuleRunResult merge(final RuleRunResult first, final RuleRunResult second) {
    final List<dev.ward.analysis.domain.ir.AnalysisFinding> findings =
        new ArrayList<>(first.findings());
    findings.addAll(second.findings());
    findings.sort(AnalysisFindingOrder.ORDER);
    final List<RuleExecutionError> errors = new ArrayList<>(first.executionErrors());
    errors.addAll(second.executionErrors());
    return new RuleRunResult(findings, errors, first.notRun());
  }
}
