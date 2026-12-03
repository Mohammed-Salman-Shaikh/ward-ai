package dev.ward.domain.buildpolicy;

import dev.ward.domain.dependency.Dependency;
import dev.ward.domain.dependency.ModuleDependencies;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * {@code ward:build/dependency-convergence}: one version of each package in a module. It counts the
 * versions the module resolves and, where the source reports them (Maven), every version that a
 * dependency requested before mediation, in every scope, which is what Maven Enforcer's {@code
 * dependencyConvergence} counts. Where the source reports the resolution contexts (Gradle, which
 * picks the highest version inside each configuration), two versions diverge only when two runtime
 * classpaths resolve different ones; a compile classpath or an annotation processor path that holds
 * another version is not a classpath the application runs with.
 */
final class DependencyConvergence implements BuildPolicyRule {
  /** The number of versions from which a package no longer converges. */
  private static final int DIVERGENT = 2;

  @Override
  public List<BuildPolicyFinding> check(final BuildPolicyInput input) {
    return input.inventory().get().modules().stream()
        .flatMap(DependencyConvergence::module)
        .toList();
  }

  private static Stream<BuildPolicyFinding> module(final ModuleDependencies module) {
    return module.dependencies().stream()
        .collect(
            Collectors.groupingBy(
                dependency -> dependency.id().key(),
                LinkedHashMap::new,
                Collectors.toList()
            )
        )
        .values()
        .stream()
        .flatMap(entries -> finding(entries).stream());
  }

  private static Optional<BuildPolicyFinding> finding(final List<Dependency> entries) {
    if (entries.stream().anyMatch(entry -> !entry.configurations().isEmpty())) {
      return perConfiguration(entries);
    }
    return perRequest(entries);
  }

  private static Optional<BuildPolicyFinding> perConfiguration(final List<Dependency> entries) {
    final Map<String, String> versions = new TreeMap<>();
    for (final Dependency entry : entries) {
      final List<String> runtime =
          entry.configurations().stream().filter(DependencyConvergence::runtime).sorted().toList();
      if (!runtime.isEmpty()) {
        versions.put(entry.id().version(), String.join(", ", runtime));
      }
    }
    return report(entries.getFirst(), versions, line(entries));
  }

  private static int line(final List<Dependency> entries) {
    return entries.stream().mapToInt(Dependency::line).filter(line -> line > 0).min().orElse(0);
  }

  /** A Gradle runtime classpath is the one a deployed application or its tests run with. */
  private static boolean runtime(final String configuration) {
    return configuration.toLowerCase(Locale.ROOT).endsWith("runtimeclasspath");
  }

  private static Optional<BuildPolicyFinding> perRequest(final List<Dependency> entries) {
    final Map<String, String> versions = new TreeMap<>();
    for (final Dependency entry : entries) {
      versions.merge(entry.id().version(), entry.source(), (first, second) -> first);
      entry
          .requested()
          .forEach(
              request ->
                  versions.merge(
                      request.version(),
                      request.requester().isEmpty() ? "the module" : request.requester(),
                      (first, second) -> first.compareTo(second) <= 0 ? first : second
                  )
          );
    }
    return report(entries.getFirst(), versions, 0);
  }

  private static Optional<BuildPolicyFinding> report(
      final Dependency first,
      final Map<String,
      String> versions,
      final int line
  ) {
    if (versions.size() < DIVERGENT) {
      return Optional.empty();
    }
    final String listed =
        versions.entrySet().stream()
            .map(version -> version.getKey() + " (" + version.getValue() + ")")
            .collect(Collectors.joining(", "));
    return Optional.of(
        new BuildPolicyFinding(
            BuildRule.DEPENDENCY_CONVERGENCE,
            first.id().name() + " comes in " + versions.size() + " versions: " + listed + ".",
            first.source(),
            line
        )
    );
  }
}
