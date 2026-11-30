package dev.ward.analysis.frontend.antlr;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.analysis.domain.ir.AnalysisLanguage;
import dev.ward.analysis.domain.ir.SourceUnit;
import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.domain.port.ParseResult;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * JSX in {@code .tsx} and {@code .jsx} units, and the TypeScript cast that must keep its meaning.
 */
class JsxSyntaxTest {
  private static final Path SYNTAX = Path.of("src/test/resources/syntax");

  private static final List<String> JSX_KINDS =
      List.of(
          "jsxElement",
          "jsxSelfClosingElement",
          "jsxOpeningElement",
          "jsxClosingElement",
          "jsxFragment",
          "jsxAttribute",
          "jsxSpreadAttribute",
          "jsxAttributeValue",
          "jsxExpressionContainer",
          "jsxText",
          "jsxElementName"
      );

  @Test
  void tsxComponentParsesWithEveryJsxNodeKind() throws IOException {
    final ParseResult result = parse(AnalysisLanguage.TYPESCRIPT, "component.tsx");

    assertThat(result.diagnostics()).isEmpty();
    assertThat(kindsOf(result.tree())).containsAll(JSX_KINDS);
  }

  @Test
  void tsxGenericFunctionExpressionParses() throws IOException {
    final ParseResult result =
        parse(AnalysisLanguage.TYPESCRIPT, "generic-function-expression.tsx");

    assertThat(result.diagnostics()).isEmpty();
    assertThat(kindsOf(result.tree())).contains("jsxSelfClosingElement", "typeParameters");
  }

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
  void tsxElementTypeArgumentsParse() throws IOException {
    final ParseResult result = parse(AnalysisLanguage.TYPESCRIPT, "jsx-type-arguments.tsx");

    assertThat(result.diagnostics()).isEmpty();
    assertThat(kindsOf(result.tree()))
        .contains("typeArguments", "jsxSelfClosingElement", "jsxClosingElement");
  }

  @Test
  void tsxBareGenericCallIsACall() throws IOException {
    final ParseResult result = parse(AnalysisLanguage.TYPESCRIPT, "bare-generic-call.tsx");

    assertThat(result.diagnostics()).isEmpty();
    assertThat(kindsOf(result.tree())).contains("arguments", "typeArguments");
    assertThat(kindsOf(result.tree())).doesNotContain("jsxElement", "jsxOpeningElement");
  }

  @Test
  void tsxCommentInClosingTagParses() throws IOException {
    final ParseResult result = parse(AnalysisLanguage.TYPESCRIPT, "closing-tag-comment.tsx");

    assertThat(result.diagnostics()).isEmpty();
    assertThat(kindsOf(result.tree())).contains("jsxClosingElement");
  }

  @Test
  void tsBareGenericCallParses() throws IOException {
    final ParseResult result = parse(AnalysisLanguage.TYPESCRIPT, "bare-generic-call.ts");

    assertThat(result.diagnostics()).isEmpty();
  }

  @Test
  void jsxComponentParsesWithEveryJsxNodeKind() throws IOException {
    final ParseResult result = parse(AnalysisLanguage.JAVASCRIPT, "component.jsx");

    assertThat(result.diagnostics()).isEmpty();
    assertThat(kindsOf(result.tree())).containsAll(JSX_KINDS);
  }

  @Test
  void tsxFragmentAndNamespacedNamesParse() {
    final ParseResult result =
        parseText(
            AnalysisLanguage.TYPESCRIPT,
            "frag.tsx",
            "const v = <><svg:rect x=\"1\" /><ui.Header/></>;\n"
        );

    assertThat(result.diagnostics()).isEmpty();
    assertThat(kindsOf(result.tree())).contains("jsxFragment", "jsxElementName");
  }

  static ParseResult parse(final AnalysisLanguage language, final String fixture)
      throws IOException {
    final String directory =
        fixture.endsWith(".tsx") ? "tsx" : fixture.endsWith(".jsx") ? "jsx" : "typescript";
    final String text =
        Files.readString(SYNTAX.resolve(directory).resolve(fixture), StandardCharsets.UTF_8);
    return parseText(language, fixture, text);
  }

  static ParseResult parseText(
      final AnalysisLanguage language,
      final String path,
      final String text
  ) {
    return new AntlrLanguageFrontend().parse(new SourceUnit(path, language, text));
  }

  static List<String> kindsOf(final SyntaxNode node) {
    return Stream.concat(
        Stream.of(node.kind()),
        node.children().stream().flatMap(child -> kindsOf(child).stream())
    )
        .toList();
  }
}
