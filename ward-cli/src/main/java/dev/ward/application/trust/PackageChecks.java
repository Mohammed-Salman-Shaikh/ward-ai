package dev.ward.application.trust;

import dev.ward.domain.config.DependencyTrustOptions;
import dev.ward.domain.dependency.Dependency;
import dev.ward.domain.dependency.Ecosystem;
import dev.ward.domain.dependency.PackageId;
import dev.ward.domain.gate.ProjectFiles;
import dev.ward.domain.project.Project;
import dev.ward.domain.trust.PackageRegistry;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Asks the registry of one package whether it is known and old enough. */
final class PackageChecks {
  private final Map<Ecosystem, PackageRegistry> registries = new LinkedHashMap<>();
  private final ProjectFiles files;
  private final Clock clock;

  PackageChecks(
      final Set<PackageRegistry> registries,
      final ProjectFiles files,
      final Clock clock
  ) {
    registries.stream()
        .sorted(Comparator.comparing(PackageRegistry::ecosystem))
        .forEach(registry -> this.registries.put(registry.ecosystem(), registry));
    this.files = files;
    this.clock = clock;
  }

  /** What one package check found: findings, or the reason it could not be checked. */
  record Verdict(List<TrustResult.Finding> findings, List<TrustResult.NotChecked> skipped) {
    static Verdict clean() {
      return new Verdict(List.of(), List.of());
    }
  }

  Clock clock() {
    return clock;
  }

  /** The reason the package of {@code dependency} cannot be asked about, if it cannot. */
  Optional<String> skipReason(final Dependency dependency) {
    final PackageId id = dependency.id();
    if (!dependency.released()) {
      return Optional.of(TrustResult.NOT_FROM_REGISTRY);
    }
    final PackageRegistry registry = registries.get(id.ecosystem());
    return registry == null
        ? Optional.of("no registry adapter reads this ecosystem")
        : registry.unsupported(id.name());
  }

  Verdict check(final Project root, final TrustEntry entry, final DependencyTrustOptions options) {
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

  private Verdict unknown(final Project root, final TrustEntry entry) {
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

  static String describe(final PackageId id) {
    return id.ecosystem().osvName() + " " + id.name() + " " + id.version();
  }

  private TrustResult.Finding finding(
      final Project root,
      final TrustEntry entry,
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
