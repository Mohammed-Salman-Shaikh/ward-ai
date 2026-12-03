package dev.ward.application.gate.buildpolicy;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.domain.buildpolicy.BuildFileException;
import dev.ward.domain.buildpolicy.BuildModel;
import dev.ward.domain.gate.FindingSeverity;
import dev.ward.domain.gate.GateResult;
import dev.ward.domain.gate.GateStatus;
import java.util.Map;
import org.junit.jupiter.api.Test;

class BuildPolicyGateTest {
  @Test
  void withoutAConfigurationFileTheStrictRulesRun() {
    final GateResult result = GateFixtures.run(GateFixtures.model(), null);
    assertThat(result.status()).isEqualTo(GateStatus.FAILED);
    assertThat(result.findings().items())
        .singleElement()
        .satisfies(
            finding -> {
              assertThat(finding.ruleId()).isEqualTo("ward:build/no-dynamic-version");
              assertThat(finding.file()).isEqualTo("pom.xml");
              assertThat(finding.line()).isEqualTo(GateFixtures.DYNAMIC_LINE);
            }
        );
  }

  /**
   * The JSON report prints the duration in milliseconds. A measured wall-clock time made two runs
   * over the same files print 1 and 0, so a cached run did not repeat a cold run on a slow machine.
   */
  @Test
  void theResultCarriesNoMeasuredDuration() {
    assertThat(GateFixtures.run(GateFixtures.model(), null).duration()).isZero();
    assertThat(GateFixtures.run(root -> BuildModel.EMPTY, null).duration()).isZero();
  }

  @Test
  void aProjectWithNoBuildFileGetsAPass() {
    assertThat(GateFixtures.run(root -> BuildModel.EMPTY, null).status())
        .isEqualTo(GateStatus.PASSED);
  }

  @Test
  void strictPresetSelectsNoConvergence() {
    assertThat(
        GateFixtures.run(
            GateFixtures.model(),
            GateFixtures.file(GateFixtures.select("strict"), Map.of())
        )
            .findings()
            .total()
    )
        .isEqualTo(1);
  }

  @Test
  void aGateWithNoBuildRuleSelectedWarnsAndNamesTheRulesToInclude() {
    final GateResult result =
        GateFixtures.run(
            GateFixtures.model(),
            GateFixtures.file(GateFixtures.select("standard"), Map.of())
        );

    assertThat(result.status()).isEqualTo(GateStatus.PASSED);
    assertThat(result.warnings()).isEqualTo(1);
    assertThat(result.findings().items())
        .singleElement()
        .satisfies(
            finding -> {
              assertThat(finding.severity()).isEqualTo(FindingSeverity.WARNING);
              assertThat(finding.message())
                  .contains("checked nothing")
                  .contains("build.no-dynamic-version")
                  .contains("build.require-upper-bound");
            }
        );
  }

  @Test
  void anUnusableBuildFileIsAnExecutionErrorNamingTheFile() {
    final GateResult result =
        GateFixtures.run(
            root -> {
              throw new BuildFileException("pom.xml", "the file is not well-formed XML");
            },
            null
        );
    assertThat(result.status()).isEqualTo(GateStatus.EXECUTION_ERROR);
    assertThat(result.stderr()).contains("pom.xml");
  }
}
