package dev.ward.analysis.frontend.antlr;

import static dev.ward.analysis.frontend.antlr.JsxSyntaxTest.kindsOf;
import static dev.ward.analysis.frontend.antlr.JsxSyntaxTest.parse;
import static dev.ward.analysis.frontend.antlr.JsxSyntaxTest.parseText;
import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.analysis.domain.ir.AnalysisLanguage;
import dev.ward.analysis.domain.port.ParseResult;
import java.io.IOException;
import org.junit.jupiter.api.Test;

/** Comments inside JSX tags, between attributes and in closing tags. */
class JsxCommentSyntaxTest {
  @Test
  void tsxCommentsBetweenAttributesParse() throws IOException {
    final ParseResult result = parse(AnalysisLanguage.TYPESCRIPT, "jsx-attribute-comments.tsx");

    assertThat(result.diagnostics()).isEmpty();
    assertThat(kindsOf(result.tree())).contains("jsxAttribute", "jsxSelfClosingElement");
  }

  @Test
  void jsxCommentsBetweenAttributesParse() {
    final ParseResult result =
        parseText(
            AnalysisLanguage.JAVASCRIPT,
            "card.jsx",
            "const v = (\n  <div\n    // note\n    id=\"x\" /* last */\n  />\n);\n"
        );

    assertThat(result.diagnostics()).isEmpty();
    assertThat(kindsOf(result.tree())).contains("jsxAttribute");
  }

  @Test
  void tsxCommentInClosingTagParses() throws IOException {
    final ParseResult result = parse(AnalysisLanguage.TYPESCRIPT, "closing-tag-comment.tsx");

    assertThat(result.diagnostics()).isEmpty();
    assertThat(kindsOf(result.tree())).contains("jsxClosingElement");
  }
}
