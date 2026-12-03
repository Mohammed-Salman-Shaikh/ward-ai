package dev.ward.application.gate;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.domain.dependency.DependencyRelation;
import dev.ward.domain.dependency.Ecosystem;
import dev.ward.domain.gate.Finding;
import dev.ward.domain.gate.GateResult;
import dev.ward.domain.gate.GateStatus;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** The two rules hold in every ecosystem of the dependency inventory (#933). */
class DependencyTrustEcosystemsTest {
  private static final String NAME = "acme-lib";
  private static final String VERSION = "1.2.3";
  private static final String YESTERDAY = "2026-11-28T12:00:00Z";
  private static final int TWO_DAYS = 2;

  private final DependencyTrustGateFixture gate = new DependencyTrustGateFixture();

  @ParameterizedTest
  @EnumSource(Ecosystem.class)
  void aVersionPublishedTooRecentlyFailsAndNamesPackageVersionAndDate(final Ecosystem ecosystem) {
    gate.registry(ecosystem).publish(NAME, VERSION, YESTERDAY);
    final GateResult result =
        gate.run(
            TrustPackages.options(TWO_DAYS),
            TrustPackages.dependency(ecosystem, NAME, VERSION, DependencyRelation.DIRECT, true)
        );
    assertThat(result.status()).isEqualTo(GateStatus.FAILED);
    final Finding finding = result.findings().items().get(0);
    assertThat(finding.ruleId()).isEqualTo("ward:deps/minimum-release-age");
    assertThat(finding.message()).contains(NAME, VERSION, YESTERDAY);
  }

  @ParameterizedTest
  @EnumSource(Ecosystem.class)
  void aDeclaredNameTheRegistryDoesNotKnowFailsAndNamesIt(final Ecosystem ecosystem) {
    final GateResult result =
        gate.run(
            TrustPackages.options(TWO_DAYS),
            TrustPackages.dependency(ecosystem, NAME, VERSION, DependencyRelation.DIRECT, true)
        );
    assertThat(result.status()).isEqualTo(GateStatus.FAILED);
    final Finding finding = result.findings().items().get(0);
    assertThat(finding.ruleId()).isEqualTo("ward:deps/unknown-package");
    assertThat(finding.message()).contains(NAME, VERSION);
  }
}
