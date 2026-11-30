package dev.ward.application.gate;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.domain.dependency.DependencyRelation;
import dev.ward.domain.dependency.Ecosystem;
import dev.ward.domain.gate.GateResult;
import dev.ward.domain.gate.GateStatus;
import org.junit.jupiter.api.Test;

/** What the {@code dependency-trust} gate leaves out, and how it says it could not verify. */
class DependencyTrustGateScopeTest {
  private static final String TYPO = "left-padd";
  private static final String FIRST_VERSION = "1.0.0";
  private static final int TWO_DAYS = 2;
  private static final String NOT_VERIFIED = "could not verify";

  private final DependencyTrustGateFixture gate = new DependencyTrustGateFixture();

  @Test
  void aNameListedAsInternalIsNotReportedAndNeverAsked() {
    final GateResult result =
        gate.run(
            gate.options(TWO_DAYS, TYPO, "@company/*"),
            gate.direct(TYPO, FIRST_VERSION),
            gate.direct("@company/ui", "3.0.0")
        );
    assertThat(result.status()).isEqualTo(GateStatus.PASSED);
    assertThat(gate.npm().asked()).isEmpty();
  }

  @Test
  void aGitOrPathDependencyIsNotAskedAboutTheRegistry() {
    final GateResult result =
        gate.run(
            gate.options(TWO_DAYS),
            gate.dependency(
                Ecosystem.NPM,
                "from-git",
                FIRST_VERSION,
                DependencyRelation.DIRECT,
                false
            )
        );
    assertThat(result.status()).isEqualTo(GateStatus.PASSED);
    assertThat(gate.npm().asked()).isEmpty();
  }

  @Test
  void withoutNetworkTheGateSaysItCouldNotVerifyAndNamesNoPackage() {
    gate.mode().useOffline(true);
    final GateResult result = gate.run(gate.options(TWO_DAYS), gate.direct(TYPO, FIRST_VERSION));
    assertThat(result.status()).isEqualTo(GateStatus.SKIPPED);
    assertThat(result.summary()).contains(NOT_VERIFIED).doesNotContain(TYPO);
    assertThat(result.findings().items()).isEmpty();
    assertThat(gate.npm().asked()).isEmpty();
  }

  @Test
  void anUnreachableRegistryIsReportedAsNotVerifiedNotAsAFinding() {
    gate.npm().goDown();
    final GateResult result = gate.run(gate.options(TWO_DAYS), gate.direct(TYPO, FIRST_VERSION));
    assertThat(result.status()).isEqualTo(GateStatus.SKIPPED);
    assertThat(result.summary()).contains(NOT_VERIFIED).doesNotContain(TYPO);
    assertThat(result.findings().items()).isEmpty();
  }

  @Test
  void anEcosystemWithoutARegistryIsSkippedAndSaidSo() {
    final GateResult result =
        gate.run(
            gate.options(TWO_DAYS),
            gate.dependency(Ecosystem.MAVEN, "org.acme:lib", "1.0", DependencyRelation.DIRECT, true)
        );
    assertThat(result.status()).isEqualTo(GateStatus.PASSED);
    assertThat(result.summary()).contains("not checked", "Maven");
  }
}
