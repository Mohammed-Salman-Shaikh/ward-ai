package dev.ward.application.gate;

import dev.ward.application.dependency.DependencyInventoryService;
import dev.ward.application.trust.DependencyTrustScan;
import dev.ward.application.vulnerability.VulnerabilityRunMode;
import dev.ward.domain.config.DependencyTrustOptions;
import dev.ward.domain.config.GateConfiguration;
import dev.ward.domain.dependency.Dependency;
import dev.ward.domain.dependency.DependencyInventory;
import dev.ward.domain.dependency.DependencyRelation;
import dev.ward.domain.dependency.DependencyScope;
import dev.ward.domain.dependency.Ecosystem;
import dev.ward.domain.dependency.ModuleDependencies;
import dev.ward.domain.dependency.PackageId;
import dev.ward.domain.gate.GateResult;
import dev.ward.domain.gate.ProjectFiles;
import dev.ward.domain.project.BuildTool;
import dev.ward.domain.project.Framework;
import dev.ward.domain.project.Language;
import dev.ward.domain.project.Project;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Runs the {@code dependency-trust} gate over an npm project with fake registries. */
final class DependencyTrustGateFixture {
  static final String MANIFEST = "package.json";
  static final String PYTHON_MANIFEST = "requirements.txt";
  private static final Instant NOW = Instant.parse("2026-11-29T12:00:00Z");
  private static final Project PROJECT =
      new Project(Path.of("/project"), Language.TYPESCRIPT, BuildTool.NPM, Framework.NONE);
  private static final String PACKAGE_JSON =
      "{\n  \"name\": \"app\",\n  \"dependencies\": {\n    \"left-pad\": \"1.3.0\",\n"
          + "    \"left-padd\": \"1.0.0\"\n  }\n}\n";
  private static final String REQUIREMENTS = "# deps\nDjango-Invented_Pkg==1.0\n";
  private static final String GATE = "dependency-trust";

  private final FakePackageRegistry npm = new FakePackageRegistry(Ecosystem.NPM);
  private final FakePackageRegistry pypi = new FakePackageRegistry(Ecosystem.PYPI);
  private final VulnerabilityRunMode mode = new VulnerabilityRunMode();

  FakePackageRegistry npm() {
    return npm;
  }

  VulnerabilityRunMode mode() {
    return mode;
  }

  GateResult run(final DependencyTrustOptions options, final Dependency... dependencies) {
    final DependencyInventory inventory =
        new DependencyInventory(List.of(new ModuleDependencies("", List.of(dependencies))));
    final DependencyInventoryService service =
        new DependencyInventoryService(Map.of(BuildTool.NPM, project -> inventory));
    final DependencyTrustScan scan =
        new DependencyTrustScan(
            service,
            Set.of(npm, pypi),
            new ManifestFiles(),
            Clock.fixed(NOW, ZoneOffset.UTC)
        );
    return new DependencyTrustGates(scan, mode).create(configuration(options)).execute(PROJECT);
  }

  Dependency dependency(
      final Ecosystem ecosystem,
      final String name,
      final String version,
      final DependencyRelation relation,
      final boolean released
  ) {
    final boolean direct = relation == DependencyRelation.DIRECT;
    final String manifest = ecosystem == Ecosystem.PYPI ? PYTHON_MANIFEST : MANIFEST;
    return new Dependency(
        new PackageId(ecosystem, name, version),
        relation,
        DependencyScope.RUNTIME,
        released,
        "package-lock.json",
        direct ? manifest : "",
        Set.of(),
        Set.of()
    );
  }

  Dependency direct(final String name, final String version) {
    return dependency(Ecosystem.NPM, name, version, DependencyRelation.DIRECT, true);
  }

  Dependency transitive(final String name, final String version) {
    return dependency(Ecosystem.NPM, name, version, DependencyRelation.TRANSITIVE, true);
  }

  DependencyTrustOptions options(final int days, final String... internal) {
    return new DependencyTrustOptions(days, List.of(internal));
  }

  private static GateConfiguration configuration(final DependencyTrustOptions options) {
    return new GateConfiguration(
        GATE,
        GATE,
        true,
        List.of(),
        Set.of("ci"),
        null,
        null,
        null,
        null,
        null,
        null,
        List.of(),
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        options,
        null,
        null,
        null
    );
  }

  /** Every file exists; the two manifests hold the declared dependencies. */
  private static final class ManifestFiles implements ProjectFiles {
    @Override
    public boolean exists(final Path root, final String path) {
      return true;
    }

    @Override
    public boolean contains(final Path root, final String path, final String text) {
      return true;
    }

    @Override
    public Optional<String> read(final Path root, final String path) {
      return switch (path) {
        case MANIFEST -> Optional.of(PACKAGE_JSON);
        case PYTHON_MANIFEST -> Optional.of(REQUIREMENTS);
        default -> Optional.empty();
      };
    }
  }
}
