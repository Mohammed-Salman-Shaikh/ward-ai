package dev.ward.application.gate;

import dev.ward.application.dependency.DependencyInventoryService;
import dev.ward.application.trust.DependencyTrustScan;
import dev.ward.application.vulnerability.VulnerabilityRunMode;
import dev.ward.domain.config.DependencyTrustOptions;
import dev.ward.domain.dependency.Dependency;
import dev.ward.domain.dependency.DependencyInventory;
import dev.ward.domain.dependency.DependencySource;
import dev.ward.domain.dependency.DependencyInventoryException;
import dev.ward.domain.dependency.Ecosystem;
import dev.ward.domain.dependency.ModuleDependencies;
import dev.ward.domain.gate.GateResult;
import dev.ward.domain.project.BuildTool;
import dev.ward.domain.project.DiscoveredProject;
import dev.ward.domain.project.Framework;
import dev.ward.domain.project.Language;
import dev.ward.domain.project.Project;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Runs the {@code dependency-trust} gate over an npm project with fake registries. */
final class DependencyTrustGateFixture {
  static final String MANIFEST = "package.json";
  static final String PYTHON_MANIFEST = "requirements.txt";
  private static final Instant NOW = Instant.parse("2026-11-29T12:00:00Z");
  private static final Project PROJECT =
      new Project(Path.of("/project"), Language.TYPESCRIPT, BuildTool.NPM, Framework.NONE);
  private static final Path NESTED_ROOT = Path.of("/project/website");
  private static final Project NESTED =
      new Project(NESTED_ROOT, Language.TYPESCRIPT, BuildTool.NPM, Framework.NONE);

  private final Map<Ecosystem, FakePackageRegistry> registries = new EnumMap<>(Ecosystem.class);
  private boolean unresolvable;
  private final VulnerabilityRunMode mode = new VulnerabilityRunMode();

  DependencyTrustGateFixture() {
    Arrays.stream(Ecosystem.values())
        .forEach(ecosystem -> registries.put(ecosystem, new FakePackageRegistry(ecosystem)));
  }

  FakePackageRegistry npm() {
    return registry(Ecosystem.NPM);
  }

  FakePackageRegistry registry(final Ecosystem ecosystem) {
    return registries.get(ecosystem);
  }

  VulnerabilityRunMode mode() {
    return mode;
  }

  GateResult run(final DependencyTrustOptions options, final Dependency... dependencies) {
    return run(options, List.of(), List.of(), dependencies);
  }

  /** Runs over the root project, and over the nested {@code website} project when it is listed. */
  GateResult runWithNested(
      final DependencyTrustOptions options,
      final List<Dependency> nested,
      final Dependency... dependencies
  ) {
    return run(options, List.of(new DiscoveredProject(NESTED, 0)), nested, dependencies);
  }

  /** Runs with a nested {@code website} project whose lockfile cannot be resolved. */
  GateResult runWithUnresolvableNested(
      final DependencyTrustOptions options,
      final Dependency... dependencies
  ) {
    unresolvable = true;
    return run(options, List.of(new DiscoveredProject(NESTED, 0)), List.of(), dependencies);
  }

  private GateResult run(
      final DependencyTrustOptions options,
      final List<DiscoveredProject> discovered,
      final List<Dependency> nested,
      final Dependency... dependencies
  ) {
    final DependencySource source =
        project -> {
          if (unresolvable && project.root().equals(NESTED_ROOT)) {
            throw new DependencyInventoryException(
                NESTED_ROOT.toString(),
                "package-lock.json",
                "the lockfile is stale",
                "run npm install"
            );
          }
          return new DependencyInventory(
              List.of(
                  new ModuleDependencies(
                      "",
                      project.root().equals(NESTED_ROOT) ? nested : List.of(dependencies)
                  )
              )
          );
        };
    final DependencyTrustScan scan =
        new DependencyTrustScan(
            new DependencyInventoryService(Map.of(BuildTool.NPM, source)),
            Set.copyOf(registries.values()),
            new ManifestFiles(),
            Clock.fixed(NOW, ZoneOffset.UTC),
            new FixedInspection(PROJECT, discovered)
        );
    return new DependencyTrustGates(scan, mode).create(TrustGateConfigurations.of(options)).execute(
        PROJECT
    );
  }
}
