package dev.ward.application.gate;

import dev.ward.domain.config.DependencyTrustOptions;
import dev.ward.domain.dependency.Dependency;
import dev.ward.domain.dependency.DependencyRelation;
import dev.ward.domain.dependency.DependencyScope;
import dev.ward.domain.dependency.Ecosystem;
import dev.ward.domain.dependency.PackageId;
import java.util.List;
import java.util.Set;

/** Resolved packages and trust options for the gate tests. */
final class TrustPackages {
  private TrustPackages() {}

  static Dependency dependency(
      final Ecosystem ecosystem,
      final String name,
      final String version,
      final DependencyRelation relation,
      final boolean released
  ) {
    final boolean direct = relation == DependencyRelation.DIRECT;
    final String manifest = ecosystem == Ecosystem.PYPI ? DependencyTrustGateFixture.PYTHON_MANIFEST : DependencyTrustGateFixture.MANIFEST;
    return new Dependency(
        new PackageId(ecosystem, name, version),
        relation,
        DependencyScope.RUNTIME,
        released,
        "package-lock.json",
        direct ? manifest : "",
        Set.of(),
        Set.of(),
        Set.of(),
        0
    );
  }

  static Dependency direct(final String name, final String version) {
    return dependency(Ecosystem.NPM, name, version, DependencyRelation.DIRECT, true);
  }

  static Dependency transitive(final String name, final String version) {
    return dependency(Ecosystem.NPM, name, version, DependencyRelation.TRANSITIVE, true);
  }

  static DependencyTrustOptions options(final int days, final String... internal) {
    return new DependencyTrustOptions(days, List.of(internal));
  }
}
