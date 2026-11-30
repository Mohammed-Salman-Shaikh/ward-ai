package dev.ward.analysis.frontend.antlr;

import static dev.ward.analysis.frontend.antlr.JsxSyntaxTest.kindsOf;
import static dev.ward.analysis.frontend.antlr.JsxSyntaxTest.parse;
import static dev.ward.analysis.frontend.antlr.JsxSyntaxTest.parseText;
import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.analysis.domain.ir.AnalysisLanguage;
import dev.ward.analysis.domain.port.ParseResult;
import java.io.IOException;
import org.junit.jupiter.api.Test;

/** A {@code <} that is not JSX keeps its TypeScript meaning: a cast, a comparison, a call. */
class JsxAmbiguityTest {
  @Test
  void tsxKeywordMemberWithTypeArgumentsIsACall() throws IOException {
    final ParseResult result =
        parse(AnalysisLanguage.TYPESCRIPT, "keyword-member-type-arguments.tsx");

    assertThat(result.diagnostics()).isEmpty();
    assertThat(kindsOf(result.tree())).contains("typeArguments", "arguments", "jsxElement");
  }

  @Test
  void typeScriptCastStaysATypeAssertion() throws IOException {
    final ParseResult result = parse(AnalysisLanguage.TYPESCRIPT, "type-assertion-cast.ts");

    assertThat(result.diagnostics()).isEmpty();
    assertThat(kindsOf(result.tree())).contains("typeArguments").doesNotContain("jsxElement");
  }

  @Test
  void typeScriptFileDoesNotParseJsxElements() {
    final ParseResult result =
        parseText(AnalysisLanguage.TYPESCRIPT, "view.ts", "const view = <div title=\"a\" />;\n");

    assertThat(result.diagnostics()).isNotEmpty();
    assertThat(kindsOf(result.tree())).doesNotContain("jsxElement");
  }

  @Test
  void tsxKeepsLessThanComparisons() {
    final ParseResult result =
        parseText(AnalysisLanguage.TYPESCRIPT, "compare.tsx", "const less = a < b && c > d;\n");

    assertThat(result.diagnostics()).isEmpty();
    assertThat(kindsOf(result.tree())).doesNotContain("jsxElement");
  }
}
