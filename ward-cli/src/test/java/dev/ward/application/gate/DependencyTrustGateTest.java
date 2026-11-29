package dev.ward.application.gate;

import static org.assertj.core.api.Assertions.assertThat;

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
import dev.ward.domain.gate.Finding;
import dev.ward.domain.gate.FindingSeverity;
import dev.ward.domain.gate.GateResult;
import dev.ward.domain.gate.GateStatus;
import dev.ward.domain.gate.ProjectFiles;
import dev.ward.domain.project.BuildTool;
import dev.ward.domain.project.Framework;
import dev.ward.domain.project.Language;
import dev.ward.domain.project.Project;
import dev.ward.domain.trust.PackageRegistry;
import dev.ward.domain.trust.RegistryUnavailableException;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.Test;

class DependencyTrustGateTest {
  private static final Instant NOW = Instant.parse("2026-11-29T12:00:00Z");
  private static final Project PROJECT =
      new Project(Path.of("/project"), Language.TYPESCRIPT, BuildTool.NPM, Framework.NONE);
  private static final String MANIFEST = "package.json";
  private static final String PYTHON_MANIFEST = "requirements.txt";
  private static final String PACKAGE_JSON =
      "{\n  \"name\": \"app\",\n  \"dependencies\": {\n    \"left-pad\": \"1.3.0\",\n"
          + "    \"left-padd\": \"1.0.0\"\n  }\n}\n";
  private static final String REQUIREMENTS = "# deps\nDjango-Invented_Pkg==1.0\n";
  private static final String OLD = "2020-01-01T00:00:00Z";
  private static final String YESTERDAY = "2026-11-28T12:00:00Z";
  private static final int TWO_DAYS = 2;

  private final FakeRegistry npm = new FakeRegistry(Ecosystem.NPM);
  private final FakeRegistry pypi = new FakeRegistry(Ecosystem.PYPI);
  private final VulnerabilityRunMode mode = new VulnerabilityRunMode();

  private GateResult run(final DependencyTrustOptions options, final Dependency... dependencies) {
    final DependencyInventory inventory =
        new DependencyInventory(List.of(new ModuleDependencies("", List.of(dependencies))));
    final DependencyInventoryService service =
        new DependencyInventoryService(Map.of(BuildTool.NPM, project -> inventory));
    final ProjectFiles files =
        new ProjectFiles() {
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
        };
    final DependencyTrustScan scan =
        new DependencyTrustScan(
            service,
            Set.of(npm, pypi),
            files,
            Clock.fixed(NOW, ZoneOffset.UTC)
        );
    return new DependencyTrustGates(scan, mode)
        .create(
            new GateConfiguration(
                "dependency-trust",
                "dependency-trust",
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
            )
        )
        .execute(PROJECT);
  }

