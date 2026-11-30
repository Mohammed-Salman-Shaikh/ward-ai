package dev.ward.analysis.domain.python;

import static dev.ward.analysis.domain.python.PythonFlowSitesTest.everySite;
import static dev.ward.analysis.domain.python.PythonFlowSitesTest.sites;
import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.analysis.domain.ir.FlowSite;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The parameter sites that the Python lowering records for a web framework's handlers. */
class PythonParameterFlowSitesTest {
  @Test
  void decoratedHandlerParametersCarryTheDecoratorAndDefaultCall() {
    final List<FlowSite> found =
        sites("@app.get('/x')\ndef f(self, q: str, n=Query(1), request=None):\n    pass\n", "f");
    assertThat(found).extracting(FlowSite::name).containsExactly("q", "n");
    assertThat(found.get(0).annotations()).containsExactly(PythonParameterSites.ANY, "@get");
    assertThat(found.get(1).annotations())
        .containsExactly(PythonParameterSites.ANY, "@get", "Query");
  }

  @Test
  void undecoratedParametersAreNotSources() {
    assertThat(sites("def f(q):\n    pass\n", "f")).isEmpty();
  }

  @Test
  void everyParameterButTheReceiverCarriesTheAnyAnnotation() {
    final List<FlowSite> found = everySite("def f(self, q, n=1):\n    pass\n", "f");
    assertThat(found).extracting(FlowSite::name).containsExactly("q", "n");
    assertThat(found).allSatisfy(site -> assertThat(site.annotations()).contains("#parameter"));
  }
}
