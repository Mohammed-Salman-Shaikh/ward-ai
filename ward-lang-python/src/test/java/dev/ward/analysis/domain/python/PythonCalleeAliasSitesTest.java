package dev.ward.analysis.domain.python;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.analysis.domain.ir.FlowSite;
import dev.ward.analysis.domain.ir.FlowSiteKind;
import org.junit.jupiter.api.Test;

/** A call of a name that is bound to a dotted name is a call of that dotted name. */
class PythonCalleeAliasSitesTest {
  @Test
  void callOfANameBoundOnceToADottedNameIsACallOfThatName() {
    final FlowSite call =
        PythonFlowSitesTest.sites(
            "def f(c, v):\n    qn = c.ops.quote_name\n    qn(v)\n",
            "f"
        ).stream()
            .filter(site -> site.kind() == FlowSiteKind.CALL)
            .findFirst()
            .orElseThrow();
    assertThat(call.name()).isEqualTo("quote_name");
    assertThat(call.qualifier()).isEqualTo("c.ops");
  }

  @Test
  void callOfAModuleLevelAliasIsACallOfThatName() {
    final FlowSite call =
        PythonFlowSitesTest.sites("qn = c.ops.quote_name\ndef f(v):\n    qn(v)\n", "f").stream()
            .filter(site -> site.kind() == FlowSiteKind.CALL)
            .findFirst()
            .orElseThrow();
    assertThat(call.name()).isEqualTo("quote_name");
  }

  @Test
  void callOfANameThatIsReboundOrAParameterIsNotAnAlias() {
    assertThat(
        PythonFlowSitesTest.sites(
            "def f(c, v):\n    qn = c.ops.quote_name\n    qn = c.other\n    qn(v)\n",
            "f"
        ).stream()
            .filter(site -> site.kind() == FlowSiteKind.CALL)
            .map(FlowSite::name)
    ).containsExactly("qn");
    assertThat(
        PythonFlowSitesTest.sites("qn = c.ops.quote_name\ndef f(qn, v):\n    qn(v)\n", "f").stream()
            .filter(site -> site.kind() == FlowSiteKind.CALL)
            .map(FlowSite::name)
    ).containsExactly("qn");
  }
}