  private static Dependency dependency(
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

  private static Dependency direct(final String name, final String version) {
    return dependency(Ecosystem.NPM, name, version, DependencyRelation.DIRECT, true);
  }

  private static Dependency transitive(final String name, final String version) {
    return dependency(Ecosystem.NPM, name, version, DependencyRelation.TRANSITIVE, true);
  }

  private static DependencyTrustOptions options(final int days, final String... internal) {
    return new DependencyTrustOptions(days, List.of(internal));
  }

  @Test
  void aDeclaredNameTheRegistryDoesNotKnowFailsAndNamesThePackageAndItsLine() {
    npm.publish("left-pad", "1.3.0", OLD);
    final GateResult result =
        run(options(TWO_DAYS), direct("left-pad", "1.3.0"), direct("left-padd", "1.0.0"));
    assertThat(result.status()).isEqualTo(GateStatus.FAILED);
    final Finding finding = result.findings().items().get(0);
    assertThat(result.findings().items()).hasSize(1);
    assertThat(finding.ruleId()).isEqualTo("ward:deps/unknown-package");
    assertThat(finding.severity()).isEqualTo(FindingSeverity.ERROR);
    assertThat(finding.message()).contains("left-padd", "1.0.0");
    assertThat(finding.file()).isEqualTo(MANIFEST);
    assertThat(finding.line()).isEqualTo(5);
  }

  @Test
  void aVersionPublishedYesterdayFailsTheMinimumAgeAndStatesTheDate() {
    npm.publish("left-pad", "1.3.0", YESTERDAY);
    final GateResult result = run(options(TWO_DAYS), direct("left-pad", "1.3.0"));
    assertThat(result.status()).isEqualTo(GateStatus.FAILED);
    final Finding finding = result.findings().items().get(0);
    assertThat(finding.ruleId()).isEqualTo("ward:deps/minimum-release-age");
    assertThat(finding.message()).contains("left-pad", "1.3.0", YESTERDAY, "2 days");
    assertThat(finding.file()).isEqualTo(MANIFEST);
    assertThat(finding.line()).isEqualTo(4);
  }

  @Test
  void aMinimumAgeOfZeroTurnsTheAgeRuleOff() {
    npm.publish("left-pad", "1.3.0", YESTERDAY);
    final GateResult result = run(options(0), direct("left-pad", "1.3.0"));
    assertThat(result.status()).isEqualTo(GateStatus.PASSED);
    assertThat(result.findings().items()).isEmpty();
  }

  @Test
  void aVersionTheLockfileAlreadyHeldIsCheckedLikeANewOne() {
    npm.publish("deep", "2.0.0", YESTERDAY);
    final GateResult result = run(options(TWO_DAYS), transitive("deep", "2.0.0"));
    assertThat(result.status()).isEqualTo(GateStatus.FAILED);
    assertThat(result.findings().items().get(0).file()).isEqualTo("package-lock.json");
  }

  @Test
  void aTransitiveNameTheRegistryDoesNotKnowIsNotReported() {
    final GateResult result = run(options(TWO_DAYS), transitive("ghost", "1.0.0"));
    assertThat(result.status()).isEqualTo(GateStatus.PASSED);
  }

  @Test
  void aNameListedAsInternalIsNotReportedAndNeverAsked() {
    final GateResult result =
        run(
            options(TWO_DAYS, "left-padd", "@company/*"),
            direct("left-padd", "1.0.0"),
            direct("@company/ui", "3.0.0")
        );
    assertThat(result.status()).isEqualTo(GateStatus.PASSED);
    assertThat(npm.asked).isEmpty();
  }

  @Test
  void aGitOrPathDependencyIsNotAskedAboutTheRegistry() {
    final GateResult result =
        run(
            options(TWO_DAYS),
            dependency(Ecosystem.NPM, "from-git", "1.0.0", DependencyRelation.DIRECT, false)
        );
    assertThat(result.status()).isEqualTo(GateStatus.PASSED);
    assertThat(npm.asked).isEmpty();
  }

  @Test
  void withoutNetworkTheGateSaysItCouldNotVerifyAndNamesNoPackage() {
    mode.useOffline(true);
    final GateResult result = run(options(TWO_DAYS), direct("left-padd", "1.0.0"));
    assertThat(result.status()).isEqualTo(GateStatus.SKIPPED);
    assertThat(result.summary()).contains("could not verify").doesNotContain("left-padd");
    assertThat(result.findings().items()).isEmpty();
    assertThat(npm.asked).isEmpty();
  }

  @Test
  void anUnreachableRegistryIsReportedAsNotVerifiedNotAsAFinding() {
    npm.down = true;
    final GateResult result = run(options(TWO_DAYS), direct("left-padd", "1.0.0"));
    assertThat(result.status()).isEqualTo(GateStatus.SKIPPED);
    assertThat(result.summary()).contains("could not verify").doesNotContain("left-padd");
    assertThat(result.findings().items()).isEmpty();
  }

  @Test
  void pypiNamesAreCheckedAndLocatedInTheirManifest() {
    final GateResult result =
        run(
            options(TWO_DAYS),
            dependency(
                Ecosystem.PYPI,
                "django-invented-pkg",
                "1.0",
                DependencyRelation.DIRECT,
                true
            )
        );
    assertThat(result.status()).isEqualTo(GateStatus.FAILED);
    final Finding finding = result.findings().items().get(0);
    assertThat(finding.ruleId()).isEqualTo("ward:deps/unknown-package");
    assertThat(finding.file()).isEqualTo(PYTHON_MANIFEST);
    assertThat(finding.line()).isEqualTo(2);
  }

  @Test
  void anEcosystemWithoutARegistryIsSkippedAndSaidSo() {
    final GateResult result =
        run(
            options(TWO_DAYS),
            dependency(Ecosystem.MAVEN, "org.acme:lib", "1.0", DependencyRelation.DIRECT, true)
        );
    assertThat(result.status()).isEqualTo(GateStatus.PASSED);
    assertThat(result.summary()).contains("not checked", "Maven");
  }

  @Test
  void aTrustedProjectPassesAndNamesTheRegistriesAsked() {
    npm.publish("left-pad", "1.3.0", OLD);
    final GateResult result = run(options(TWO_DAYS), direct("left-pad", "1.3.0"));
    assertThat(result.status()).isEqualTo(GateStatus.PASSED);
    assertThat(result.summary()).contains("1 packages checked", "npm", "all trusted");
  }

  /** A registry that holds what a test publishes and records the names it is asked about. */
  private static final class FakeRegistry implements PackageRegistry {
    private final Ecosystem ecosystem;
    private final Map<String, Map<String, Instant>> packages = new ConcurrentHashMap<>();
    private final List<String> asked = Collections.synchronizedList(new ArrayList<>());
    private volatile boolean down;

    FakeRegistry(final Ecosystem ecosystem) {
      this.ecosystem = ecosystem;
    }

    void publish(final String name, final String version, final String at) {
      packages.computeIfAbsent(name, key -> new ConcurrentHashMap<>()).put(
          version,
          Instant.parse(at)
      );
    }

    @Override
    public Ecosystem ecosystem() {
      return ecosystem;
    }

    @Override
    public boolean exists(final String name) {
      ask(name);
      return packages.containsKey(name);
    }

    @Override
    public Optional<Instant> publishedAt(final String name, final String version) {
      ask(name);
      return Optional.ofNullable(packages.getOrDefault(name, Map.of()).get(version));
    }

    private void ask(final String name) {
      if (down) {
        throw new RegistryUnavailableException("the registry cannot be reached");
      }
      asked.add(name);
    }
  }
}
