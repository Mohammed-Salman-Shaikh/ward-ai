package dev.ward.infrastructure.cli.gate;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.JsonTree;
import dev.ward.domain.gate.CheckReport;
import dev.ward.domain.gate.Finding;
import dev.ward.domain.gate.FindingSeverity;
import dev.ward.domain.gate.GateFindings;
import dev.ward.domain.gate.GateResult;
import dev.ward.domain.gate.GateStatus;
import dev.ward.domain.project.BuildTool;
import dev.ward.domain.project.Framework;
import dev.ward.domain.project.Language;
import dev.ward.domain.project.Project;
import dev.ward.infrastructure.json.ForyJsonCodec;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

class FailedGateSeverityTest {
  private final Project project =
      new Project(Path.of("/p"), Language.JAVA, BuildTool.MAVEN, Framework.NONE);

  private static Finding finding(final FindingSeverity severity, final String id) {
    return new Finding(
        "vulnerabilities",
        "osv",
        id,
        severity,
        "advisory " + id,
        "pom.xml",
        null,
        null,
        null,
        List.of(),
        null,
        List.of()
    );
  }

  private CheckReport report(final GateStatus status, final Finding... findings) {
    final GateResult result =
        GateResult.builder("vulnerabilities", status)
            .summary("2 packages scanned, " + findings.length + " vulnerabilities")
            .build()
            .withFindings(GateFindings.of(List.of(findings)));
    return new CheckReport(project, List.of(result));
  }

  private static JsonTree check(final CheckReport report) {
    return JsonTree.parse(new JsonReportRenderer(new ForyJsonCodec()).render(report))
        .get("checks")
        .get(0);
  }

  @Test
  void aFailedGateWhoseFindingsAreAllBelowTheThresholdStillListsThem() {
    final CheckReport report =
        report(
            GateStatus.FAILED,
            finding(FindingSeverity.NOTE, "GHSA-1"),
            finding(FindingSeverity.NOTE, "GHSA-2")
        );
    final JsonTree check = check(report);
    assertThat(check.get("status").asString()).isEqualTo("FAILED");
    assertThat(check.get("findings").size()).isEqualTo(2);
    assertThat(check.get("findingsHidden").asInt()).isZero();
    assertThat(new TextReportRenderer().render(report)).contains("GHSA-1", "GHSA-2");
    assertThat(new SarifReportRenderer(new ForyJsonCodec()).render(report)).contains(
        "GHSA-1",
        "GHSA-2"
    );
  }

  @Test
  void textReportNamesTheHiddenCountAndTheFlagThatShowsThem() {
    final String text =
        new TextReportRenderer()
            .render(
                report(
                    GateStatus.FAILED,
                    finding(FindingSeverity.ERROR, "GHSA-1"),
                    finding(FindingSeverity.NOTE, "GHSA-2")
                )
            );
    assertThat(text).contains("GHSA-1").doesNotContain("advisory GHSA-2");
    assertThat(text).contains("1 below --severity warning", "--severity info");
  }

  @Test
  void aPassedGateKeepsHidingItsNotes() {
    final JsonTree check =
        check(report(GateStatus.PASSED, finding(FindingSeverity.NOTE, "GHSA-1")));
    assertThat(check.get("findings").size()).isZero();
    assertThat(check.get("findingsHidden").asInt()).isEqualTo(1);
  }
}
