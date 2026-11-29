package dev.ward.application.trust;

import dev.ward.application.dependency.DependencyInventoryService;
import dev.ward.domain.config.DependencyTrustOptions;
import dev.ward.domain.dependency.Dependency;
import dev.ward.domain.dependency.Ecosystem;
import dev.ward.domain.dependency.PackageId;
import dev.ward.domain.gate.ProjectFiles;
import dev.ward.domain.project.Project;
import dev.ward.domain.trust.PackageRegistry;
import dev.ward.domain.trust.RegistryUnavailableException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.inject.Inject;

/**
 * Asks the public registries about the resolved packages of a project: a direct dependency the
 * registry does not know, and a resolved version published less than the minimum age ago. Only
 * packages from a registry are asked; a Git, URL or path dependency and a name listed as internal
 * are not. Diagnostics name registries and counts, never packages.
 */
public final class DependencyTrustScan {
  private static final Logger LOGGER = Logger.getLogger(DependencyTrustScan.class.getName());
  private final DependencyInventoryService inventory;
  private final Map<Ecosystem, PackageRegistry> registries = new LinkedHashMap<>();
  private final ProjectFiles files;
  private final Clock clock;

  /** Creates the scan over the inventory, the registries, the project files and the clock. */
  @Inject
  public DependencyTrustScan(
      final DependencyInventoryService inventory,
      final Set<PackageRegistry> registries,
      final ProjectFiles files,
      final Clock clock
  ) {
    this.inventory = inventory;
    registries.stream()
        .sorted(Comparator.comparing(PackageRegistry::ecosystem))
        .forEach(registry -> this.registries.put(registry.ecosystem(), registry));
    this.files = files;
    this.clock = clock;
  }

  /**
   * Scans {@code project}. When {@code offline} is set, or a registry cannot be asked, the result
   * says it could not verify and holds no finding.
   *
   * @throws dev.ward.domain.dependency.DependencyInventoryException if the inventory cannot be
   *     resolved
   */
  public TrustResult scan(
      final Project project,
      final DependencyTrustOptions options,
      final boolean offline
  ) {
    final List<Dependency> all =
        inventory.inventory(project).modules().stream()
            .flatMap(module -> module.dependencies().stream())
            .toList();
    final Set<Ecosystem> notChecked = notChecked(all);
    final List<Dependency> candidates = candidates(all, options);
    if (candidates.isEmpty()) {
      return new TrustResult(List.of(), 0, Set.of(), notChecked, Optional.empty());
    }
    if (offline) {
      return TrustResult.unverified("offline: no registry was asked", notChecked);
    }
    final Instant start = clock.instant();
    try {
      final List<TrustResult.Finding> findings =
          candidates.parallelStream()
              .flatMap(dependency -> check(project, dependency, options).stream())
              .sorted(
                  Comparator.comparing(TrustResult.Finding::file)
                      .thenComparing(finding -> finding.pkg().name())
                      .thenComparing(TrustResult.Finding::ruleId)
              )
              .toList();
      final Set<Ecosystem> asked = EnumSet.noneOf(Ecosystem.class);
      candidates.forEach(dependency -> asked.add(dependency.id().ecosystem()));
      LOGGER.log(
          Level.INFO,
          () ->
              "event=dependency-trust registries="
                  + asked
                  + " packages="
                  + candidates.size()
                  + " findings="
                  + findings.size()
                  + " millis="
                  + Duration.between(start, clock.instant()).toMillis()
      );
      return new TrustResult(findings, candidates.size(), asked, notChecked, Optional.empty());
    } catch (RegistryUnavailableException e) {
      LOGGER.log(Level.INFO, "event=dependency-trust outcome=unverified");
      return TrustResult.unverified("could not reach a registry: " + e.getMessage(), notChecked);
    }
  }

  /** The distinct packages to ask about; a package that is also declared counts as declared. */
  private List<Dependency> candidates(
      final List<Dependency> all,
      final DependencyTrustOptions options
  ) {
    final Map<PackageId, Dependency> distinct = new LinkedHashMap<>();
    all.stream()
        .filter(dependency -> registries.containsKey(dependency.id().ecosystem()))
        .filter(Dependency::released)
        .filter(dependency -> !options.isInternal(dependency.id().name()))
        .forEach(
            dependency ->
                distinct.merge(
                    dependency.id(),
                    dependency,
                    (first, second) -> second.direct() && !first.direct() ? second : first
                )
        );
    return List.copyOf(distinct.values());
  }

  private Set<Ecosystem> notChecked(final List<Dependency> all) {
    final Set<Ecosystem> missing = EnumSet.noneOf(Ecosystem.class);
    all.stream()
        .map(dependency -> dependency.id().ecosystem())
        .filter(ecosystem -> !registries.containsKey(ecosystem))
        .forEach(missing::add);
    return missing;
  }

  private List<TrustResult.Finding> check(
      final Project project,
      final Dependency dependency,
      final DependencyTrustOptions options
  ) {
    final PackageRegistry registry = registries.get(dependency.id().ecosystem());
    final PackageId id = dependency.id();
    final List<TrustResult.Finding> findings = new ArrayList<>();
    if (!registry.exists(id.name())) {
      if (dependency.direct()) {
        findings.add(
            finding(
                project,
                dependency,
                TrustResult.UNKNOWN_PACKAGE,
                "is not known to the " + id.ecosystem().osvName() + " registry"
            )
        );
      }
      return findings;
    }
    if (options.minimumAgeDays() > 0) {
      registry
          .publishedAt(id.name(), id.version())
          .filter(
              published ->
                  published.isAfter(
                      clock.instant().minus(Duration.ofDays(options.minimumAgeDays()))
                  )
          )
          .ifPresent(
              published ->
                  findings.add(
                      finding(
                          project,
                          dependency,
                          TrustResult.MINIMUM_RELEASE_AGE,
                          "was published "
                              + published
                              + ", less than "
                              + options.minimumAgeDays()
                              + " days ago"
                      )
                  )
          );
    }
    return findings;
  }

  private TrustResult.Finding finding(
      final Project project,
      final Dependency dependency,
      final String rule,
      final String what
  ) {
    final PackageId id = dependency.id();
    final String file = dependency.declaredIn().isEmpty() ? dependency.source() : dependency.declaredIn();
    return new TrustResult.Finding(
        rule,
        id,
        file,
        DeclarationLine.of(files.read(project.root(), file), id.name()).orElse(null),
        id.ecosystem().osvName() + " " + id.name() + " " + id.version() + " " + what
    );
  }
}
