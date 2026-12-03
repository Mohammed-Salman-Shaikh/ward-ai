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
            TrustPackages.options(TWO_DAYS, TYPO, "@company/*"),
            TrustPackages.direct(TYPO, FIRST_VERSION),
            TrustPackages.direct("@company/ui", "3.0.0")
        );
    assertThat(result.status()).isEqualTo(GateStatus.PASSED);
    assertThat(gate.npm().asked()).isEmpty();
  }

  @Test
  void aGitOrPathDependencyIsNotAskedAboutTheRegistryAndIsReportedAsNotChecked() {
    final GateResult result =
        gate.run(
            TrustPackages.options(TWO_DAYS),
            TrustPackages.dependency(
                Ecosystem.NPM,
                "from-git",
                FIRST_VERSION,
                DependencyRelation.DIRECT,
                false
            )
        );
    assertThat(result.status()).isEqualTo(GateStatus.PASSED);
    assertThat(result.summary())
        .contains("0 packages checked", "not checked", "from-git", "Git, URL, path or snapshot");
    assertThat(gate.npm().asked()).isEmpty();
  }

  @Test
  void withoutNetworkTheGateSaysItCouldNotVerifyAndNamesNoPackage() {
    gate.mode().useOffline(true);
    final GateResult result = gate.run(
        TrustPackages.options(TWO_DAYS),
        TrustPackages.direct(TYPO, FIRST_VERSION)
    );
    assertThat(result.status()).isEqualTo(GateStatus.SKIPPED);
    assertThat(result.summary()).contains(NOT_VERIFIED).doesNotContain(TYPO);
    assertThat(result.findings().items()).isEmpty();
    assertThat(gate.npm().asked()).isEmpty();
  }

  @Test
  void anUnreachableRegistryIsReportedAsNotVerifiedNotAsAFinding() {
    gate.npm().goDown();
    final GateResult result = gate.run(
        TrustPackages.options(TWO_DAYS),
        TrustPackages.direct(TYPO, FIRST_VERSION)
    );
    assertThat(result.status()).isEqualTo(GateStatus.SKIPPED);
    assertThat(result.summary()).contains(NOT_VERIFIED).doesNotContain(TYPO);
    assertThat(result.findings().items()).isEmpty();
  }

  @Test
  void aPackageThatTheRegistryGivesNoPublicationDateForIsNotCheckedAndNeverTrusted() {
    gate.registry(Ecosystem.MAVEN).publishWithoutDate("org.acme:lib", "1.0");
    final GateResult result =
        gate.run(
            TrustPackages.options(TWO_DAYS),
            TrustPackages.dependency(
                Ecosystem.MAVEN,
                "org.acme:lib",
                "1.0",
                DependencyRelation.DIRECT,
                true
            )
        );
    assertThat(result.status()).isEqualTo(GateStatus.PASSED);
    assertThat(result.summary())
        .contains("not checked", "Maven org.acme:lib 1.0", "no publication date")
        .doesNotContain("all trusted");
  }

  @Test
  void aSourceTheRegistryCannotAnswerForIsNotCheckedAndNamesTheReason() {
    gate.registry(Ecosystem.SWIFT_URL).refuse("gitlab.com/acme/lib", "only github.com is read");
    final GateResult result =
        gate.run(
            TrustPackages.options(TWO_DAYS),
            TrustPackages.dependency(
                Ecosystem.SWIFT_URL,
                "gitlab.com/acme/lib",
                "1.0.0",
                DependencyRelation.DIRECT,
                true
            )
        );
    assertThat(result.status()).isEqualTo(GateStatus.PASSED);
    assertThat(result.summary()).contains("not checked", "gitlab.com/acme/lib", "only github.com");
    assertThat(gate.registry(Ecosystem.SWIFT_URL).asked()).isEmpty();
  }

  @Test
  void aTransitiveNameTheRegistryDoesNotKnowIsSaidToBeNotChecked() {
    final GateResult result =
        gate.run(TrustPackages.options(TWO_DAYS), TrustPackages.transitive("ghost", FIRST_VERSION));
    assertThat(result.status()).isEqualTo(GateStatus.PASSED);
    assertThat(result.summary()).contains("not checked", "ghost", "not known");
  }

  @Test
  void aNestedProjectIsCheckedWithTheRootProject() {
    gate.npm().publish("website-dep", "1.0.0", "2026-11-29T00:00:00Z");
    final GateResult result =
        gate.runWithNested(
            TrustPackages.options(TWO_DAYS),
            java.util.List.of(TrustPackages.direct("website-dep", "1.0.0"))
        );
    assertThat(result.status()).isEqualTo(GateStatus.FAILED);
    assertThat(result.findings().items().get(0).message()).contains("website-dep");
  }

  @Test
  void aNestedProjectThatCannotBeResolvedIsSaidToBeNotChecked() {
    final GateResult result =
        gate.runWithUnresolvableNested(
            TrustPackages.options(TWO_DAYS),
            TrustPackages.direct(TYPO, FIRST_VERSION)
        );
    assertThat(result.summary()).contains("not checked", "website", "lockfile is stale");
  }
}
