package dev.ward.application.trust;

import dev.ward.application.dependency.DependencyInventoryService;
import dev.ward.domain.config.DependencyTrustOptions;
import dev.ward.domain.config.WardException;
import dev.ward.domain.dependency.Dependency;
import dev.ward.domain.dependency.Ecosystem;
import dev.ward.domain.dependency.PackageId;
import dev.ward.domain.gate.ProjectFiles;
import dev.ward.domain.project.DiscoveredProject;
import dev.ward.domain.project.Project;
import dev.ward.domain.project.ProjectInspection;
import dev.ward.domain.trust.PackageRegistry;
import dev.ward.domain.trust.RegistryUnavailableException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.inject.Inject;

/**
 * Asks the public registries about the resolved packages of a project and of the projects nested
 * under it: a direct dependency the registry does not know, and a resolved version published less
 * than the minimum age ago. Only packages from a registry are asked. A package that cannot be
 * checked (a Git, URL or path dependency, a version the registry gives no date for, a source the
 * registry cannot answer for, a nested project that cannot be resolved) is listed with its reason
 * and never counted as trusted; a name listed as internal is not asked and not listed. Diagnostics
 * name registries and counts, never packages.
 */
public final class DependencyTrustScan {
  private static final Logger LOGGER = Logger.getLogger(DependencyTrustScan.class.getName());
  private final DependencyInventoryService inventory;
  private final Map<Ecosystem, PackageRegistry> registries = new LinkedHashMap<>();
  private final ProjectFiles files;
  private final Clock clock;
  private final ProjectInspection inspection;

  /** Creates the scan over the inventory, the registries, the files, the clock and discovery. */
  @Inject
  public DependencyTrustScan(
      final DependencyInventoryService inventory,
      final Set<PackageRegistry> registries,
      final ProjectFiles files,
      final Clock clock,
      final ProjectInspection inspection
  ) {
    this.inventory = inventory;
    registries.stream()
        .sorted(Comparator.comparing(PackageRegistry::ecosystem))
        .forEach(registry -> this.registries.put(registry.ecosystem(), registry));
    this.files = files;
    this.clock = clock;
    this.inspection = inspection;
  }

  /** A resolved package with the project whose inventory holds it. */
  private record Entry(Project project, Dependency dependency) {}

  /** What one package check found: findings, or the reason it could not be checked. */
  private record Verdict(List<TrustResult.Finding> findings, List<TrustResult.NotChecked> skipped) {
    static Verdict clean() {
      return new Verdict(List.of(), List.of());
    }
  }

