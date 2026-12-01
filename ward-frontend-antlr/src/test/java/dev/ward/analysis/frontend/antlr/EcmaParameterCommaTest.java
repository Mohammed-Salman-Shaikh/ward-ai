package dev.ward.analysis.frontend.antlr;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.analysis.domain.ir.AnalysisLanguage;
import dev.ward.analysis.domain.ir.SourceUnit;
import dev.ward.analysis.domain.port.ParseResult;
import java.util.List;
import org.junit.jupiter.api.Test;

/** A comma in a parameter list that has no parameter before it is a syntax error. */
class EcmaParameterCommaTest {
  @Test
  void loneOrDoubledCommaInParametersStaysASyntaxError() {
    for (final String source : List.of("function f(,) {}", "function f(a,,) {}", "(,) => 1;")) {
      assertThat(parseJavaScript(source).diagnostics()).as(source).isNotEmpty();
    }
  }

  private static ParseResult parseJavaScript(final String source) {
    return new AntlrLanguageFrontend()
        .parse(new SourceUnit("fixture", AnalysisLanguage.JAVASCRIPT, source));
  }
}
