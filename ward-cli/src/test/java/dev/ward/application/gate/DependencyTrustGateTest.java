package dev.ward.application.gate;

import static dev.ward.application.gate.DependencyTrustGateFixture.MANIFEST;
import static dev.ward.application.gate.DependencyTrustGateFixture.PYTHON_MANIFEST;
import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.domain.dependency.DependencyRelation;
import dev.ward.domain.dependency.Ecosystem;
import dev.ward.domain.gate.Finding;
import dev.ward.domain.gate.FindingSeverity;
import dev.ward.domain.gate.GateResult;
import dev.ward.domain.gate.GateStatus;
import org.junit.jupiter.api.Test;

/** The {@code dependency-trust} gate reports unknown names and too recent versions. */
class DependencyTrustGateTest {
  private static final String LEFT_PAD = "left-pad";
  private static final String LEFT_PAD_VERSION = "1.3.0";
  private static final String TYPO = "left-padd";
  private static final String FIRST_VERSION = "1.0.0";
  private static final String OLD = "2020-01-01T00:00:00Z";
  private static final String YESTERDAY = "2026-11-28T12:00:00Z";
  private static final int TWO_DAYS = 2;
  private static final int TYPO_LINE = 5;
  private static final int LEFT_PAD_LINE = 4;
  private static final String UNKNOWN_PACKAGE = "ward:deps/unknown-package";

  private final DependencyTrustGateFixture gate = new DependencyTrustGateFixture();

  @Test
  void aDeclaredNameTheRegistryDoesNotKnowFailsAndNamesThePackageAndItsLine() {
    gate.npm().publish(LEFT_PAD, LEFT_PAD_VERSION, OLD);
    final GateResult result =
        gate.run(
            TrustPackages.options(TWO_DAYS),
            TrustPackages.direct(LEFT_PAD, LEFT_PAD_VERSION),
            TrustPackages.direct(TYPO, FIRST_VERSION)
        );
    assertThat(result.status()).isEqualTo(GateStatus.FAILED);
    final Finding finding = result.findings().items().get(0);
    assertThat(result.findings().items()).hasSize(1);
    assertThat(finding.ruleId()).isEqualTo(UNKNOWN_PACKAGE);
    assertThat(finding.severity()).isEqualTo(FindingSeverity.ERROR);
    assertThat(finding.message()).contains(TYPO, FIRST_VERSION);
    assertThat(finding.file()).isEqualTo(MANIFEST);
    assertThat(finding.line()).isEqualTo(TYPO_LINE);
  }

  @Test
  void aVersionPublishedYesterdayFailsTheMinimumAgeAndStatesTheDate() {
    gate.npm().publish(LEFT_PAD, LEFT_PAD_VERSION, YESTERDAY);
    final GateResult result = gate.run(
        TrustPackages.options(TWO_DAYS),
        TrustPackages.direct(LEFT_PAD, LEFT_PAD_VERSION)
    );
    assertThat(result.status()).isEqualTo(GateStatus.FAILED);
    final Finding finding = result.findings().items().get(0);
    assertThat(finding.ruleId()).isEqualTo("ward:deps/minimum-release-age");
    assertThat(finding.message()).contains(LEFT_PAD, LEFT_PAD_VERSION, YESTERDAY, "2 days");
    assertThat(finding.file()).isEqualTo(MANIFEST);
    assertThat(finding.line()).isEqualTo(LEFT_PAD_LINE);
  }

  @Test
  void aMinimumAgeOfZeroTurnsTheAgeRuleOff() {
    gate.npm().publish(LEFT_PAD, LEFT_PAD_VERSION, YESTERDAY);
    final GateResult result = gate.run(
        TrustPackages.options(0),
        TrustPackages.direct(LEFT_PAD, LEFT_PAD_VERSION)
    );
    assertThat(result.status()).isEqualTo(GateStatus.PASSED);
    assertThat(result.findings().items()).isEmpty();
  }

  @Test
  void aVersionTheLockfileAlreadyHeldIsCheckedLikeANewOne() {
    gate.npm().publish("deep", "2.0.0", YESTERDAY);
    final GateResult result = gate.run(
        TrustPackages.options(TWO_DAYS),
        TrustPackages.transitive("deep", "2.0.0")
    );
    assertThat(result.status()).isEqualTo(GateStatus.FAILED);
    assertThat(result.findings().items().get(0).file()).isEqualTo("package-lock.json");
  }

  @Test
  void aTransitiveNameTheRegistryDoesNotKnowIsNotReported() {
    final GateResult result = gate.run(
        TrustPackages.options(TWO_DAYS),
        TrustPackages.transitive("ghost", FIRST_VERSION)
    );
    assertThat(result.status()).isEqualTo(GateStatus.PASSED);
  }

  @Test
  void pypiNamesAreCheckedAndLocatedInTheirManifest() {
    final GateResult result =
        gate.run(
            TrustPackages.options(TWO_DAYS),
            TrustPackages.dependency(
                Ecosystem.PYPI,
                "django-invented-pkg",
                "1.0",
                DependencyRelation.DIRECT,
                true
            )
        );
    assertThat(result.status()).isEqualTo(GateStatus.FAILED);
    final Finding finding = result.findings().items().get(0);
    assertThat(finding.ruleId()).isEqualTo(UNKNOWN_PACKAGE);
    assertThat(finding.file()).isEqualTo(PYTHON_MANIFEST);
    assertThat(finding.line()).isEqualTo(2);
  }

  @Test
  void aTrustedProjectPassesAndNamesTheRegistriesAsked() {
    gate.npm().publish(LEFT_PAD, LEFT_PAD_VERSION, OLD);
    final GateResult result = gate.run(
        TrustPackages.options(TWO_DAYS),
        TrustPackages.direct(LEFT_PAD, LEFT_PAD_VERSION)
    );
    assertThat(result.status()).isEqualTo(GateStatus.PASSED);
    assertThat(result.summary()).contains("1 packages checked", "npm 1", "all trusted");
  }
}
