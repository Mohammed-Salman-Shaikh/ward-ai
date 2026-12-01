package dev.ward.application.trust;

import dev.ward.domain.config.DependencyTrustOptions;
import dev.ward.domain.dependency.Ecosystem;
import dev.ward.domain.dependency.PackageId;
import dev.ward.domain.project.Project;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Asks the registries about the candidate packages and summarizes what they answered. */
final class TrustRun {
  private static final Logger LOGGER = Logger.getLogger(TrustRun.class.getName());

  private TrustRun() {}

  /**
   * Checks every candidate, adding what could not be verified to {@code notChecked}.
   *
   * @throws dev.ward.domain.trust.RegistryUnavailableException if a registry cannot be asked
   */
  static TrustResult of(
      final PackageChecks checks,
      final Project project,
      final List<TrustEntry> candidates,
      final DependencyTrustOptions options,
      final List<TrustResult.NotChecked> notChecked
  ) {
    final Instant start = checks.clock().instant();
    final List<PackageChecks.Verdict> verdicts =
        candidates.parallelStream().map(entry -> checks.check(project, entry, options)).toList();
    final List<TrustResult.Finding> findings =
        verdicts.stream()
            .flatMap(verdict -> verdict.findings().stream())
            .sorted(
                Comparator.comparing(TrustResult.Finding::file)
                    .thenComparing(finding -> finding.pkg().name())
                    .thenComparing(TrustResult.Finding::ruleId)
            )
            .toList();
    final List<TrustResult.NotChecked> unverified =
        verdicts.stream().flatMap(verdict -> verdict.skipped().stream()).toList();
    notChecked.addAll(unverified);
    final Set<String> unverifiedSubjects = new HashSet<>();
    unverified.forEach(item -> unverifiedSubjects.add(item.subject()));
    final Map<Ecosystem, Integer> asked = new EnumMap<>(Ecosystem.class);
    final Set<PackageId> distinct = new HashSet<>();
    candidates.stream()
        .filter(
            entry -> !unverifiedSubjects.contains(PackageChecks.describe(entry.dependency().id()))
        )
        .filter(entry -> distinct.add(entry.dependency().id()))
        .forEach(entry -> asked.merge(entry.dependency().id().ecosystem(), 1, Integer::sum));
    LOGGER.log(
        Level.INFO,
        () ->
            "event=dependency-trust registries="
                + asked
                + " packages="
                + distinct.size()
                + " findings="
                + findings.size()
                + " notChecked="
                + notChecked.size()
                + " millis="
                + Duration.between(start, checks.clock().instant()).toMillis()
    );
    return new TrustResult(findings, distinct.size(), asked, notChecked, Optional.empty());
  }
}
