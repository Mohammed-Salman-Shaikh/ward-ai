package dev.ward.application.gate;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.analysis.domain.ir.AnalysisFinding;
import dev.ward.analysis.domain.ir.AnalysisSeverity;
import dev.ward.analysis.domain.rule.RuleRunResult;
import dev.ward.domain.gate.GateResult;
import java.util.List;
import org.junit.jupiter.api.Test;

class AnalysisGateResultsTest {
  private static final int THIRD_LINE = 3;

  private static AnalysisFinding finding(final String ruleId, final String file, final int line) {
    return new AnalysisFinding(
        ruleId,
        AnalysisSeverity.ERROR,
        "message",
        file,
        line,
        1,
        null,
        List.of(),
        null,
        List.of()
    );
  }

  private static GateResult resultOf(final AnalysisFinding... findings) {
    return AnalysisGateResults.result(
        "ward",
        new RuleRunResult(List.of(findings), List.of(), List.of()),
        List.of()
    );
  }

  @Test
  void countsFilesWithoutAnalysisApartFromRuleFindings() {
    final GateResult result =
        resultOf(
            finding("syntax", "a.js", 1),
            finding("syntax", "a.js", 2),
            finding("syntax", "b.py", 1),
            finding("ward:java/rule", "C.java", THIRD_LINE)
        );
    assertThat(result.summary()).isEqualTo("0 rule(s), 1 finding(s), 2 file(s) without analysis");
  }

  @Test
  void leavesTheSummaryAloneWhenEveryFileWasParsed() {
    assertThat(resultOf(finding("ward:java/rule", "C.java", THIRD_LINE)).summary())
        .isEqualTo("0 rule(s), 1 finding(s)");
  }
}