  /**
   * Scans {@code project} and the projects nested under it. When {@code offline} is set, or a
   * registry cannot be asked, the result says it could not verify and holds no finding.
   *
   * @throws dev.ward.domain.dependency.DependencyInventoryException if the inventory of {@code
   *     project} cannot be resolved
   */
  public TrustResult scan(
      final Project project,
      final DependencyTrustOptions options,
      final boolean offline
  ) {
    final List<TrustResult.NotChecked> notChecked = new ArrayList<>();
    final List<Entry> candidates = candidates(entries(project, notChecked), options, notChecked);
    if (candidates.isEmpty()) {
      return new TrustResult(List.of(), 0, Map.of(), notChecked, Optional.empty());
    }
    if (offline) {
      return TrustResult.unverified("offline: no registry was asked", notChecked);
    }
    final Instant start = clock.instant();
    try {
      final List<Verdict> verdicts =
          candidates.parallelStream().map(entry -> check(project, entry, options)).toList();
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
          .filter(entry -> !unverifiedSubjects.contains(describe(entry.dependency().id())))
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
                  + Duration.between(start, clock.instant()).toMillis()
      );
      return new TrustResult(findings, distinct.size(), asked, notChecked, Optional.empty());
    } catch (RegistryUnavailableException e) {
      LOGGER.log(Level.INFO, "event=dependency-trust outcome=unverified");
      return TrustResult.unverified("could not reach a registry: " + e.getMessage(), notChecked);
    }
  }

  /**
   * The resolved packages of {@code project} and of every project nested under it. A nested
   * project that cannot be resolved is listed as not checked; the root project must resolve.
   */
  private List<Entry> entries(
      final Project project,
      final List<TrustResult.NotChecked> notChecked
  ) {
    final List<Entry> entries = new ArrayList<>(read(project));
    for (final Project nested : nested(project)) {
      try {
        entries.addAll(read(nested));
      } catch (WardException e) {
        LOGGER.log(Level.INFO, "event=dependency-trust nested=unresolved");
        notChecked.add(
            new TrustResult.NotChecked(
                "project " + project.root().relativize(nested.root()),
                "its dependencies could not be read: " + e.getMessage()
            )
        );
      }
    }
    return entries;
  }

  private List<Entry> read(final Project project) {
    return inventory.inventory(project).modules().stream()
        .flatMap(module -> module.dependencies().stream())
        .map(dependency -> new Entry(project, dependency))
        .toList();
  }

  private List<Project> nested(final Project project) {
    return inspection.discover(project.root()).stream()
        .map(DiscoveredProject::project)
        .filter(found -> !found.root().equals(project.root()))
        .filter(found -> found.root().startsWith(project.root()))
        .toList();
  }

  /**
   * The distinct packages to ask about; a package that is also declared counts as declared. The
   * others are listed in {@code notChecked} with their reason.
   */
  private List<Entry> candidates(
      final List<Entry> entries,
      final DependencyTrustOptions options,
      final List<TrustResult.NotChecked> notChecked
  ) {
    final Map<String, Entry> distinct = new LinkedHashMap<>();
    final Map<PackageId, TrustResult.NotChecked> skipped = new LinkedHashMap<>();
    for (final Entry entry : entries) {
      final PackageId id = entry.dependency().id();
      final Optional<String> reason = skipReason(entry.dependency());
      if (options.isInternal(id.name())) {
        continue;
      }
      if (reason.isPresent()) {
        skipped.putIfAbsent(id, new TrustResult.NotChecked(describe(id), reason.get()));
        continue;
      }
      distinct.merge(
          entry.project().root() + "\n" + id,
          entry,
          (first, second) ->
              second.dependency().direct() && !first.dependency().direct() ? second : first
      );
    }
    notChecked.addAll(skipped.values());
    return List.copyOf(distinct.values());
  }

  private Optional<String> skipReason(final Dependency dependency) {
    final PackageId id = dependency.id();
    if (!dependency.released()) {
      return Optional.of(TrustResult.NOT_FROM_REGISTRY);
    }
    final PackageRegistry registry = registries.get(id.ecosystem());
    return registry == null
        ? Optional.of("no registry adapter reads this ecosystem")
        : registry.unsupported(id.name());
  }

  private Verdict check(
      final Project root,
      final Entry entry,
      final DependencyTrustOptions options
  ) {
    final PackageId id = entry.dependency().id();
    final PackageRegistry registry = registries.get(id.ecosystem());
    if (!registry.exists(id.name())) {
      return unknown(root, entry);
    }
    if (options.minimumAgeDays() == 0) {
      return Verdict.clean();
    }
    final Optional<Instant> published = registry.publishedAt(id.name(), id.version());
    if (published.isEmpty()) {
      return new Verdict(
          List.of(),
          List.of(new TrustResult.NotChecked(describe(id), TrustResult.NO_DATE))
      );
    }
    final Instant limit = clock.instant().minus(Duration.ofDays(options.minimumAgeDays()));
    if (!published.get().isAfter(limit)) {
      return Verdict.clean();
    }
    final String what =
        "was published "
            + published.get()
            + ", less than "
            + options.minimumAgeDays()
            + " days ago";
    return new Verdict(
        List.of(finding(root, entry, TrustResult.MINIMUM_RELEASE_AGE, what)),
        List.of()
    );
  }

  private Verdict unknown(final Project root, final Entry entry) {
    final PackageId id = entry.dependency().id();
    if (!entry.dependency().direct()) {
      return new Verdict(
          List.of(),
          List.of(new TrustResult.NotChecked(describe(id), TrustResult.UNKNOWN_TRANSITIVE))
      );
    }
    final String what = "is not known to the " + id.ecosystem().osvName() + " registry";
    return new Verdict(List.of(finding(root, entry, TrustResult.UNKNOWN_PACKAGE, what)), List.of());
  }

  private static String describe(final PackageId id) {
    return id.ecosystem().osvName() + " " + id.name() + " " + id.version();
  }

  private TrustResult.Finding finding(
      final Project root,
      final Entry entry,
      final String rule,
      final String what
  ) {
    final Dependency dependency = entry.dependency();
    final PackageId id = dependency.id();
    final String file =
        dependency.declaredIn().isEmpty() ? dependency.source() : dependency.declaredIn();
    final String prefix = root.root().relativize(entry.project().root()).toString();
    return new TrustResult.Finding(
        rule,
        id,
        prefix.isEmpty() ? file : prefix + "/" + file,
        DeclarationLine.of(files.read(entry.project().root(), file), id.name()).orElse(null),
        describe(id) + " " + what
    );
  }
}
