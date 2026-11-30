package dev.ward.application.gate;

import dev.ward.application.trust.DependencyTrustScan;
import dev.ward.application.trust.TrustResult;
import dev.ward.application.vulnerability.VulnerabilityRunMode;
import dev.ward.domain.config.DependencyTrustOptions;
import dev.ward.domain.config.WardException;
import dev.ward.domain.dependency.Ecosystem;
import dev.ward.domain.gate.Finding;
import dev.ward.domain.gate.FindingSeverity;
import dev.ward.domain.gate.GateFindings;
import dev.ward.domain.gate.GateResult;
import dev.ward.domain.gate.GateStatus;
import dev.ward.domain.gate.QualityGate;
import dev.ward.domain.project.Project;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Collectors;

/**
 * The native {@code dependency-trust} gate. A scan that could not reach a registry is a skipped
 * gate that says so, never a pass and never a finding: nothing was verified, so no package is
 * named.
 */
final class DependencyTrustGate implements QualityGate {
  private static final Logger LOGGER = Logger.getLogger(DependencyTrustGate.class.getName());
  private static final String TOOL = "ward";
  private final String name;
  private final DependencyTrustScan scan;
  private final VulnerabilityRunMode mode;
  private final DependencyTrustOptions options;

  DependencyTrustGate(
      final String name,
      final DependencyTrustScan scan,
      final VulnerabilityRunMode mode,
      final DependencyTrustOptions options
  ) {
    this.name = name;
    this.scan = scan;
    this.mode = mode;
    this.options = options;
  }

  @Override
  public String name() {
    return name;
  }

  @Override
  public GateResult execute(final Project project) {
    try {
      return report(scan.scan(project, options, mode.offline()));
    } catch (WardException e) {
      LOGGER.log(Level.INFO, "event=dependency-trust-gate outcome=execution-error");
      return GateResult.builder(name, GateStatus.EXECUTION_ERROR)
          .summary(e.getMessage())
          .stderr(e.getMessage())
          .build();
    }
  }

  private GateResult report(final TrustResult result) {
    if (result.unverified().isPresent()) {
      return GateResult.builder(name, GateStatus.SKIPPED)
          .summary("could not verify dependencies, " + result.unverified().get())
          .build();
    }
    final List<Finding> findings = result.findings().stream().map(this::finding).toList();
    return GateResult.builder(name, findings.isEmpty() ? GateStatus.PASSED : GateStatus.FAILED)
        .summary(summary(result))
        .errors(findings.size())
        .warnings(0)
        .build()
        .withFindings(GateFindings.of(findings));
  }

  private Finding finding(final TrustResult.Finding found) {
    return new Finding(
        name,
        TOOL,
        found.ruleId(),
        FindingSeverity.ERROR,
        found.message(),
        found.file(),
        found.line(),
        null,
        null,
        List.of(),
        null,
        List.of()
    );
  }

  private static String summary(final TrustResult result) {
    final String registries = names(result.registries());
    final String checked =
        result.checked()
            + " packages checked"
            + (registries.isEmpty() ? "" : " (" + registries + ")")
            + (result.findings().isEmpty()
                ? (result.checked() == 0 ? "" : ", all trusted")
                : ", " + result.findings().size() + " untrusted");
    return result.notChecked().isEmpty()
        ? checked
        : checked + "; not checked: " + result.describeNotChecked();
  }

  private static String names(final Map<Ecosystem, Integer> counts) {
    return counts.entrySet().stream()
        .sorted(Comparator.comparing(entry -> entry.getKey().osvName()))
        .map(entry -> entry.getKey().osvName() + " " + entry.getValue())
        .collect(Collectors.joining(", "));
  }
}
